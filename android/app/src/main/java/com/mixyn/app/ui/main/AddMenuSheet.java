package com.mixyn.app.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.mixyn.app.R;
import com.mixyn.app.ui.additem.AddSourceSheet;
import com.mixyn.app.ui.canvas.OutfitCanvasActivity;
import com.mixyn.app.ui.checks.CheckCameraActivity;

/** The central + menu: Add clothes, Create outfit and OutfitCHECK. */
public class AddMenuSheet extends BottomSheetDialogFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_add_menu, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        view.findViewById(R.id.menu_add_clothes).setOnClickListener(v -> {
            AddSourceSheet.show(getParentFragmentManager());
            dismiss();
        });
        view.findViewById(R.id.menu_create_outfit).setOnClickListener(v -> {
            OutfitCanvasActivity.start(requireContext());
            dismiss();
        });
        view.findViewById(R.id.menu_outfit_check).setOnClickListener(v -> {
            CheckCameraActivity.start(requireContext());
            dismiss();
        });
    }
}
