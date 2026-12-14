package com.mixyn.outfit;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.mixyn.outfit.ChatDtos.ChatDetail;
import com.mixyn.outfit.ChatDtos.ChatSummary;
import com.mixyn.outfit.ChatDtos.FolderRequest;
import com.mixyn.outfit.ChatDtos.FolderResponse;
import com.mixyn.outfit.ChatDtos.HistoryResponse;
import com.mixyn.outfit.ChatDtos.MessageRequest;
import com.mixyn.outfit.ChatDtos.MoveRequest;
import com.mixyn.outfit.ChatDtos.SentResponse;
import com.mixyn.outfit.ChatDtos.TitleRequest;

import jakarta.validation.Valid;

/** The kept Stylist chats. AuthInterceptor has already checked that {userId} is the logged-in user. */
@RestController
@RequestMapping("/api/users/{userId}")
public class ChatController {

    private final ChatService chats;

    public ChatController(ChatService chats) {
        this.chats = chats;
    }

    @GetMapping("/chats")
    public HistoryResponse history(@PathVariable Long userId) {
        return chats.history(userId);
    }

    @GetMapping("/chats/{chatId}")
    public ChatDetail open(@PathVariable Long userId, @PathVariable Long chatId) {
        return chats.open(userId, chatId);
    }

    /** The first message of a new chat. */
    @PostMapping("/chats")
    public SentResponse start(@PathVariable Long userId, @Valid @RequestBody MessageRequest request) {
        return chats.send(userId, null, request.folderId(), request.message());
    }

    @PostMapping("/chats/{chatId}/messages")
    public SentResponse send(@PathVariable Long userId, @PathVariable Long chatId,
            @Valid @RequestBody MessageRequest request) {
        return chats.send(userId, chatId, null, request.message());
    }

    @PatchMapping("/chats/{chatId}")
    public ChatSummary rename(@PathVariable Long userId, @PathVariable Long chatId,
            @Valid @RequestBody TitleRequest request) {
        return chats.rename(userId, chatId, request.title());
    }

    @PutMapping("/chats/{chatId}/folder")
    public ChatSummary move(@PathVariable Long userId, @PathVariable Long chatId,
            @RequestBody MoveRequest request) {
        return chats.move(userId, chatId, request.folderId());
    }

    @DeleteMapping("/chats/{chatId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long userId, @PathVariable Long chatId) {
        chats.delete(userId, chatId);
    }

    @PostMapping("/chat-folders")
    @ResponseStatus(HttpStatus.CREATED)
    public FolderResponse createFolder(@PathVariable Long userId, @Valid @RequestBody FolderRequest request) {
        return chats.createFolder(userId, request.name());
    }

    @PatchMapping("/chat-folders/{folderId}")
    public FolderResponse renameFolder(@PathVariable Long userId, @PathVariable Long folderId,
            @Valid @RequestBody FolderRequest request) {
        return chats.renameFolder(userId, folderId, request.name());
    }

    @DeleteMapping("/chat-folders/{folderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFolder(@PathVariable Long userId, @PathVariable Long folderId) {
        chats.deleteFolder(userId, folderId);
    }
}
