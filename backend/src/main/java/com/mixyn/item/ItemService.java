package com.mixyn.item;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mixyn.ai.AiBudget;
import com.mixyn.ai.CutoutService;
import com.mixyn.ai.CutoutService.ClothMasks;
import com.mixyn.ai.Fabric;
import com.mixyn.ai.PieceFinder;
import com.mixyn.ai.PieceFinder.Found;
import com.mixyn.ai.PieceFinder.Piece;
import com.mixyn.ai.TaggingService;
import com.mixyn.ai.TaggingService.Box;
import com.mixyn.ai.TaggingService.Opening;
import com.mixyn.ai.TaggingService.Subject;
import com.mixyn.ai.TaggingService.Tags;
import com.mixyn.common.ApiException;
import com.mixyn.item.ItemDtos.ItemUpdate;
import com.mixyn.item.ItemDtos.PhotoEdit;
import com.mixyn.outfit.OutfitService;
import com.mixyn.outfit.OutfitService.ItemUse;
import com.mixyn.storage.ImageStorage;

@Service
public class ItemService {

    private static final Logger log = LoggerFactory.getLogger(ItemService.class);
    private static final int MIN_SCALE = 50;
    private static final int MAX_SCALE = 150;

    private final ItemRepository items;
    private final CutoutService cutouts;
    private final ImageStorage storage;
    private final TaggingService tagging;
    private final OutfitService outfits;
    private final PieceFinder pieceFinder;
    private final AiBudget aiBudget;

    public ItemService(ItemRepository items, CutoutService cutouts, ImageStorage storage, TaggingService tagging,
            OutfitService outfits, PieceFinder pieceFinder, AiBudget aiBudget) {
        this.items = items;
        this.cutouts = cutouts;
        this.storage = storage;
        this.tagging = tagging;
        this.outfits = outfits;
        this.pieceFinder = pieceFinder;
        this.aiBudget = aiBudget;
    }

    /**
     * The whole "add clothes" pipeline in one request:
     * check the file → remove the background → crop → ask the AI what it is (one item? category? color?) → save.
     * If background removal fails, or the photo isn't about a single item, nothing is saved;
     * if the AI is simply unavailable the item is still saved, without tags.
     * A piece photographed on a person (a headscarf on a model) is accepted: background removal keeps
     * the person too, so the cutout is then cut down to the box the AI drew around the piece.
     */
    public Item addItem(Long userId, byte[] photo, String filename) {
        return items.save(prepare(userId, photo, filename, true));
    }

    /**
     * The pipeline up to saving: the item comes back with its picture already stored, but not yet in
     * the wardrobe. A batch import passes hedge = false, so no second AI model is asked just for speed.
     */
    Item prepare(Long userId, byte[] photo, String filename, boolean hedge) {
        if (!looksLikeImage(photo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_image", "This file isn't a photo we can read");
        }
        long start = System.currentTimeMillis();
        byte[] cutout = storage.cropToItem(cutouts.cutOut(photo, filename == null ? "photo" : filename));
        long afterRembg = System.currentTimeMillis();
        Tags tags = tagging.tag(cutout, hedge);
        rejectIfNotOneItem(tags.subject());
        return single(userId, cutout, tags, start, afterRembg);
    }

    /**
     * A piece found in a photo, not yet in the wardrobe.
     *
     * @param partial part of the piece was hidden in the photo, so its picture may be incomplete
     */
    record Prepared(Item item, boolean partial) {
    }

    /**
     * The pipeline of a batch import, which also takes photos of several pieces: a flat lay, a saved
     * outfit picture, an outfit on a person. Such a photo is split: the AI says where each piece is,
     * and each one is cut out on its own (see cutPieces). A photo of one piece goes the usual way.
     * Unlike a single upload, a photo the AI couldn't look at is refused rather than saved untagged:
     * nobody would notice that one "piece" is really a whole outfit among twenty photos.
     */
    List<Prepared> prepareAll(Long userId, byte[] photo, boolean hedge) {
        aiBudget.forUser(userId); // the import queue's thread serves no request, so it says whose photo this is
        try {
            return findPieces(userId, photo, hedge);
        } finally {
            aiBudget.forUser(null);
        }
    }

    private List<Prepared> findPieces(Long userId, byte[] photo, boolean hedge) {
        if (!looksLikeImage(photo)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_image", "This file isn't a photo we can read");
        }
        long start = System.currentTimeMillis();
        byte[] cutout = storage.cropToItem(cutouts.cutOut(photo, "photo.jpg"));
        long afterRembg = System.currentTimeMillis();
        Tags tags = tagging.tag(cutout, hedge);
        if (tags.subject() == null) {
            throw aiUnavailable();
        }
        return switch (tags.subject()) {
            case SINGLE_ITEM -> List.of(new Prepared(single(userId, cutout, tags, start, afterRembg), false));
            case PERSON, MULTIPLE_ITEMS -> cutPieces(userId, photo, tags.subject() == Subject.PERSON);
            default -> {
                rejectIfNotOneItem(tags.subject());
                yield List.of();
            }
        };
    }

    private Item single(Long userId, byte[] cutout, Tags tags, long start, long afterRembg) {
        long afterTagging = System.currentTimeMillis();
        boolean cutToBox = tags.onBody() && tags.box() != null;
        if (cutToBox) {
            Box box = tags.box();
            cutout = storage.cropToItem(
                    storage.cropToBox(cutout, box.top(), box.left(), box.bottom(), box.right(), Box.SCALE));
        }
        String file = storage.save(cutout);
        Item item = new Item(userId, file, tags.type(), tags.category(), tags.colors());
        fill(item, tags.fabric());
        // The opening was measured on the picture the AI saw, so it is dropped if that picture was cut again.
        if (tags.opening() != null && !cutToBox && canBeOpen(item)) {
            item.setOpening(tags.opening().numbers());
        }
        log.info("Photo processed: background removal {} ms, crop + AI tagging {} ms, type {}, category {}",
                afterRembg - start, afterTagging - afterRembg, item.getType(), item.getCategory());
        return item;
    }

    /**
     * Every piece of a photo with several: the AI draws a box around each, and each box is cut out on
     * its own. Clothes worn by a person are cut with the clothing model, which leaves out the face and
     * body; shoes, bags and accessories, and laid-out pieces, by background removal on their box.
     * On a photo of a person only what the person wears or carries is kept (see Found.keep); on a photo
     * without one, every piece. A piece that can't be cut out is skipped; the others are still kept.
     */
    private List<Prepared> cutPieces(Long userId, byte[] photo, boolean person) {
        long start = System.currentTimeMillis();
        BufferedImage image = readImage(photo);
        Found found = pieceFinder.find(CutoutService.jpegOf(image)).orElseThrow(ItemService::aiUnavailable);
        long afterAi = System.currentTimeMillis();
        List<Piece> wanted = found.keep(found.onPerson());
        if (wanted.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "not_single_item",
                    "We couldn't find clothing pieces in this photo.");
        }
        boolean onPerson = person || found.onPerson();
        ClothMasks clothes = null;
        if (onPerson) {
            clothes = cutouts.clothes(photo, image.getWidth(), image.getHeight());
        }
        int[] worn = clothes == null ? null : max(clothes.upper(), clothes.lower(), clothes.full());
        List<Prepared> pieces = new ArrayList<>();
        for (Piece piece : wanted) {
            if (piece.covered() && area(piece.box()) < MIN_COVERED_AREA) {
                // A T-shirt that shows only at the neckline of a zipped hoodie: a scrap, not a piece.
                continue;
            }
            if (piece.covered() && clothes != null && underAnother(piece, wanted)) {
                // A T-shirt under a cardigan: the clothing model marks both as one upper-body piece, so
                // its picture would just repeat the cardigan.
                continue;
            }
            try {
                int[] mask = clothMask(piece, clothes);
                byte[] png = storage.cropToItem(
                        cutouts.cutPiece(image, piece.box(), mask, mask == null ? worn : null,
                                piece.category() == Category.SHOES));
                Item item = new Item(userId, storage.save(png), piece.type(), piece.category(), piece.colors());
                fill(item, piece.fabric());
                pieces.add(new Prepared(item, piece.covered()));
            } catch (RuntimeException e) {
                log.warn("A {} could not be cut out of a photo: {}", piece.type(), e.toString());
            }
        }
        log.info("Photo split: AI {} ms, {} of {} pieces cut out in {} ms{}", afterAi - start, pieces.size(),
                wanted.size(), System.currentTimeMillis() - afterAi, onPerson ? ", worn by a person" : "");
        if (pieces.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "background_removal_failed",
                    "We couldn't cut out the pieces in this photo");
        }
        return pieces;
    }

    /**
     * A partly hidden piece whose box is smaller than this (in millionths of the photo, here 2%) shows
     * too little of itself to be worth keeping.
     */
    static final long MIN_COVERED_AREA = 20_000;

    /**
     * Whether a partly hidden worn piece lies mostly inside another, visible piece that the clothing
     * model cuts with the same mask (a T-shirt under a cardigan: both upper-body clothes).
     */
    static boolean underAnother(Piece piece, List<Piece> pieces) {
        String mine = maskGroup(piece);
        if (mine == null) {
            return false;
        }
        for (Piece other : pieces) {
            if (other != piece && !other.covered() && mine.equals(maskGroup(other))
                    && PieceFinder.insideShare(piece.box(), other.box()) >= 60) {
                return true;
            }
        }
        return false;
    }

    /** Which clothing mask a piece is cut with (see clothMask), or null when it isn't cut with one. */
    private static String maskGroup(Piece piece) {
        if (piece.type() == ItemType.DRESS) {
            return "dress";
        }
        if (piece.category() == null) {
            return null;
        }
        return switch (piece.category()) {
            case TOP, OUTERWEAR -> "upper";
            case BOTTOM -> "lower";
            default -> null;
        };
    }

    private static long area(Box box) {
        return (long) (box.bottom() - box.top()) * (box.right() - box.left());
    }

    /**
     * The clothing mask a piece worn by a person is cut with: the upper-body one for tops and outerwear,
     * the lower-body one for bottoms, all of them for a dress; also the whole-body one, which is where the
     * model puts long pieces. Null for shoes, bags and accessories, which the model doesn't know.
     */
    static int[] clothMask(Piece piece, ClothMasks clothes) {
        if (clothes == null || piece.category() == null) {
            return null;
        }
        if (piece.type() == ItemType.DRESS) {
            return max(clothes.upper(), clothes.lower(), clothes.full());
        }
        return switch (piece.category()) {
            case TOP, OUTERWEAR -> max(clothes.upper(), clothes.full());
            case BOTTOM -> max(clothes.lower(), clothes.full());
            default -> null;
        };
    }

    private static int[] max(int[]... masks) {
        int[] out = masks[0].clone();
        for (int[] mask : masks) {
            for (int i = 0; i < out.length; i++) {
                out[i] = Math.max(out[i], mask[i]);
            }
        }
        return out;
    }

    private static BufferedImage readImage(byte[] photo) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(photo));
            if (image != null) {
                return image;
            }
        } catch (IOException e) {
            // reported below
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_image", "This file isn't a photo we can read");
    }

    private static ApiException aiUnavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ai_unavailable",
                "We couldn't recognize the clothes in this photo right now. Try it again later.");
    }

    /**
     * A wardrobe item is one piece. If the AI saw a whole outfit on a person, several separate pieces or
     * something that isn't clothing, nothing is saved. The code "several_pieces" tells the app that the
     * same photo can go through an import, which splits it; anything else is "not_single_item".
     * When the AI gave no answer (subject == null) the upload is accepted: an outage must not block adding clothes.
     */
    private static void rejectIfNotOneItem(Subject subject) {
        if (subject == null || subject == Subject.SINGLE_ITEM) {
            return;
        }
        String message = switch (subject) {
            case PERSON -> "This photo shows a whole outfit on a person. Add a photo where one piece is the clear subject.";
            case MULTIPLE_ITEMS -> "There are several pieces in this photo. Add one piece per photo.";
            default -> "We couldn't find a clothing item in this photo. Add a photo of just one item.";
        };
        String code = subject == Subject.PERSON || subject == Subject.MULTIPLE_ITEMS
                ? "several_pieces" : "not_single_item";
        throw new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    private static void fill(Item item, Fabric fabric) {
        item.fill(fabric.pattern(), fabric.material(), fabric.seasons());
    }

    /** Only tops and outerwear have a front that can be worn open. */
    private static boolean canBeOpen(Item item) {
        return item.fits(Category.TOP) || item.fits(Category.OUTERWEAR);
    }

    /**
     * The user corrects or enriches an item on its card. Null fields in the update are left as they are.
     * A new type also moves the piece in the saved outfits that have it, in the same transaction.
     */
    @Transactional
    public Item updateItem(Long userId, Long itemId, ItemUpdate update) {
        Item item = ownItem(userId, itemId);
        if (update.type() != null) {
            ItemType type = ItemType.fromCode(update.type());
            if (type == null) {
                throw invalid("Choose a type from the list");
            }
            if (type != item.getType()) {
                outfits.fitTypeChange(item, type); // may refuse: a saved outfit has no room for the new kind
            }
            item.setType(type);
            if (!canBeOpen(item)) {
                item.setOpening(null); // trousers have no front to wear open
            }
        }
        if (update.openFront() != null) {
            if (update.openFront() && !canBeOpen(item)) {
                throw invalid("Only tops and outerwear can be worn open");
            }
            if (!update.openFront()) {
                item.setOpening(null);
            } else if (item.getOpening().isEmpty()) {
                // Nobody measured where this piece opens, so it gets a typical opening.
                item.setOpening(Opening.TYPICAL.numbers());
            }
        }
        if (update.colors() != null) {
            List<ItemColor> colors = ItemColor.fromCodes(update.colors());
            // Every code must be a palette color, with no repeats and no more than the limit.
            if (colors.size() != update.colors().size()) {
                throw invalid("Choose up to " + ItemColor.MAX_PER_ITEM + " colors from the list");
            }
            item.setColors(colors);
        }
        if (update.pattern() != null) {
            ItemPattern pattern = ItemPattern.from(update.pattern());
            if (pattern == null) {
                throw invalid("Choose a pattern from the list");
            }
            item.setPattern(pattern);
        }
        if (update.material() != null) {
            ItemMaterial material = ItemMaterial.from(update.material());
            if (material == null) {
                throw invalid("Choose a material from the list");
            }
            item.setMaterial(material);
        }
        if (update.name() != null) {
            String name = update.name().trim();
            if (name.length() > 60) {
                throw invalid("The name is too long (max 60 characters)");
            }
            item.setName(name.isEmpty() ? null : name); // an empty name clears it
        }
        if (update.tags() != null) {
            item.setTags(Labels.joinTags(update.tags()));
        }
        if (update.seasons() != null) {
            item.setSeason(Labels.joinSeasons(update.seasons()));
        }
        return items.save(item);
    }

    /**
     * "Edit photo": rotate and/or mirror the stored picture and set its display size.
     * A changed picture gets a new file name so apps don't keep showing a cached old one.
     */
    public Item editPhoto(Long userId, Long itemId, PhotoEdit edit) {
        if (edit.rotation() % 90 != 0 || edit.rotation() < 0 || edit.rotation() > 270) {
            throw invalid("Rotate by 0, 90, 180 or 270 degrees");
        }
        if (edit.scale() < MIN_SCALE || edit.scale() > MAX_SCALE) {
            throw invalid("Size must be between " + MIN_SCALE + "% and " + MAX_SCALE + "%");
        }
        Item item = ownItem(userId, itemId);
        item.setScale(edit.scale());
        String oldFile = null;
        if (edit.rotation() != 0 || edit.mirror()) {
            oldFile = item.getImageFile();
            // Mirror first, then turn: the same order the app uses for its live preview.
            byte[] png = storage.read(oldFile);
            if (edit.mirror()) {
                png = storage.mirror(png);
            }
            item.setImageFile(storage.save(storage.rotate(png, edit.rotation())));
            // The opening of an open-front piece is measured across the upright picture.
            List<Integer> opening = item.getOpening();
            if (edit.rotation() != 0) {
                item.setOpening(null);
            } else if (!opening.isEmpty()) {
                item.setOpening(List.of(Box.SCALE - opening.get(1), Box.SCALE - opening.get(0),
                        Box.SCALE - opening.get(3), Box.SCALE - opening.get(2)));
            }
        }
        Item saved = items.save(item);
        if (oldFile != null) {
            storage.delete(oldFile);
        }
        return saved;
    }

    /**
     * "Remove from wardrobe": the item and its picture are gone for good. Saved outfits that had the
     * piece lose it in the same transaction, so no outfit is left pointing at an item that isn't there.
     */
    @Transactional
    public void deleteItem(Long userId, Long itemId) {
        Item item = ownItem(userId, itemId);
        outfits.forgetItem(itemId);
        items.delete(item);
        storage.delete(item.getImageFile());
    }

    /** Where the user's item is worn: asked before "Remove from wardrobe", which leaves the outfits' pictures as they are. */
    public ItemUse useOf(Long userId, Long itemId) {
        return outfits.useOf(ownItem(userId, itemId).getId());
    }

    /** Someone else's item is reported as "not found", so ids can't be probed. */
    private Item ownItem(Long userId, Long itemId) {
        return items.findById(itemId)
                .filter(item -> item.getUserId().equals(userId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "Item not found"));
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", message);
    }

    public List<Item> listItems(Long userId) {
        return items.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** JPEG, PNG, WebP or HEIC/HEIF, recognized by the first bytes of the file (not by its name). */
    static boolean looksLikeImage(byte[] b) {
        if (b == null || b.length < 12) {
            return false;
        }
        boolean jpeg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean webp = b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E';
        boolean heif = b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p';
        return jpeg || png || webp || heif;
    }
}
