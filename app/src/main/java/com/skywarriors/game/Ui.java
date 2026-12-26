package com.skywarriors.game;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/* shared look: chamfered glass panels, neon edges, vector icons */
final class Ui {
    static final int CYAN = 0xFF29D9FF, PURPLE = 0xFF9B4DFF, RED = 0xFFFF4D5E, GOLD = 0xFFF5B515;
    static final int PLAY = 0, PLANE = 1, TARGET = 2, SHOP = 3, GEAR = 4, BACK = 5, EXIT = 6, PAUSE = 7, CAMERA = 8,
            TILT = 9, ROLL = 10, GUN = 11, MISSILE = 12, SWAP = 13, MAP = 14, BRAKE = 15, UP = 16, DOWN = 17, BOOST = 18;
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path path = new Path();

    /* press goes 0..1; used by both the menus and the flight HUD (UI thread only) */
    static void panel(Canvas c, float l, float t, float r, float b, int accent, float press) {
        float k = Math.min(r - l, b - t) * 0.28f;
        path.reset();
        path.moveTo(l + k, t); path.lineTo(r, t); path.lineTo(r, b - k);
        path.lineTo(r - k, b); path.lineTo(l, b); path.lineTo(l, t + k); path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xA00A0C1E); c.drawPath(path, p);
        p.setColor(accent & 0x00FFFFFF | (int) (0x28 + press * 0x70) << 24); c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        for (int i = 3; i >= 1; i--) {   // cheap glow, no blur filter
            p.setStrokeWidth(i * i * (1.2f + press));
            p.setColor(accent & 0x00FFFFFF | (i == 1 ? 0xFF : 0x60 / i) << 24);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x30FFFFFF); c.drawRect(l + k, t + 3, r - 6, t + (b - t) * 0.12f, p);
    }

    static void icon(Canvas c, int id, float x, float y, float s, int color) {
        p.setColor(color); p.setStrokeWidth(s * 0.18f); p.setStyle(Paint.Style.STROKE);
        path.reset();
        switch (id) {
            case PLAY: poly(x, y, s, -.6f, -.8f, .8f, 0, -.6f, .8f); p.setStyle(Paint.Style.FILL); break;
            case PLANE: poly(x, y, s, 0, -1, .2f, -.3f, 1, .3f, .2f, .2f, .15f, .65f, .45f, .95f,
                    -.45f, .95f, -.15f, .65f, -.2f, .2f, -1, .3f, -.2f, -.3f); p.setStyle(Paint.Style.FILL); break;
            case TARGET: case GUN: c.drawCircle(x, y, s * .65f, p);
                line(c, x, y, s, 0, -1, 0, -.3f); line(c, x, y, s, 0, .3f, 0, 1);
                line(c, x, y, s, -1, 0, -.3f, 0); line(c, x, y, s, .3f, 0, 1, 0); return;
            case SHOP: line(c, x, y, s, -.7f, .7f, .2f, -.2f); c.drawCircle(x + s * .4f, y - s * .4f, s * .4f, p); return;
            case GEAR: c.drawCircle(x, y, s * .5f, p);
                for (int i = 0; i < 8; i++) { float a = i * .785f, co = (float) Math.cos(a), si = (float) Math.sin(a);
                    line(c, x, y, s, co * .6f, si * .6f, co, si); } return;
            case BACK: poly(x, y, s, .1f, -.7f, -.7f, 0, .1f, .7f); line(c, x, y, s, -.7f, 0, .8f, 0);
                p.setStyle(Paint.Style.STROKE); break;
            case EXIT: line(c, x, y, s, -.7f, -.7f, .7f, .7f); line(c, x, y, s, -.7f, .7f, .7f, -.7f); return;
            case PAUSE: line(c, x, y, s, -.35f, -.7f, -.35f, .7f); line(c, x, y, s, .35f, -.7f, .35f, .7f); return;
            case CAMERA: c.drawRect(x - s, y - s * .55f, x + s, y + s * .7f, p); c.drawCircle(x, y + s * .08f, s * .33f, p); return;
            case TILT: c.drawRect(x - s * .5f, y - s * .9f, x + s * .5f, y + s * .9f, p);
                line(c, x, y, s, -1, .5f, -.8f, -.5f); line(c, x, y, s, 1, -.5f, .8f, .5f); return;
            case ROLL: c.drawCircle(x, y, s * .7f, p); poly(x, y, s, .4f, -.2f, .7f, .25f, 1, -.2f); p.setStyle(Paint.Style.FILL); break;
            case MISSILE: poly(x, y, s, .9f, -.9f, .6f, -.1f, -.3f, .8f, -.3f, .3f, -.8f, .3f, .1f, -.6f);
                p.setStyle(Paint.Style.FILL); break;
            case SWAP: line(c, x, y, s, -.8f, -.35f, .8f, -.35f); line(c, x, y, s, .4f, -.75f, .8f, -.35f);
                line(c, x, y, s, -.8f, .35f, .8f, .35f); line(c, x, y, s, -.8f, .35f, -.4f, .75f); return;
            case MAP: poly(x, y, s, -1, -.7f, -.33f, -.4f, .33f, -.7f, 1, -.4f, 1, .7f, .33f, .4f, -.33f, .7f, -1, .4f); break;
            case BRAKE: c.drawCircle(x, y, s * .8f, p); line(c, x, y, s, -.4f, 0, .4f, 0); return;
            case UP: line(c, x, y, s, -.7f, .3f, 0, -.4f); line(c, x, y, s, 0, -.4f, .7f, .3f); return;
            case DOWN: line(c, x, y, s, -.7f, -.3f, 0, .4f); line(c, x, y, s, 0, .4f, .7f, -.3f); return;
            default: for (int i = 0; i < 2; i++) { float d = i * .7f - .5f;
                    line(c, x, y, s, -.6f, d + .4f, 0, d); line(c, x, y, s, 0, d, .6f, d + .4f); } return;
        }
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }
    private static void line(Canvas c, float x, float y, float s, float a, float b, float d, float e) {
        c.drawLine(x + a * s, y + b * s, x + d * s, y + e * s, p);
    }
    private static void poly(float x, float y, float s, float... v) {
        path.moveTo(x + v[0] * s, y + v[1] * s);
        for (int i = 2; i < v.length; i += 2) path.lineTo(x + v[i] * s, y + v[i + 1] * s);
        path.close();
    }

    /* menu button background */
    static final class Skin extends Drawable {
        private final int icon, accent;
        private boolean down;
        Skin(int icon, int accent) { this.icon = icon; this.accent = accent; }
        @Override public void draw(Canvas c) {
            float l = getBounds().left + 8, t = getBounds().top + 6, r = getBounds().right - 8, b = getBounds().bottom - 6;
            panel(c, l, t, r, b, accent, down ? 1 : 0);
            float h = b - t;
            Ui.icon(c, icon, r - h * 0.55f, t + h / 2, h * 0.24f, 0xFFFFFFFF);
        }
        @Override public boolean isStateful() { return true; }
        @Override protected boolean onStateChange(int[] state) {
            boolean now = false;
            for (int s : state) if (s == android.R.attr.state_pressed) now = true;
            if (now == down) return false;
            down = now; invalidateSelf(); return true;
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
