package com.mixyn.friend;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.storage.ImageStorage;
import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendDtos.AddResult;
import com.mixyn.friend.FriendDtos.FriendsResponse;
import com.mixyn.friend.FriendDtos.Group;
import com.mixyn.friend.FriendDtos.Person;
import com.mixyn.user.User;
import com.mixyn.user.UserRepository;

/**
 * Friends. A code typed into the app sends a request the other person accepts or declines; opening
 * someone's invitation link makes the two friends right away, since they sent the link themselves.
 */
@Service
public class FriendService {

    /** No 0/O or 1/I/L, so a code can be read out loud and typed. */
    static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int CODE_LENGTH = 10;

    static final int MAX_GROUPS = 50;

    private final FriendshipRepository friendships;
    private final FriendGroupRepository groups;
    private final UserRepository users;
    private final ImageStorage storage;
    private final SecureRandom random = new SecureRandom();

    public FriendService(FriendshipRepository friendships, FriendGroupRepository groups, UserRepository users,
            ImageStorage storage) {
        this.friendships = friendships;
        this.groups = groups;
        this.users = users;
        this.storage = storage;
    }

    @Transactional
    public FriendsResponse list(Long userId) {
        List<Person> friends = new ArrayList<>();
        List<Person> requests = new ArrayList<>();
        for (Friendship friendship : friendships.findAllOf(userId)) {
            // My own unanswered requests are not shown anywhere.
            if (!friendship.isAccepted() && friendship.getRequesterId().equals(userId)) {
                continue;
            }
            users.findById(friendship.other(userId)).map(Person::from)
                    .ifPresent(person -> (friendship.isAccepted() ? friends : requests).add(person));
        }
        return new FriendsResponse(codeOf(userId), friends, requests,
                groups.findByOwnerIdOrderByCreatedAt(userId).stream().map(Group::from).toList());
    }

    /** A typed code: asks to be friends. If that person had already asked, the two are friends now. */
    @Transactional
    public AddResult request(Long userId, String code) {
        User other = userWithCode(userId, code);
        Friendship friendship = between(userId, other.getId());
        if (friendship == null) {
            friendship = friendships.save(new Friendship(userId, other.getId(), false));
        } else if (!friendship.isAccepted() && !friendship.getRequesterId().equals(userId)) {
            friendship.accept();
        }
        return new AddResult(Person.from(other), friendship.isAccepted());
    }

    /** An invitation link: friends right away. */
    @Transactional
    public AddResult invited(Long userId, String code) {
        User other = userWithCode(userId, code);
        Friendship friendship = between(userId, other.getId());
        if (friendship == null) {
            friendships.save(new Friendship(other.getId(), userId, true));
        } else {
            friendship.accept();
        }
        return new AddResult(Person.from(other), true);
    }

    /** Only the one who was asked can accept. */
    @Transactional
    public void accept(Long userId, Long otherId) {
        Friendship friendship = between(userId, otherId);
        if (friendship == null || friendship.getRequesterId().equals(userId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found", "There is no such request");
        }
        friendship.accept();
    }

    /** Declines a request or ends a friendship; the two also leave each other's groups. */
    @Transactional
    public void remove(Long userId, Long otherId) {
        Friendship friendship = between(userId, otherId);
        if (friendship != null) {
            friendships.delete(friendship);
            groups.findByOwnerIdOrderByCreatedAt(userId).forEach(group -> group.getMemberIds().remove(otherId));
            groups.findByOwnerIdOrderByCreatedAt(otherId).forEach(group -> group.getMemberIds().remove(userId));
        }
    }

    /** The ids of the user's accepted friends. */
    @Transactional(readOnly = true)
    public Set<Long> friendIds(Long userId) {
        return friendships.findAllOf(userId).stream().filter(Friendship::isAccepted)
                .map(friendship -> friendship.other(userId))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Transactional
    public Group createGroup(Long userId, String name, List<Long> memberIds) {
        if (groups.findByOwnerIdOrderByCreatedAt(userId).size() >= MAX_GROUPS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "too_many_groups", "That's too many groups");
        }
        FriendGroup group = new FriendGroup(userId);
        group.change(name.trim(), onlyFriends(userId, memberIds));
        return Group.from(groups.save(group));
    }

    @Transactional
    public Group changeGroup(Long userId, Long groupId, String name, List<Long> memberIds) {
        FriendGroup group = ownGroup(userId, groupId);
        group.change(name.trim(), onlyFriends(userId, memberIds));
        return Group.from(group);
    }

    /** The group's picture, cut square like a profile photo; the one before it is removed. */
    @Transactional
    public Group setGroupPhoto(Long userId, Long groupId, byte[] photo) {
        FriendGroup group = ownGroup(userId, groupId);
        String old = group.getAvatarFile();
        group.setAvatarFile(storage.save(storage.squareAvatar(photo)));
        if (old != null) {
            storage.delete(old);
        }
        return Group.from(group);
    }

    @Transactional
    public void deleteGroup(Long userId, Long groupId) {
        delete(ownGroup(userId, groupId));
    }

    /** All of the user's groups with their pictures, when the account is deleted. */
    @Transactional
    public void deleteGroups(Long userId) {
        groups.findByOwnerIdOrderByCreatedAt(userId).forEach(this::delete);
    }

    private void delete(FriendGroup group) {
        groups.delete(group);
        if (group.getAvatarFile() != null) {
            storage.delete(group.getAvatarFile());
        }
    }

    private FriendGroup ownGroup(Long userId, Long groupId) {
        return groups.findById(groupId).filter(group -> group.getOwnerId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "There is no such group"));
    }

    private Set<Long> onlyFriends(Long userId, List<Long> memberIds) {
        Set<Long> friends = friendIds(userId);
        Set<Long> members = new LinkedHashSet<>(memberIds);
        if (!friends.containsAll(members)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "not_friends", "Only friends can be in a group");
        }
        return members;
    }

    private Friendship between(Long a, Long b) {
        return friendships.findByUserLowAndUserHigh(Math.min(a, b), Math.max(a, b)).orElse(null);
    }

    private User userWithCode(Long userId, String typed) {
        User other = users.findByFriendCode(normalizeCode(typed))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "invalid_code",
                        "No one has this code. Check it and try again."));
        if (other.getId().equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "own_code", "This is your own code");
        }
        return other;
    }

    /** The user's code, made the first time it is needed. */
    private String codeOf(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "User not found"));
        if (user.getFriendCode() == null) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            user.setFriendCode(code.toString());
            users.save(user);
        }
        return user.getFriendCode();
    }

    /** "k7mx4-q9pdr " → "K7MX4Q9PDR". */
    static String normalizeCode(String typed) {
        return typed.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }
}
