package com.example.recordexpenses;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.ImageView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class FullscreenImageTest {

    private ImageView findCurrentImage(ActivityScenario<FullscreenImageActivity> scenario) throws Exception {
        AtomicReference<ImageView> ref = new AtomicReference<>();
        for (int i = 0; i < 50; i++) {
            scenario.onActivity(activity -> {
                ViewPager2 pager = activity.findViewById(R.id.vp_images);
                if (pager == null) {
                    return;
                }
                for (int j = 0; j < pager.getChildCount(); j++) {
                    if (pager.getChildAt(j) instanceof RecyclerView) {
                        RecyclerView recycler = (RecyclerView) pager.getChildAt(j);
                        if (recycler.getChildCount() > 0 && recycler.getChildAt(0) instanceof ImageView) {
                            ref.set((ImageView) recycler.getChildAt(0));
                        }
                    }
                }
            });
            if (ref.get() != null) {
                return ref.get();
            }
            Thread.sleep(100);
        }
        return null;
    }

    private boolean isPlaceholder(Context context, ImageView imageView) {
        Drawable actual = imageView.getDrawable();
        if (actual == null || actual.getConstantState() == null) {
            return false;
        }
        Drawable placeholder = context.getDrawable(android.R.drawable.ic_menu_report_image);
        return placeholder != null && placeholder.getConstantState() != null
                && actual.getConstantState().equals(placeholder.getConstantState());
    }

    private ActivityScenario<FullscreenImageActivity> launch(ArrayList<String> uris) {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(target, FullscreenImageActivity.class);
        intent.putStringArrayListExtra(FullscreenImageActivity.EXTRA_URIS, uris);
        intent.putExtra(FullscreenImageActivity.EXTRA_INDEX, 0);
        return ActivityScenario.launch(intent);
    }

    private ArrayList<String> list(String... uris) {
        ArrayList<String> result = new ArrayList<>();
        for (String uri : uris) {
            result.add(uri);
        }
        return result;
    }

    @Test
    public void badUri_showsPlaceholder() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<FullscreenImageActivity> scenario =
                     launch(list("content://invalid.test/nonexistent.jpg"))) {
            ImageView imageView = findCurrentImage(scenario);
            Assert.assertNotNull(imageView);
            Assert.assertTrue(isPlaceholder(target, imageView));
        }
    }

    @Test
    public void badUri_tapRetry_keepsPlaceholderWithoutCrash() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<FullscreenImageActivity> scenario =
                     launch(list("content://invalid.test/nonexistent.jpg"))) {
            ImageView imageView = findCurrentImage(scenario);
            Assert.assertNotNull(imageView);
            Assert.assertTrue(isPlaceholder(target, imageView));
            scenario.onActivity(activity -> imageView.performClick());
            ImageView after = findCurrentImage(scenario);
            Assert.assertNotNull(after);
            Assert.assertTrue(isPlaceholder(target, after));
        }
    }

    @Test
    public void emptyUri_showsPlaceholder() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (ActivityScenario<FullscreenImageActivity> scenario = launch(list(""))) {
            ImageView imageView = findCurrentImage(scenario);
            Assert.assertNotNull(imageView);
            Assert.assertTrue(isPlaceholder(target, imageView));
        }
    }

    @Test
    public void validUri_showsImage() throws Exception {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bitmap bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFFFF0000);
        File file = new File(target.getCacheDir(), "fullscreen-test.png");
        FileOutputStream output = new FileOutputStream(file);
        try {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        } finally {
            output.close();
        }
        try (ActivityScenario<FullscreenImageActivity> scenario =
                     launch(list(Uri.fromFile(file).toString()))) {
            ImageView imageView = findCurrentImage(scenario);
            Assert.assertNotNull(imageView);
            Assert.assertFalse(isPlaceholder(target, imageView));
        }
    }
}
