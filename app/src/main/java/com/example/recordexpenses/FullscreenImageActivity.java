package com.example.recordexpenses;

import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;

public class FullscreenImageActivity extends AppCompatActivity {

    public static final String EXTRA_URIS = "image_uris";
    public static final String EXTRA_INDEX = "image_index";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fullscreen_image);

        ViewPager2 viewPager = findViewById(R.id.vp_images);
        findViewById(R.id.action_close).setOnClickListener(v -> finish());

        ArrayList<String> uris = getIntent().getStringArrayListExtra(EXTRA_URIS);
        int index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (uris == null) {
            uris = new ArrayList<>();
        }

        viewPager.setAdapter(new ImagePagerAdapter(uris));
        viewPager.setCurrentItem(Math.max(0, Math.min(index, uris.size() - 1)), false);
    }

    private class ImagePagerAdapter extends androidx.recyclerview.widget.RecyclerView.Adapter<ImagePagerAdapter.Holder> {
        private final List<String> items;

        ImagePagerAdapter(List<String> items) {
            this.items = items;
        }

        @Override
        public Holder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            ImageView imageView = new ImageView(parent.getContext());
            imageView.setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT));
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setBackgroundColor(android.graphics.Color.BLACK);
            return new Holder(imageView);
        }

        @Override
        public void onBindViewHolder(Holder holder, int position) {
            bindImage(holder.imageView, items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class Holder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final ImageView imageView;

            Holder(ImageView itemView) {
                super(itemView);
                imageView = itemView;
            }
        }
    }

    // 与手帐缩略图一致的失败兜底：加载失败显示占位图，点击占位图可重试；
    // 空 URI 不解析，直接显示占位图，避免空指针。
    private void bindImage(ImageView imageView, String uri) {
        boolean loaded = false;
        if (uri != null && !uri.isEmpty()) {
            try {
                imageView.setImageURI(Uri.parse(uri));
                loaded = imageView.getDrawable() != null;
            } catch (Exception ignored) {
                loaded = false;
            }
        }
        if (!loaded) {
            imageView.setImageResource(android.R.drawable.ic_menu_report_image);
            imageView.setOnClickListener(v -> retryImageLoad(imageView, uri));
            return;
        }
        imageView.setOnClickListener(null);
    }

    private void retryImageLoad(ImageView imageView, String uri) {
        if (uri == null || uri.isEmpty()) {
            Toast.makeText(imageView.getContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            imageView.setImageURI(Uri.parse(uri));
            if (imageView.getDrawable() == null) {
                imageView.setImageResource(android.R.drawable.ic_menu_report_image);
                Toast.makeText(imageView.getContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
            } else {
                imageView.setOnClickListener(null);
            }
        } catch (Exception exception) {
            imageView.setImageResource(android.R.drawable.ic_menu_report_image);
            Toast.makeText(imageView.getContext(), R.string.journal_image_load_failed, Toast.LENGTH_SHORT).show();
        }
    }
}
