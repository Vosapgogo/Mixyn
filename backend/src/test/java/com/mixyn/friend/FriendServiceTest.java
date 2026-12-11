package com.mixyn.friend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.mixyn.storage.ImageStorage;
import com.mixyn.common.ApiException;
import com.mixyn.user.User;
import com.mixyn.user.UserRepository;

/** Who can become whose friend, and who sees what. */
class FriendServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final FriendshipRepository friendships = mock(FriendshipRepository.class);
    private final FriendGroupRepository groups = mock(FriendGroupRepository.class);
    private final FriendService friends = new FriendService(friendships, groups, users,
            mock(ImageStorage.class));
    private final List<Friendship> rows = new ArrayList<>();

    @BeforeEach
    void setUp() {
        person(1L, "Koko", "AAAAAAAAAA");
        person(2L, "Mira", "BBBBBBBBBB");
        when(friendships.save(any())).thenAnswer(call -> {
            rows.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(friendships.findByUserLowAndUserHigh(any(), any())).thenAnswer(call -> rows.stream()
                .filter(f -> f.other(call.getArgument(0)).equals(call.getArgument(1))).findFirst());
        when(friendships.findAllOf(any())).thenReturn(rows);
        doAnswer(call -> rows.remove((Friendship) call.getArgument(0))).when(friendships).delete(any(Friendship.class));
    }

    @Test
    void aTypedCodeAsksAndTheOtherSideAccepts() {
        assertFalse(friends.request(1L, "bbbbb-bbbbb").friends());
        assertFalse(friends.request(1L, "BBBBBBBBBB").friends()); // asking twice changes nothing
        assertEquals(1, rows.size());
        assertEquals(List.of(), friends.list(1L).requests()); // my own request is not "for me"
        assertEquals("Koko", friends.list(2L).requests().get(0).name());

        // The one who asked can't accept for the other.
        assertThrows(ApiException.class, () -> friends.accept(1L, 2L));
        friends.accept(2L, 1L);

        assertEquals("Mira", friends.list(1L).friends().get(0).name());
        assertEquals("Koko", friends.list(2L).friends().get(0).name());
    }

    @Test
    void typingTheCodeOfSomeoneWhoAskedAccepts() {
        friends.request(1L, "BBBBBBBBBB");

        assertTrue(friends.request(2L, "AAAAAAAAAA").friends());
        assertEquals(1, rows.size());
    }

    @Test
    void anInvitationLinkMakesFriendsRightAway() {
        assertTrue(friends.invited(2L, "AAAAAAAAAA").friends());

        assertEquals("Koko", friends.list(2L).friends().get(0).name());
        assertEquals("Mira", friends.list(1L).friends().get(0).name());
    }

    @Test
    void ownAndUnknownCodesAreRefused() {
        assertEquals("own_code", assertThrows(ApiException.class,
                () -> friends.invited(1L, "AAAAAAAAAA")).getCode());
        assertEquals("invalid_code", assertThrows(ApiException.class,
                () -> friends.request(1L, "ZZZZZZZZZZ")).getCode());
        assertTrue(rows.isEmpty());
    }

    @Test
    void aCodeIsMadeOnceAndIsEasyToType() {
        User fresh = person(3L, "Sofia", null);

        String code = friends.list(3L).code();

        assertEquals(FriendService.CODE_LENGTH, code.length());
        assertTrue(code.chars().allMatch(c -> FriendService.CODE_ALPHABET.indexOf(c) >= 0));
        assertEquals(code, friends.list(3L).code());
        assertEquals(code, fresh.getFriendCode());
    }

    @Test
    void aGroupHoldsOnlyFriendsAndOnlyItsOwnerTouchesIt() {
        when(groups.save(any())).thenAnswer(call -> {
            FriendGroup group = call.getArgument(0);
            ReflectionTestUtils.setField(group, "id", 7L);
            when(groups.findById(7L)).thenReturn(Optional.of(group));
            when(groups.findByOwnerIdOrderByCreatedAt(1L)).thenReturn(List.of(group));
            return group;
        });
        assertEquals("not_friends", assertThrows(ApiException.class,
                () -> friends.createGroup(1L, "Uni", List.of(2L))).getCode());

        friends.invited(2L, "AAAAAAAAAA");
        assertEquals(List.of(2L), friends.createGroup(1L, " Uni ", List.of(2L, 2L)).memberIds());
        assertEquals("Uni", friends.list(1L).groups().get(0).name());
        assertThrows(ApiException.class, () -> friends.changeGroup(2L, 7L, "Mine", List.of()));
        assertThrows(ApiException.class, () -> friends.deleteGroup(2L, 7L));

        friends.remove(2L, 1L); // ending the friendship also empties the group
        assertEquals(List.of(), friends.list(1L).groups().get(0).memberIds());
    }

    private User person(Long id, String name, String code) {
        User user = new User(name, name.toLowerCase() + "@example.com", "hash", "Kyiv", "Ukraine", 50.45, 30.52);
        ReflectionTestUtils.setField(user, "id", id);
        user.setFriendCode(code);
        when(users.findById(id)).thenReturn(Optional.of(user));
        if (code != null) {
            when(users.findByFriendCode(code)).thenReturn(Optional.of(user));
        }
        return user;
    }
}
