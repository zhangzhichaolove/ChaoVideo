package com.app.chao.chaoapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public class GuideActivity extends AppCompatActivity {
    private static final long SPLASH_DURATION_MS = 3000;
    private ImageView background;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        controller.hide(WindowInsetsCompat.Type.systemBars());
        setContentView(R.layout.activity_guide);
        background = findViewById(R.id.splash_bg_img);
    }

    @Override protected void onResume() {
        super.onResume();
        float offset = 12 * getResources().getDisplayMetrics().density;
        background.setScaleX(1.06f);
        background.setScaleY(1.06f);
        background.setTranslationX(-offset);
        background.setTranslationY(offset / 2);
        background.animate()
                .scaleX(1.14f).scaleY(1.14f)
                .translationX(offset).translationY(-offset / 2)
                .setDuration(SPLASH_DURATION_MS)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> {
                    startActivity(new Intent(this, HomeActivity.class));
                    finish();
                })
                .start();
    }

    @Override protected void onPause() {
        background.animate().cancel();
        super.onPause();
    }
}
