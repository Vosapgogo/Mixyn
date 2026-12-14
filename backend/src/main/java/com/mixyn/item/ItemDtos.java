package com.mixyn.item;

import java.time.Instant;
import java.util.List;

public final class ItemDtos {

    private ItemDtos() {
    }

    /**
     * Body of PATCH /api/items/{id}: only the fields that are present are changed.
     * openFront: the user says the piece is worn open down the front (true) or closed (false).
     */
    public record ItemUpdate(String type, List<String> colors, String name, List<String> tags,
            List<String> seasons, Boolean openFront, String pattern, String material) {
    }

    /**
     * A piece an import found, waiting to be accepted. typeLabel is null when the AI couldn't tell;
     * partial: the piece was partly hidden in its photo, so its picture may be incomplete.
     */
    public record DraftResponse(Long id, String imageUrl, String typeLabel, boolean partial) {
    }

    /**
     * How far an import is: of "total" uploaded photos "processed" are through the queue. "problems"
     * says, one line per photo, why nothing came out of it.
     */
    public record ImportResponse(Long id, long total, long processed, List<DraftResponse> drafts,
            List<String> problems) {

        static ImportResponse of(Long id, long total, long processed, List<ImportDraft> drafts,
                List<String> problems) {
            return new ImportResponse(id, total, processed, drafts.stream()
                    .map(d -> new DraftResponse(d.getId(), "/images/" + d.getImageFile(),
                            d.getType() == null ? null : d.getType().getLabel(), d.isPartial()))
                    .toList(), problems);
        }
    }

    /** Body of POST /api/imports/{id}/accept: the drafts to put in the wardrobe. */
    public record ImportChoice(List<Long> draftIds) {
    }

    public record ColorResponse(String code, String label, String hex) {
    }

    /**
     * Body of POST /api/items/{id}/photo ("Edit photo" → Done): turn the picture clockwise by
     * 0/90/180/270 degrees, optionally mirror it left-right, and set the display size in percent.
     */
    public record PhotoEdit(int rotation, boolean mirror, int scale) {
    }

    /**
     * alsoCategory: a second slot the item can be worn in (a cardigan as OUTERWEAR), usually null.
     * underLayer: true for a thin top that can also be worn under another top.
     * opening: for a piece photographed open down the front, [neckLeft, neckRight, hemLeft, hemRight] in
     * thousandths of the picture's width; empty for closed pieces.
     */
    public record ItemResponse(Long id, String imageUrl, String type, String typeLabel, Category category,
            Category alsoCategory, boolean underLayer, List<Integer> opening, List<ColorResponse> colors, String colorName, String colorHex, int scale,
            String name, List<String> tags, List<String> seasons, Instant createdAt, String pattern,
            String patternLabel, String material, String materialLabel) {

        public static ItemResponse from(Item item) {
            List<String> tags = Labels.split(item.getTags());
            ItemType type = item.getType();
            List<ColorResponse> colors = item.getColors().stream()
                    .map(c -> new ColorResponse(c.name(), c.getLabel(), c.getHex())).toList();
            // colorName / colorHex repeat the main (first) color for places that show just one.
            ColorResponse main = colors.isEmpty() ? null : colors.get(0);
            return new ItemResponse(item.getId(), "/images/" + item.getImageFile(),
                    type == null ? null : type.name(), type == null ? null : type.getLabel(), item.getCategory(),
                    item.getAlsoCategory(), item.canGoUnder(), item.getOpening(), colors, main == null ? null : main.label(), main == null ? null : main.hex(), item.getScale(), item.getName(), tags, Labels.split(item.getSeason()),
                    item.getCreatedAt(),
                    item.getPattern() == null ? null : item.getPattern().name(),
                    item.getPattern() == null ? null : item.getPattern().getLabel(),
                    item.getMaterial() == null ? null : item.getMaterial().name(),
                    item.getMaterial() == null ? null : item.getMaterial().getLabel());
        }
    }
}
