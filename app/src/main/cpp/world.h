#pragma once
#include <cmath>
#include <cstdlib>
#include <vector>
// procedural world: the same data drives drawing and collision
static const float CHUNK = 1400, CELL = 60;
static const int GRID = 20;   // island spans -600..600
enum Land { SEA, FOREST, MOUNTAIN, DESERT, CITY, BASE };
struct Box { float x, z, hw, hd, h, r, g, b; };
inline float rnd(int a, int b, int c) {
    unsigned n = a * 374761393u + b * 668265263u + c * 2246822519u;
    n = (n ^ (n >> 13)) * 1274126177u;
    return (n ^ (n >> 16)) % 10000 / 10000.f;
}
inline int landType(int cx, int cz) {
    if (cx == 0 && (cz == 0 || cz == -1)) return SEA;   // home runway
    if (cx == 1 && cz == -1) return CITY;
    if (cx == -1 && cz == -1) return MOUNTAIN;
    if (cx == -1 && cz == 0) return FOREST;
    if (cx == 1 && cz == -2) return BASE;
    if (cx == 0 && cz == -3) return DESERT;
    static const int t[10] = {SEA, SEA, SEA, FOREST, FOREST, MOUNTAIN, MOUNTAIN, DESERT, CITY, BASE};
    return t[(int)(rnd(cx, cz, 1) * 10)];
}
inline float vertexH(int cx, int cz, int i, int j) {
    int t = landType(cx, cz);
    if (t < FOREST || t > DESERT) return 0;
    float x = i * CELL - 600, z = j * CELL - 600;
    float e = 1 - (x * x + z * z) / (580.f * 580.f);
    if (e <= 0) return 0;
    float amp = t == MOUNTAIN ? 480.f : t == FOREST ? 130.f : 60.f;
    return amp * e * (t == MOUNTAIN ? e : 1) * (0.45f + 0.55f * rnd(cx * 31 + i, cz * 17 + j, 2));
}
inline std::vector<Box> boxes(int cx, int cz) {
    std::vector<Box> v;
    int t = landType(cx, cz);
    if (t == CITY) for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
        float a = rnd(cx + i, cz + j, 3);
        v.push_back({i * 160.f, j * 160.f, 35, 35, 30 + a * 130, .45f + a * .3f, .5f, .65f});
    }
    if (t == BASE) {
        for (int j = -1; j <= 1; j++) v.push_back({130, j * 130.f, 40, 45, 25, .55f, .58f, .5f});  // hangars
        v.push_back({-110, 0, 12, 12, 70, .8f, .8f, .82f});      // control tower
        v.push_back({-110, 0, 20, 20, 82, .2f, .35f, .6f});
        v.push_back({-160, 220, 30, 30, 14, .9f, .9f, .9f});     // radar
    }
    return v;
}
inline int chunkOf(float v) { return (int)std::floor(v / CHUNK + 0.5f); }
inline bool runway(float x, float z) {
    if (std::fabs(x) < 30 && z < 200 && z > -2000) return true;
    int cx = chunkOf(x), cz = chunkOf(z);
    return landType(cx, cz) == BASE && std::fabs(x - cx * CHUNK) < 30 && std::fabs(z - cz * CHUNK) < 450;
}
inline float ground(float x, float z) {
    int cx = chunkOf(x), cz = chunkOf(z);
    float lx = x - cx * CHUNK, lz = z - cz * CHUNK, best = 0;
    for (const Box& b : boxes(cx, cz))
        if (std::fabs(lx - b.x) < b.hw && std::fabs(lz - b.z) < b.hd && b.h > best) best = b.h;
    float u = (lx + 600) / CELL, w = (lz + 600) / CELL;
    if (u < 0 || w < 0 || u >= GRID || w >= GRID) return best;
    int i = (int)u, j = (int)w; u -= i; w -= j;
    // same diagonal as the mesh: (i,j)-(i+1,j+1)
    float a = vertexH(cx, cz, i, j), c = vertexH(cx, cz, i + 1, j + 1);
    float h = w >= u ? a + (vertexH(cx, cz, i, j + 1) - a) * (w - u) + (c - a) * u
                     : a + (vertexH(cx, cz, i + 1, j) - a) * (u - w) + (c - a) * w;
    return h > best ? h : best;
}
