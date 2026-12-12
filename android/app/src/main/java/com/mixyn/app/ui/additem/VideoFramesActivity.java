package com.mixyn.app.ui.additem;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.button.MaterialButton;
import com.mixyn.app.R;
import com.mixyn.app.ui.base.BaseActivity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A video of clothes as a grid of stills: the user ticks the ones that show a piece to add, and those
 * go through {@link ImportActivity} like photos. Nothing is ticked at first, because every still costs an
 * AI request.
 */
public class VideoFramesActivity extends BaseActivity {

    private static final int COLUMNS = 3;
    private static final String STATE_STILLS = "stills";
    private static final String STATE_TICKED = "ticked";

    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private final List<Uri> stills = new ArrayList<>();
    private final Set<Uri> ticked = new LinkedHashSet<>();
    private final Stills adapter = new Stills();
    private TextView status;
    private MaterialButton add;

    /** The picker's right to read the video is handed on with it, as in {@link ImportActivity#start}. */
    public static void start(Context context, Uri video) {
        context.startActivity(new Intent(context, VideoFramesActivity.class)
                .setData(video)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_frames);
        status = findViewById(R.id.video_status);
        add = findViewById(R.id.video_add);
        RecyclerView grid = findViewById(R.id.video_grid);
        grid.setLayoutManager(new GridLayoutManager(this, COLUMNS));
        grid.setAdapter(adapter);
        add.setOnClickListener(v -> {
            List<Uri> chosen = new ArrayList<>(stills);
            chosen.retainAll(ticked); // in the order of the video
            ImportActivity.start(this, chosen);
            finish();
        });
        showButton();

        ArrayList<String> saved = savedInstanceState == null ? null
                : savedInstanceState.getStringArrayList(STATE_STILLS);
        if (saved == null || saved.isEmpty()) {
            read(getIntent().getData());
            return;
        }
        for (String still : saved) stills.add(Uri.parse(still));
        List<String> wereTicked = savedInstanceState.getStringArrayList(STATE_TICKED);
        if (wereTicked != null) for (String still : wereTicked) ticked.add(Uri.parse(still));
        status.setVisibility(View.GONE);
        showButton();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        ArrayList<String> saved = new ArrayList<>();
        for (Uri still : stills) saved.add(still.toString());
        outState.putStringArrayList(STATE_STILLS, saved);
        ArrayList<String> chosen = new ArrayList<>();
        for (Uri still : ticked) chosen.add(still.toString());
        outState.putStringArrayList(STATE_TICKED, chosen);
    }

    private void read(@Nullable Uri video) {
        status.setText(R.string.video_reading);
        background.execute(() -> {
            List<Uri> found = new ArrayList<>();
            int problem = R.string.video_unreadable;
            try {
                if (video != null) found = VideoFrames.take(getApplicationContext(), video);
            } catch (VideoFrames.TooLong e) {
                problem = R.string.video_too_long;
            } catch (Exception e) {
                // said below
            }
            List<Uri> result = found;
            int said = problem;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (result.isEmpty()) {
                    status.setText(said);
                    return;
                }
                status.setVisibility(View.GONE);
                stills.addAll(result);
                adapter.notifyDataSetChanged();
            });
        });
    }

    private void showButton() {
        add.setEnabled(!ticked.isEmpty());
        add.setText(ticked.isEmpty() ? getString(R.string.video_choose)
                : getResources().getQuantityString(R.plurals.video_add, ticked.size(), ticked.size()));
    }

    @Override
    protected void onDestroy() {
        background.shutdown();
        super.onDestroy();
    }

    private final class Stills extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RecyclerView.ViewHolder(
                    LayoutInflater.from(parent.getContext()).inflate(R.layout.item_import_draft, parent, false)) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Uri still = stills.get(position);
            ImageView image = holder.itemView.findViewById(R.id.draft_image);
            // The next video writes its stills under the same names, so nothing is kept from this one.
            Glide.with(image).load(still).diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                    .into(image);
            boolean on = ticked.contains(still);
            holder.itemView.findViewById(R.id.draft_check).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            holder.itemView.setSelected(on);
            holder.itemView.setOnClickListener(v -> {
                if (!ticked.remove(still)) ticked.add(still);
                notifyItemChanged(holder.getBindingAdapterPosition());
                showButton();
            });
        }

        @Override
        public int getItemCount() {
            return stills.size();
        }
    }
}
