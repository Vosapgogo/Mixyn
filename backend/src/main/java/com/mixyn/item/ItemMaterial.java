package com.mixyn.item;

/** The fixed list of materials. From a photo the AI can only guess; the user can correct it. */
public enum ItemMaterial {
    COTTON("Cotton"),
    DENIM("Denim"),
    KNIT("Knit"),
    WOOL("Wool"),
    LEATHER("Leather"),
    SUEDE("Suede"),
    SILK("Silk or satin"),
    LINEN("Linen"),
    SYNTHETIC("Synthetic"),
    FUR("Fur"),
    OTHER("Other");

    private final String label;

    ItemMaterial(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The value with this code, or null if it isn't on the list. */
    public static ItemMaterial from(String code) {
        for (ItemMaterial value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        return null;
    }
}
