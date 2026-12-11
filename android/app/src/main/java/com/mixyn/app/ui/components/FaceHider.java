package com.mixyn.app.ui.components;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Covers the faces in a photo of clothes with a coarse mosaic, on the phone: the photo goes on to the
 * server and to the AI that finds the pieces, and neither needs to know who is wearing them. Only the
 * face itself is covered, so a hat, a scarf or a collar stays in the picture.
 */
final class FaceHider {

    /** A face this wide, as a share of the photo's width, is still looked for: a full-length mirror shot. */
    private static final float SMALLEST_FACE = 0.05f;
    /** How many blocks are left across a face: too few to recognize anyone. */
    private static final int BLOCKS = 5;

    private FaceHider() {
    }

    /** Paints over the faces of a mutable bitmap. Slow: call it off the main thread. */
    static void hide(Bitmap photo) throws ExecutionException, InterruptedException {
        FaceDetector detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setMinFaceSize(SMALLEST_FACE)
                .build());
        try {
            List<Face> faces = Tasks.await(detector.process(InputImage.fromBitmap(photo, 0)));
            Canvas canvas = new Canvas(photo);
            for (Face face : faces) cover(canvas, photo, face.getBoundingBox());
        } finally {
            detector.close();
        }
    }

    private static void cover(Canvas canvas, Bitmap photo, Rect face) {
        Rect area = new Rect(face);
        area.inset(-face.width() / 20, -face.height() / 20);
        if (!area.intersect(0, 0, photo.getWidth(), photo.getHeight())) return;
        Bitmap cut = Bitmap.createBitmap(photo, area.left, area.top, area.width(), area.height());
        // Halving step by step averages every pixel; one big jump would only sample a few of them.
        Bitmap small = cut;
        while (small.getWidth() > BLOCKS * 2) {
            small = Bitmap.createScaledBitmap(small, small.getWidth() / 2, Math.max(1, small.getHeight() / 2), true);
        }
        small = Bitmap.createScaledBitmap(small, BLOCKS,
                Math.max(1, Math.round((float) BLOCKS * area.height() / area.width())), true);
        BitmapShader mosaic = new BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix stretch = new Matrix();
        stretch.setScale((float) area.width() / small.getWidth(), (float) area.height() / small.getHeight());
        stretch.postTranslate(area.left, area.top);
        mosaic.setLocalMatrix(stretch);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(mosaic);
        canvas.drawOval(new RectF(area), paint);
    }
}
