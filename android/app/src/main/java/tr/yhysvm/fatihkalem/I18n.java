package tr.yhysvm.fatihkalem;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Basit arayüz çevirisi (i18n.py).
 *
 * Kaynak dil Türkçedir; {@code I18n.t("Türkçe metin")} seçili dile çevirir.
 * Dil ayarı "auto" ise sistem dili Türkçe değilse İngilizce kullanılır.
 */
public final class I18n {
    private I18n() {
    }

    private static volatile String lang = "tr";

    /** lang: "auto", "tr", "en" (null / "" = auto). */
    public static void setLanguage(String l) {
        if (l == null || l.isEmpty() || "auto".equals(l)) {
            String env = Locale.getDefault().getLanguage();
            if (env == null || env.isEmpty()) env = "tr";
            l = env.toLowerCase(Locale.ROOT).startsWith("tr") ? "tr" : "en";
        }
        lang = ("tr".equals(l) || "en".equals(l)) ? l : "tr";
    }

    public static String language() {
        return lang;
    }

    /** Python _(text). */
    public static String t(String text) {
        if ("tr".equals(lang)) return text;
        String e = EN.get(text);
        return e == null ? text : e;
    }

    /** Python _(text) % args (%s, %d biçimleri aynıdır). */
    public static String f(String text, Object... args) {
        return String.format(Locale.ROOT, t(text), args);
    }

    /** İngilizce tablo (Türkçe kaynak metin -> İngilizce). */
    public static final Map<String, String> EN = new HashMap<String, String>();

    private static void p(String tr, String en) {
        EN.put(tr, en);
    }

    static {
        p("Kapat", "Close");
        p("Vazgeç", "Cancel");
        p("Tamam", "OK");
        p("Kaydet", "Save");
        p("Aç", "Open");
        p("Evet", "Yes");
        p("Hayır", "No");
        p("Sil", "Delete");
        p("Ayarlar", "Settings");
        p("Varsayılan", "Default");
        p("Fatih Kalem - Ayarlar", "Fatih Kalem - Settings");
        p("Resim Dosyaları", "Image files");
        p("Arka Plan Sayfası Seç", "Choose background page");
        p("Görsel Seç", "Choose image");
        p("Seç", "Select");
        p("Metin", "Text");
        p("Lazer", "Laser");
        p("Kaybolan", "Fading");
        p("Kesikli", "Dashed");
        p("Noktalı", "Dotted");
        p("Oklu", "Arrow pen");
        p("Normal", "Normal");
        p("Cetvel", "Ruler");
        p("Gönye", "Set square");
        p("İletki", "Protractor");
        p("Pergel", "Compass");
        p("Spot", "Spotlight");
        p("Büyüteç", "Magnifier");
        p("Sayaç", "Timer");
        p("Kura", "Draw lots");
        p("Dolgu", "Fill");
        p("Ekran", "Screen");
        p("Temizle", "Clear");
        p("Tanıma", "Recognize");
        p("PNG", "PNG");
        p("PDF", "PDF");
        p("Ders kaydet", "Save lesson");
        p("Ders aç", "Open lesson");
        p("Paylaş", "Share");
        p("Yeni sayfa", "New page");
        p("Sayfa sil", "Delete page");
        p("Önceki", "Previous");
        p("Sonraki", "Next");
        p("Son renkler", "Recent colours");
        p("Renk kaydet", "Save colour");
        p("Sayfa %d / %d", "Page %d / %d");
        p("Tüm çizimler silinsin mi?", "Delete all drawings?");
        p("Bu sayfadaki her şey silinir. Geri al ile geri getirebilirsiniz.",
                "Everything on this page will be deleted. You can bring it back with Undo.");
        p("Bu sayfa silinsin mi?", "Delete this page?");
        p("Metin yazın", "Type text");
        p("Yazı boyutu", "Text size");
        p("Ekle", "Add");
        p("Çizimleri resim olarak kaydet", "Save drawing as image");
        p("Tüm sayfaları PDF olarak kaydet", "Save all pages as PDF");
        p("Dersi kaydet", "Save lesson");
        p("Ders aç", "Open lesson");
        p("Fatih Kalem dersi", "Fatih Kalem lesson");
        p("Kaydedildi: %s", "Saved: %s");
        p("Kaydedilemedi: %s", "Could not save: %s");
        p("Açılamadı: %s", "Could not open: %s");
        p("Otomatik kayıt yapılamadı: %s", "Autosave failed: %s");
        p("Tahtadaki kaydedilmemiş çizimler kapanacak. Devam edilsin mi?",
                "Unsaved drawings on the board will be closed. Continue?");
        p("Ekran görüntüsü alınamadı. Wayland oturumunda ekran yakalama desteklenmiyor olabilir.",
                "Could not take a screenshot. Screen capture may not be supported in a Wayland session.");
        p("Paylaşım başlatılamadı.", "Could not start sharing.");
        p("Bağlantı açılamadı: %s", "Could not open link: %s");
        p("Telefonunuzla QR kodu okutun", "Scan the QR code with your phone");
        p("Aynı ağdaki cihazlar bu adresten indirebilir:",
                "Devices on the same network can download from:");
        p("Ağ bağlantısı bulunamadı.", "No network connection found.");
        p("Paylaşımı durdur", "Stop sharing");
        p("Sayaç", "Timer");
        p("Kronometre", "Stopwatch");
        p("Başlat", "Start");
        p("Durdur", "Pause");
        p("Sıfırla", "Reset");
        p("Süre doldu!", "Time is up!");
        p("Kura çek", "Draw lots");
        p("Öğrenci listesi (her satıra bir isim)", "Student list (one name per line)");
        p("ya da numara aralığı", "or number range");
        p("Seçilen", "Selected");
        p("Seçilenleri tekrar seçme", "Do not pick the same one again");
        p("Çek", "Draw");
        p("Yeni bir sürüm var: %s", "A new version is available: %s");
        p("İndirme sayfasını aç", "Open download page");
        p("Otomatik kayıt", "Autosave");
        p("Başlangıç Kalemi", "Starting Pen");
        p("Başlangıç Konumu", "Starting Position");
        p("Sık Kullanılanlar", "Favourites");
        p("Hızlı Erişim", "Quick Access");
        p("Kapatma Onayı", "Close Confirmation");
        p("Otomatik Başlatma", "Autostart");
        p("Görünüm", "Appearance");
        p("Gelişmiş", "Advanced");
        p("Hakkında", "About");
        p("Program açıldığında kullanılacak kalem", "Pen used when the program starts");
        p("Kalem tipi : %s\nBoyut : %d\nRenk :", "Pen type : %s\nSize : %d\nColour :");
        p("Geçerli Kalemi Kaydet", "Save Current Pen");
        p("Program açıldığında menünün duracağı yer",
                "Where the menu appears at startup");
        p("Geçerli Konumu Kaydet", "Save Current Position");
        p("Sık kullandığınız komutları ana menüye eklemek için üzerine uzun basın (farede sağ tıklayın). Komutu ana menüden kaldırmak için üzerine uzun basın.",
                "Long-press a command (right-click with a mouse) to add it to the main menu. Long-press it in the main menu to remove it.");
        p("Yukarı", "Up");
        p("Aşağı", "Down");
        p("Kaldır", "Remove");
        p("Geçerli Sıralamayı Kaydet", "Save Current Order");
        p("Kısa çekince programı yanıma getir.",
                "Bring the menu to me on a short drag.");
        p("Çift parmakla çekince hızlı erişim menüsünü aç.",
                "Open the quick access menu with a two-finger drag.");
        p("Ekran alt kenarlarında çağırma oklarını göster.",
                "Show call arrows at the bottom screen corners.");
        p("Fare ile: sağ tuşa basılı tutup sola (kırmızı), sağa (mavi), yukarı (siyah) ya da aşağı (silgi) çekin.",
                "With a mouse: hold the right button and drag left (red), right (blue), up (black) or down (eraser).");
        p("Programı kapatırken onay iste.", "Ask for confirmation when closing.");
        p("Sistem açılışında otomatik başlat", "Start automatically at login");
        p("Sistem açılışında ön yükleme yap. (Faz 1 tahtaları için önerilir.)",
                "Preload at login. (Recommended for older boards.)");
        p("Ön yükleme, program dosyalarını açılışta belleğe alıp hemen kapanır; böylece kalem ilk açılışta daha hızlı gelir.",
                "Preloading loads the program files into memory at login and exits, so the pen opens faster later.");
        p("Dil", "Language");
        p("Otomatik", "Automatic");
        p("Menü boyutu", "Menu size");
        p("Otomatik (şu an %%%d)", "Automatic (now %%%d)");
        p("Alt menüler", "Submenus");
        p("Otomatik (yer varsa sağda)", "Automatic (right if there is room)");
        p("Her zaman solda (sol el)", "Always on the left (left-handed)");
        p("Her zaman sağda", "Always on the right");
        p("Renk körlüğüne uygun renkler", "Colour-blind friendly colours");
        p("El yazısını yumuşat", "Smooth handwriting");
        p("Elle çizilen şekilleri düzelt (şekil tanıma)",
                "Straighten hand-drawn shapes (shape recognition)");
        p("Ekran", "Screen");
        p("Birincil ekran", "Primary screen");
        p("Tüm ekranlar", "All screens");
        p("Ekran %d", "Screen %d");
        p("Ekran değişikliği programı yeniden başlatınca uygulanır.",
                "The screen change applies after restarting the program.");
        p("Güncellemeleri denetle", "Check for updates");
        p("Dersi her dakika otomatik kaydet", "Autosave the lesson every minute");
        p("Ayarları dışa aktar", "Export settings");
        p("Ayarları içe aktar", "Import settings");
        p("Hata raporu oluştur", "Create bug report");
        p("Ayarlar içe aktarıldı. Bazı ayarlar yeniden başlatınca uygulanır.",
                "Settings imported. Some settings apply after a restart.");
        p("Hata raporu kaydedildi:\n%s\n\nGitHub'da yeni bir kayıt açılıyor; dosyayı oraya ekleyin.",
                "Bug report saved:\n%s\n\nA new GitHub issue is opening; please attach the file.");
        p("Geliştiren: %s (%s)", "Developer: %s (%s)");
        p("Proje sayfası (GitHub)", "Project page (GitHub)");
        p("Yeni sürümler", "Releases");
        p("Hata bildir", "Report a bug");

        // Android'e özgü metinler
        p("Diğer...", "Other...");
        p("Ekran kalemi açık", "Screen pen is on");
        p("Göster", "Show");
        p("İzin ver", "Allow");
        p("Ayarlar açılamadı", "Could not open settings");
        p("Dosya seçici bulunamadı", "No file picker found");
        p("Dosya açılamadı: %s", "Could not open file: %s");
        p("Açılışta başlat", "Start at boot");
        p("Ekranın üzerinde çizim izni yok.", "No permission to draw over the screen.");
        p("Ayar dosyasını bu adla bu klasöre koyup yeniden deneyin.",
                "Put the settings file at this path and try again.");
        p("Fatih Kalem, diğer uygulamaların ve ekranın üzerinde çizim "
                        + "yapabilmek için \"Diğer uygulamaların üzerinde göster\" iznine ihtiyaç duyar.\n\n"
                        + "Aşağıdaki düğmeye dokunup açılan ekranda Fatih Kalem için izni açın, "
                        + "sonra geri dönün.",
                "Fatih Kalem needs the \"Display over other apps\" permission to draw over "
                        + "the screen and other apps.\n\n"
                        + "Tap the button below, allow Fatih Kalem on the screen that opens, "
                        + "then come back.");
        p("Ekran görüntüsü almak için Android 5.0 ya da üstü gerekir.",
                "Taking a screenshot requires Android 5.0 or later.");
        p("Ekran görüntüsü alınamadı.", "Could not take a screenshot.");
        p("Bu dosyayı açabilecek bir uygulama bulunamadı.", "No app found that can open this file.");
        p("\"%s\" zaten var. Üzerine yazılsın mı?", "\"%s\" already exists. Overwrite it?");
        p("Bu sürümü atla", "Skip this version");
        p("Sayaç süresi", "Timer duration");
        p("dk", "min");
        p("sn", "s");
    }
}
