package com.mixyn.app.ui.additem;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.dto.ImportDto;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The found pieces, each with a tick: chosen ones in full, left-out ones faded. A piece that was partly
 * hidden in its photo says it may be incomplete.
 */
class DraftsAdapter extends RecyclerView.Adapter<DraftsAdapter.Holder> {

    private static final float LEFT_OUT_ALPHA = 0.3f;

    private final List<ImportDto.Draft> drafts = new ArrayList<>();
    private final Set<Long> leftOut = new HashSet<>();
    private final Runnable onChange;

    DraftsAdapter(Runnable onChange) {
        this.onChange = onChange;
    }

    void show(List<ImportDto.Draft> found) {
        drafts.clear();
        drafts.addAll(found);
        leftOut.clear();
        notifyDataSetChanged();
    }

    List<Long> chosen() {
        List<Long> ids = new ArrayList<>();
        for (ImportDto.Draft draft : drafts) {
            if (!leftOut.contains(draft.id)) ids.add(draft.id);
        }
        return ids;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_import_draft, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        ImportDto.Draft draft = drafts.get(position);
        Glide.with(holder.image).load(ApiClient.imageUrl(draft.imageUrl)).into(holder.image);
        holder.image.setContentDescription(draft.typeLabel != null ? draft.typeLabel
                : holder.image.getContext().getString(R.string.item_photo));
        holder.partial.setVisibility(draft.partial ? View.VISIBLE : View.GONE);
        bindChoice(holder, !leftOut.contains(draft.id));
        holder.itemView.setOnClickListener(v -> {
            boolean wasLeftOut = leftOut.remove(draft.id);
            if (!wasLeftOut) leftOut.add(draft.id);
            bindChoice(holder, wasLeftOut);
            onChange.run();
        });
    }

    private static void bindChoice(Holder holder, boolean chosen) {
        holder.itemView.setSelected(chosen);
        holder.check.setSelected(chosen);
        holder.check.setImageAlpha(chosen ? 255 : 0);
        holder.image.setAlpha(chosen ? 1f : LEFT_OUT_ALPHA);
    }

    @Override
    public int getItemCount() {
        return drafts.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ImageView image;
        final ImageView check;
        final TextView partial;

        Holder(View view) {
            super(view);
            image = view.findViewById(R.id.draft_image);
            check = view.findViewById(R.id.draft_check);
            partial = view.findViewById(R.id.draft_partial);
        }
    }
}
