package com.mixyn.check;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.mixyn.item.Item;
import com.mixyn.item.ItemType;
import com.mixyn.outfit.Wear;

class UnwornServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

    @Test
    void aNewPieceIsNotWaitingYetAndAnOldOneIs() {
        Item old = item(1, "2026-10-01");
        Item fresh = item(2, "2026-12-10");
        assertEquals(List.of(old), unworn(List.of(old, fresh), List.of()));
    }

    @Test
    void aRecentOutfitCheckCountsAsWearing() {
        Item onPhoto = item(1, "2026-10-01");
        Item onOldPhoto = item(2, "2026-10-01");
        List<OutfitCheck> photos = List.of(photo("2026-12-01", 1L), photo("2026-10-20", 2L));
        assertEquals(List.of(onOldPhoto), unworn(List.of(onPhoto, onOldPhoto), photos));
    }

    @Test
    void aPhotoFromADayToComeDoesNotCount() {
        Item item = item(1, "2026-10-01");
        assertEquals(List.of(item), unworn(List.of(item), List.of(photo("2026-12-20", 1L))));
    }

    private static List<Item> unworn(List<Item> wardrobe, List<OutfitCheck> photos) {
        return UnwornService.unworn(wardrobe, List.of(), List.<Wear>of(), photos, TODAY, ZoneOffset.UTC);
    }

    private static Item item(long id, String added) {
        Item item = new Item(1L, id + ".png", ItemType.JEANS, null, List.of());
        ReflectionTestUtils.setField(item, "id", id);
        ReflectionTestUtils.setField(item, "createdAt", Instant.parse(added + "T12:00:00Z"));
        return item;
    }

    private static OutfitCheck photo(String day, long itemId) {
        OutfitCheck photo = new OutfitCheck(1L, LocalDate.parse(day), "p", "c", Instant.now());
        photo.setItemIds(List.of(itemId));
        return photo;
    }
}
