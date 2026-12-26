package com.skywarriors.game;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/* flight HUD: joystick, throttle, neon buttons, radar, map, pause; drag to orbit, pinch to zoom */
final class ControlsView extends View {
    volatile float stickX, stickY, pitchBtn, throttle, camYaw, camPitch = 0.25f, camDist = 18, speed, altitude, pitch, roll, tiltX, tiltY, fps;
    volatile boolean cockpit, tilt, rollRequest, recalibrate, gun, missileRequest, paused, mapOpen;
    volatile int state;
    final float[] hud = new float[34];

    static final int PAUSE = 0, CAM = 1, CTRL = 2, ROLL = 3, MAP = 4, UP = 5, DOWN = 6, BOOST = 7, BRAKE = 8,
            FIRE = 9, MISSILE = 10, SWAP = 11, COUNT = 12, STICK = 20, BAR = 21, ORBIT = 22, ZOOM = 23, NONE = -1;
    final float[] bx = new float[COUNT], by = new float[COUNT], br = new float[COUNT];
    private final float[] glow = new float[COUNT];
    private final int[] role = new int[32];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float lastX, lastY, lastGap;
    private long last;
    int weapon;   // 0 gun, 1 missile: what the big fire button shoots

    ControlsView(Context c) { super(c); release(); }

    float u() { return Math.min(getHeight() / 100f, getWidth() / 178f); }
    void layout() {
        float u = u(), w = getWidth(), h = getHeight();
        for (int i = PAUSE; i <= MAP; i++) place(i, w - u * (8 + i * 13), u * 8, u * 5.8f);
        place(UP, u * 49, h - u * 28, u * 7); place(DOWN, u * 49, h - u * 11, u * 7);
        place(BOOST, w - u * 8, h - u * 68, u * 6); place(BRAKE, w - u * 8, h - u * 9, u * 7);
        place(FIRE, w - u * 27, h - u * 19, u * 11); place(MISSILE, w - u * 46, h - u * 11, u * 7.5f);
        place(SWAP, w - u * 25, h - u * 40, u * 6);
    }
    private void place(int i, float x, float y, float r) { bx[i] = x; by[i] = y; br[i] = r; }
    float stickCx() { return u() * 23; }
    float stickCy() { return getHeight() - u() * 23; }
    float barX() { return getWidth() - u() * 8; }
    float barTop() { return getHeight() - u() * 59; }
    float barBottom() { return getHeight() - u() * 21; }

    void release() {
        java.util.Arrays.fill(role, NONE);
        stickX = stickY = pitchBtn = 0; gun = false;
    }
    private boolean has(int what) { for (int r : role) if (r == what) return true; return false; }
    private static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }
    private void exit() { ((Activity) getContext()).finish(); }

    private void press(int b) {
        glow[b] = 1;
        if (b == PAUSE) { release(); paused = true; }
        else if (b == CAM) { cockpit = !cockpit; camYaw = 0; camPitch = 0.25f; }
        else if (b == CTRL) { tilt = !tilt; recalibrate = true; tiltX = tiltY = stickX = stickY = 0; Store.put(getContext(), "tilt", tilt ? 1 : 0); }
        else if (b == ROLL) rollRequest = true;
        else if (b == MAP) { release(); mapOpen = true; }
        else if (b == SWAP) { weapon = 1 - weapon; gun = false; }
        else if (b == MISSILE || (b == FIRE && weapon == 1)) missileRequest = true;
    }
    private void held() {
        gun = weapon == 0 && has(FIRE);
        pitchBtn = has(UP) ? 0.8f : has(DOWN) ? -0.8f : 0;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        layout();
        int action = e.getActionMasked(), i = e.getActionIndex(), id = e.getPointerId(i) & 31;
        boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
        float u = u(), x = e.getX(i), y = e.getY(i), w = getWidth(), h = getHeight();
        if (paused || mapOpen) {
            if (down && mapOpen) mapOpen = false;
            else if (down && Math.abs(x - w / 2) < u * 32) {
                if (Math.abs(y - h * 0.45f) < u * 7) paused = false;
                else if (Math.abs(y - h * 0.65f) < u * 7) exit();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) { release(); return true; }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            if (role[id] == STICK) stickX = stickY = 0;
            role[id] = NONE; held(); return true;
        }
        if (down) {
            if (action == MotionEvent.ACTION_DOWN) release();
            if (hud[10] > 0 && Math.abs(x - w / 2) < u * 24 && Math.abs(y - h * 0.55f) < u * 7) { exit(); return true; }
            if (Math.hypot(x - u * 15, y - u * 33) < u * 12) { press(MAP); return true; }   // radar
            int hit = NONE;
            for (int b = 0; b < COUNT; b++) if (Math.hypot(x - bx[b], y - by[b]) <= br[b] * 1.15f) hit = b;
            if (hit == NONE) {
                if (!tilt && Math.hypot(x - stickCx(), y - stickCy()) < u * 24) hit = STICK;
                else if (Math.abs(x - barX()) < u * 8 && y > barTop() - u && y < barBottom() + u) hit = BAR;
                else if (!has(ORBIT)) { hit = ORBIT; lastX = x; lastY = y; }
                else { hit = ZOOM; lastGap = 0; }
            }
            role[id] = hit;
            if (hit < COUNT) press(hit);
            if (paused || mapOpen) return true;
        }
        int zoom = -1;
        for (int k = 0; k < e.getPointerCount(); k++) if (role[e.getPointerId(k) & 31] == ZOOM) zoom = k;
        for (int k = 0; k < e.getPointerCount(); k++) {
            int what = role[e.getPointerId(k) & 31];
            float px = e.getX(k), py = e.getY(k);
            if (what == STICK) {
                stickX = clamp((px - stickCx()) / (u * 16), -1, 1);
                stickY = clamp((py - stickCy()) / (u * 16), -1, 1);
            } else if (what == BAR) {
                throttle = clamp((barBottom() - py) / (barBottom() - barTop()), 0, 1);
            } else if (what == ORBIT) {
                if (zoom >= 0) {
                    float gap = (float) Math.hypot(px - e.getX(zoom), py - e.getY(zoom));
                    if (lastGap > 0 && gap > 0) camDist = clamp(camDist * lastGap / gap, 9, 60);
                    lastGap = gap;
                } else {
                    camYaw += (px - lastX) * 0.006f;
                    camPitch = clamp(camPitch + (py - lastY) * 0.004f, -0.2f, 1.2f);
                }
                lastX = px; lastY = py;
            }
        }
        held();
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        layout();
        float u = u(), w = getWidth(), h = getHeight();
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        if (!paused && !mapOpen) {
            if (has(BOOST)) throttle = Math.min(1, throttle + dt * 0.6f);
            if (has(BRAKE)) throttle = 0;
        }
        if (cockpit) drawCockpit(c, u, w, h);

        // flight data, health, radar
        Ui.panel(c, u * 2, u * 2, u * 46, u * 18, Ui.CYAN, 0);
        text(c, "SPD " + Math.round(speed * 3.6f) + " km/h", u * 5, u * 8, u * 4, Ui.CYAN, false);
        text(c, "ALT " + Math.round(altitude) + " m", u * 5, u * 13, u * 4, 0xFFFFFFFF, false);
        float hp = clamp(hud[0] / 100, 0, 1);
        p.setColor(0x60FFFFFF); c.drawRect(u * 5, u * 15, u * 43, u * 16.5f, p);
        p.setColor(hp > 0.45f ? Ui.CYAN : Ui.RED); c.drawRect(u * 5, u * 15, u * (5 + 38 * hp), u * 16.5f, p);
        radar(c, u * 15, u * 33, u * 11);
        text(c, "FPS " + Math.round(fps), u * 3, u * 49, u * 3, 0xAAFFFFFF, false);

        // joystick
        float sx = stickCx(), sy = stickCy();
        if (!tilt) {
            p.setColor(0x700A0C1E); c.drawCircle(sx, sy, u * 17, p);
            ring(c, sx, sy, u * 17, Ui.PURPLE, u * 0.7f); ring(c, sx, sy, u * 11, 0x6029D9FF, u * 0.3f);
            Ui.icon(c, Ui.UP, sx, sy - u * 14, u * 2.5f, Ui.CYAN); Ui.icon(c, Ui.DOWN, sx, sy + u * 14, u * 2.5f, Ui.CYAN);
            float kx = sx + stickX * u * 16, ky = sy + stickY * u * 16;
            p.setColor(0xD0241463); c.drawCircle(kx, ky, u * 7.5f, p);
            ring(c, kx, ky, u * 7.5f, Ui.CYAN, u * (has(STICK) ? 1.4f : 0.7f));
            Ui.icon(c, Ui.PLANE, kx, ky, u * 4, 0xFFFFFFFF);
        }
        // throttle
        float top = barTop(), bot = barBottom(), ty = bot - throttle * (bot - top), bx0 = barX();
        Ui.panel(c, bx0 - u * 3.5f, top - u, bx0 + u * 3.5f, bot + u, Ui.PURPLE, 0);
        for (int i = 0; i < 10; i++) {
            float y = bot - (i + 1) * (bot - top) / 10;
            p.setColor(throttle > i / 10f + 0.02f ? (i > 7 ? Ui.GOLD : Ui.CYAN) : 0x30FFFFFF);
            c.drawRect(bx0 - u * 2, y + u * 0.5f, bx0 + u * 2, y + (bot - top) / 10, p);
        }
        p.setColor(0xFFFFFFFF); c.drawRect(bx0 - u * 5, ty - u, bx0 + u * 5, ty + u, p);

        int[] icons = {Ui.PAUSE, Ui.CAMERA, Ui.TILT, Ui.ROLL, Ui.MAP, Ui.UP, Ui.DOWN, Ui.BOOST, Ui.BRAKE,
                weapon == 0 ? Ui.GUN : Ui.MISSILE, Ui.MISSILE, Ui.SWAP};
        for (int i = 0; i < COUNT; i++) {
            boolean on = has(i) || (i == CTRL && tilt) || (i == CAM && cockpit);
            glow[i] = on ? 1 : Math.max(0, glow[i] - dt * 4);
            float r = br[i] * (1 - 0.1f * glow[i]);
            int accent = i == FIRE ? Ui.RED : i == MISSILE ? Ui.GOLD : i <= MAP ? Ui.PURPLE : Ui.CYAN;
            Ui.panel(c, bx[i] - r, by[i] - r, bx[i] + r, by[i] + r, accent, glow[i]);
            Ui.icon(c, icons[i], bx[i], by[i], r * 0.5f, 0xFFFFFFFF);
        }
        text(c, "" + (int) hud[weapon == 0 ? 1 : 2], bx[FIRE], by[FIRE] + br[FIRE] * 0.85f, u * 3.5f, 0xFFFFFFFF, true);
        text(c, "" + (int) hud[2], bx[MISSILE], by[MISSILE] + br[MISSILE] * 0.85f, u * 3, 0xFFFFFFFF, true);

        // mission line, warnings, sights
        String info = "النقاط " + (int) hud[3] + (hud[12] > 0 ? "   الأهداف " + (int) hud[12] : "")
                + (hud[11] < 100 ? "   القاعدة " + Math.max(0, (int) hud[11]) + "%" : "");
        text(c, info, w / 2, u * 21, u * 4, 0xFFFFFFFF, true);
        String msg = state == 3 ? "تحطمت الطائرة!" : state == 2 ? "انهيار! زد السرعة"
                : state == 0 ? (speed < 65 ? "ارفع السرعة للإقلاع" : "اسحب للأسفل للإقلاع") : "";
        text(c, msg, w / 2, u * 28, u * 4, Ui.GOLD, true);
        if (state == 1 || state == 2) ring(c, (hud[4] + 1) * w / 2, (1 - hud[5]) * h / 2, u * 3, Ui.CYAN, u * 0.5f);
        if (hud[8] > 0) ring(c, (hud[6] + 1) * w / 2, (1 - hud[7]) * h / 2, u * 5, Ui.RED, u * 0.8f);

        if (hud[10] > 0) {
            text(c, hud[10] == 1 ? "انتصرت!" : "فشلت المهمة", w / 2, h * 0.42f, u * 9, hud[10] == 1 ? Ui.GOLD : Ui.RED, true);
            wide(c, "القائمة الرئيسية", Ui.BACK, w / 2, h * 0.55f, u * 24, u * 6);
        }
        if (mapOpen) {
            p.setColor(0xE0060818); c.drawRect(0, 0, w, h, p);
            radar(c, w / 2, h / 2, u * 34);
            String[] goals = {"طيران حر: تدرب على الأهداف", "أسقط طائرات العدو", "احم القاعدة من الهجوم", "دمر منصات الدفاع"};
            int m = ((Activity) getContext()).getIntent().getIntExtra("mission", 0);
            text(c, goals[m], w / 2, u * 10, u * 5, Ui.GOLD, true);
            text(c, info + "   •   المس للإغلاق", w / 2, h - u * 7, u * 4, 0xFFFFFFFF, true);
        } else if (paused) {
            p.setColor(0xC0060818); c.drawRect(0, 0, w, h, p);
            text(c, "اللعبة متوقفة", w / 2, h * 0.27f, u * 8, Ui.CYAN, true);
            wide(c, "متابعة", Ui.PLAY, w / 2, h * 0.45f, u * 32, u * 7);
            wide(c, "القائمة الرئيسية", Ui.EXIT, w / 2, h * 0.65f, u * 32, u * 7);
        }
    }
    private void wide(Canvas c, String s, int icon, float x, float y, float hw, float hh) {
        Ui.panel(c, x - hw, y - hh, x + hw, y + hh, Ui.PURPLE, 0);
        Ui.icon(c, icon, x + hw - hh, y, hh * 0.45f, 0xFFFFFFFF);
        text(c, s, x, y + hh * 0.3f, hh * 0.85f, 0xFFFFFFFF, true);
    }
    private void text(Canvas c, String s, float x, float y, float size, int color, boolean center) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color); p.setTextSize(size);
        p.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(s, x, y, p);
    }
    private void ring(Canvas c, float x, float y, float r, int color, float width) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width); p.setColor(color);
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.FILL);
    }
    private void radar(Canvas c, float x, float y, float r) {
        p.setColor(0xA0041A14); c.drawCircle(x, y, r, p);
        ring(c, x, y, r, Ui.CYAN, r * 0.05f); ring(c, x, y, r * 0.5f, 0x5029D9FF, r * 0.02f);
        Ui.icon(c, Ui.PLANE, x, y, r * 0.12f, Ui.CYAN);
        p.setColor(Ui.RED);
        for (int i = 0; i < (int) hud[13]; i++)
            c.drawCircle(x + hud[14 + i * 2] * r, y - hud[15 + i * 2] * r, r * 0.07f, p);
    }
    private void drawCockpit(Canvas c, float u, float w, float h) {
        p.setColor(0xF0141726); c.drawRect(0, h - u * 30, w, h, p);
        p.setStrokeWidth(u * 3);
        c.drawLine(w * 0.12f, h - u * 30, w * 0.28f, 0, p); c.drawLine(w * 0.88f, h - u * 30, w * 0.72f, 0, p);
        p.setColor(Ui.PURPLE); c.drawRect(0, h - u * 30, w, h - u * 29.3f, p);
        float x = w / 2, y = h - u * 15, r = u * 12;
        c.save();
        c.clipRect(x - r, y - r, x + r, y + r);
        c.rotate((float) Math.toDegrees(-roll), x, y);
        float horizon = y + pitch * r;
        p.setColor(0xFF2F7FD0); c.drawRect(x - 3 * r, y - 3 * r, x + 3 * r, horizon, p);
        p.setColor(0xFF5A3D2A); c.drawRect(x - 3 * r, horizon, x + 3 * r, y + 3 * r, p);
        c.restore();
        p.setColor(Ui.GOLD); p.setStrokeWidth(u * 0.6f);
        c.drawLine(x - r * 0.6f, y, x + r * 0.6f, y, p);
    }
}
