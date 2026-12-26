package com.skywarriors.game;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private LinearLayout panel;
    private int screen;   // 0 main, 1 missions, 2 planes, 3 settings, 4 upgrades

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(12, 10, 40));
        ImageView art = new ImageView(this);
        art.setImageResource(R.drawable.art);
        root.addView(art, new FrameLayout.LayoutParams(-1, -1, Gravity.START));
        art.setScaleType(ImageView.ScaleType.FIT_START);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(24, 16, 24, 16);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xCC100A35);
        scroll.addView(panel);
        root.addView(scroll, new FrameLayout.LayoutParams(
                getResources().getDisplayMetrics().widthPixels * 2 / 5, -1, Gravity.END));
        setContentView(root);
    }
    @Override protected void onResume() { super.onResume(); Store.music(this, true); show(screen); }
    @Override protected void onPause() { Store.music(this, false); super.onPause(); }
    @Override public void onBackPressed() { if (screen != 0) show(0); else super.onBackPressed(); }

    private void show(int s) {
        screen = s;
        panel.removeAllViews();
        label("العملات: " + Store.get(this, "coins", 0));
        if (s == 0) {
            button("بدء اللعبة", Ui.PLAY, Ui.GOLD, v -> startActivity(new Intent(this, GameActivity.class).putExtra("mission", 0)));
            button("اختيار المهمة", Ui.TARGET, v -> show(1));
            button("اختيار الطائرة", Ui.PLANE, v -> show(2));
            button("المتجر والتطوير", Ui.SHOP, v -> show(4));
            button("الإعدادات", Ui.GEAR, v -> show(3));
            button("خروج", Ui.EXIT, Ui.RED, v -> finish());
            animateIn();
            return;
        }
        if (s == 1) {
            String[] names = {"طيران حر", "إسقاط السرب (500)", "حماية القاعدة (700)", "تدمير الدفاعات (600)"};
            for (int i = 0; i < names.length; i++) {
                final int mission = i;
                button(names[i], Ui.TARGET, v -> startActivity(
                        new Intent(this, GameActivity.class).putExtra("mission", mission)));
            }
        } else if (s == 2) {
            hangar();
        } else if (s == 4) {
            upgrades();
        } else {
            toggle("التحكم بالإمالة", "tilt", 0);
            toggle("المؤثرات", "sound", 1);
            toggle("الموسيقى", "music", 1);
            int q = Store.get(this, "quality", 1);
            String[] levels = {"منخفضة", "متوسطة", "عالية"};
            button("جودة الرسوم: " + levels[q], Ui.GEAR, v -> { Store.put(this, "quality", (q + 1) % 3); show(3); });
        }
        button("رجوع", Ui.BACK, v -> show(0));
        animateIn();
    }
    private void animateIn() {
        panel.setAlpha(0);
        panel.setTranslationX(80);
        panel.animate().alpha(1).translationX(0).setDuration(220).start();
    }
    private void hangar() {
        int chosen = Store.get(this, "plane", 0);
        for (int i = 0; i < Store.NAMES.length; i++) {
            final int id = i;
            boolean owned = id == 0 || Store.get(this, "own" + id, 0) == 1;
            float[] s = Store.SPECS[id];
            label(Store.NAMES[id] + "  سرعة " + Math.round(s[0] * 100) + "  درع " + Math.round(s[2] * 100));
            String text = id == chosen ? "مختارة" : owned ? "اختيار" : "شراء " + Store.PRICES[id];
            button(text, Ui.PLANE, id == chosen ? Ui.GOLD : Ui.CYAN, v -> {
                if (!owned && !pay(Store.PRICES[id])) return;
                Store.put(this, "own" + id, 1);
                Store.put(this, "plane", id);
                show(2);
            });
        }
    }
    private void upgrades() {
        int chosen = Store.get(this, "plane", 0);
        label("تطوير " + Store.NAMES[chosen]);
        upgrade("المحرك", "engine" + chosen);
        upgrade("الدرع", "armor" + chosen);
        upgrade("الرشاش", "weapon" + chosen);
    }
    private void upgrade(String name, String key) {
        int level = Store.get(this, key, 0);
        int cost = 400 * (level + 1);
        button(name + " " + level + "/3" + (level < 3 ? "  (" + cost + ")" : ""), Ui.SHOP, v -> {
            if (level < 3 && pay(cost)) { Store.put(this, key, level + 1); show(4); }
        });
    }
    private boolean pay(int cost) {
        if (Store.get(this, "coins", 0) < cost) return false;
        Store.addCoins(this, -cost);
        return true;
    }
    private void toggle(String name, String key, int def) {
        int on = Store.get(this, key, def);
        button(name + (on == 1 ? ": نعم" : ": لا"), Ui.GEAR, on == 1 ? Ui.CYAN : Ui.PURPLE, v -> {
            Store.put(this, key, 1 - on);
            Store.music(this, true);
            if (Store.get(this, "music", 1) == 0) Store.music(this, false);
            show(3);
        });
    }
    private void label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFF5B515);
        t.setTextSize(17);
        t.setGravity(Gravity.CENTER);
        panel.addView(t);
    }
    private void button(String text, int icon, View.OnClickListener click) { button(text, icon, Ui.PURPLE, click); }
    private void button(String text, int icon, int accent, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(15);
        b.setStateListAnimator(null);
        b.setBackground(new Ui.Skin(icon, accent));
        int dp = Math.round(getResources().getDisplayMetrics().density);
        b.setPadding(16 * dp, 12 * dp, 48 * dp, 12 * dp);
        b.setOnTouchListener((v, e) -> {
            boolean down = e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE;
            v.animate().scaleX(down ? 0.95f : 1).scaleY(down ? 0.95f : 1).setDuration(90).start();
            return false;   // the click listener still runs
        });
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = 4 * dp;
        panel.addView(b, lp);
    }
}