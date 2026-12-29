package com.app.chao.chaoapp.net;

import static org.junit.Assert.*;

import android.content.Intent;
import android.os.Looper;
import android.widget.ImageView;
import com.app.chao.chaoapp.GuideActivity;
import com.app.chao.chaoapp.HomeActivity;
import com.app.chao.chaoapp.R;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowChoreographer;

@RunWith(org.robolectric.RobolectricTestRunner.class)
@Config(sdk = 28)
public class LaunchTest {
    @Before public void useRealFrameIntervals() {
        ShadowChoreographer.setPaused(true);
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16));
    }

    private static void advanceFrames(int count) {
        for (int i = 0; i < count; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS);
        }
    }

    @Test public void splashAnimatesBeforeOpeningHomeOnce() {
        try (var controller = Robolectric.buildActivity(GuideActivity.class).setup()) {
            GuideActivity activity = controller.get();
            ImageView image = activity.findViewById(R.id.splash_bg_img);
            assertNotNull(image);
            assertNotNull(image.getDrawable());
            assertEquals(3000L, image.animate().getDuration());
            float initialX = image.getTranslationX();
            float initialScale = image.getScaleX();

            advanceFrames(100);
            assertTrue(image.getTranslationX() > initialX);
            assertTrue(image.getScaleX() > initialScale);
            assertNull(Shadows.shadowOf(activity).getNextStartedActivity());

            advanceFrames(100);
            Intent intent = Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull(intent);
            assertEquals(HomeActivity.class.getName(), intent.getComponent().getClassName());
            assertTrue(activity.isFinishing());
            assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        }
    }

    @Test public void pausedSplashDoesNotLaunchHomeInBackground() {
        try (var controller = Robolectric.buildActivity(GuideActivity.class).setup()) {
            GuideActivity activity = controller.get();
            advanceFrames(30);
            controller.pause();
            advanceFrames(250);
            assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
            controller.resume();
            advanceFrames(250);
            assertTrue(activity.isFinishing());
        }
    }
}
