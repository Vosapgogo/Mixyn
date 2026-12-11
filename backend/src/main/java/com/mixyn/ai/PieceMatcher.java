package com.mixyn.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.google.genai.types.Schema;
import com.google.genai.types.Type;

import tools.jackson.databind.JsonNode;

/**
 * Asks Gemini which pieces of a wardrobe a person is wearing: their photo (face already covered by the
 * phone) goes in one request together with a small picture of every piece.
 */
@Service
public class PieceMatcher {

    /** One piece of the wardrobe as the AI is shown it. */
    public record Candidate(long itemId, String label, byte[] jpeg) {
    }

    /** @param unmatched the person also wears something the wardrobe doesn't have */
    public record Match(Set<Long> itemIds, boolean unmatched) {
    }

    private static final String PROMPT = """
            The first photo shows a person in an outfit. After it come the pieces in that person's wardrobe, \
            each with its number. Decide which of these pieces the person is wearing or carrying in the photo.
            - worn: the numbers of those pieces. Choose a piece only when its kind, color and details really \
            match what you see; when two similar pieces could both be it, choose the single closest one. \
            Never choose a piece just to fill a gap.
            - somethingElse: true if the person clearly wears or carries a garment, shoes or a bag that is \
            none of the pieces below, otherwise false.
            """;

    private static final Schema SCHEMA = Schema.builder()
            .type(Type.Known.OBJECT)
            .properties(Map.of(
                    "worn", Schema.builder().type(Type.Known.ARRAY)
                            .items(Schema.builder().type(Type.Known.INTEGER).build()).build(),
                    "somethingElse", Schema.builder().type(Type.Known.BOOLEAN).build()))
            .required(List.of("worn", "somethingElse"))
            .build();

    private final GeminiJson gemini;
    private final AiBudget budget;

    public PieceMatcher(GeminiJson gemini, AiBudget budget) {
        this.gemini = gemini;
        this.budget = budget;
    }

    /** Slow, and spends one of the user's AI requests. Empty when the AI gave no answer. */
    public Optional<Match> match(Long userId, byte[] photo, List<Candidate> wardrobe) {
        List<GeminiJson.Picture> pictures = new ArrayList<>();
        pictures.add(new GeminiJson.Picture("The person:", photo));
        for (Candidate piece : wardrobe) {
            pictures.add(new GeminiJson.Picture("Piece " + piece.itemId() + " (" + piece.label() + "):",
                    piece.jpeg()));
        }
        budget.forUser(userId); // this runs on its own thread, not the request's
        try {
            return gemini.generatePatiently(PROMPT, pictures, SCHEMA).map(answer -> read(answer, wardrobe));
        } finally {
            budget.forUser(null);
        }
    }

    private static Match read(JsonNode answer, List<Candidate> wardrobe) {
        Set<Long> worn = new LinkedHashSet<>();
        for (JsonNode number : answer.path("worn")) {
            long id = number.asLong();
            if (wardrobe.stream().anyMatch(piece -> piece.itemId() == id)) {
                worn.add(id);
            }
        }
        return new Match(worn, answer.path("somethingElse").asBoolean(false));
    }
}
