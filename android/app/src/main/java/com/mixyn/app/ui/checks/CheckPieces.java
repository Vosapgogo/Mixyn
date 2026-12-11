package com.mixyn.app.ui.checks;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.ui.components.ItemNames;
import com.mixyn.app.ui.item.ItemDetailActivity;

/** Fills view_check_pieces: what the AI found on the photo (or the user ticked), and the way to change it. */
final class CheckPieces {

    /** How often a card asks again while the AI is still looking, and for how long at most. */
    static final long ASK_AGAIN_MS = 3_000;
    static final int ASK_AGAIN_TIMES = 40;

    private CheckPieces() {
    }

    static boolean pending(@Nullable CheckDto check) {
        return check != null && "PENDING".equals(check.recognition);
    }

    /** @param gaveUp the AI has been waited for long enough */
    static void show(Activity screen, CheckDto check, boolean gaveUp) {
        boolean looking = pending(check) && !gaveUp;
        int note = looking ? R.string.check_pieces_looking
                : "FAILED".equals(check.recognition) || pending(check) ? R.string.check_pieces_failed
                : "PARTIAL".equals(check.recognition) ? R.string.check_pieces_partial
                : check.pieces.isEmpty() ? R.string.check_pieces_none : 0;
        TextView noteView = screen.findViewById(R.id.check_pieces_note);
        noteView.setVisibility(note == 0 ? View.GONE : View.VISIBLE);
        if (note != 0) noteView.setText(note);

        LinearLayout list = screen.findViewById(R.id.check_pieces);
        list.removeAllViews();
        list.setVisibility(check.pieces.isEmpty() ? View.GONE : View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(screen);
        for (ItemDto item : check.pieces) {
            View row = inflater.inflate(R.layout.item_outfit_piece, list, false);
            row.findViewById(R.id.piece_divider).setVisibility(list.getChildCount() == 0 ? View.GONE : View.VISIBLE);
            Glide.with(screen).load(ApiClient.imageUrl(item.imageUrl))
                    .into((ImageView) row.findViewById(R.id.piece_image));
            ((TextView) row.findViewById(R.id.piece_name)).setText(ItemNames.of(screen, item));
            row.findViewById(R.id.piece_row).setOnClickListener(v -> ItemDetailActivity.start(screen, item));
            list.addView(row);
        }

        View change = screen.findViewById(R.id.check_pieces_change);
        change.setEnabled(!looking);
        change.setOnClickListener(v -> screen.startActivity(PickPiecesActivity.of(screen, check)));
    }
}
