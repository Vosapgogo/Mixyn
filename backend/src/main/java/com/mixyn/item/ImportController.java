package com.mixyn.item;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mixyn.item.ItemDtos.ImportChoice;
import com.mixyn.item.ItemDtos.ImportResponse;
import com.mixyn.item.ItemDtos.ItemResponse;
import com.mixyn.user.AuthInterceptor;

/** Adding several photos at once. The service checks that the import belongs to the logged-in user. */
@RestController
public class ImportController {

    private final ImportService imports;

    public ImportController(ImportService imports) {
        this.imports = imports;
    }

    /** AuthInterceptor has already checked that {userId} is the logged-in user. */
    @PostMapping("/api/users/{userId}/imports")
    @ResponseStatus(HttpStatus.CREATED)
    public ImportResponse start(@PathVariable Long userId) {
        return imports.start(userId);
    }

    @PostMapping("/api/imports/{importId}/photos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ImportResponse addPhoto(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @PathVariable Long importId, @RequestParam("photo") MultipartFile photo) throws IOException {
        return imports.addPhoto(userId, importId, photo.getBytes());
    }

    @GetMapping("/api/imports/{importId}")
    public ImportResponse get(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long importId) {
        return imports.get(userId, importId);
    }

    @PostMapping("/api/imports/{importId}/accept")
    public List<ItemResponse> accept(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @PathVariable Long importId, @RequestBody ImportChoice choice) {
        List<Long> ids = choice.draftIds() == null ? List.of() : choice.draftIds();
        return imports.accept(userId, importId, new HashSet<>(ids)).stream().map(ItemResponse::from).toList();
    }

    @DeleteMapping("/api/imports/{importId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long importId) {
        imports.discard(userId, importId);
    }
}
