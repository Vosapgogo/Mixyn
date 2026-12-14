package com.mixyn.app.api.dto;

import androidx.annotation.Nullable;

/** The answer to a sent message, and the chat it is kept in. */
public class SentChatDto {
    /** Null when nothing was kept: the stylist couldn't answer. */
    @Nullable
    public ChatHistoryDto.Chat chat;
    public ChatReply answer;
}
