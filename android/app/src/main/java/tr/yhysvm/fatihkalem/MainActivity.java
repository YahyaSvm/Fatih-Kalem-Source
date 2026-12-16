package tr.yhysvm.fatihkalem;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Başlatıcı: ekran üzerinde çizim iznini denetler, KalemService'i başlatır ve
 * kapanır. İzin yoksa Türkçe açıklama ve izin düğmesi gösterir.
 */
public final class MainActivity extends Activity {
    private static final String NOTIF_ASKED = "bildirim_izni_soruldu";
    private boolean waitingForPermission = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Settings s = Settings.create(this);
        I18n.setLanguage(s.getString("Language"));
        // Android 13+: bildirim izni (verilmese de kalem çalışır)
        SharedPreferences prefs = getSharedPreferences("kalem", Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean(NOTIF_ASKED, false)
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean(NOTIF_ASKED, true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
            return;
        }
        proceed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        proceed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForPermission && Diagnostics.canDrawOverlays(this)) {
            waitingForPermission = false;
            startKalem();
        }
    }

    private void proceed() {
        if (Diagnostics.canDrawOverlays(this)) {
            startKalem();
        } else {
            showExplanation();
        }
    }

    private void startKalem() {
        startKalem(this);
        finish();
    }

    /** Servisi (ön planda) başlatır. */
    static void startKalem(Context ctx) {
        Intent i = new Intent(ctx, KalemService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    private void showExplanation() {
        waitingForPermission = true;
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 24,
                getResources().getDisplayMetrics());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("Fatih Kalem");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setGravity(Gravity.CENTER);
        TextView text = new TextView(this);
        text.setText(I18n.t("Fatih Kalem, diğer uygulamaların ve ekranın üzerinde çizim "
                + "yapabilmek için \"Diğer uygulamaların üzerinde göster\" iznine ihtiyaç duyar.\n\n"
                + "Aşağıdaki düğmeye dokunup açılan ekranda Fatih Kalem için izni açın, "
                + "sonra geri dönün."));
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, pad, 0, pad);
        Button btn = new Button(this);
        btn.setText(I18n.t("İzin ver"));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openOverlaySettings();
            }
        });
        Button close = new Button(this);
        close.setText(I18n.t("Kapat"));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        box.addView(title);
        box.addView(text);
        box.addView(btn);
        box.addView(close);
        setContentView(box);
    }

    private void openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION",
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (RuntimeException ignored) {
            }
            try {
                startActivity(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION"));
            } catch (RuntimeException ignored) {
            }
        }
    }
}
