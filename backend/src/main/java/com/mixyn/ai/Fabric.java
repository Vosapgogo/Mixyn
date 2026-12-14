package com.mixyn.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import com.mixyn.item.ItemMaterial;
import com.mixyn.item.ItemPattern;

import tools.jackson.databind.JsonNode;

/**
 * A piece's pattern, material and seasons as the AI sees them; the same question is asked of one photo,
 * of every piece of a split photo and of the pieces already in the closet. pattern and material are null,
 * and seasons empty, when the AI gave nothing usable.
 */
public record Fabric(ItemPattern pattern, ItemMaterial material, List<String> seasons) {

    public static final Fabric NONE = new Fabric(null, null, List.of());

    private static final List<String> SEASONS = List.of("Spring", "Summer", "Autumn", "Winter");

    static final String PROMPT = """
            - pattern: SOLID for one plain color (a rib or a small logo is still SOLID), STRIPED, CHECKED \
            (also plaid and tartan), FLORAL, DOTTED, ANIMAL (leopard, snake…), or PRINT for any other print \
            or picture.
            - material: your best guess from the texture. KNIT for knitwear whose yarn you can't tell, WOOL \
            for felted or woven wool, DENIM for jeans fabric, SILK also for satin, SYNTHETIC for technical \
            and nylon fabrics.
            - seasons: every season the piece suits, from Spring, Summer, Autumn, Winter; all four for a \
            piece worn all year.
            """;

    static final List<String> REQUIRED = List.of("pattern", "material", "seasons");

    /** The schema of the three answers, to add to the properties of a piece. */
    static Map<String, Schema> properties() {
        return Map.of(
                "pattern", oneOf(Arrays.stream(ItemPattern.values()).map(Enum::name).toList()),
                "material", oneOf(Arrays.stream(ItemMaterial.values()).map(Enum::name).toList()),
                "seasons", Schema.builder().type(Type.Known.ARRAY).items(oneOf(SEASONS)).minItems(1L).build());
    }

    private static Schema oneOf(List<String> values) {
        return Schema.builder().type(Type.Known.STRING).enum_(values).build();
    }

    /** The model's answer is untrusted input: only values on the lists are kept. */
    static Fabric read(JsonNode node) {
        List<String> seasons = new ArrayList<>();
        for (JsonNode season : node.path("seasons")) {
            seasons.add(season.asString(""));
        }
        return new Fabric(ItemPattern.from(node.path("pattern").asString("")),
                ItemMaterial.from(node.path("material").asString("")),
                SEASONS.stream().filter(seasons::contains).toList());
    }
}
