package com.mixyn.app.ui.checks;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.ItemNames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The wardrobe with a tick on every piece worn on an OutfitCHECK: add what wasn't found, take off what's wrong. */
public class PickPiecesActivity extends BaseActivity {

    private static final String EXTRA_ID = "check";
    private static final String EXTRA_TICKED = "ticked";
    private static final int COLUMNS = 3;

    private final List<ItemDto> wardrobe = new ArrayList<>();
    private final Set<Long> ticked = new LinkedHashSet<>();
    private final Pieces pieces = new Pieces();

    static Intent of(Context context, CheckDto check) {
        long[] ids = new long[check.pieces.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = check.pieces.get(i).id;
        return new Intent(context, PickPiecesActivity.class).putExtra(EXTRA_ID, check.id).putExtra(EXTRA_TICKED, ids);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pick_pieces);
        long[] ids = savedInstanceState != null ? savedInstanceState.getLongArray(EXTRA_TICKED)
                : getIntent().getLongArrayExtra(EXTRA_TICKED);
        if (ids != null) for (long id : ids) ticked.add(id);
        RecyclerView grid = findViewById(R.id.pick_grid);
        grid.setLayoutManager(new GridLayoutManager(this, COLUMNS));
        grid.setAdapter(pieces);
        findViewById(R.id.pick_save).setOnClickListener(this::save);

        ApiClient.get(this).items(new SessionStore(this).getUserId()).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable List<ItemDto> items) {
                if (items == null) return;
                wardrobe.addAll(items);
                pieces.notifyDataSetChanged();
                findViewById(R.id.pick_empty).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                findViewById(R.id.pick_save).setEnabled(!items.isEmpty());
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                toast(message);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLongArray(EXTRA_TICKED, ticked.stream().mapToLong(Long::longValue).toArray());
    }

    private void save(View button) {
        button.setEnabled(false);
        List<Long> chosen = new ArrayList<>();
        for (ItemDto item : wardrobe) if (ticked.contains(item.id)) chosen.add(item.id);
        ApiClient.get(this)
                .setCheckPieces(getIntent().getLongExtra(EXTRA_ID, 0), Collections.singletonMap("itemIds", chosen))
                .enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable CheckDto check) {
                        finish();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        button.setEnabled(true);
                        toast(message);
                    }
                });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private final class Pieces extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RecyclerView.ViewHolder(
                    LayoutInflater.from(parent.getContext()).inflate(R.layout.item_import_draft, parent, false)) {
            };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            ItemDto item = wardrobe.get(position);
            ImageView image = holder.itemView.findViewById(R.id.draft_image);
            Glide.with(image).load(ApiClient.imageUrl(item.imageUrl)).into(image);
            image.setContentDescription(ItemNames.of(PickPiecesActivity.this, item));
            boolean on = ticked.contains(item.id);
            holder.itemView.findViewById(R.id.draft_check).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            holder.itemView.setSelected(on);
            holder.itemView.setOnClickListener(v -> {
                if (!ticked.remove(item.id)) ticked.add(item.id);
                notifyItemChanged(holder.getBindingAdapterPosition());
            });
        }

        @Override
        public int getItemCount() {
            return wardrobe.size();
        }
    }
}
