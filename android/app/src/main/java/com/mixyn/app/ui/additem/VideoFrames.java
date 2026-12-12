package com.mixyn.app.ui.additem;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Takes a few stills out of a video of clothes, on the phone: the sharpest moment of every stretch of
 * the video, leaving out the ones that look like a still already taken. The video itself is never sent.
 */
final class VideoFrames {

    static final long MAX_MS = 60_000;
    private static final int MAX_FRAMES = 12;
    /** How many moments of one stretch are compared for sharpness. */
    private static final int TRIES = 3;
    private static final String DIR = "frames";
    /** Sharpness is measured on a picture this wide, so that it costs little and ignores noise. */
    private static final int SHARPNESS_SIDE = 160;
    private static final int LOOK_SIDE = 16;
    /** Two stills whose small copies differ less than this (of 255, on average) show the same thing. */
    private static final int SAME_LOOK = 14;

    private VideoFrames() {
    }

    static class TooLong extends Exception {
    }

    /** Slow: call it off the main thread. Empty if no still could be taken. */
    static List<Uri> take(Context context, Uri video) throws TooLong, IOException {
        File folder = new File(context.getCacheDir(), DIR);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("no folder for the stills");
        File[] old = folder.listFiles();
        if (old != null) for (File file : old) file.delete();

        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(context, video);
            String duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long ms = duration == null ? 0 : Long.parseLong(duration);
            // A recording stopped "at one minute" runs a little over it.
            if (ms > MAX_MS + 1_000) throw new TooLong();
            // A short clip has fewer stretches: stills less than half a second apart are the same still.
            int count = (int) Math.max(1, Math.min(MAX_FRAMES, ms / 500));
            List<Uri> stills = new ArrayList<>();
            List<int[]> looks = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Bitmap best = sharpest(reader, ms * i / count, ms / count);
                if (best == null) continue;
                int[] look = look(best);
                if (seen(looks, look)) continue;
                looks.add(look);
                File file = new File(folder, "frame-" + i + ".jpg");
                try (OutputStream out = new FileOutputStream(file)) {
                    best.compress(Bitmap.CompressFormat.JPEG, 92, out);
                }
                stills.add(FileProvider.getUriForFile(context, context.getPackageName() + ".files", file));
            }
            return stills;
        } finally {
            try {
                reader.release();
            } catch (IOException ignored) {
                // nothing to do with a reader that won't close
            }
        }
    }

    @Nullable
    private static Bitmap sharpest(MediaMetadataRetriever reader, long fromMs, long lengthMs) {
        Bitmap best = null;
        double bestScore = -1;
        for (int i = 0; i < TRIES; i++) {
            long atUs = (fromMs + lengthMs * (2 * i + 1) / (2 * TRIES)) * 1000;
            Bitmap frame = reader.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST);
            if (frame == null) continue;
            frame = shrink(frame, AddItemActivity.MAX_UPLOAD_SIDE);
            double score = sharpness(frame);
            if (score > bestScore) {
                best = frame;
                bestScore = score;
            }
        }
        return best;
    }

    private static Bitmap shrink(Bitmap picture, int maxSide) {
        int longSide = Math.max(picture.getWidth(), picture.getHeight());
        if (longSide <= maxSide) return picture;
        float scale = (float) maxSide / longSide;
        return Bitmap.createScaledBitmap(picture, Math.max(1, Math.round(picture.getWidth() * scale)),
                Math.max(1, Math.round(picture.getHeight() * scale)), true);
    }

    /** The variance of the Laplacian: a blurred picture has no sharp steps between neighbouring pixels. */
    private static double sharpness(Bitmap frame) {
        Bitmap small = shrink(frame, SHARPNESS_SIDE);
        int w = small.getWidth(), h = small.getHeight();
        int[] pixels = new int[w * h];
        small.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] grey = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i];
            grey[i] = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
        }
        double sum = 0, squares = 0;
        int n = 0;
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int i = y * w + x;
                int step = 4 * grey[i] - grey[i - 1] - grey[i + 1] - grey[i - w] - grey[i + w];
                sum += step;
                squares += (double) step * step;
                n++;
            }
        }
        return n == 0 ? 0 : squares / n - (sum / n) * (sum / n);
    }

    private static int[] look(Bitmap frame) {
        Bitmap small = Bitmap.createScaledBitmap(shrink(frame, SHARPNESS_SIDE), LOOK_SIDE, LOOK_SIDE, true);
        int[] pixels = new int[LOOK_SIDE * LOOK_SIDE];
        small.getPixels(pixels, 0, LOOK_SIDE, 0, 0, LOOK_SIDE, LOOK_SIDE);
        return pixels;
    }

    private static boolean seen(List<int[]> looks, int[] look) {
        for (int[] other : looks) {
            long difference = 0;
            for (int i = 0; i < look.length; i++) {
                difference += Math.abs(Color.red(look[i]) - Color.red(other[i]))
                        + Math.abs(Color.green(look[i]) - Color.green(other[i]))
                        + Math.abs(Color.blue(look[i]) - Color.blue(other[i]));
            }
            if (difference / (look.length * 3) < SAME_LOOK) return true;
        }
        return false;
    }
}
