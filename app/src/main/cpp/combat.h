#pragma once
#include <vector>
#include "flight.h"
// weapons, targets, damage and particles (no GL)
struct Vec { float x, y, z; };
inline Vec operator+(Vec a, Vec b) { return {a.x+b.x, a.y+b.y, a.z+b.z}; }
inline Vec operator-(Vec a, Vec b) { return {a.x-b.x, a.y-b.y, a.z-b.z}; }
inline Vec operator*(Vec a, float s) { return {a.x*s, a.y*s, a.z*s}; }
inline float dot(Vec a, Vec b) { return a.x*b.x + a.y*b.y + a.z*b.z; }
inline float len(Vec a) { return std::sqrt(dot(a, a)); }
inline Vec unit(Vec a) { float l = len(a); return l > 0 ? a * (1 / l) : Vec{0, 0, -1}; }
enum Ev { EV_GUN = 1, EV_MISSILE = 2, EV_BOOM = 4, EV_HIT = 8 };
struct Target { Vec p; bool turret; float hp, respawn, cool; bool enemy = false; float heading = 0, pitch = 0, roll = 0, evade = 0; };
enum Mission { FREE, DOGFIGHT, DEFEND, STRIKE };
struct Shot { Vec p, v; float life; bool missile; int target; };
struct Puff { Vec p, v; float life, size; bool fire; };
struct Combat {
    float health = 100, gunCool = 0, smoke = 0;
    int ammo = spec.ammo, missiles = spec.missiles, score = 0, events = 0, lock = -1, lastState = GROUND;
    std::vector<Target> targets; std::vector<Shot> shots; std::vector<Puff> puffs;
    int mission, result = 0;   // result: 1 won, 2 lost
    float baseHp = 100;
    Combat(int m = FREE) : mission(m) {
        if (m == DOGFIGHT || m == DEFEND) {
            for (int i = 0; i < (m == DEFEND ? 6 : 5); i++) {
                Target e{{(i - 2) * 280.f, 250.f + i * 20, (m == DEFEND ? -2600.f : -1700.f) - i * 250}, false, 50, 0, 1};
                e.enemy = true; e.heading = 3.14159f; targets.push_back(e);
            }
            return;
        }
        for (int i = 0; m == FREE && i < 12; i++)
            targets.push_back({{(i % 3 - 1) * 160.f, 90.f + (i % 4) * 40, -900.f - i * 170}, false, 20, 0, 0});
        for (Vec p : {Vec{450,8,-1900}, Vec{-450,8,-2500}, Vec{300,8,-3300}, Vec{-300,8,600}})
            targets.push_back({p, true, 100, 0, 2});
    }
    void puff(Vec p, Vec v, float life, float size, bool fire) {
        if (puffs.size() < 160) puffs.push_back({p, v, life, size, fire});
    }
    void boom(Vec p, float size) {
        for (int i = 0; i < 18; i++)
            puff(p, Vec{rnd(i,1,7)-.5f, rnd(i,2,7)-.5f, rnd(i,3,7)-.5f} * (size*8), 0.5f + rnd(i,4,7), size, i % 3 != 0);
        events |= EV_BOOM;
    }
    void damageTarget(Target& t, float d) {
        t.hp -= d; events |= EV_HIT;
        if (t.hp <= 0) { boom(t.p, t.turret ? 9 : 6); t.respawn = 40; score += t.enemy ? 300 : t.turret ? 250 : 100; if (mission) t.respawn = 1e9f; }
        else if (t.enemy && t.hp <= 20) t.evade = 3;
    }
    int remaining() const {
        int n = 0;
        for (const Target& t : targets) if (t.respawn <= 0 && (t.enemy || (mission == STRIKE && t.turret))) n++;
        return n;
    }
    void fly(Target& t, float dt, Vec pos, bool armed) {
        const Vec base{0, 30, -300};
        float dist = len(pos - t.p);
        if (dist < 90) t.evade = 2.5f;
        t.evade -= dt;
        Vec goal = armed ? pos : pos + Vec{0, 250, 0};
        if (mission == DEFEND && (!armed || dist > 600)) goal = base + Vec{0, 150, 0};
        if (t.evade > 0) goal = t.p + (t.p - pos) + Vec{200, 80, 0};
        Vec d = unit(goal - t.p);
        float turn = std::remainder(std::atan2(d.x, -d.z) - t.heading, 6.2831853f);
        turn = std::max(-0.7f * dt, std::min(0.7f * dt, turn));
        t.heading += turn;
        t.roll = dt > 0 ? turn / dt : 0;
        float want = std::asin(std::max(-0.6f, std::min(0.6f, d.y)));
        if (t.p.y < ground(t.p.x + std::sin(t.heading) * 200, t.p.z - std::cos(t.heading) * 200) + 90) want = 0.7f;
        t.pitch += std::max(-0.6f * dt, std::min(0.6f * dt, want - t.pitch));
        Vec f{std::sin(t.heading) * std::cos(t.pitch), std::sin(t.pitch), -std::cos(t.heading) * std::cos(t.pitch)};
        t.p = t.p + f * (90 * dt);
        t.p.y = std::max(t.p.y, ground(t.p.x, t.p.z) + 20);
        t.cool -= dt;
        if (result || t.cool > 0) return;
        if (armed && dist < 500 && dot(f, unit(pos - t.p)) > 0.97f) {
            t.cool = 0.5f;
            for (int k = 1; k < 5; k++) puff(t.p + f * (dist * k / 5), f * 200, 0.15f, 0.8f, true);
            damagePlane(*player, 4);
        } else if (mission == DEFEND && len(base - t.p) < 450) {
            t.cool = 1; baseHp -= 3; puff(base, {0, 8, 0}, 1, 8, true);
        }
    }
    Plane* player = nullptr;
    void damagePlane(Plane& pl, float d) {
        if (pl.state == CRASHED) return;
        health -= d / spec.armor; events |= EV_HIT;
        if (health <= 0) pl.crash();
    }
    void update(float dt, Plane& pl, bool gun, bool fireMissile) {
        dt = std::min(std::max(dt, 0.f), 0.05f);
        events = 0;
        player = &pl;
        Vec pos{pl.x, pl.y, pl.z};
        Vec fwd{std::sin(pl.heading) * std::cos(pl.pitch), std::sin(pl.pitch), -std::cos(pl.heading) * std::cos(pl.pitch)};
        if (pl.state == CRASHED && lastState != CRASHED) boom(pos, 8);
        if (pl.state != CRASHED && lastState == CRASHED) health = 100;
        lastState = pl.state;
        if (pl.state == GROUND && pl.speed < 1) { health = 100; ammo = spec.ammo; missiles = spec.missiles; }   // rearm
        bool armed = pl.state == AIR || pl.state == STALL;
        lock = -1; float best = 1500;
        for (size_t i = 0; i < targets.size(); i++) {
            Target& t = targets[i];
            if (t.respawn > 0) { if ((t.respawn -= dt) <= 0) t.hp = t.turret ? 100 : 20; continue; }
            Vec d = t.p - pos; float dist = len(d);
            if (armed && dist < best && dot(unit(d), fwd) > 0.9f) { best = dist; lock = (int)i; }
            if (t.enemy) {
                fly(t, dt, pos, armed);
                if (armed && dist < 16) { damagePlane(pl, 50); damageTarget(t, 100); }
                continue;
            }
            if (!t.turret && armed && dist < 16) { damagePlane(pl, 30); damageTarget(t, 100); }
            if (t.turret && armed && dist < 700 && (t.cool -= dt) <= 0) {   // flak
                t.cool = 1.6f; puff(pos + fwd * 15, {0, 3, 0}, 0.6f, 3, false); damagePlane(pl, 7);
            }
        }
        gunCool -= dt;
        if (gun && armed && ammo > 0 && gunCool <= 0) {
            gunCool = 0.1f; ammo--; events |= EV_GUN;
            shots.push_back({pos + fwd * 6, fwd * (700 + pl.speed), 1.4f, false, -1});
        }
        if (fireMissile && armed && missiles > 0) {
            missiles--; events |= EV_MISSILE;
            shots.push_back({pos + fwd * 5 + Vec{0,-1,0}, fwd * (pl.speed + 80), 5, true, lock});
        }
        for (size_t i = 0; i < shots.size();) {
            Shot& s = shots[i];
            if (s.missile) {
                Vec dir = unit(s.v);
                if (s.target >= 0 && targets[s.target].respawn <= 0)
                    dir = unit(dir + unit(targets[s.target].p - s.p) * (dt * 3));
                s.v = dir * std::min(450.f, len(s.v) + 250 * dt);
                puff(s.p, {0,0,0}, 0.5f, 1, false);
            }
            Vec a = s.p, step = s.v * dt; s.p = a + step; s.life -= dt;
            bool hit = false;
            for (Target& t : targets) {
                if (t.respawn > 0) continue;
                float u = std::min(1.f, std::max(0.f, dot(t.p - a, step) / std::max(0.001f, dot(step, step))));
                if (len(a + step * u - t.p) < (s.missile ? 22 : 14)) { damageTarget(t, s.missile ? 100 : 10 * spec.damage); hit = true; break; }
            }
            if (!hit && (s.p.y < 0 || s.p.y < ground(s.p.x, s.p.z))) { hit = true; if (s.missile) boom(s.p, 5); }
            if (hit || s.life <= 0) { shots[i] = shots.back(); shots.pop_back(); } else i++;
        }
        if (armed && health < 45 && (smoke -= dt) <= 0) { smoke = 0.07f; puff(pos - fwd * 5, {0,2,0}, 1, 2, health < 20); }
        if (mission && !result) {
            if (pl.state == CRASHED || baseHp <= 0) result = 2;
            else if (remaining() == 0) result = 1;
        }
        for (size_t i = 0; i < puffs.size();) {
            Puff& p = puffs[i]; p.p = p.p + p.v * dt; p.life -= dt;
            if (p.life <= 0) { puffs[i] = puffs.back(); puffs.pop_back(); } else i++;
        }
    }
};
