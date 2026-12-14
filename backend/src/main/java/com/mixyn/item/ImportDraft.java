package com.mixyn.item;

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

/** A piece an import found. It becomes a wardrobe item only if the user accepts it. */
@Entity
@Table(name = "import_drafts")
public class ImportDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "import_id", nullable = false)
    private Long importId;

    @Column(name = "image_file", nullable = false)
    private String imageFile;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ItemType type;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Category category;

    /** Palette codes, main one first, as items store them: "GREY,BROWN". */
    @Column(length = 60)
    private String colors;

    /** Part of the piece was hidden in its photo, so its picture may be incomplete. */
    @Column(nullable = false)
    private boolean partial;

    /** The four numbers of an open front, as items store them. */
    @Column(length = 40)
    private String opening;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemPattern pattern;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemMaterial material;

    @Column(length = 30)
    private String season;

    protected ImportDraft() {
    }

    /** Keeps what the pipeline worked out about a not yet saved item. */
    public ImportDraft(Long importId, Item item, boolean partial) {
        this.importId = importId;
        this.partial = partial;
        this.imageFile = item.getImageFile();
        this.type = item.getType();
        this.category = item.getCategory();
        this.colors = item.getColors().stream().map(Enum::name).collect(Collectors.joining(","));
        this.opening = item.getOpening().stream().map(String::valueOf).collect(Collectors.joining(","));
        this.pattern = item.getPattern();
        this.material = item.getMaterial();
        this.season = item.getSeason();
    }

    public Item toItem(Long userId) {
        List<ItemColor> palette = colors == null ? List.of() : ItemColor.fromCodes(Arrays.asList(colors.split(",")));
        Item item = new Item(userId, imageFile, type, category, palette);
        if (opening != null && !opening.isBlank()) {
            item.setOpening(Arrays.stream(opening.split(",")).map(Integer::valueOf).toList());
        }
        item.setPattern(pattern);
        item.setMaterial(material);
        item.setSeason(season);
        return item;
    }

    public Long getId() {
        return id;
    }

    public String getImageFile() {
        return imageFile;
    }

    public ItemType getType() {
        return type;
    }

    public boolean isPartial() {
        return partial;
    }
}
