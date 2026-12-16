package tr.yhysvm.fatihkalem;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.util.Log;

/**
 * Ekran yakalama iznini (MediaProjection, API 21+) isteyen görünmez etkinlik:
 * kaplama servisinden startActivityForResult yapılamaz. Sonuç geri çağrıyla
 * döner (vazgeçilirse data null).
 */
@TargetApi(21)
public final class ScreenCaptureActivity extends Activity {
    public interface Callback {
        void onResult(int resultCode, Intent data);
    }

    private static Callback pending;

    public static void request(Context ctx, Callback cb) {
        Callback old = pending;
        pending = cb;
        if (old != null) old.onResult(RESULT_CANCELED, null);
        Intent i = new Intent(ctx, ScreenCaptureActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        try {
            ctx.startActivity(i);
        } catch (RuntimeException e) {
            Log.e(Kalem.TAG, "Ekran yakalama etkinliği açılamadı", e);
            finishWith(RESULT_CANCELED, null);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(
                Context.MEDIA_PROJECTION_SERVICE);
        try {
            startActivityForResult(mpm.createScreenCaptureIntent(), 1);
        } catch (ActivityNotFoundException e) {
            Log.e(Kalem.TAG, "Ekran yakalama izni istenemedi", e);
            finishWith(RESULT_CANCELED, null);
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        finishWith(resultCode, resultCode == RESULT_OK ? data : null);
        finish();
        overridePendingTransition(0, 0);
    }

    private static void finishWith(int resultCode, Intent data) {
        Callback cb = pending;
        pending = null;
        if (cb != null) cb.onResult(resultCode, data);
    }
}
