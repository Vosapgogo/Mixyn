package com.mixyn.check;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.mixyn.item.ItemDtos.ItemResponse;
import com.mixyn.user.AuthInterceptor;

@RestController
public class UnwornController {

    private final UnwornService unworn;

    public UnwornController(UnwornService unworn) {
        this.unworn = unworn;
    }

    /** The logged-in user's pieces that weren't worn for a month: what the weekly reminder is about. */
    @GetMapping("/api/me/unworn")
    public List<ItemResponse> unworn(@RequestAttribute(AuthInterceptor.USER_ID) Long userId) {
        return unworn.unworn(userId).stream().map(ItemResponse::from).toList();
    }
}
