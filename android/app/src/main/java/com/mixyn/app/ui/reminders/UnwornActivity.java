package com.mixyn.app.ui.reminders;

import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.item.ItemDetailActivity;
import com.mixyn.app.ui.main.ClothesAdapter;

import java.util.List;

/** "Waiting for you": the pieces not worn for a month, opened by the weekly reminder. */
public class UnwornActivity extends BaseActivity {

    private static final int COLUMNS = 3;

    private ClothesAdapter adapter;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_unworn);
        adapter = new ClothesAdapter(item -> ItemDetailActivity.start(this, item));
        RecyclerView grid = findViewById(R.id.unworn_grid);
        grid.setLayoutManager(new GridLayoutManager(this, COLUMNS));
        grid.setAdapter(adapter);
    }

    /** Loaded on every return, so a piece changed or removed on its card is right here too. */
    @Override
    protected void onResume() {
        super.onResume();
        ApiClient.get(this).unworn().enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable List<ItemDto> items) {
                if (items == null) return;
                adapter.setItems(items);
                findViewById(R.id.unworn_empty).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                Toast.makeText(UnwornActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }
}
