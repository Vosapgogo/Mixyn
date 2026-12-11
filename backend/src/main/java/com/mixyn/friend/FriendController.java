package com.mixyn.friend;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mixyn.friend.FriendDtos.AddResult;
import com.mixyn.friend.FriendDtos.CodeRequest;
import com.mixyn.friend.FriendDtos.FriendsResponse;
import com.mixyn.friend.FriendDtos.Group;
import com.mixyn.friend.FriendDtos.GroupRequest;
import com.mixyn.user.AuthInterceptor;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/me/friends")
public class FriendController {

    private final FriendService friends;

    public FriendController(FriendService friends) {
        this.friends = friends;
    }

    @GetMapping
    public FriendsResponse list(@RequestAttribute(AuthInterceptor.USER_ID) Long userId) {
        return friends.list(userId);
    }

    @PostMapping("/requests")
    public AddResult request(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @Valid @RequestBody CodeRequest body) {
        return friends.request(userId, body.code());
    }

    @PostMapping("/invites")
    public AddResult invited(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @Valid @RequestBody CodeRequest body) {
        return friends.invited(userId, body.code());
    }

    @PostMapping("/{otherId}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long otherId) {
        friends.accept(userId, otherId);
    }

    @DeleteMapping("/{otherId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long otherId) {
        friends.remove(userId, otherId);
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    public Group createGroup(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @Valid @RequestBody GroupRequest body) {
        return friends.createGroup(userId, body.name(), body.memberIds());
    }

    @PutMapping("/groups/{groupId}")
    public Group changeGroup(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long groupId,
            @Valid @RequestBody GroupRequest body) {
        return friends.changeGroup(userId, groupId, body.name(), body.memberIds());
    }

    @PostMapping("/groups/{groupId}/photo")
    public Group setGroupPhoto(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long groupId,
            @RequestParam("photo") MultipartFile photo) throws IOException {
        return friends.setGroupPhoto(userId, groupId, photo.getBytes());
    }

    @DeleteMapping("/groups/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteGroup(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long groupId) {
        friends.deleteGroup(userId, groupId);
    }
}
