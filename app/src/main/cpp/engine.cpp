#include <jni.h>
#include <GLES3/gl3.h>
#include <android/log.h>
#include <vector>
#include <map>
#include "combat.h"

struct Mat { float m[16]; };
static Mat identity() { return {{1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1}}; }
static Mat operator*(const Mat& a, const Mat& b) {
    Mat r{};
    for (int c = 0; c < 4; c++) for (int i = 0; i < 4; i++)
        for (int k = 0; k < 4; k++) r.m[c*4+i] += a.m[k*4+i] * b.m[c*4+k];
    return r;
}
static Mat translate(float x, float y, float z) { Mat r = identity(); r.m[12]=x; r.m[13]=y; r.m[14]=z; return r; }
static Mat rotate(int axis, float a) {   // 0=x 1=y 2=z
    Mat r = identity(); int i = (axis+1)%3, j = (axis+2)%3;
    r.m[i*4+i] = r.m[j*4+j] = std::cos(a);
    r.m[i*4+j] = std::sin(a); r.m[j*4+i] = -std::sin(a);
    return r;
}
static Mat perspective(float aspect) {
    float f = 1.f / std::tan(0.55f), n = 2, fa = 6000;
    Mat r{}; r.m[0]=f/aspect; r.m[5]=f; r.m[10]=(fa+n)/(n-fa); r.m[11]=-1; r.m[14]=2*fa*n/(n-fa);
    return r;
}

struct Mesh { GLuint vao = 0, vbo = 0; GLsizei count = 0; };
static Plane plane;
static GLuint program; static GLint mvpLoc;
static Mesh foe, jet, sea, grid, field, gear;
static float aspect = 2;
static int radius = 2; static GLint fogLoc;
static Combat combat;
static Mesh mRed, mGrey, mYellow, mWhite, mFire, mSmoke;
static float aim[2], lockPos[2]; static bool locked = false;

struct V { float x, y, z; };
static void tri(std::vector<float>& d, V a, V b, V c, V col) {
    V u{b.x-a.x, b.y-a.y, b.z-a.z}, w{c.x-a.x, c.y-a.y, c.z-a.z};
    V n{u.y*w.z-u.z*w.y, u.z*w.x-u.x*w.z, u.x*w.y-u.y*w.x};
    float len = std::sqrt(n.x*n.x+n.y*n.y+n.z*n.z);
    float s = len > 0 ? 0.55f + 0.45f * std::fabs(n.y*0.8f + n.x*0.5f + n.z*0.3f) / len : 1;
    for (V p : {a, b, c}) d.insert(d.end(), {p.x, p.y, p.z, col.x*s, col.y*s, col.z*s});
}
static Mesh upload(const std::vector<float>& d) {
    Mesh m;
    glGenVertexArrays(1, &m.vao); glBindVertexArray(m.vao);
    glGenBuffers(1, &m.vbo); glBindBuffer(GL_ARRAY_BUFFER, m.vbo);
    glBufferData(GL_ARRAY_BUFFER, d.size()*sizeof(float), d.data(), GL_STATIC_DRAW);
    for (int i = 0; i < 2; i++) {
        glEnableVertexAttribArray(i);
        glVertexAttribPointer(i, 3, GL_FLOAT, GL_FALSE, 6*sizeof(float), (void*)(i*3*sizeof(float)));
    }
    m.count = (GLsizei)(d.size()/6);
    return m;
}
static Mesh buildJet(bool enemy = false, int paint = 0) {
    std::vector<float> d;
    V grey{.45f,.47f,.55f}, dark{.22f,.23f,.3f}, purple{.45f,.12f,.85f}, glass{.08f,.15f,.45f}, fire{1,.6f,.1f};
    if (enemy) { grey = {.6f,.16f,.14f}; dark = {.25f,.08f,.08f}; purple = {1,.8f,.1f}; }
    if (paint == 1) { grey = {.2f,.45f,.75f}; purple = {1,.8f,.1f}; }
    if (paint == 2) { grey = {.35f,.45f,.28f}; purple = {.8f,.55f,.1f}; }
    if (paint == 3) { grey = {.14f,.14f,.18f}; purple = {.7f,.2f,1}; }
    V nose{0,0,-5}, top{0,.7f,0}, bot{0,-.5f,0};
    for (float s : {-1.f, 1.f}) {
        V side{s*.9f,0,0}, tail{s*.7f,0,3.5f}, tt{0,.5f,3.5f}, tb{0,-.35f,3.5f};
        tri(d, nose, side, top, grey);  tri(d, nose, bot, side, dark);
        tri(d, top, side, tail, grey);  tri(d, top, tail, tt, grey);
        tri(d, bot, tail, side, dark);  tri(d, bot, tb, tail, dark);
        tri(d, tt, tail, tb, fire);
        tri(d, {s*.8f,0,-1}, {s*4.8f,0,2}, {s*.8f,0,2.4f}, grey);      // wing
        tri(d, {s*2.6f,.02f,.6f}, {s*4.8f,.02f,2}, {s*2.6f,.02f,1.1f}, purple);
        tri(d, {s*.6f,0,2.2f}, {s*2.4f,0,4.3f}, {s*.6f,0,3.8f}, dark);  // tailplane
        tri(d, {s*.6f,.3f,1.4f}, {s*1.3f,2.2f,3.8f}, {s*.6f,.3f,3.4f}, dark); // fin
        tri(d, {0,.45f,-3}, {s*.45f,.45f,-1.6f}, {0,1.05f,-1.6f}, glass);
        tri(d, {0,1.05f,-1.6f}, {s*.45f,.45f,-1.6f}, {0,.72f,-.2f}, glass);
    }
    return upload(d);
}
static void quad(std::vector<float>& d, float x0, float x1, float z0, float z1, V c) {
    tri(d, {x0,0,z0}, {x0,0,z1}, {x1,0,z1}, c); tri(d, {x0,0,z0}, {x1,0,z1}, {x1,0,z0}, c);
}
static void buildField() {
    std::vector<float> d;
    quad(d, -200, 200, -2100, 300, {.2f,.45f,.18f});
    quad(d, -30, 30, -2000, 200, {.22f,.22f,.25f});
    for (float z = -1980; z < 180; z += 60) quad(d, -1, 1, z, z + 30, {1,1,1});
    for (float z = -1900; z < 200; z += 200) quad(d, 60, 90, z, z + 40, {.6f,.6f,.65f});
    field = upload(d);
    d.clear();
    for (V p : {V{0,0,-2.5f}, V{-1.3f,0,1}, V{1.3f,0,1}}) {
        tri(d, {p.x-.1f,0,p.z}, {p.x+.1f,0,p.z}, {p.x,-1.7f,p.z}, {.5f,.5f,.5f});
        tri(d, {p.x,-1.4f,p.z-.4f}, {p.x,-2,p.z}, {p.x,-1.4f,p.z+.4f}, {.05f,.05f,.05f});
    }
    gear = upload(d);
}
static std::map<std::pair<int,int>, Mesh> chunks;
static void flat(std::vector<float>& d, float hw, float hd, float y, V c, float x = 0, float z = 0) {
    tri(d, {x-hw,y,z-hd}, {x-hw,y,z+hd}, {x+hw,y,z+hd}, c); tri(d, {x-hw,y,z-hd}, {x+hw,y,z+hd}, {x+hw,y,z-hd}, c);
}
static Mesh buildChunk(int cx, int cz) {
    std::vector<float> d;
    int t = landType(cx, cz);
    if (t >= FOREST && t <= DESERT) for (int i = 0; i < GRID; i++) for (int j = 0; j < GRID; j++) {
        auto P = [&](int a, int b) { return V{a*CELL-600, vertexH(cx, cz, a, b), b*CELL-600}; };
        V q[2][3] = {{P(i,j), P(i,j+1), P(i+1,j+1)}, {P(i,j), P(i+1,j+1), P(i+1,j)}};
        for (auto& f : q) {
            float h = (f[0].y + f[1].y + f[2].y) / 3;
            if (h <= 0) continue;
            V c = t == DESERT || h < 12 ? V{.85f,.72f,.42f} : h > 280 ? V{.95f,.95f,1}
                : h > 140 ? V{.45f,.4f,.36f} : V{.22f,.55f,.2f};
            tri(d, f[0], f[1], f[2], c);
        }
    }
    if (t == FOREST) for (int n = 0; n < 90; n++) {
        float x = rnd(cx, n, 4) * 900 - 450, z = rnd(n, cz, 5) * 900 - 450;
        float y = ground(cx*CHUNK + x, cz*CHUNK + z);
        if (y < 10) continue;
        V a{x-9,y,z-6}, b{x+9,y,z-6}, c{x,y,z+10}, top{x,y+28,z}, col{.08f,.35f,.14f};
        tri(d, a, b, top, col); tri(d, b, c, top, col); tri(d, c, a, top, col);
    }
    if (t == CITY) flat(d, 450, 450, .3f, {.35f,.36f,.4f});
    if (t == BASE) {
        flat(d, 260, 520, .2f, {.3f,.45f,.22f});
        flat(d, 30, 450, .5f, {.22f,.22f,.25f});
        for (int z = -420; z < 420; z += 70) flat(d, 1.5f, 18, .8f, {1,1,1}, 0, z);
    }
    for (const Box& b : boxes(cx, cz)) {
        float x0 = b.x-b.hw, x1 = b.x+b.hw, z0 = b.z-b.hd, z1 = b.z+b.hd;
        V c{b.r, b.g, b.b}, k[4] = {{x0,0,z0}, {x1,0,z0}, {x1,0,z1}, {x0,0,z1}};
        for (int i = 0; i < 4; i++) {
            V p = k[i], q = k[(i+1)%4];
            tri(d, p, q, {q.x,b.h,q.z}, c); tri(d, p, {q.x,b.h,q.z}, {p.x,b.h,p.z}, c);
        }
        flat(d, b.hw, b.hd, b.h, c, b.x, b.z);
    }
    return upload(d);
}
// keep a 7x7 area loaded, building at most one chunk per frame
static void stream() {
    int px = chunkOf(plane.x), pz = chunkOf(plane.z);
    for (auto it = chunks.begin(); it != chunks.end();) {
        if (std::abs(it->first.first - px) > radius + 1 || std::abs(it->first.second - pz) > radius + 1) {
            glDeleteVertexArrays(1, &it->second.vao); glDeleteBuffers(1, &it->second.vbo);
            it = chunks.erase(it);
        } else ++it;
    }
    for (int r = 0; r <= radius; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) {
        std::pair<int,int> key{px+i, pz+j};
        if (!chunks.count(key)) { chunks[key] = buildChunk(key.first, key.second); return; }
    }
}
static void draw(const Mesh& m, const Mat& mvp, GLenum mode) {
    glUniformMatrix4fv(mvpLoc, 1, GL_FALSE, mvp.m);
    glBindVertexArray(m.vao);
    glDrawArrays(mode, 0, m.count);
}

static Mesh ball(float r, float g, float b) {
    std::vector<float> d; V c{r,g,b}, up{0,1,0}, dn{0,-1,0}, k[4] = {{1,0,0}, {0,0,1}, {-1,0,0}, {0,0,-1}};
    for (int i = 0; i < 4; i++) { tri(d, k[i], up, k[(i+1)%4], c); tri(d, k[i], k[(i+1)%4], dn, c); }
    return upload(d);
}
static Mat scale(float x, float y, float z) { Mat m = identity(); m.m[0] = x; m.m[5] = y; m.m[10] = z; return m; }
static bool project(const Mat& vp, Vec p, float* out) {
    float x = vp.m[0]*p.x + vp.m[4]*p.y + vp.m[8]*p.z + vp.m[12];
    float y = vp.m[1]*p.x + vp.m[5]*p.y + vp.m[9]*p.z + vp.m[13];
    float w = vp.m[3]*p.x + vp.m[7]*p.y + vp.m[11]*p.z + vp.m[15];
    if (w <= 0) return false;
    out[0] = x / w; out[1] = y / w; return true;
}
static void drawCombat(const Mat& vp) {
    Vec me{plane.x, plane.y, plane.z};
    auto at = [&](const Mesh& m, Vec p, float sx, float sy, float sz) {
        Vec r = p - me; draw(m, vp * translate(r.x, r.y, r.z) * scale(sx, sy, sz), GL_TRIANGLES);
    };
    for (const Target& t : combat.targets) {
        if (t.respawn > 0) continue;
        if (t.enemy) {
            Vec r = t.p - me;
            draw(foe, vp * translate(r.x, r.y, r.z) * rotate(1, -t.heading) * rotate(0, t.pitch) * rotate(2, -t.roll) * scale(1.8f, 1.8f, 1.8f), GL_TRIANGLES);
        }
        else if (t.turret) { at(mGrey, t.p, 22, 8, 22); at(mYellow, t.p + Vec{0,12,0}, 4, 9, 4); }
        else at(mRed, t.p, 9, 11, 9);
    }
    for (const Shot& s : combat.shots) at(s.missile ? mWhite : mYellow, s.p, .8f, .8f, .8f);
    for (const Puff& p : combat.puffs) { float z = p.size * std::min(1.f, p.life + .3f); at(p.fire ? mFire : mSmoke, p.p, z, z, z); }
}
static GLuint shader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr); glCompileShader(s);
    GLint ok = 0; glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) { char log[512]; glGetShaderInfoLog(s, 512, nullptr, log); __android_log_print(ANDROID_LOG_ERROR, "Sky", "%s", log); }
    return s;
}
#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL Java_com_skywarriors_game_NativeBridge_##name

JNI(void, init)(JNIEnv*, jclass) {
    program = glCreateProgram();
    glAttachShader(program, shader(GL_VERTEX_SHADER,
        "#version 300 es\nlayout(location=0) in vec3 p; layout(location=1) in vec3 c; uniform mat4 m; out vec3 v; out float d;\n"
        "void main(){ v=c; gl_Position=m*vec4(p,1.0); d=gl_Position.w; }"));
    glAttachShader(program, shader(GL_FRAGMENT_SHADER,
        "#version 300 es\nprecision mediump float; in vec3 v; in float d; uniform vec2 f; out vec4 o; void main(){ o=vec4(mix(v,vec3(0.45,0.65,0.95),clamp((d-f.x)/f.y,0.0,1.0)),1.0); }"));
    glLinkProgram(program);
    mvpLoc = glGetUniformLocation(program, "m");
    fogLoc = glGetUniformLocation(program, "f");
    jet = buildJet(false, spec.paint);
    foe = buildJet(true);
    buildField();
    mRed = ball(.9f,.12f,.15f); mGrey = ball(.3f,.32f,.36f); mYellow = ball(1,.85f,.2f);
    mWhite = ball(.95f,.95f,.95f); mFire = ball(1,.5f,.05f); mSmoke = ball(.35f,.35f,.38f);
    chunks.clear();   // old GL objects died with the context
    std::vector<float> d;
    V blue{.04f,.25f,.5f};
    tri(d, {-4000,0,-4000}, {-4000,0,4000}, {4000,0,4000}, blue);
    tri(d, {-4000,0,-4000}, {4000,0,4000}, {4000,0,-4000}, blue);
    sea = upload(d);
    d.clear();
    for (float i = -2000; i <= 2000; i += 100)
        for (V p : {V{i,0,-2000}, V{i,0,2000}, V{-2000,0,i}, V{2000,0,i}})
            d.insert(d.end(), {p.x, 0, p.z, .35f, .6f, .85f});
    grid = upload(d);
}
JNI(void, resize)(JNIEnv*, jclass, jint w, jint h) { glViewport(0, 0, w, h); aspect = h > 0 ? (float)w/h : 1; }
JNI(void, frame)(JNIEnv*, jclass, jfloat dt, jfloat sx, jfloat sy, jfloat thr, jfloat camYaw, jfloat camPitch, jfloat dist, jint flags) {
    if (flags & 2) plane.barrelRoll();
    if (dt > 0) {
        plane.update(dt, sx, sy, thr);
        combat.update(dt, plane, flags & 4, flags & 8);
    }
    bool cockpit = flags & 1;
    if (plane.state == CRASHED) glClearColor(.8f, .3f, .1f, 1); else glClearColor(.45f, .65f, .95f, 1);
    glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    glUseProgram(program);
    glUniform2f(fogLoc, 400.f + radius * 550, radius * 900.f + 500);
    float roll = plane.roll + plane.spin;
    camPitch = std::max(camPitch, std::asin(std::max(-1.f, std::min(0.f, (1 - plane.y) / dist))));
    Mat view = cockpit
        ? rotate(0, camPitch - 0.25f) * rotate(1, camYaw) * translate(0, -1, -1.5f)
            * rotate(2, roll) * rotate(0, -plane.pitch) * rotate(1, plane.heading)
        : translate(0, -2, -dist) * rotate(0, camPitch) * rotate(1, plane.heading + camYaw);
    Mat vp = perspective(aspect) * view;
    Mat world = vp * translate(-plane.x, -plane.y, -plane.z);
    glDisable(GL_DEPTH_TEST);   // flat ground layers: painter's order
    draw(sea, vp * translate(0, -plane.y, 0), GL_TRIANGLES);
    draw(grid, vp * translate(-std::fmod(plane.x, 100.f), -plane.y, -std::fmod(plane.z, 100.f)), GL_LINES);
    draw(field, world, GL_TRIANGLES);
    glEnable(GL_DEPTH_TEST);
    stream();
    for (auto& c : chunks) {
        float x = c.first.first*CHUNK - plane.x, z = c.first.second*CHUNK - plane.z;
        if (vp.m[3]*x - vp.m[7]*plane.y + vp.m[11]*z + vp.m[15] < -1100) continue;
        draw(c.second, vp * translate(x, -plane.y, z), GL_TRIANGLES);
    }
    drawCombat(vp);
    Vec f{std::sin(plane.heading) * std::cos(plane.pitch), std::sin(plane.pitch), -std::cos(plane.heading) * std::cos(plane.pitch)};
    project(vp, f * 400, aim);
    locked = combat.lock >= 0 && project(vp, combat.targets[combat.lock].p - Vec{plane.x, plane.y, plane.z}, lockPos);
    if (cockpit || plane.state == CRASHED) return;
    Mat model = rotate(1, -plane.heading) * rotate(0, plane.pitch) * rotate(2, -roll);
    draw(jet, vp * model, GL_TRIANGLES);
    if (plane.y < 30) draw(gear, vp * model, GL_TRIANGLES);
}
JNI(jfloat, speed)(JNIEnv*, jclass) { return plane.speed; }
JNI(jfloat, altitude)(JNIEnv*, jclass) { return plane.y - GEAR; }
JNI(jfloat, pitch)(JNIEnv*, jclass) { return plane.pitch; }
JNI(jfloat, roll)(JNIEnv*, jclass) { return plane.roll + plane.spin; }
JNI(jint, state)(JNIEnv*, jclass) { return plane.state; }
JNI(void, start)(JNIEnv* env, jclass, jint mission, jfloatArray data, jint quality) {
    float v[7];
    env->GetFloatArrayRegion(data, 0, 7, v);
    spec = {v[0], v[1], v[2], v[3], (int)v[4], (int)v[5], (int)v[6]};
    radius = quality + 1;
    plane = Plane(); combat = Combat(mission); locked = false;
}
JNI(void, hud)(JNIEnv* env, jclass, jfloatArray out) {
    float v[34] = {combat.health, (float)combat.ammo, (float)combat.missiles, (float)combat.score,
        aim[0], aim[1], lockPos[0], lockPos[1], locked ? 1.f : 0.f, (float)combat.events,
        (float)combat.result, combat.baseHp, (float)combat.remaining()};
    int n = 0;   // radar blips: right/forward, 2500 m range
    float c = std::cos(plane.heading), sn = std::sin(plane.heading);
    for (const Target& t : combat.targets) {
        if (t.respawn > 0 || n == 10) continue;
        float dx = t.p.x - plane.x, dz = t.p.z - plane.z;
        float a = (dx*c + dz*sn) / 2500, b = (dx*sn - dz*c) / 2500, l = std::max(1.f, std::sqrt(a*a + b*b));
        v[14 + n*2] = a / l; v[15 + n*2] = b / l; n++;
    }
    v[13] = (float)n;
    env->SetFloatArrayRegion(out, 0, 34, v);
}
