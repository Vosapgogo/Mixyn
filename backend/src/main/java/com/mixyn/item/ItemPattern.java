package com.mixyn.item;

/** The fixed list of patterns, chosen by the AI and correctable by the user. */
public enum ItemPattern {
    SOLID("Plain"),
    STRIPED("Striped"),
    CHECKED("Checked"),
    FLORAL("Floral"),
    DOTTED("Polka dot"),
    ANIMAL("Animal print"),
    PRINT("Print");

    private final String label;

    ItemPattern(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The value with this code, or null if it isn't on the list. */
    public static ItemPattern from(String code) {
        for (ItemPattern value : values()) {
            if (value.name().equals(code)) {
                return value;
            }
        }
        return null;
    }
}
