package com.mixyn.friend;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.common.ApiException;
import com.mixyn.friend.FriendDtos.AddResult;
import com.mixyn.friend.FriendDtos.FriendsResponse;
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

    private final FriendshipRepository friendships;
    private final UserRepository users;
    private final SecureRandom random = new SecureRandom();

    public FriendService(FriendshipRepository friendships, UserRepository users) {
        this.friendships = friendships;
        this.users = users;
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
        return new FriendsResponse(codeOf(userId), friends, requests);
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

    /** Declines a request or ends a friendship. */
    @Transactional
    public void remove(Long userId, Long otherId) {
        Friendship friendship = between(userId, otherId);
        if (friendship != null) {
            friendships.delete(friendship);
        }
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
