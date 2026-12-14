package com.mixyn.app.api.dto;

import androidx.annotation.Nullable;

import java.util.List;

/** The kept Stylist chats: the folders, and every chat, the last written first. */
public class ChatHistoryDto {
    public List<Folder> folders;
    public List<Chat> chats;

    public static class Folder {
        public long id;
        public String name;
    }

    public static class Chat {
        public long id;
        public String title;
        /** Null: not in any folder. */
        @Nullable
        public Long folderId;
        /** When the last message was written, e.g. "2026-12-14T21:20:43Z". */
        public String updatedAt;
    }
}
