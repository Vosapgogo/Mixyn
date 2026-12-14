package com.mixyn.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.google.genai.types.Schema;
import com.google.genai.types.Type;
import com.mixyn.ai.TaggingService.Box;
import com.mixyn.item.Category;
import com.mixyn.item.ItemColor;
import com.mixyn.item.ItemType;

import tools.jackson.databind.JsonNode;

/**
 * Asks Gemini where every separate piece is in a photo of several pieces: a flat lay, a saved outfit
 * picture, or an outfit worn by a person. Each piece comes back with its box, so it can be cut out
 * on its own. Asked only for photos the tagging already found to hold more than one piece.
 */
@Service
public class PieceFinder {

    /** No photo of an outfit holds more pieces than this; anything beyond is ignored. */
    static final int MAX_PIECES = 12;

    /**
     * One piece in the photo. type and category may be null when the AI's answer wasn't on the list.
     *
     * @param covered a large part of the piece is hidden (under another piece, behind an arm), so its
     *                cut-out will be incomplete
     * @param worn    the person in the photo wears or carries it (false for a piece on a hanger or the floor)
     */
    public record Piece(ItemType type, Category category, List<ItemColor> colors, Box box, boolean covered,
            boolean worn, Fabric fabric) {

        public Piece(ItemType type, Category category, List<ItemColor> colors, Box box, boolean covered,
                boolean worn) {
            this(type, category, colors, box, covered, worn, Fabric.NONE);
        }
    }

    /**
     * @param onPerson a person in the photo wears an outfit
     * @param person   where that person is, or null when the AI gave no usable box
     */
    public record Found(boolean onPerson, Box person, List<Piece> pieces) {

        /**
         * The pieces to keep. On a photo of a person only what that person wears or carries counts: the
         * learner's rule (2026-12-08), since boots standing next to her or a skirt on a fitting-room hook
         * are not part of the outfit. A piece must also lie mostly inside the person's box, because a lite
         * model marked a skirt on a hanger as worn. On a photo without a person every piece counts.
         */
        public List<Piece> keep(boolean personInPhoto) {
            if (!personInPhoto) {
                return pieces;
            }
            return pieces.stream().filter(p -> p.worn() && (person == null || insideShare(p.box(), person) >= 50))
                    .toList();
        }
    }

    /** How much of box a lies inside box b, in percent of a. */
    public static int insideShare(Box a, Box b) {
        long w = Math.max(0, Math.min(a.right(), b.right()) - Math.max(a.left(), b.left()));
        long h = Math.max(0, Math.min(a.bottom(), b.bottom()) - Math.max(a.top(), b.top()));
        long area = (long) (a.right() - a.left()) * (a.bottom() - a.top());
        return area == 0 ? 0 : (int) (w * h * 100 / area);
    }

    private static final String PROMPT = """
            Find every separate clothing item, pair of shoes, bag and accessory in this photo that someone \
            could keep in their wardrobe as its own piece.
            - onPerson: true if a person in the photo wears an outfit, false if the pieces are laid out or \
            shown on their own.
            - person: the box of that person, head to feet, as [ymin, xmin, ymax, xmax]; [0, 0, 0, 0] if there \
            is no person.
            - pieces: one entry per piece. A pair of shoes or gloves is one piece. Skip the person's body, \
            skin, hair, jewellery smaller than a fingernail and anything that is not clothing.
              * type: the best match from the allowed list. Use COAT, TRENCH_COAT or PUFFER_COAT only for \
            a piece reaching well below the hips. ZIP_UP closes with a zip down the whole front; CARDIGAN is \
            an open or buttoned knit.
              * category: TOP (also dresses), BOTTOM, SHOES, OUTERWEAR, BAG or ACCESSORY.
              * colors: the piece's 1 to 3 most visible colors from the allowed list, the main one first.
              * box: [ymin, xmin, ymax, xmax] of that piece alone, integers 0-1000 of the image height and width.
              * covered: true if a large part of the piece is hidden under another piece or the person's \
            arm, so a cut-out of it would be incomplete.
              * worn: true only if the person is wearing or carrying the piece right now. False for clothes \
            on a hanger, a hook, a chair or the floor, even right next to the person, and false for every \
            piece when there is no person.
            And for each piece:
            """ + Fabric.PROMPT;

    private static final Schema SCHEMA = schema();

    private final GeminiJson gemini;

    public PieceFinder(GeminiJson gemini) {
        this.gemini = gemini;
    }

    /** The pieces in the photo, or empty when the AI is unavailable. */
    public Optional<Found> find(byte[] jpeg) {
        return gemini.generatePatiently(PROMPT, jpeg, SCHEMA).map(PieceFinder::validate);
    }

    /** The answer is untrusted input: a piece without a usable box can't be cut out, so it is left out. */
    static Found validate(JsonNode node) {
        List<Piece> pieces = new ArrayList<>();
        for (JsonNode piece : node.path("pieces")) {
            Box box = TaggingService.box(piece.path("box"));
            if (box == null || pieces.size() == MAX_PIECES) {
                continue;
            }
            Category category = null;
            try {
                category = Category.valueOf(piece.path("category").asString(""));
            } catch (IllegalArgumentException ignored) {
                // left for the user to choose
            }
            List<String> codes = new ArrayList<>();
            for (JsonNode color : piece.path("colors")) {
                codes.add(color.asString(""));
            }
            pieces.add(new Piece(ItemType.fromCode(piece.path("type").asString("")), category,
                    ItemColor.fromCodes(codes), box, piece.path("covered").asBoolean(false),
                    piece.path("worn").asBoolean(false), Fabric.read(piece)));
        }
        return new Found(node.path("onPerson").asBoolean(false), TaggingService.box(node.path("person")),
                joinPairs(pieces));
    }

    /** How far apart (in thousandths of the photo) two shoes of one type may be and still be one pair. */
    static final int PAIR_GAP = 150;

    /**
     * Two shoes (or gloves) of the same type close together are one pair, even when the AI listed them
     * separately, as a lite model did with two boots standing side by side (2026-12-08).
     */
    static List<Piece> joinPairs(List<Piece> pieces) {
        List<Piece> joined = new ArrayList<>(pieces);
        for (int i = 0; i < joined.size(); i++) {
            for (int j = i + 1; j < joined.size(); j++) {
                Piece a = joined.get(i);
                Piece b = joined.get(j);
                boolean pairable = a.type() != null && a.type() == b.type()
                        && (a.category() == Category.SHOES || a.type() == ItemType.GLOVES);
                if (pairable && gap(a.box(), b.box()) <= PAIR_GAP) {
                    Box box = new Box(Math.min(a.box().top(), b.box().top()), Math.min(a.box().left(), b.box().left()),
                            Math.max(a.box().bottom(), b.box().bottom()), Math.max(a.box().right(), b.box().right()));
                    joined.set(i, new Piece(a.type(), a.category(), a.colors(), box, a.covered() || b.covered(),
                            a.worn() || b.worn(), a.fabric()));
                    joined.remove(j);
                    j = i; // the bigger box may now reach another one
                }
            }
        }
        return joined;
    }

    /** The distance between two boxes: 0 when they touch or overlap. */
    private static int gap(Box a, Box b) {
        int dx = Math.max(0, Math.max(a.left(), b.left()) - Math.min(a.right(), b.right()));
        int dy = Math.max(0, Math.max(a.top(), b.top()) - Math.min(a.bottom(), b.bottom()));
        return Math.max(dx, dy);
    }

    private static Schema schema() {
        Schema integer = Schema.builder().type(Type.Known.INTEGER).build();
        Schema piece = Schema.builder().type(Type.Known.OBJECT).properties(TaggingService.withFabric(Map.of(
                "type", Schema.builder().type(Type.Known.STRING)
                        .enum_(Arrays.stream(ItemType.values()).map(Enum::name).toList()).build(),
                "category", Schema.builder().type(Type.Known.STRING)
                        .enum_(Arrays.stream(Category.values()).map(Enum::name).toList()).build(),
                "colors", Schema.builder().type(Type.Known.ARRAY)
                        .items(Schema.builder().type(Type.Known.STRING)
                                .enum_(Arrays.stream(ItemColor.values()).map(Enum::name).toList()).build())
                        .minItems(1L).maxItems((long) ItemColor.MAX_PER_ITEM).build(),
                "box", Schema.builder().type(Type.Known.ARRAY).items(integer).minItems(4L).maxItems(4L).build(),
                "covered", Schema.builder().type(Type.Known.BOOLEAN).build(),
                "worn", Schema.builder().type(Type.Known.BOOLEAN).build())))
                .required(TaggingService.withFabric(List.of("type", "category", "colors", "box", "covered",
                        "worn")))
                .build();
        return Schema.builder().type(Type.Known.OBJECT).properties(Map.of(
                "onPerson", Schema.builder().type(Type.Known.BOOLEAN).build(),
                "person", Schema.builder().type(Type.Known.ARRAY).items(integer).minItems(4L).maxItems(4L).build(),
                "pieces", Schema.builder().type(Type.Known.ARRAY).items(piece).build()))
                .required(List.of("onPerson", "person", "pieces")).build();
    }
}
