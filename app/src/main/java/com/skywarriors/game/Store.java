package com.skywarriors.game;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;

/* saved progress, plane data and background music */
final class Store {
    static final String[] NAMES = {"الصقر", "البرق", "القلعة", "الشبح"};
    static final int[] PRICES = {0, 1500, 2500, 5000};
    // speed, turn, armor, gun damage, ammo, missiles
    static final float[][] SPECS = {{1, 1, 1, 1, 300, 6}, {1.2f, 1.15f, 0.85f, 1, 300, 6},
            {0.9f, 0.8f, 1.6f, 1.2f, 500, 8}, {1.3f, 1.3f, 1.2f, 1.3f, 400, 8}};

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("save", Context.MODE_PRIVATE); }
    static int get(Context c, String key, int def) { return prefs(c).getInt(key, def); }
    static void put(Context c, String key, int value) { prefs(c).edit().putInt(key, value).apply(); }
    static void addCoins(Context c, int n) { put(c, "coins", get(c, "coins", 0) + n); }

    static float[] spec(Context c) {
        int id = get(c, "plane", 0);
        float[] s = SPECS[id];
        return new float[] {s[0] * (1 + 0.07f * get(c, "engine" + id, 0)), s[1],
                s[2] * (1 + 0.15f * get(c, "armor" + id, 0)), s[3] * (1 + 0.2f * get(c, "weapon" + id, 0)),
                s[4], s[5], id};
    }

    private static MediaPlayer music;
    static void music(Context c, boolean play) {
        if (play && get(c, "music", 1) == 1) {
            if (music == null) {
                music = MediaPlayer.create(c.getApplicationContext(), R.raw.music);
                if (music == null) return;
                music.setLooping(true);
                music.setVolume(0.35f, 0.35f);
            }
            music.start();
        } else if (music != null && music.isPlaying()) {
            music.pause();
        }
    }
}
