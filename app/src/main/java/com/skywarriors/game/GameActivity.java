package com.skywarriors.game;
import android.app.Activity;
import android.media.SoundPool;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameActivity extends Activity implements GLSurfaceView.Renderer, SensorEventListener {
    private SensorManager sensors;
    private float neutral, volume;
    private int mission, score, paidScore;
    private boolean paid;
    private SoundPool audio;
    private final int[] sounds = new int[4];
    private GLSurfaceView gl;
    private ControlsView controls;
    private long last;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            System.loadLibrary("native-lib");
        } catch (UnsatisfiedLinkError e) {
            Toast.makeText(this, "C++: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        mission = getIntent().getIntExtra("mission", 0);
        NativeBridge.start(mission, Store.spec(this), Store.get(this, "quality", 1));
        volume = Store.get(this, "sound", 1) * 0.7f;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(3);
        gl.setEGLConfigChooser(8, 8, 8, 8, 24, 0);
        gl.setRenderer(this);
        controls = new ControlsView(this);
        controls.tilt = Store.get(this, "tilt", 0) == 1;
        audio = new SoundPool.Builder().setMaxStreams(6).build();
        int[] res = {R.raw.gun, R.raw.missile, R.raw.boom, R.raw.hit};
        for (int i = 0; i < 4; i++) sounds[i] = audio.load(this, res[i], 1);
        sensors = (SensorManager) getSystemService(SENSOR_SERVICE);
        FrameLayout root = new FrameLayout(this);
        root.addView(gl);
        root.addView(controls);
        setContentView(root);
    }
    @Override public void onSurfaceCreated(GL10 g, EGLConfig c) { NativeBridge.init(); last = 0; }
    @Override public void onSurfaceChanged(GL10 g, int w, int h) { NativeBridge.resize(w, h); }
    @Override public void onDrawFrame(GL10 g) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : (now - last) / 1e9f;
        last = now;
        ControlsView c = controls;
        if (dt > 0) c.fps += (1 / dt - c.fps) * 0.05f;
        int flags = (c.cockpit ? 1 : 0) | (c.rollRequest ? 2 : 0)
                | (c.gun ? 4 : 0) | (c.missileRequest ? 8 : 0);
        c.missileRequest = false;
        boolean paused = c.paused || c.mapOpen;
        if (paused) { dt = 0; flags &= 1; }
        c.rollRequest = false;
        NativeBridge.frame(dt, c.tilt ? c.tiltX : c.stickX, c.pitchBtn != 0 ? c.pitchBtn : c.tilt ? c.tiltY : c.stickY, c.throttle, c.camYaw, c.camPitch, c.camDist, flags);
        c.pitch = NativeBridge.pitch();
        c.roll = NativeBridge.roll();
        c.state = NativeBridge.state();
        NativeBridge.hud(c.hud);
        for (int i = 0; i < 4; i++)
            if (!paused && ((int) c.hud[9] & (1 << i)) != 0) audio.play(sounds[i], volume, volume, 1, 0, 1);
        score = (int) c.hud[3];
        if (mission > 0 && !paid && c.hud[10] > 0) {
            paid = true;
            int[] reward = {0, 500, 700, 600};
            Store.addCoins(this, c.hud[10] == 1 ? reward[mission] + score / 10 : score / 20);
        }
        c.speed = NativeBridge.speed();
        c.altitude = NativeBridge.altitude();
        c.postInvalidate();
    }
    @Override protected void onResume() { super.onResume(); if (gl == null) return;
        gl.onResume();
        Store.music(this, true);
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (s != null) sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
        else Toast.makeText(this, "الإمالة غير مدعومة", Toast.LENGTH_LONG).show();
        controls.recalibrate = true;
    }
    @Override protected void onDestroy() {
        if (audio != null) audio.release();
        super.onDestroy();
    }
    @Override public void onAccuracyChanged(Sensor s, int a) { }
    @Override public void onSensorChanged(SensorEvent e) {
        float[] m = new float[9];
        SensorManager.getRotationMatrixFromVector(m, e.values);
        boolean flip = getWindowManager().getDefaultDisplay().getRotation() == Surface.ROTATION_270;
        float right = flip ? m[7] : -m[7], up = flip ? -m[6] : m[6];
        float angle = (float) Math.atan2(m[8], up);
        if (controls.recalibrate) { neutral = angle; controls.recalibrate = false; }
        controls.tiltX = clamp((float) Math.asin(clamp(-right)) / 0.5f);
        controls.tiltY = clamp((neutral - angle) / 0.35f);
    }
    private static float clamp(float v) { return Math.max(-1, Math.min(1, v)); }
    @Override protected void onPause() {
        if (gl != null) {
            Store.music(this, false);
            controls.paused = true;
            if (mission == 0) {
                int coins = (score - paidScore) / 10;
                Store.addCoins(this, coins);
                paidScore += coins * 10;
            }
            sensors.unregisterListener(this); controls.release(); gl.onPause(); }
        super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }
}
