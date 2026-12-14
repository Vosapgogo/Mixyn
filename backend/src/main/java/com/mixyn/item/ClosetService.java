package com.mixyn.item;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.mixyn.ai.Fabric;
import com.mixyn.ai.TaggingService;
import com.mixyn.storage.ImageStorage;

/**
 * "Analyze my closet": the pieces added before the AI looked at patterns, materials and seasons get
 * them, a few per request to spare the free quota. Only empty fields are filled.
 */
@Service
public class ClosetService {

    /** How many pieces one AI request looks at. */
    static final int BATCH = 8;

    /** @param analyzed pieces the AI answered for now; remaining: pieces still without something */
    public record Analyzed(int analyzed, int remaining) {
    }

    private final ItemRepository items;
    private final ImageStorage storage;
    private final TaggingService tagging;

    public ClosetService(ItemRepository items, ImageStorage storage, TaggingService tagging) {
        this.items = items;
        this.storage = storage;
        this.tagging = tagging;
    }

    public Analyzed analyze(Long userId) {
        List<Item> missing = items.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(Item::missesFabric)
                .toList();
        List<Item> batch = missing.subList(0, Math.min(BATCH, missing.size()));
        if (batch.isEmpty()) {
            return new Analyzed(0, 0);
        }
        Map<Integer, Fabric> found = tagging.describe(batch.stream()
                .map(item -> storage.read(item.getImageFile()))
                .toList());
        int analyzed = 0;
        int done = 0;
        for (Map.Entry<Integer, Fabric> answer : found.entrySet()) {
            // The AI took a while: fill the item as it is now, if it is still there.
            Item item = items.findById(batch.get(answer.getKey()).getId()).orElse(null);
            if (item == null) {
                continue;
            }
            Fabric fabric = answer.getValue();
            item.fill(fabric.pattern(), fabric.material(), fabric.seasons());
            items.save(item);
            analyzed++;
            if (!item.missesFabric()) {
                done++;
            }
        }
        return new Analyzed(analyzed, missing.size() - done);
    }
}
