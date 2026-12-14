package com.mixyn.app.ui.stylist;

import androidx.annotation.Nullable;

import com.mixyn.app.api.dto.ChatDetailDto;
import com.mixyn.app.api.dto.ChatReply;
import com.mixyn.app.api.dto.GenerateResult;
import com.mixyn.app.api.dto.ItemDto;

import java.util.List;

/** One message of the Stylist chat: what the user wrote, or the stylist's answer with what it showed. */
class ChatMessage {

    final boolean fromUser;
    final String text;
    final List<GenerateResult> looks;
    final List<ItemDto> items;
    /** A request that failed (no connection…): shown here only, never kept. */
    final boolean failed;

    private ChatMessage(boolean fromUser, String text, @Nullable List<GenerateResult> looks,
            @Nullable List<ItemDto> items, boolean failed) {
        this.fromUser = fromUser;
        this.text = text;
        this.looks = looks == null ? List.of() : looks;
        this.items = items == null ? List.of() : items;
        this.failed = failed;
    }

    /** A message of a kept chat, opened from the history. */
    static ChatMessage kept(ChatDetailDto.Message message) {
        return "user".equals(message.role) ? user(message.text)
                : new ChatMessage(false, message.text, message.looks, message.items, false);
    }

    static ChatMessage user(String text) {
        return new ChatMessage(true, text, null, null, false);
    }

    static ChatMessage stylist(ChatReply reply) {
        return new ChatMessage(false, reply.reply == null ? "" : reply.reply, reply.looks, reply.items, false);
    }

    static ChatMessage failed(String message) {
        return new ChatMessage(false, message, null, null, true);
    }
}
