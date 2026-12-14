package com.mixyn.app.ui.stylist;

import android.os.Bundle;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mixyn.app.R;
import com.mixyn.app.api.ApiCallback;
import com.mixyn.app.api.ApiClient;
import com.mixyn.app.api.MixynApi;
import com.mixyn.app.api.dto.ChatHistoryDto;
import com.mixyn.app.session.SessionStore;
import com.mixyn.app.ui.components.MixynLogoHeader;
import com.mixyn.app.ui.components.OptionsSheet;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import retrofit2.Call;

/**
 * The Stylist tab: the kept chats, in folders or on their own, and New chat.
 * A tap opens a chat; a chat's menu renames, moves or deletes it, and a long press on a folder renames
 * or deletes the folder.
 */
public class ChatsFragment extends Fragment {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final int MAX_FOLDER_NAME = 40;
    private static final int MAX_TITLE = 60;

    private final Set<Long> openFolders = new HashSet<>();
    private MixynApi api;
    private long userId;
    private LinearLayout list;
    private ChatHistoryDto history;

    public ChatsFragment() {
        super(R.layout.fragment_chats);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        api = ApiClient.get(requireContext());
        userId = new SessionStore(requireContext()).getUserId();
        list = view.findViewById(R.id.chats_list);
        ((MixynLogoHeader) view.findViewById(R.id.chats_header)).setOnActionClickListener(v -> newFolder(null));
        view.findViewById(R.id.chats_new).setOnClickListener(
                v -> StylistChatActivity.start(requireContext(), StylistChatActivity.NEW_CHAT));
    }

    /** Every time the list shows: a chat may have been written in meanwhile. */
    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        call(api.chats(userId), loaded -> {
            history = loaded;
            show();
        });
    }

    /** A call to the backend; a failure is told in a toast. */
    private <T> void call(Call<T> call, Consumer<T> done) {
        call.enqueue(new ApiCallback<>(requireActivity()) {
            @Override
            protected void onSuccess(@Nullable T body) {
                // Not after the tab was left.
                if (getView() != null) done.accept(body);
            }

            @Override
            protected void onError(@Nullable String code, @NonNull String message) {
                if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void show() {
        list.removeAllViews();
        if (!history.folders.isEmpty()) {
            label(R.string.chats_folders);
            LinearLayout card = card();
            for (ChatHistoryDto.Folder folder : history.folders) folderRows(card, folder);
        }
        List<ChatHistoryDto.Chat> loose = chatsIn(null);
        if (!loose.isEmpty()) {
            label(R.string.chats_recent);
            LinearLayout card = card();
            for (ChatHistoryDto.Chat chat : loose) chatRow(card, chat, false);
        }
        if (history.folders.isEmpty() && history.chats.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.chats_empty);
            empty.setPadding(0, getResources().getDimensionPixelSize(R.dimen.space_l), 0, 0);
            list.addView(empty);
        }
    }

    private List<ChatHistoryDto.Chat> chatsIn(@Nullable Long folderId) {
        List<ChatHistoryDto.Chat> in = new ArrayList<>();
        for (ChatHistoryDto.Chat chat : history.chats) {
            if (Objects.equals(chat.folderId, folderId)) in.add(chat);
        }
        return in;
    }

    private void folderRows(LinearLayout card, ChatHistoryDto.Folder folder) {
        List<ChatHistoryDto.Chat> chats = chatsIn(folder.id);
        boolean open = openFolders.contains(folder.id);
        View row = row(card, folder.name, null);
        ((TextView) row.findViewById(R.id.chats_row_count)).setText(String.valueOf(chats.size()));
        ImageButton arrow = row.findViewById(R.id.chats_row_action);
        arrow.setImageResource(R.drawable.ic_chevron_right);
        arrow.setRotation(open ? 90 : 0);
        // The whole row is the button; the arrow only says which way it is.
        arrow.setClickable(false);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.setOnClickListener(v -> {
            if (!openFolders.remove(folder.id)) openFolders.add(folder.id);
            show();
        });
        row.setOnLongClickListener(v -> {
            folderMenu(folder);
            return true;
        });
        if (!open) return;
        for (ChatHistoryDto.Chat chat : chats) chatRow(card, chat, true);
        if (chats.isEmpty()) {
            View none = row(card, null, getString(R.string.chats_folder_empty));
            none.findViewById(R.id.chats_row_action).setVisibility(View.INVISIBLE);
            inFolder(none);
        }
    }

    private void chatRow(LinearLayout card, ChatHistoryDto.Chat chat, boolean inFolder) {
        View row = row(card, chat.title, day(chat.updatedAt));
        row.findViewById(R.id.chats_row_icon).setVisibility(View.GONE);
        ImageButton more = row.findViewById(R.id.chats_row_action);
        more.setImageResource(R.drawable.ic_more);
        more.setContentDescription(getString(R.string.chats_options));
        more.setOnClickListener(v -> chatMenu(chat));
        row.setOnClickListener(v -> StylistChatActivity.start(requireContext(), chat.id));
        if (inFolder) inFolder(row);
    }

    /** A chat shown under its folder: on the quiet color, set in from the folder's name. */
    private void inFolder(View row) {
        row.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.soft));
        row.findViewById(R.id.chats_row_icon).setVisibility(View.GONE);
        row.setPaddingRelative(getResources().getDimensionPixelSize(R.dimen.space_xxl), row.getPaddingTop(),
                row.getPaddingEnd(), row.getPaddingBottom());
    }

    private String day(String instant) {
        LocalDate day = Instant.parse(instant).atZone(ZoneId.systemDefault()).toLocalDate();
        return day.equals(LocalDate.now()) ? getString(R.string.chats_today) : DAY.format(day);
    }

    private void label(@StringRes int text) {
        TextView label = (TextView) LayoutInflater.from(requireContext()).inflate(R.layout.item_chats_label, list, false);
        label.setText(text);
        list.addView(label);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card_white);
        card.setClipToOutline(true);
        int stroke = getResources().getDimensionPixelSize(R.dimen.stroke);
        card.setPadding(stroke, stroke, stroke, stroke);
        list.addView(card);
        return card;
    }

    /** A row of a card, with a hairline above every one but the first. A null title or date is left out. */
    private View row(LinearLayout card, @Nullable String title, @Nullable String date) {
        if (card.getChildCount() > 0) {
            View divider = new View(requireContext());
            divider.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.line));
            card.addView(divider, LinearLayout.LayoutParams.MATCH_PARENT,
                    getResources().getDimensionPixelSize(R.dimen.stroke));
        }
        View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_chats_row, card, false);
        text(row.findViewById(R.id.chats_row_title), title);
        text(row.findViewById(R.id.chats_row_date), date);
        card.addView(row);
        return row;
    }

    private static void text(TextView view, @Nullable String text) {
        view.setText(text);
        view.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private void chatMenu(ChatHistoryDto.Chat chat) {
        BottomSheetDialog sheet = sheet(chat.title);
        action(sheet, R.drawable.ic_edit, getString(R.string.chats_rename), R.color.ink, () -> renameChat(chat));
        action(sheet, R.drawable.ic_folder, getString(R.string.chats_move), R.color.ink, () -> moveMenu(chat));
        action(sheet, R.drawable.ic_delete, getString(R.string.chats_delete), R.color.remove,
                () -> confirm(R.string.chats_delete_title, R.string.chats_delete_body,
                        () -> call(api.deleteChat(userId, chat.id), nothing -> load())));
        sheet.show();
    }

    private void moveMenu(ChatHistoryDto.Chat chat) {
        BottomSheetDialog sheet = sheet(getString(R.string.chats_move));
        for (ChatHistoryDto.Folder folder : history.folders) {
            if (Objects.equals(chat.folderId, folder.id)) continue;
            action(sheet, R.drawable.ic_folder, folder.name, R.color.ink, () -> move(chat, folder.id));
        }
        if (chat.folderId != null) {
            action(sheet, R.drawable.ic_close, getString(R.string.chats_no_folder), R.color.ink,
                    () -> move(chat, null));
        }
        action(sheet, R.drawable.ic_folder_add, getString(R.string.chats_new_folder), R.color.ink,
                () -> newFolder(chat));
        sheet.show();
    }

    private void move(ChatHistoryDto.Chat chat, @Nullable Long folderId) {
        Map<String, Object> body = new HashMap<>();
        if (folderId != null) body.put("folderId", folderId);
        call(api.moveChat(userId, chat.id, body), moved -> {
            if (folderId != null) openFolders.add(folderId);
            load();
        });
    }

    private void renameChat(ChatHistoryDto.Chat chat) {
        askName(R.string.chats_rename, R.string.action_save, chat.title, MAX_TITLE, false,
                title -> call(api.renameChat(userId, chat.id, Map.of("title", title)), renamed -> load()));
    }

    /** @param moved the chat that goes into the new folder, or null */
    private void newFolder(@Nullable ChatHistoryDto.Chat moved) {
        askName(R.string.chats_new_folder, R.string.chats_create, "", MAX_FOLDER_NAME, true,
                name -> call(api.createChatFolder(userId, Map.of("name", name)), folder -> {
                    if (moved == null) load();
                    else move(moved, folder.id);
                }));
    }

    private void folderMenu(ChatHistoryDto.Folder folder) {
        BottomSheetDialog sheet = sheet(folder.name);
        action(sheet, R.drawable.ic_edit, getString(R.string.chats_rename), R.color.ink,
                () -> askName(R.string.chats_rename, R.string.action_save, folder.name, MAX_FOLDER_NAME, false,
                        name -> call(api.renameChatFolder(userId, folder.id, Map.of("name", name)),
                                renamed -> load())));
        action(sheet, R.drawable.ic_delete, getString(R.string.chats_folder_delete), R.color.remove,
                () -> confirm(R.string.chats_folder_delete_title, R.string.chats_folder_delete_body,
                        () -> call(api.deleteChatFolder(userId, folder.id), nothing -> load())));
        sheet.show();
    }

    private BottomSheetDialog sheet(String title) {
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        sheet.setContentView(R.layout.sheet_actions);
        ((TextView) sheet.findViewById(R.id.actions_title)).setText(title);
        return sheet;
    }

    private void action(BottomSheetDialog sheet, @DrawableRes int icon, String label, @ColorRes int color,
            Runnable run) {
        LinearLayout rows = sheet.findViewById(R.id.actions_rows);
        TextView row = (TextView) LayoutInflater.from(requireContext()).inflate(R.layout.item_action_row, rows, false);
        row.setText(label);
        row.setTextColor(ContextCompat.getColor(requireContext(), color));
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        row.setCompoundDrawableTintList(ContextCompat.getColorStateList(requireContext(), color));
        row.setOnClickListener(v -> {
            sheet.dismiss();
            run.run();
        });
        rows.addView(row);
    }

    private void confirm(@StringRes int title, @StringRes int body, Runnable delete) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(body)
                .setNegativeButton(R.string.add_item_cancel, null)
                .setPositiveButton(R.string.chats_delete_confirm, (d, w) -> delete.run())
                .show();
    }

    private void askName(@StringRes int title, @StringRes int confirm, String now, int max, boolean suggest,
            Consumer<String> named) {
        View view = getLayoutInflater().inflate(R.layout.dialog_name, null);
        EditText input = view.findViewById(R.id.name_input);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(max)});
        input.setHint(suggest ? R.string.chats_folder_name : 0);
        input.setText(now);
        input.setSelection(input.length());
        if (suggest) {
            ChipGroup chips = view.findViewById(R.id.name_suggestions);
            for (String name : getResources().getStringArray(R.array.chats_folder_suggestions)) {
                TextView chip = OptionsSheet.chip(requireContext(), new OptionsSheet.Option(name, name, null, 0));
                chip.setOnClickListener(v -> {
                    input.setText(name);
                    input.setSelection(input.length());
                });
                chips.addView(chip);
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(view)
                .setNegativeButton(R.string.add_item_cancel, null)
                .setPositiveButton(confirm, (d, w) -> {
                    String typed = input.getText().toString().trim();
                    if (!typed.isEmpty()) named.accept(typed);
                })
                .show();
    }
}
