#pragma once
#include <algorithm>
#include <cmath>
#include "world.h"
// flight physics, no Android or GL dependencies
enum State { GROUND = 0, AIR = 1, STALL = 2, CRASHED = 3 };
static const float GEAR = 2.f;
struct Spec { float speed = 1, turn = 1, armor = 1, damage = 1; int ammo = 300, missiles = 6, paint = 0; };
inline Spec spec;   // chosen aircraft and upgrades
struct Plane {
    float x = 0, y = GEAR, z = 100, heading = 0, pitch = 0, roll = 0, speed = 0;
    float spin = 0, timer = 0;          // barrel roll angle, crash timer
    int state = GROUND;
    void barrelRoll() { if (state == AIR && spin == 0 && y > 40) spin = 0.001f; }
    void update(float dt, float sx, float sy, float thr) {
        dt = std::min(std::max(dt, 0.f), 0.05f);
        if (state == CRASHED) { if ((timer -= dt) <= 0) *this = Plane(); return; }
        float k = std::min(1.f, dt * 3.f);
        if (state == GROUND) {
            float a = thr < 0.05f ? -25.f : (thr * 190 * spec.speed - speed) * 0.15f;
            speed = std::max(0.f, speed + a * dt);
            heading += sx * std::min(speed, 30.f) / 30.f * 0.5f * dt;
            roll = pitch = 0;
            if (speed >= 65 && sy > 0.25f) { state = AIR; y = GEAR + 0.2f; pitch = 0.1f; }
            else if (speed > 5 && !runway(x, z)) { crash(); return; }
        } else {
            roll += (sx * 1.25f - roll) * k;
            pitch += (sy * 0.8f - pitch) * k;
            speed += ((thr * 190 * spec.speed - speed) * 0.15f - 9.8f * std::sin(pitch)) * dt;
            speed = std::max(20.f, speed);
            state = speed < 55 ? STALL : AIR;
            float turn = 14.f * spec.turn * std::tan(roll) / std::max(speed, 60.f);
            heading += turn * dt;
            if (spin > 0) { spin += dt * 5.2f; if (spin >= 6.2831853f) spin = 0; }
        }
        float flat = std::cos(pitch) * speed * dt;
        x += std::sin(heading) * flat;
        z -= std::cos(heading) * flat;
        if (state == GROUND) return;
        float vy = std::sin(pitch) * speed - (state == STALL ? (55 - speed) * 1.2f : 0.f);
        y = std::min(2000.f, y + vy * dt);
        float g = ground(x, z);
        if (g > 0 && y - GEAR < g) { crash(); return; }
        if (y <= GEAR && vy <= 0) {
            bool soft = vy > -10 && std::fabs(roll) < 0.25f && speed < 115 && spin == 0;
            if (soft && runway(x, z)) { state = GROUND; y = GEAR; pitch = roll = 0; }
            else crash();
        }
    }
    void crash() { state = CRASHED; timer = 2.5f; speed = 0; spin = 0; y = std::max(y, GEAR); }
};
