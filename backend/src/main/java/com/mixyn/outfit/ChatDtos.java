package com.mixyn.outfit;

import java.time.Instant;
import java.util.List;

import com.mixyn.item.ItemDtos.ItemResponse;
import com.mixyn.outfit.OutfitDtos.ChatResponse;
import com.mixyn.outfit.OutfitDtos.GenerateResponse;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record FolderRequest(@NotBlank @Size(max = 40) String name) {
    }

    public record TitleRequest(@NotBlank @Size(max = 60) String title) {
    }

    /** Where a chat goes; folderId null takes it out of its folder. */
    public record MoveRequest(Long folderId) {
    }

    /** A message to the stylist. folderId matters only for a new chat: the folder it starts in. */
    public record MessageRequest(@NotBlank @Size(max = 500) String message, Long folderId) {
    }

    public record FolderResponse(Long id, String name) {

        static FolderResponse from(ChatFolder folder) {
            return new FolderResponse(folder.getId(), folder.getName());
        }
    }

    public record ChatSummary(Long id, String title, Long folderId, Instant updatedAt) {

        static ChatSummary from(Chat chat) {
            return new ChatSummary(chat.getId(), chat.getTitle(), chat.getFolderId(), chat.getUpdatedAt());
        }
    }

    /** The history screen: the folders, and every chat, the last written first. */
    public record HistoryResponse(List<FolderResponse> folders, List<ChatSummary> chats) {
    }

    /** One stored message, with what the stylist showed filled in from the wardrobe as it is now. */
    public record MessageResponse(String role, String text, boolean offTopic, List<GenerateResponse> looks,
            List<ItemResponse> items) {
    }

    public record ChatDetail(ChatSummary chat, List<MessageResponse> messages) {
    }

    /** The answer to a sent message. chat is null when nothing was kept (the stylist couldn't answer). */
    public record SentResponse(ChatSummary chat, ChatResponse answer) {
    }
}
