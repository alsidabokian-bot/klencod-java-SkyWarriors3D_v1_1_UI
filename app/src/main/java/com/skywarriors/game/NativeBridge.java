package com.skywarriors.game;
final class NativeBridge {
    static native void init();
    static native void start(int mission, float[] spec, int quality);
    static native void resize(int w, int h);
    static native void frame(float dt, float stickX, float stickY, float throttle, float camYaw, float camPitch, float camDist, int flags);
    static native float pitch();
    static native float roll();
    static native int state();
    static native void hud(float[] out);
    static native float speed();
    static native float altitude();
}
