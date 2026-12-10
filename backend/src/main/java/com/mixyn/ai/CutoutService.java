package com.mixyn.ai;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.mixyn.ai.TaggingService.Box;
import com.mixyn.common.ApiException;

/**
 * Cuts a piece out of its photo.
 *
 * Normally that is just the background-removal tool's own cutout. But on a piece close in color to the
 * backdrop (a cream striped beanie on white) the model is unsure about most of the piece: whole stripes
 * come out half see-through, and darkened, because the tool dims whatever it is unsure about. Such a
 * cutout is repaired: a second model, which fails in other places, is asked for its mask, the stronger
 * answer wins at every pixel, "probably the piece" becomes fully opaque (clothing is solid), stray
 * specks are dropped, and the colors are taken from the photo itself.
 *
 * The repair is kept for cutouts that need it. Used on every photo it leaves patches of backdrop
 * around pieces the first model had cut out cleanly, and it doubles the waiting time.
 */
@Service
public class CutoutService {

    /** The second opinion. Like u2net it is about 170 MB, Apache 2.0, and baked into the rembg image. */
    static final String SECOND_MODEL = "isnet-general-use";

    /**
     * A cutout needs repair when the model was unsure about this much of the piece. A clean cutout is
     * unsure only along its edge (a few percent; under a third even for a bag on a thin chain), the
     * striped beanie was unsure about two thirds.
     */
    static final double UNSURE_LIMIT = 0.45;
    /** Mask values (0–255): above BARELY the model saw something, from SURE up it was sure. */
    static final int BARELY = 20;
    static final int SURE = 235;

    /** Repair: values up to LOW become background, from HIGH up the piece; between them the edge stays soft. */
    static final int LOW = 20;
    static final int HIGH = 60;
    /** A separate blob is kept if it is at least this share of the largest one (the second shoe of a pair)… */
    static final int MIN_BLOB_PERCENT = 2;
    /** …and solid on average, not a faint smudge the models weren't sure about. */
    static final int MIN_BLOB_ALPHA = 128;

    private static final Logger log = LoggerFactory.getLogger(CutoutService.class);

    private final RembgClient rembg;

    public CutoutService(RembgClient rembg) {
        this.rembg = rembg;
    }

    /** Beside the person, a separate blob stays only if it is this big: another person, not boots on the floor. */
    static final int PERSON_BLOB_PERCENT = 40;
    static final int PERSON_MIN_ALPHA = 100;

    /** The person of an OutfitCHECK photo as a transparent PNG, without things standing around them. */
    public byte[] person(byte[] photo, String filename) {
        byte[] cutout = rembg.person(photo, filename);
        try {
            BufferedImage read = ImageIO.read(new ByteArrayInputStream(cutout));
            if (read == null) {
                return cutout;
            }
            int w = read.getWidth();
            int h = read.getHeight();
            int[] argb = read.getRGB(0, 0, w, h, null, 0, w);
            int[] alpha = new int[argb.length];
            for (int i = 0; i < argb.length; i++) {
                alpha[i] = argb[i] >>> 24;
            }
            keepPerson(alpha, w, h);
            for (int i = 0; i < argb.length; i++) {
                argb[i] = alpha[i] << 24 | argb[i] & 0x00ffffff;
            }
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            out.setRGB(0, 0, w, h, argb, 0, w);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(out, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            return cutout; // better with the boots than no photo
        }
    }

    /**
     * Clears, in place, what is not the person. The faint haze around the model's mask goes first. Then
     * the shapes are shrunk, so that a boot lying against a foot comes apart from it, and whatever turns
     * out to be a small shape of its own is cleared. Only that is cleared: fingers and hair stay.
     */
    static void keepPerson(int[] alpha, int width, int height) {
        int reach = Math.max(2, width / 80);
        int[] solid = new int[alpha.length];
        for (int i = 0; i < alpha.length; i++) {
            if (alpha[i] < PERSON_MIN_ALPHA) {
                alpha[i] = 0;
            }
            solid[i] = alpha[i] == 0 ? 0 : 255;
        }
        int[] core = spread(solid, width, height, reach, false);
        int[] kept = core.clone();
        dropBlobs(kept, width, height, PERSON_BLOB_PERCENT, 0);
        int[] dropped = new int[alpha.length];
        for (int i = 0; i < alpha.length; i++) {
            dropped[i] = core[i] != 0 && kept[i] == 0 ? 255 : 0;
        }
        int[] nearDropped = spread(dropped, width, height, reach + 2, true);
        int[] nearKept = spread(kept, width, height, reach, true);
        for (int i = 0; i < alpha.length; i++) {
            if (nearDropped[i] != 0 && nearKept[i] == 0) {
                alpha[i] = 0;
            }
        }
        dropBlobs(alpha, width, height, PERSON_BLOB_PERCENT, 0);
    }

    /** Grows (or, with grow false, shrinks) the shapes of a 0/255 mask by reach pixels: rows, then columns. */
    private static int[] spread(int[] mask, int width, int height, int reach, boolean grow) {
        int wanted = grow ? 255 : 0;
        int[] rows = mask.clone();
        int[] out = new int[mask.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                for (int d = -reach; d <= reach; d++) {
                    if (x + d >= 0 && x + d < width && mask[y * width + x + d] == wanted) {
                        rows[y * width + x] = wanted;
                        break;
                    }
                }
            }
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int value = rows[y * width + x];
                for (int d = -reach; d <= reach && value != wanted; d++) {
                    if (y + d >= 0 && y + d < height && rows[(y + d) * width + x] == wanted) {
                        value = wanted;
                    }
                }
                out[y * width + x] = value;
            }
        }
        return out;
    }

    /** PNG bytes of the photo with its background made transparent. */
    public byte[] cutOut(byte[] photo, String filename) {
        byte[] cutout = rembg.removeBackground(photo, filename);
        BufferedImage first = read(cutout);
        BufferedImage picture = read(photo); // null for a format Java can't decode (HEIC from another client)
        if (first == null || picture == null
                || first.getWidth() != picture.getWidth() || first.getHeight() != picture.getHeight()) {
            return cutout;
        }
        int width = picture.getWidth();
        int height = picture.getHeight();
        int[] alpha = first.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < alpha.length; i++) {
            alpha[i] >>>= 24;
        }
        double unsure = unsureShare(alpha);
        if (unsure < UNSURE_LIMIT) {
            return cutout; // the usual case: nothing to repair
        }
        int[] second = mask(photo, filename, SECOND_MODEL, width, height);
        if (second == null) {
            return cutout;
        }
        log.info("The first model was unsure about {}% of the piece; repairing the cutout with {}",
                Math.round(unsure * 100), SECOND_MODEL);
        for (int i = 0; i < alpha.length; i++) {
            alpha[i] = Math.max(alpha[i], second[i]);
        }
        solidify(alpha, width, height);

        int[] pixels = picture.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (alpha[i] << 24) | (pixels[i] & 0xFFFFFF);
        }
        BufferedImage repaired = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        repaired.setRGB(0, 0, width, height, pixels, 0, width);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(repaired, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            return cutout;
        }
    }

    /** Of the pixels where the model saw anything at all, the share it wasn't sure about. */
    static double unsureShare(int[] alpha) {
        long seen = 0;
        long unsure = 0;
        for (int a : alpha) {
            if (a > BARELY) {
                seen++;
                if (a < SURE) unsure++;
            }
        }
        return seen == 0 ? 0 : (double) unsure / seen;
    }

    /**
     * One model's mask as 0–255 per pixel, or null if the model failed or its mask doesn't fit the
     * picture (the tool turns a photo by its EXIF orientation and Java doesn't; the app's own uploads
     * carry none).
     */
    private int[] mask(byte[] photo, String filename, String model, int width, int height) {
        try {
            BufferedImage mask = read(rembg.mask(photo, filename, model));
            if (mask == null || mask.getWidth() != width || mask.getHeight() != height) {
                log.warn("The {} mask doesn't fit the photo; ignoring it", model);
                return null;
            }
            int[] values = mask.getRGB(0, 0, width, height, null, 0, width);
            for (int i = 0; i < values.length; i++) {
                values[i] &= 0xFF; // a gray picture: any channel is the mask value
            }
            return values;
        } catch (RuntimeException e) {
            log.warn("Background model {} failed: {}", model, e.toString());
            return null;
        }
    }

    /**
     * Turns a soft, unsure mask into the mask of a solid object, in place: values are stretched so that
     * LOW and below become 0 and HIGH and above 255, then every separate blob that is small next to the
     * largest one, or faint on average, is cleared.
     */
    static void solidify(int[] alpha, int width, int height) {
        for (int i = 0; i < alpha.length; i++) {
            int a = alpha[i];
            alpha[i] = a <= LOW ? 0 : a >= HIGH ? 255 : (a - LOW) * 255 / (HIGH - LOW);
        }
        dropBlobs(alpha, width, height, MIN_BLOB_PERCENT, MIN_BLOB_ALPHA);
    }

    /**
     * Clears, in place, every separate blob smaller than minPercent of the largest one or fainter than
     * minAlpha on average.
     */
    static void dropBlobs(int[] alpha, int width, int height, int minPercent, int minAlpha) {
        // Label the blobs: label[i] is the blob a visible pixel belongs to.
        int[] label = new int[alpha.length];
        int[] stack = new int[alpha.length];
        ArrayList<long[]> blobs = new ArrayList<>(); // {area, sum of alpha}
        for (int start = 0; start < alpha.length; start++) {
            if (alpha[start] == 0 || label[start] != 0) {
                continue;
            }
            int id = blobs.size() + 1;
            long area = 0;
            long sum = 0;
            int top = 0;
            stack[top++] = start;
            label[start] = id;
            while (top > 0) {
                int p = stack[--top];
                area++;
                sum += alpha[p];
                int x = p % width;
                if (x > 0) top = visit(p - 1, id, alpha, label, stack, top);
                if (x < width - 1) top = visit(p + 1, id, alpha, label, stack, top);
                if (p >= width) top = visit(p - width, id, alpha, label, stack, top);
                if (p < alpha.length - width) top = visit(p + width, id, alpha, label, stack, top);
            }
            blobs.add(new long[] {area, sum});
        }
        long largest = blobs.stream().mapToLong(blob -> blob[0]).max().orElse(0);
        for (int i = 0; i < alpha.length; i++) {
            if (label[i] == 0) {
                continue;
            }
            long[] blob = blobs.get(label[i] - 1);
            boolean keep = blob[0] * 100 >= largest * minPercent && blob[1] >= blob[0] * minAlpha;
            if (!keep) {
                alpha[i] = 0;
            }
        }
    }

    /**
     * rembg's clothing model: for a photo of a person it marks the clothes worn on the upper body, on
     * the lower body and over the whole body (a dress), and leaves out the face, hair, hands and legs.
     * About 170 MB, MIT licence, baked into the rembg image.
     */
    static final String CLOTHES_MODEL = "u2net_cloth_seg";

    /** The clothing model's three masks for one photo, 0–255 per pixel. */
    public record ClothMasks(int[] upper, int[] lower, int[] full) {
    }

    /** The clothing masks of a photo of a person, or null if the model failed or its answer doesn't fit. */
    public ClothMasks clothes(byte[] photo, int width, int height) {
        try {
            // The tool answers with the three masks stacked one above the other.
            BufferedImage mask = read(rembg.mask(photo, "photo.jpg", CLOTHES_MODEL));
            if (mask == null || mask.getWidth() != width || mask.getHeight() != 3 * height) {
                log.warn("The clothing masks don't fit the photo; ignoring them");
                return null;
            }
            int[] all = mask.getRGB(0, 0, width, 3 * height, null, 0, width);
            for (int i = 0; i < all.length; i++) {
                all[i] &= 0xFF;
            }
            int n = width * height;
            return new ClothMasks(Arrays.copyOfRange(all, 0, n),
                    Arrays.copyOfRange(all, n, 2 * n), Arrays.copyOfRange(all, 2 * n, 3 * n));
        } catch (RuntimeException e) {
            log.warn("Clothing model failed: {}", e.toString());
            return null;
        }
    }

    /** Around a piece's box, this much of the photo is cut out with it, so its edges are seen whole. */
    static final int CROP_MARGIN_PERCENT = 4;
    /** Outside its box (plus this hair of margin) nothing belongs to the piece: AI boxes are a little tight. */
    static final int KEEP_MARGIN_PERCENT = 1;
    /**
     * Of what is left in the box, a blob is part of the piece if it is at least this share of the
     * largest: the second shoe of a pair is, the corner of a neighbouring piece usually isn't.
     */
    static final int PIECE_BLOB_PERCENT = 30;
    /** A clothing mask that covers less than this share of the piece's box missed the piece. */
    static final int MIN_MASK_PERCENT = 5;

    /**
     * One piece of a photo with several pieces, as a transparent PNG of its part of the photo.
     *
     * @param box     where the piece is, as the AI saw it
     * @param clothes the clothing mask for this piece when a person wears it, or null: the piece is then
     *                cut out of its part of the photo by background removal
     * @param worn    for a piece the clothing model doesn't know (shoes, a bag) on a person: all the
     *                clothes it found, which are not part of this piece; else null
     * @param footwear whether the piece is shoes, which on feet drag a streak of the hem or floor with them
     */
    public byte[] cutPiece(BufferedImage photo, Box box, int[] clothes, int[] worn, boolean footwear) {
        int w = photo.getWidth();
        int h = photo.getHeight();
        int cx0 = clamp(w * box.left() / Box.SCALE - w * CROP_MARGIN_PERCENT / 100, w);
        int cy0 = clamp(h * box.top() / Box.SCALE - h * CROP_MARGIN_PERCENT / 100, h);
        int cx1 = clamp(w * box.right() / Box.SCALE + w * CROP_MARGIN_PERCENT / 100, w);
        int cy1 = clamp(h * box.bottom() / Box.SCALE + h * CROP_MARGIN_PERCENT / 100, h);
        int cw = cx1 - cx0;
        int ch = cy1 - cy0;
        if (cw < 8 || ch < 8) {
            throw failed();
        }
        // The box itself, in the cropped part's coordinates.
        int bx0 = clamp(w * box.left() / Box.SCALE - w * KEEP_MARGIN_PERCENT / 100, w) - cx0;
        int by0 = clamp(h * box.top() / Box.SCALE - h * KEEP_MARGIN_PERCENT / 100, h) - cy0;
        int bx1 = clamp(w * box.right() / Box.SCALE + w * KEEP_MARGIN_PERCENT / 100, w) - cx0;
        int by1 = clamp(h * box.bottom() / Box.SCALE + h * KEEP_MARGIN_PERCENT / 100, h) - cy0;

        int[] alpha = null;
        boolean byClothes = false;
        if (clothes != null) {
            alpha = new int[cw * ch];
            for (int y = 0; y < ch; y++) {
                System.arraycopy(clothes, (cy0 + y) * w + cx0, alpha, y * cw, cw);
            }
            keepPiece(alpha, cw, ch, bx0, by0, bx1, by1);
            long boxArea = (long) (bx1 - bx0) * (by1 - by0);
            if (visible(alpha) * 100 < boxArea * MIN_MASK_PERCENT) {
                alpha = null; // the clothing model didn't see this piece: fall back to background removal
            } else {
                byClothes = true;
            }
        }
        BufferedImage part = photo.getSubimage(cx0, cy0, cw, ch);
        if (alpha == null) {
            BufferedImage cut = read(cutOut(jpegOf(part), "piece.jpg"));
            if (cut == null || cut.getWidth() != cw || cut.getHeight() != ch) {
                throw failed();
            }
            alpha = cut.getRGB(0, 0, cw, ch, null, 0, cw);
            for (int i = 0; i < alpha.length; i++) {
                alpha[i] >>>= 24;
            }
            if (worn != null) {
                // Shoes on feet come out with the trouser hems: what the clothing model calls clothes goes.
                int[] without = alpha.clone();
                for (int y = 0; y < ch; y++) {
                    for (int x = 0; x < cw; x++) {
                        if (worn[(cy0 + y) * w + cx0 + x] >= HIGH) {
                            without[y * cw + x] = 0;
                        }
                    }
                }
                keepPiece(without, cw, ch, bx0, by0, bx1, by1);
                long boxArea = (long) (bx1 - bx0) * (by1 - by0);
                if (visible(without) * 100 >= boxArea * MIN_MASK_PERCENT) {
                    alpha = without; // otherwise the clothing model took the piece itself for clothes
                }
                if (footwear) { // not on bags and accessories: their straps and chains are thin too
                    snipStems(alpha, cw, ch, Math.max(2, (bx1 - bx0) / 30));
                }
            }
            keepPiece(alpha, cw, ch, bx0, by0, bx1, by1);
        }
        int[] pixels = part.getRGB(0, 0, cw, ch, null, 0, cw);
        if (byClothes) {
            tidyNeckline(alpha, pixels, cw, ch, bx0, by0, bx1, by1);
        }
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (alpha[i] << 24) | (pixels[i] & 0xFFFFFF);
        }
        BufferedImage piece = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_ARGB);
        piece.setRGB(0, 0, cw, ch, pixels, 0, cw);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(piece, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw failed();
        }
    }

    /** The top of a worn piece, where the head covers it: this share of the box's height is tidied. */
    static final int NECK_BAND_PERCENT = 35;
    /** A gap at the top counts as the neck if it is at most this share of the box's width wide… */
    static final int NECK_BRIDGE_PERCENT = 60;
    /** …and the edge of skin and hair is looked for this close to it (share of the box's width). */
    static final int NECK_SMOOTH_PERCENT = 3;
    /** Skin and hair at the edge of the gap: pixels this far (RGB distance) from the piece's own color. */
    static final int FOREIGN_COLOR = 50;

    /**
     * A person's head and hair hide the collar of what they wear, and the clothing model leaves a gap
     * there with a ragged edge of skin and hair. Along that gap (not the ones between an arm and the
     * body) pixels of another color than the piece are dropped, so the piece
     * has a clean neckline. Changes alpha in place.
     */
    static void tidyNeckline(int[] alpha, int[] pixels, int w, int h, int x0, int y0, int x1, int y1) {
        int band = y0 + (y1 - y0) * NECK_BAND_PERCENT / 100;
        int[] solid = new int[alpha.length];
        for (int i = 0; i < alpha.length; i++) {
            solid[i] = alpha[i] > BARELY ? 255 : 0;
        }
        int bridge = Math.max(2, (x1 - x0) * NECK_BRIDGE_PERCENT / 200);
        int[] closed = spread(spread(solid, w, h, bridge, true), w, h, bridge, false);
        int[] hole = new int[alpha.length];
        long holeArea = 0;
        for (int y = Math.max(0, y0); y < Math.min(h, band); y++) {
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) {
                int i = y * w + x;
                if (closed[i] != 0 && solid[i] == 0) {
                    hole[i] = 255;
                    holeArea++;
                }
            }
        }
        if (holeArea * 1000 < (long) (x1 - x0) * (y1 - y0)) {
            return; // no gap at the top
        }
        // The piece's own color: the median of what it has below the neck.
        int[] red = new int[alpha.length];
        int[] green = new int[alpha.length];
        int[] blue = new int[alpha.length];
        int n = 0;
        for (int y = band; y < Math.min(h, y1); y++) {
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) {
                int i = y * w + x;
                if (solid[i] != 0) {
                    red[n] = pixels[i] >> 16 & 255;
                    green[n] = pixels[i] >> 8 & 255;
                    blue[n++] = pixels[i] & 255;
                }
            }
        }
        if (n == 0) {
            return;
        }
        int mr = median(red, n);
        int mg = median(green, n);
        int mb = median(blue, n);
        int[] near = spread(hole, w, h, Math.max(3, (x1 - x0) * NECK_SMOOTH_PERCENT / 100), true);
        for (int i = 0; i < solid.length; i++) {
            if (near[i] != 0 && solid[i] != 0 && foreign(pixels[i], mr, mg, mb)) {
                solid[i] = 0;
            }
        }
        // The ragged rim goes too: shrink and grow back by a few pixels, along the gap only.
        int rim = Math.max(2, (x1 - x0) / 100);
        int[] opened = spread(spread(solid, w, h, rim, false), w, h, rim, true);
        for (int i = 0; i < alpha.length; i++) {
            if (solid[i] == 0 || near[i] != 0 && opened[i] == 0) {
                alpha[i] = 0;
            }
        }
        dropBlobs(alpha, w, h, PIECE_BLOB_PERCENT, 0);
    }

    private static boolean foreign(int pixel, int r, int g, int b) {
        int dr = (pixel >> 16 & 255) - r;
        int dg = (pixel >> 8 & 255) - g;
        int db = (pixel & 255) - b;
        return dr * dr + dg * dg + db * db > FOREIGN_COLOR * FOREIGN_COLOR;
    }

    private static int median(int[] values, int n) {
        int[] copy = Arrays.copyOf(values, n);
        Arrays.sort(copy);
        return copy[n / 2];
    }

    /**
     * Cuts the thin stalks off a piece, in place: the shape is shrunk by reach pixels and grown back, and
     * what does not come back was a faint streak (the floor seen between two shoes), not the piece.
     */
    static void snipStems(int[] alpha, int w, int h, int reach) {
        int[] solid = new int[alpha.length];
        for (int i = 0; i < alpha.length; i++) {
            solid[i] = alpha[i] >= HIGH * 2 ? 255 : 0;
        }
        int[] opened = spread(spread(solid, w, h, reach, false), w, h, reach + 1, true);
        for (int i = 0; i < alpha.length; i++) {
            if (opened[i] == 0) {
                alpha[i] = 0;
            }
        }
    }

    /**
     * Keeps, in place, only the piece: everything outside its box is cleared, faint pixels too, and of
     * what is left every blob that is small next to the largest one.
     */
    static void keepPiece(int[] alpha, int width, int height, int x0, int y0, int x1, int y1) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                boolean inside = x >= x0 && x < x1 && y >= y0 && y < y1;
                if (!inside || alpha[i] <= BARELY) {
                    alpha[i] = 0;
                }
            }
        }
        dropBlobs(alpha, width, height, PIECE_BLOB_PERCENT, 0);
    }

    private static long visible(int[] alpha) {
        long n = 0;
        for (int a : alpha) {
            if (a > BARELY) n++;
        }
        return n;
    }

    private static int clamp(int v, int max) {
        return Math.max(0, Math.min(max, v));
    }

    /** A part of a photo as JPEG bytes, the way background removal takes it. */
    public static byte[] jpegOf(BufferedImage image) {
        BufferedImage flat = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = flat.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, flat.getWidth(), flat.getHeight());
        g.drawImage(image, 0, 0, null);
        g.dispose();
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(flat, "jpg", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw failed();
        }
    }

    private static ApiException failed() {
        return new ApiException(HttpStatus.BAD_GATEWAY,
                "background_removal_failed", "We couldn't cut out this piece");
    }

    private static int visit(int p, int id, int[] alpha, int[] label, int[] stack, int top) {
        if (alpha[p] != 0 && label[p] == 0) {
            label[p] = id;
            stack[top++] = p;
        }
        return top;
    }

    private static BufferedImage read(byte[] bytes) {
        try {
            return bytes == null ? null : ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            return null;
        }
    }
}
