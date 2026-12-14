package com.mixyn.item;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One piece of clothing in a user's wardrobe. The photo itself is a file; this row points to it. */
@Entity
@Table(name = "items")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "image_file", nullable = false)
    private String imageFile;

    /** What it is, from the fixed list (Blazer, Jeans…). Null when the AI couldn't tell; the user then chooses. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ItemType type;

    /** The outfit slot. Follows the type when there is one. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Category category;

    /** Up to three palette colors, main one first, stored as codes: "GREY,BROWN". */
    @Column(length = 60)
    private String colors;

    /** Older single free-text color; read only as a fallback for items saved before the palette existed. */
    @Column(name = "color_name", length = 30)
    private String colorName;

    @Column(length = 60)
    private String name;

    /** Comma-separated, e.g. "Casual,Work". */
    private String tags;

    /** One or more seasons, comma-separated ("Spring,Autumn"), or "All". */
    @Column(length = 30)
    private String season;

    /** How large the item is drawn inside its frame, in percent (set in "Edit photo"). Null means 100. */
    private Integer scale;

    /**
     * For a piece photographed open down the front (an open cardigan): where the opening is, as
     * "neckLeft,neckRight,hemLeft,hemRight" in thousandths of the picture's width. Null for closed pieces.
     */
    @Column(length = 40)
    private String opening;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemPattern pattern;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemMaterial material;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Item() {
    }

    public Item(Long userId, String imageFile, ItemType type, Category category, List<ItemColor> colors) {
        this.userId = userId;
        this.imageFile = imageFile;
        this.type = type;
        this.category = type != null ? type.getCategory() : category;
        setColors(colors);
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getImageFile() {
        return imageFile;
    }

    public ItemType getType() {
        return type;
    }

    /** Choosing a type also moves the item to that type's outfit slot. */
    public void setType(ItemType type) {
        this.type = type;
        if (type != null) {
            this.category = type.getCategory();
        }
    }

    public Category getCategory() {
        return category;
    }

    /** The opening of an open-front piece as four numbers (see the field), or an empty list. */
    public List<Integer> getOpening() {
        if (opening == null || opening.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(opening.split(",")).map(Integer::valueOf).toList();
    }

    /** Four numbers, or null / an empty list for a closed piece. */
    public void setOpening(List<Integer> numbers) {
        this.opening = numbers == null || numbers.size() != 4 ? null
                : numbers.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    /** The second way to wear it (a cardigan as an outer layer), or null. */
    public Category getAlsoCategory() {
        return type == null ? null : type.getAlsoCategory();
    }

    /** Whether it can be worn under another top (a T-shirt under a sweater). */
    public boolean canGoUnder() {
        return type != null && type.canGoUnder();
    }

    /** Whether it takes the place of the bottom as well as the top (a dress): a bottom is then optional. */
    public boolean replacesBottom() {
        return type == ItemType.DRESS;
    }

    /** Whether the item can stand in this outfit slot or layer. */
    public boolean fits(Category slot) {
        return slot != null && (slot == category || slot == getAlsoCategory());
    }

    public int getScale() {
        return scale == null ? 100 : scale;
    }

    public void setScale(int scale) {
        this.scale = scale;
    }

    public void setImageFile(String imageFile) {
        this.imageFile = imageFile;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public void setSeason(String season) {
        this.season = season;
    }

    public ItemPattern getPattern() {
        return pattern;
    }

    public void setPattern(ItemPattern pattern) {
        this.pattern = pattern;
    }

    public ItemMaterial getMaterial() {
        return material;
    }

    public void setMaterial(ItemMaterial material) {
        this.material = material;
    }

    /** Takes what the AI saw for the fields that are still empty; the user's choices stay. */
    public void fill(ItemPattern seenPattern, ItemMaterial seenMaterial, List<String> seenSeasons) {
        if (pattern == null) {
            pattern = seenPattern;
        }
        if (material == null) {
            material = seenMaterial;
        }
        if (season == null && !seenSeasons.isEmpty()) {
            season = Labels.joinSeasons(seenSeasons);
        }
    }

    /** Whether the AI has something left to say about it. */
    public boolean missesFabric() {
        return pattern == null || material == null || season == null;
    }

    public List<ItemColor> getColors() {
        if (colors != null && !colors.isBlank()) {
            return ItemColor.fromCodes(Arrays.asList(colors.split(",")));
        }
        ItemColor legacy = ItemColor.from(colorName);
        return legacy == null ? List.of() : List.of(legacy);
    }

    public void setColors(List<ItemColor> newColors) {
        this.colors = newColors == null || newColors.isEmpty()
                ? null : newColors.stream().map(Enum::name).collect(Collectors.joining(","));
        this.colorName = null;
    }

    public String getName() {
        return name;
    }

    public String getTags() {
        return tags;
    }

    public String getSeason() {
        return season;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
