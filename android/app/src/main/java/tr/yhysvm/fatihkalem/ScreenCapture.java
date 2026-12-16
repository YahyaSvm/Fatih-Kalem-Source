package tr.yhysvm.fatihkalem;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;

import java.nio.ByteBuffer;

/**
 * Tek karelik ekran görüntüsü (MediaProjection + ImageReader, API 21+).
 * Sonuç (tam ekran, ARGB) ana iş parçacığında döner; alınamazsa null.
 */
@TargetApi(21)
final class ScreenCapture {
    private ScreenCapture() {
    }

    interface Done {
        void onBitmap(Bitmap full);
    }

    /** İzin penceresi kapanırken görüntüye girmesin diye beklenen süre. */
    static final long SETTLE_MS = 450;
    static final long TIMEOUT_MS = 3000;

    static void capture(Context ctx, int resultCode, Intent data, final Handler h, final Done done) {
        final MediaProjection mp;
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) ctx.getSystemService(
                    Context.MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(resultCode, data);
        } catch (RuntimeException e) {
            Log.e(Kalem.TAG, "MediaProjection alınamadı", e);
            done.onBitmap(null);
            return;
        }
        if (mp == null) {
            done.onBitmap(null);
            return;
        }
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(dm);
        final int w = dm.widthPixels, hgt = dm.heightPixels;
        final ImageReader reader;
        final VirtualDisplay vd;
        try {
            // Android 14: sanal ekrandan önce geri çağrı kaydı zorunlu
            mp.registerCallback(new MediaProjection.Callback() {
            }, h);
            reader = ImageReader.newInstance(w, hgt, PixelFormat.RGBA_8888, 2);
            vd = mp.createVirtualDisplay("fatih-kalem", w, hgt, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, h);
        } catch (RuntimeException e) {
            Log.e(Kalem.TAG, "Sanal ekran açılamadı", e);
            try {
                mp.stop();
            } catch (RuntimeException ignored) {
            }
            done.onBitmap(null);
            return;
        }
        final long t0 = SystemClock.uptimeMillis();
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                Bitmap out = null;
                boolean finished = false;
                Image img = null;
                try {
                    img = reader.acquireLatestImage();
                    if (img != null) {
                        out = toBitmap(img, w, hgt);
                        finished = true;
                    }
                } catch (RuntimeException e) {
                    Log.e(Kalem.TAG, "Ekran görüntüsü okunamadı", e);
                    finished = true;
                } finally {
                    if (img != null) img.close();
                }
                if (!finished && SystemClock.uptimeMillis() - t0 < TIMEOUT_MS) {
                    h.postDelayed(this, 60);
                    return;
                }
                try {
                    vd.release();
                    reader.close();
                    mp.stop();
                } catch (RuntimeException ignored) {
                }
                done.onBitmap(out);
            }
        }, SETTLE_MS);
    }

    private static Bitmap toBitmap(Image img, int w, int h) {
        Image.Plane plane = img.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int pixelStride = plane.getPixelStride();
        int rowStride = plane.getRowStride();
        int bw = rowStride / pixelStride;
        Bitmap b = Bitmap.createBitmap(bw, h, Bitmap.Config.ARGB_8888);
        b.copyPixelsFromBuffer(buf);
        if (bw == w) return b;
        Bitmap c = Bitmap.createBitmap(b, 0, 0, w, h);
        if (c != b) b.recycle();
        return c;
    }
}
