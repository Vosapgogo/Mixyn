package com.mixyn.app.api.dto;

import java.util.List;

/** One kept chat, opened. A stylist's message carries what it showed, like the answer did then. */
public class ChatDetailDto {
    public ChatHistoryDto.Chat chat;
    public List<Message> messages;

    public static class Message extends ChatReply {
        /** "user" or "stylist". */
        public String role;
        public String text;
    }
}
