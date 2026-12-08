package com.mixyn.friend;

import java.util.List;

import com.mixyn.user.User;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class FriendDtos {

    private FriendDtos() {
    }

    /** All a friend (or someone asking to be one) sees of another user. Never the email or the city. */
    public record Person(Long id, String name, String username, String avatarUrl) {
        static Person from(User user) {
            return new Person(user.getId(), user.getName(), user.getUsername(),
                    user.getAvatarFile() == null ? null : "/images/" + user.getAvatarFile());
        }
    }

    /** The user's own code, their friends, and who is waiting for their answer. */
    public record FriendsResponse(String code, List<Person> friends, List<Person> requests) {
    }

    /** Someone's code, typed or from their link. */
    public record CodeRequest(@NotBlank @Size(max = 32) String code) {
    }

    /** The person behind the code, and whether you are friends now or they still have to accept. */
    public record AddResult(Person person, boolean friends) {
    }
}
