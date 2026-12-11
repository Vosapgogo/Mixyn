package com.mixyn.check;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mixyn.check.CheckDtos.Change;
import com.mixyn.check.CheckDtos.OwnCheck;
import com.mixyn.check.CheckDtos.PiecesRequest;
import com.mixyn.check.CheckDtos.Recap;
import com.mixyn.check.CheckDtos.Received;
import com.mixyn.check.CheckDtos.SendRequest;
import com.mixyn.check.CheckDtos.StarsRequest;
import com.mixyn.user.AuthInterceptor;

import jakarta.validation.Valid;

/** Everything here is for the logged-in user; CheckService decides what that user may see. */
@RestController
public class CheckController {

    private final CheckService checks;

    private final RecapService recaps;

    public CheckController(CheckService checks, RecapService recaps) {
        this.checks = checks;
        this.recaps = recaps;
    }

    /** The last finished month, or the one asked for (YYYY-MM). */
    @GetMapping("/api/me/recap")
    public Recap recap(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return recaps.recap(userId, month);
    }

    @PostMapping("/api/me/checks")
    @ResponseStatus(HttpStatus.CREATED)
    public OwnCheck create(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @RequestPart("photo") MultipartFile photo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date)
            throws IOException {
        return checks.create(userId, photo.getBytes(), date);
    }

    /** "photo" is the same photo with the face covered, for the AI; the pieces appear on the check later. */
    @PostMapping("/api/me/checks/{checkId}/recognize")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OwnCheck recognize(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId,
            @RequestPart("photo") MultipartFile photo) throws IOException {
        return checks.recognize(userId, checkId, photo.getBytes());
    }

    @PutMapping("/api/me/checks/{checkId}/pieces")
    public OwnCheck pieces(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId,
            @Valid @RequestBody PiecesRequest body) {
        return checks.setPieces(userId, checkId, body.itemIds());
    }

    /** The user's own, for the calendar: both days included. */
    @GetMapping("/api/me/checks")
    public List<OwnCheck> list(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return checks.list(userId, from, to);
    }

    @GetMapping("/api/me/checks/received")
    public List<Received> received(@RequestAttribute(AuthInterceptor.USER_ID) Long userId) {
        return checks.received(userId);
    }

    @GetMapping("/api/me/checks/{checkId}")
    public OwnCheck get(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId) {
        return checks.get(userId, checkId);
    }

    @PatchMapping("/api/me/checks/{checkId}")
    public OwnCheck change(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId,
            @Valid @RequestBody Change body) {
        return checks.change(userId, checkId, body.tags(), body.seasons(), body.caption());
    }

    @DeleteMapping("/api/me/checks/{checkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId) {
        checks.delete(userId, checkId);
    }

    @PostMapping("/api/me/checks/{checkId}/send")
    public OwnCheck send(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId,
            @Valid @RequestBody SendRequest body) {
        return checks.send(userId, checkId, body.friendIds());
    }

    @PutMapping("/api/checks/{checkId}/rating")
    public Received rate(@RequestAttribute(AuthInterceptor.USER_ID) Long userId, @PathVariable Long checkId,
            @Valid @RequestBody StarsRequest body) {
        return checks.rate(userId, checkId, body.stars());
    }

    @GetMapping("/api/checks/{checkId}/photo")
    public ResponseEntity<byte[]> photo(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @PathVariable Long checkId) {
        return picture(MediaType.IMAGE_JPEG, checks.photo(userId, checkId));
    }

    @GetMapping("/api/checks/{checkId}/cutout")
    public ResponseEntity<byte[]> cutout(@RequestAttribute(AuthInterceptor.USER_ID) Long userId,
            @PathVariable Long checkId) {
        return picture(MediaType.IMAGE_PNG, checks.cutout(userId, checkId));
    }

    private static ResponseEntity<byte[]> picture(MediaType type, byte[] bytes) {
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore()).body(bytes);
    }
}
