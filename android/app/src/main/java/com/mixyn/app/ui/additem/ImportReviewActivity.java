package com.mixyn.app.ui.additem;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ImportDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.ui.base.BaseActivity;
import com.mixyn.app.ui.components.MixynBackHeader;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a batch of photos turned into: every piece is ticked, a tap leaves it out, then they are added. */
public class ImportReviewActivity extends BaseActivity {

    private static final String EXTRA_IMPORT_ID = "importId";
    private static final String EXTRA_UNREADABLE = "unreadable";

    private MixynBackHeader header;
    private TextView skipped;
    private MaterialButton add;
    private DraftsAdapter adapter;
    private long importId;
    private boolean found;

    static void start(Context context, long importId, int unreadable) {
        context.startActivity(new Intent(context, ImportReviewActivity.class)
                .putExtra(EXTRA_IMPORT_ID, importId)
                .putExtra(EXTRA_UNREADABLE, unreadable));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_review);
        importId = getIntent().getLongExtra(EXTRA_IMPORT_ID, -1);
        header = findViewById(R.id.import_header);
        skipped = findViewById(R.id.import_skipped);
        add = findViewById(R.id.import_add);
        adapter = new DraftsAdapter(this::showCount);
        RecyclerView grid = findViewById(R.id.import_grid);
        grid.setLayoutManager(new GridLayoutManager(this, 2));
        grid.setAdapter(adapter);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                leave();
            }
        });
        load();
    }

    private void load() {
        add.setVisibility(View.INVISIBLE);
        ApiClient.get(this).getImport(importId).enqueue(new ApiCallback<>(this) {
            @Override
            protected void onSuccess(@Nullable ImportDto result) {
                if (result != null) show(result);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                header.setTexts(getString(R.string.import_error_title), message);
                add.setText(R.string.add_item_retry);
                add.setEnabled(true);
                add.setVisibility(View.VISIBLE);
                add.setOnClickListener(v -> load());
            }
        });
    }

    private void show(ImportDto result) {
        List<ImportDto.Draft> drafts = result.drafts == null ? new ArrayList<>() : result.drafts;
        found = !drafts.isEmpty();
        adapter.show(drafts);
        boolean partial = false;
        for (ImportDto.Draft draft : drafts) partial |= draft.partial;
        findViewById(R.id.import_partial_hint).setVisibility(partial ? View.VISIBLE : View.GONE);

        List<String> problems = new ArrayList<>(result.problems == null ? new ArrayList<>() : result.problems);
        for (int i = 0; i < getIntent().getIntExtra(EXTRA_UNREADABLE, 0); i++) {
            problems.add(getString(R.string.error_photo_unreadable));
        }
        if (!problems.isEmpty()) {
            Set<String> reasons = new LinkedHashSet<>(problems); // the same reason once
            skipped.setText(getResources().getQuantityString(R.plurals.import_skipped,
                    problems.size(), problems.size()) + "\n" + String.join("\n", reasons));
            skipped.setVisibility(View.VISIBLE);
        }

        add.setVisibility(View.VISIBLE);
        if (found) {
            header.setTexts(getResources().getQuantityString(R.plurals.import_found, drafts.size(), drafts.size()),
                    getString(R.string.import_found_hint));
            add.setOnClickListener(v -> accept());
            showCount();
        } else {
            header.setTexts(getString(R.string.import_none_title), null);
            add.setText(R.string.import_choose_others);
            add.setEnabled(true);
            add.setOnClickListener(v -> {
                // A new batch throws this empty one out on the backend.
                AddItemActivity.start(this, false);
                finish();
            });
        }
    }

    private void showCount() {
        int count = adapter.chosen().size();
        add.setEnabled(count > 0);
        add.setText(count > 0 ? getResources().getQuantityString(R.plurals.import_add, count, count)
                : getString(R.string.import_add_none));
    }

    private void accept() {
        add.setEnabled(false);
        ApiClient.get(this).acceptImport(importId, Map.of("draftIds", adapter.chosen()))
                .enqueue(new ApiCallback<>(this) {
                    @Override
                    protected void onSuccess(@Nullable List<ItemDto> added) {
                        int count = added == null ? 0 : added.size();
                        Toast.makeText(ImportReviewActivity.this, getResources()
                                .getQuantityString(R.plurals.import_added, count, count), Toast.LENGTH_SHORT).show();
                        finish();
                    }

                    @Override
                    protected void onError(@Nullable String code, @NonNull String message) {
                        showCount();
                        Toast.makeText(ImportReviewActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /** Back would lose the found pieces, so it asks first. */
    private void leave() {
        if (!found) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.import_discard_title)
                .setMessage(R.string.import_discard_body)
                .setNegativeButton(R.string.import_keep, null)
                .setPositiveButton(R.string.import_discard, (dialog, which) ->
                        ApiClient.get(this).discardImport(importId).enqueue(new ApiCallback<>(this) {
                            @Override
                            protected void onSuccess(@Nullable Void body) {
                                finish();
                            }

                            @Override
                            protected void onError(@Nullable String code, @NonNull String message) {
                                finish(); // the next batch cleans it up
                            }
                        }))
                .show();
    }
}
