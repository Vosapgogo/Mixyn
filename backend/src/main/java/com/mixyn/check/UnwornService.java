package com.mixyn.check;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.mixyn.item.Item;
import com.mixyn.item.ItemRepository;
import com.mixyn.outfit.Outfit;
import com.mixyn.outfit.OutfitRepository;
import com.mixyn.outfit.Wear;
import com.mixyn.outfit.WearRepository;

/**
 * The pieces that have been waiting in the closet: added more than a month ago, and in that month
 * neither in an outfit worn in the calendar nor on an OutfitCHECK. A plan for a day to come is not
 * wearing yet.
 */
@Service
public class UnwornService {

    static final int DAYS = 30;

    private final ItemRepository items;
    private final OutfitRepository outfits;
    private final WearRepository wears;
    private final OutfitCheckRepository checks;

    public UnwornService(ItemRepository items, OutfitRepository outfits, WearRepository wears,
            OutfitCheckRepository checks) {
        this.items = items;
        this.outfits = outfits;
        this.wears = wears;
        this.checks = checks;
    }

    public List<Item> unworn(Long userId) {
        return unworn(items.findByUserIdOrderByCreatedAtDesc(userId), outfits.findByUserIdOrderByCreatedAtDesc(userId),
                wears.findByUserIdOrderByWornOn(userId), checks.findByUserId(userId), LocalDate.now(),
                ZoneId.systemDefault());
    }

    static List<Item> unworn(List<Item> wardrobe, List<Outfit> every, List<Wear> days, List<OutfitCheck> photos,
            LocalDate today, ZoneId zone) {
        LocalDate since = today.minus(DAYS, ChronoUnit.DAYS);
        Map<Long, Outfit> byId = new HashMap<>();
        every.forEach(outfit -> byId.put(outfit.getId(), outfit));
        Set<Long> worn = new HashSet<>();
        for (Wear day : days) {
            Outfit outfit = byId.get(day.getOutfitId());
            if (outfit != null && recent(day.getWornOn(), since, today)) {
                outfit.getPieces().forEach(piece -> worn.add(piece.getItemId()));
            }
        }
        for (OutfitCheck photo : photos) {
            if (recent(photo.getTakenOn(), since, today)) {
                worn.addAll(photo.getItemIds());
            }
        }
        Instant addedBefore = since.atStartOfDay(zone).toInstant();
        return wardrobe.stream()
                .filter(item -> item.getCreatedAt().isBefore(addedBefore) && !worn.contains(item.getId()))
                .toList();
    }

    private static boolean recent(LocalDate day, LocalDate since, LocalDate today) {
        return !day.isBefore(since) && !day.isAfter(today);
    }
}
