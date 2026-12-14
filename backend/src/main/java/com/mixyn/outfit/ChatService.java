package com.mixyn.outfit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.common.ApiException;
import com.mixyn.item.Item;
import com.mixyn.item.ItemDtos.ItemResponse;
import com.mixyn.item.ItemRepository;
import com.mixyn.outfit.ChatDtos.ChatDetail;
import com.mixyn.outfit.ChatDtos.ChatSummary;
import com.mixyn.outfit.ChatDtos.FolderResponse;
import com.mixyn.outfit.ChatDtos.HistoryResponse;
import com.mixyn.outfit.ChatDtos.MessageResponse;
import com.mixyn.outfit.ChatDtos.SentResponse;
import com.mixyn.outfit.OutfitDtos.ChatResponse;
import com.mixyn.outfit.OutfitDtos.ChatTurn;
import com.mixyn.outfit.OutfitDtos.GenerateResponse;
import com.mixyn.outfit.OutfitDtos.LookIds;
import com.mixyn.outfit.StylistChatService.ChatAnswer;
import com.mixyn.outfit.StylistService.Look;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The kept Stylist chats and their folders. The answer itself comes from StylistChatService; here it is
 * stored, and the last messages of a chat go back to it as context. Every chat and folder is checked to
 * be the user's own.
 */
@Service
public class ChatService {

    /** How much of a chat the model is reminded of. */
    static final int MAX_HISTORY = 12;
    static final int MAX_FOLDERS = 30;
    private static final int MAX_TITLE = 60;

    private final ChatRepository chats;
    private final ChatFolderRepository folders;
    private final ChatMessageRepository messages;
    private final ItemRepository items;
    private final StylistChatService stylist;
    private final ObjectMapper json;

    public ChatService(ChatRepository chats, ChatFolderRepository folders, ChatMessageRepository messages,
            ItemRepository items, StylistChatService stylist, ObjectMapper json) {
        this.chats = chats;
        this.folders = folders;
        this.messages = messages;
        this.items = items;
        this.stylist = stylist;
        this.json = json;
    }

    public HistoryResponse history(Long userId) {
        return new HistoryResponse(
                folders.findByUserIdOrderByCreatedAt(userId).stream().map(FolderResponse::from).toList(),
                chats.findByUserIdOrderByUpdatedAtDesc(userId).stream().map(ChatSummary::from).toList());
    }

    public FolderResponse createFolder(Long userId, String name) {
        if (folders.countByUserId(userId) >= MAX_FOLDERS) {
            throw new ApiException(HttpStatus.CONFLICT, "too_many_folders",
                    "You already have " + MAX_FOLDERS + " folders");
        }
        return FolderResponse.from(folders.save(new ChatFolder(userId, name.trim())));
    }

    public FolderResponse renameFolder(Long userId, Long folderId, String name) {
        ChatFolder folder = folder(userId, folderId);
        folder.setName(name.trim());
        return FolderResponse.from(folders.save(folder));
    }

    /** The chats in it stay: the database takes them out of the folder. */
    public void deleteFolder(Long userId, Long folderId) {
        folders.delete(folder(userId, folderId));
    }

    public ChatSummary rename(Long userId, Long chatId, String title) {
        Chat chat = chat(userId, chatId);
        chat.setTitle(title.trim());
        return ChatSummary.from(chats.save(chat));
    }

    public ChatSummary move(Long userId, Long chatId, Long folderId) {
        Chat chat = chat(userId, chatId);
        chat.setFolderId(folderId == null ? null : folder(userId, folderId).getId());
        return ChatSummary.from(chats.save(chat));
    }

    @Transactional
    public void delete(Long userId, Long chatId) {
        chats.delete(chat(userId, chatId));
    }

    public ChatDetail open(Long userId, Long chatId) {
        Chat chat = chat(userId, chatId);
        Map<Long, Item> wardrobe = wardrobe(userId);
        return new ChatDetail(ChatSummary.from(chat), messages.findByChatIdOrderById(chatId).stream()
                .map(message -> show(message, wardrobe))
                .toList());
    }

    /**
     * One message into a chat (chatId null starts one). Not one transaction: the model takes seconds. An
     * answer the stylist couldn't give is shown but not kept.
     */
    public SentResponse send(Long userId, Long chatId, Long folderId, String text) {
        Chat chat = chatId == null ? null : chat(userId, chatId);
        Long folder = chat == null && folderId != null ? folder(userId, folderId).getId() : null;
        String message = text.trim();
        List<ChatTurn> history = chat == null ? List.of() : turns(messages.findByChatIdOrderById(chat.getId()));
        ChatAnswer answer = stylist.answer(userId, message, history);
        ChatResponse response = ChatResponse.from(answer);
        if (StylistChatService.UNAVAILABLE_REPLY.equals(answer.reply())
                || StylistChatService.EMPTY_CLOSET_REPLY.equals(answer.reply())) {
            return new SentResponse(chat == null ? null : ChatSummary.from(chat), response);
        }
        if (chat == null) {
            chat = new Chat(userId, folder, title(message));
        }
        chat.touch();
        chat = chats.save(chat);
        messages.save(new ChatMessage(chat.getId(), ChatMessage.USER, message, false, null, null));
        messages.save(new ChatMessage(chat.getId(), ChatMessage.STYLIST, answer.reply(), answer.offTopic(),
                answer.looks().isEmpty() ? null
                        : json.writeValueAsString(answer.looks().stream().map(ChatService::ids).toList()),
                answer.items().isEmpty() ? null
                        : answer.items().stream().map(item -> String.valueOf(item.getId()))
                                .collect(Collectors.joining(","))));
        return new SentResponse(ChatSummary.from(chat), response);
    }

    /** The first message, cut to fit the list. */
    static String title(String message) {
        String line = message.replaceAll("\\s+", " ").trim();
        return line.length() <= MAX_TITLE ? line : line.substring(0, MAX_TITLE - 1).trim() + "…";
    }

    /** The end of a chat as the model reads it. */
    List<ChatTurn> turns(List<ChatMessage> all) {
        return all.subList(Math.max(0, all.size() - MAX_HISTORY), all.size()).stream()
                .map(m -> new ChatTurn(m.getRole(), m.getText(), looks(m), itemIds(m)))
                .toList();
    }

    private MessageResponse show(ChatMessage message, Map<Long, Item> wardrobe) {
        List<GenerateResponse> looks = looks(message).stream()
                .map(ids -> look(ids, wardrobe))
                .filter(Objects::nonNull)
                .map(GenerateResponse::from)
                .toList();
        List<ItemResponse> pieces = itemIds(message).stream()
                .map(wardrobe::get)
                .filter(Objects::nonNull)
                .map(ItemResponse::from)
                .toList();
        return new MessageResponse(message.getRole(), message.getText(), message.isOffTopic(), looks, pieces);
    }

    /** A stored outfit with the pieces still owned; null when none are. */
    private static Look look(LookIds ids, Map<Long, Item> wardrobe) {
        Look look = new Look(wardrobe.get(ids.topId()), wardrobe.get(ids.bottomId()), wardrobe.get(ids.shoesId()),
                wardrobe.get(ids.outerwearId()), wardrobe.get(ids.underId()), wardrobe.get(ids.bagId()),
                ids.accessoryIds() == null ? List.of()
                        : ids.accessoryIds().stream().map(wardrobe::get).filter(Objects::nonNull).toList(),
                true, "", true);
        boolean empty = look.top() == null && look.bottom() == null && look.shoes() == null
                && look.outerwear() == null && look.under() == null && look.bag() == null
                && look.accessories().isEmpty();
        return empty ? null : look;
    }

    private static LookIds ids(Look look) {
        return new LookIds(id(look.top()), id(look.bottom()), id(look.shoes()), id(look.outerwear()),
                id(look.under()), id(look.bag()), look.accessories().stream().map(Item::getId).toList());
    }

    private static Long id(Item item) {
        return item == null ? null : item.getId();
    }

    private List<LookIds> looks(ChatMessage message) {
        return message.getLooks() == null ? List.of()
                : json.readValue(message.getLooks(), new TypeReference<List<LookIds>>() {
                });
    }

    private static List<Long> itemIds(ChatMessage message) {
        return message.getItemIds() == null ? List.of()
                : Arrays.stream(message.getItemIds().split(",")).map(Long::valueOf).toList();
    }

    private Map<Long, Item> wardrobe(Long userId) {
        Map<Long, Item> wardrobe = new HashMap<>();
        for (Item item : items.findByUserIdOrderByCreatedAtDesc(userId)) {
            wardrobe.put(item.getId(), item);
        }
        return wardrobe;
    }

    private Chat chat(Long userId, Long chatId) {
        return chats.findById(chatId)
                .filter(chat -> chat.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "Chat not found"));
    }

    private ChatFolder folder(Long userId, Long folderId) {
        return folders.findById(folderId)
                .filter(folder -> folder.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "Folder not found"));
    }
}
