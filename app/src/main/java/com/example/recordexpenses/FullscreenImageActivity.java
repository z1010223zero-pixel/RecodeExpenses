package com.example.recordexpenses;

import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;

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
            holder.imageView.setImageURI(Uri.parse(items.get(position)));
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
}
