package com.mixyn.outfit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.mixyn.common.ApiException;
import com.mixyn.item.Item;
import com.mixyn.item.ItemColor;
import com.mixyn.item.ItemRepository;
import com.mixyn.item.ItemType;
import com.mixyn.outfit.ChatDtos.ChatDetail;
import com.mixyn.outfit.ChatDtos.SentResponse;
import com.mixyn.outfit.OutfitDtos.ChatTurn;
import com.mixyn.outfit.StylistChatService.ChatAnswer;
import com.mixyn.outfit.StylistService.Look;

import tools.jackson.databind.ObjectMapper;

/**
 * Tests the kept chats: what is stored and shown again, what the model is reminded of, and that nobody
 * reaches another user's chat or folder. The repositories are stand-ins; no database, no network.
 */
class ChatServiceTest {

    private static final long USER = 1L;

    private final ChatRepository chats = mock(ChatRepository.class);
    private final ChatFolderRepository folders = mock(ChatFolderRepository.class);
    private final ChatMessageRepository messages = mock(ChatMessageRepository.class);
    private final ItemRepository items = mock(ItemRepository.class);
    private final StylistChatService stylist = mock(StylistChatService.class);
    private final ChatService service =
            new ChatService(chats, folders, messages, items, stylist, new ObjectMapper());

    private final Item sweater = item(10, ItemType.SWEATER);
    private final Item jeans = item(20, ItemType.JEANS);
    private final List<ChatMessage> stored = new ArrayList<>();
    private Chat saved;

    @BeforeEach
    void setUp() {
        when(chats.save(any(Chat.class))).thenAnswer(call -> {
            saved = call.getArgument(0);
            setId(Chat.class, saved, 5L);
            return saved;
        });
        when(chats.findById(5L)).thenAnswer(call -> Optional.ofNullable(saved));
        when(messages.save(any(ChatMessage.class))).thenAnswer(call -> {
            stored.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(messages.findByChatIdOrderById(5L)).thenReturn(stored);
        when(items.findByUserIdOrderByCreatedAtDesc(USER)).thenReturn(List.of(sweater, jeans));
    }

    @Test
    void anAnswerIsKeptAndShownAgain() {
        answers(new ChatAnswer("Try this", false, List.of(look(sweater, jeans)), List.of(jeans)));

        SentResponse sent = service.send(USER, null, null, "  something   warm ");
        ChatDetail chat = service.open(USER, sent.chat().id());

        assertEquals("something warm", sent.chat().title());
        assertEquals(2, chat.messages().size());
        assertEquals("something   warm", chat.messages().get(0).text());
        assertEquals(10L, chat.messages().get(1).looks().get(0).top().id());
        assertNull(chat.messages().get(1).looks().get(0).shoes());
        assertEquals(20L, chat.messages().get(1).items().get(0).id());
    }

    @Test
    void aDeletedItemDropsOutOfAnOldAnswer() {
        answers(new ChatAnswer("Try this", false, List.of(look(sweater, jeans), look(sweater, null)),
                List.of(sweater)));
        service.send(USER, null, null, "warm");
        when(items.findByUserIdOrderByCreatedAtDesc(USER)).thenReturn(List.of(jeans));

        ChatDetail chat = service.open(USER, 5L);

        assertEquals(1, chat.messages().get(1).looks().size());
        assertNull(chat.messages().get(1).looks().get(0).top());
        assertEquals(List.of(), chat.messages().get(1).items());
    }

    @Test
    void theModelIsRemindedOfTheEndOfTheChat() {
        answers(new ChatAnswer("Try this", false, List.of(look(sweater, jeans)), List.of()));
        for (int i = 0; i < 8; i++) {
            service.send(USER, i == 0 ? null : 5L, null, "message " + i);
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatTurn>> history = ArgumentCaptor.forClass(List.class);
        verify(stylist, org.mockito.Mockito.times(8)).answer(eq(USER), any(), history.capture());

        List<ChatTurn> last = history.getValue();
        assertEquals(ChatService.MAX_HISTORY, last.size());
        assertEquals("message 1", last.get(0).text());
        assertEquals(10L, last.get(1).looks().get(0).topId());
    }

    @Test
    void aFailedAnswerIsNotKept() {
        answers(new ChatAnswer(StylistChatService.UNAVAILABLE_REPLY, false, List.of(), List.of()));

        SentResponse sent = service.send(USER, null, null, "warm");

        assertNull(sent.chat());
        verify(chats, never()).save(any());
        verify(messages, never()).save(any());
    }

    @Test
    void someoneElsesChatAndFolderAreNotFound() {
        Chat theirs = new Chat(2L, null, "Theirs");
        when(chats.findById(9L)).thenReturn(Optional.of(theirs));
        when(folders.findById(3L)).thenReturn(Optional.of(new ChatFolder(2L, "Theirs")));

        assertThrows(ApiException.class, () -> service.open(USER, 9L));
        assertThrows(ApiException.class, () -> service.delete(USER, 9L));
        assertThrows(ApiException.class, () -> service.send(USER, 9L, null, "hi"));
        assertThrows(ApiException.class, () -> service.send(USER, null, 3L, "hi"));
        assertThrows(ApiException.class, () -> service.deleteFolder(USER, 3L));
        verify(stylist, never()).answer(any(), any(), any());
    }

    private void answers(ChatAnswer answer) {
        when(stylist.answer(eq(USER), any(), any())).thenReturn(answer);
    }

    private static Look look(Item top, Item bottom) {
        return new Look(top, bottom, null, null, null, null, List.of(), true, "", true);
    }

    private static Item item(long id, ItemType type) {
        Item item = new Item(USER, id + ".png", type, type.getCategory(), List.<ItemColor>of());
        setId(Item.class, item, id);
        return item;
    }

    private static void setId(Class<?> type, Object entity, long id) {
        try {
            Field field = type.getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
