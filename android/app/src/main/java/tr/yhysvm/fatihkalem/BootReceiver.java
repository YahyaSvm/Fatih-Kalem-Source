package tr.yhysvm.fatihkalem;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Açılışta başlat (AutoStart ayarı); izin yoksa hiçbir şey yapmaz. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        try {
            Settings s = Settings.create(context);
            if (s.getBool("AutoStart") && Diagnostics.canDrawOverlays(context)) {
                MainActivity.startKalem(context);
            }
        } catch (RuntimeException e) {
            Log.e("FatihKalem", "Açılışta başlatılamadı", e);
        }
    }
}
