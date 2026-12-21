# Değişiklik Günlüğü

## 2.4.0 — 2026-12-22

### Yeni: akıllı tahtalarda büyük menü
- Menü boyutu artık **Otomatik**: 4K ya da yüksek çözünürlüklü ekranlarda ve 45 inç ve
  üzeri tahtalarda ana menü ve alt menüler kendiliğinden büyük açılır.
- Elle seçim için daha fazla adım: %100, %125, %150, %175, %200, %250, %300.
  Seçilen boyut anında uygulanır; menü ekrandan taşmaz.
- **Windows** sürümüne de menü boyutu geldi: Ayarlar → Hızlı Erişim → Menü boyutu.
- Pardus: Ayarlar → Görünüm → Menü boyutu. Android: Ayarlar → Görünüm → Menü boyutu.
- Önceki sürümlerde menü boyutunu elle değiştirenlerin seçimi korunur; değiştirmeyenler
  otomatiğe geçer. Okul yöneticileri `/etc/fatih-kalem/ayarlar.json` içinde
  `"MenuSize"` ile tüm kullanıcılar için boyut belirleyebilir.

Öneri için teşekkürler: [#1](https://github.com/YahyaSvm/Fatih-Kalem-Source/issues/1).

## 2.3.0 — 2026-12-16

### Yeni: Android sürümü
- Fatih Kalem artık Android'de: tek `.apk`, Android 4.0'dan en yeni sürüme kadar.
  Ekranda açık her uygulamanın üzerine yazılır.
- Menü, simgeler ve dokunma noktaları Pardus ve Windows sürümleriyle aynı.
- Araçlar menüsünün tamamı: kalem çeşitleri, şekil tanıma, seçme, metin, lazer,
  kaybolan kalem, dolgu, cetvel, gönye, iletki, pergel, spot ışığı, büyüteç, sayaç,
  kura, sayfalar, PNG / PDF, ders kaydetme ve QR ile paylaşma.
- `.fkalem` ders dosyaları Pardus ile ortak.
- Yoğun ekranlarda menü ve ölçme araçları tahtadaki boyutlarıyla görünür.

### Düzeltme (Pardus / Linux)
- Ekran boyutu değiştiğinde sayfa şablonlarının yalnızca ilki yeniden üretiliyordu.

## 2.2.0 — 2026-12-16

### Yeni görünüm
- Tüm menü simgeleri yenilendi: sade çizgi simgeler, tek vurgu rengi, yüksek çözünürlüklü
  ekranlarda net görünüm. Menülerin yerleşimi ve dokunma noktaları değişmedi.
- Yeni logo ve açılış ekranı.

### Düzeltme (Pardus / Linux)
- Bir düğmeyi basılı tuttuktan sonra (ör. son favoriyi silince) ana menü düğmelerinin
  tepki vermemesi düzeltildi.
- Otomatik kayıt: her ders kendi dosyasına yazılıyor; aynı dakikada başlayan yeni ders
  eskisinin üzerine yazmıyor, 30 ders saklanıyor. Kayıt hatası artık bir kez bildiriliyor.
  Kayıt arka planda yapıldığından çizim takılmıyor.
- Ders açarken tahtadaki çizimler kaybolmuyor (önce kaydediliyor; otomatik kayıt
  kapalıysa onay soruluyor).
- Bozuk ya da hazırlanmış `.fkalem` dosyaları açılışta doğrulanıyor; boyut sınırları ve
  güvenli görsel çıkarma eklendi.
- Araçlar paneli ekranın sağ kenarına yakınken artık ekran dışına taşmıyor.
- İki parmak jesti sırasında ilk parmak kalkınca yarım kalan sürükleme/seçim sıfırlanıyor.
- Yeniden seçilen kütüphane görselinde Geri Al görseli yok etmiyor.
- Kesikli çizgi uç noktaya kadar çiziliyor; çok kısa çizgiler kaybolmuyor.
- Aynı saniyede alınan ekran görüntüleri birbirinin üzerine yazmıyor; Wayland'de
  yakalama başarısızsa siyah sayfa yerine uyarı gösteriliyor.
- Sayfa şablonları açılışı yavaşlatmıyor; kullanıcının değiştirdiği şablonların
  üzerine yazılmıyor.
- Dolma kalem çizimi ~30 kat, silgi belirgin biçimde hızlandı; görsel önbelleği sınırlandı.

### Düzeltme (Windows)
- Beklenmeyen bir hata artık programı kapatıp çizimleri silmiyor; hata günlüğe yazılıyor.
- Ayarlar (favoriler, kalem, renk) yeni sürüme geçince sıfırlanmıyor.
- Sürüm numarası tek yerden geliyor; Hakkında doğru sürümü gösteriyor.
- Güncelleme denetimi: yöneticiler kapatabiliyor (`HKLM\SOFTWARE\Policies\Fatih Kalem`,
  `DisableUpdateCheck=1`), okul ağında başarısız olunca her açılışta yeniden denemiyor.
- Bozuk arka plan sayfası Geri Al'ı bozmuyor ve dosyayı kilitli tutmuyor.
- Kurulum: "tüm kullanıcılar" kurulumunda otomatik başlatma her hesapta çalışıyor;
  kaldırınca ayarlar ve otomatik başlatma kaydı temizleniyor.

## 2.1.1 — 2026-10-06

### Düzeltme (yalnızca Pardus / Linux; Windows'ta davranış değişmedi)
- El moduna geçerken temizlenen çizimler artık kaybolmuyor: kalemi yeniden açıp
  **Silgi → Geri Al**'a basınca tüm sayfalarıyla geri geliyor (**Yinele** ile tekrar
  temizlenir). Ders ayrıca otomatik olarak diske de kaydediliyor.

## 2.1.0 — 2026-10-06

### Yeni: Araçlar menüsü (Pardus / Linux)
Ana menüde şekillerin altına **Araçlar** düğmesi eklendi. İçindekiler:

- **Kalem çeşitleri:** normal, kesikli, noktalı ve oklu kalem
- **Şekil tanıma:** elle çizilen çizgi, daire, üçgen ve dikdörtgen düzgün şekle dönüşür
- **Seç:** çizimleri kementle seçip taşıma, büyütme, kopyalama ve silme
- **Metin:** ekrana yazı ekleme ve düzenleme (Ctrl+Enter ile ekle)
- **Lazer işaretçi** ve birkaç saniyede kendiliğinden silinen **kaybolan kalem**
- **Dolgu:** kapalı şekillerin içini boyama
- **Cetvel, gönye, iletki ve pergel:** kalem cetvelin kenarına yapışır, düz çizgi çekilir;
  pergelle yay ve çember çizilir
- **Spot ışığı, büyüteç, sayaç / kronometre ve kura çekme**
- **Ekran görüntüsünü sayfa yapma** ve üzerine yazma
- **Çok sayfalı tahta:** yeni sayfa, sayfalar arası geçiş, sayfa silme
- **Kaydetme:** PNG, tüm sayfaları tek PDF, ders dosyası (`.fkalem`) kaydetme ve açma;
  ders dosyasına çift tıklayınca açılır
- **Paylaş:** dersi PDF olarak aynı ağdaki telefonlara QR kodla gönderme
- **Son renkler** ve kendi renk paletiniz
- **Tümünü temizle** (onaylı, geri alınabilir)

### Yeni: Şablonlar
Dört çizgili defter (ilkokul), müzik portesi, koordinat düzlemi, sayı doğrusu ve
izometrik kâğıt.

### Yeni: Ayarlar
- **Görünüm:** dil (Türkçe / English), menü boyutu (%100–%200), alt menülerin yönü
  (sol el kullanımı), ekran seçimi (çoklu ekran), renk körlüğüne uygun renkler
- **Gelişmiş:** el yazısını yumuşatma, şekil tanıma, dakikada bir otomatik kayıt,
  güncelleme denetimi, ayarları dışa / içe aktarma, tek tıkla hata raporu

### Pardus / ETAP
- El moduna dönerken ve tahta kapatılırken ders otomatik kaydedilir
  (Araçlar → Ders aç ile geri gelir)
- Okul yöneticileri için ortak ayar dosyası: `/etc/fatih-kalem/ayarlar.json`
- ETAP ekran klavyesiyle uyum için erişilebilirlik köprüsü açık bırakıldı
- Yeni sürüm çıkınca bildirim

### Windows
- Kurulum sihirbazı (yönetici yetkisi gerekmez; isteğe bağlı masaüstü kısayolu ve açılışta başlatma)
- Yeni sürüm bildirimi
- Ekran başına yüksek DPI desteği (4K tahta, farklı ölçekli ikinci ekran)

### Altyapı
- 94 otomatik test; arayüz testleri GitHub'da sanal ekranda çalışır
- Çok uzun çizgiler parçalanarak çizim ve silgi hızlandırıldı

## 2.0.0 — 2026-10-06

### Yeni
- Pardus / Linux sürümü (Python 3 + GTK3): Pardus ETAP 23, Pardus 23/25
  (GNOME, XFCE), Debian ve Ubuntu desteği; `.deb` paketi.
- Wayland oturumlarında otomatik XWayland kullanımı.
- Saydamlık (bileşikleştirici) olmayan masaüstlerinde ekran görüntüsü kipi.
- İki parmak jestleri ve kısa çekince menüyü yanına getirme.
- Kalem basıncı ve kalemin silgi ucu desteği.
- HiDPI / 4K tahta desteği.
- Yeni arka plan sayfaları: beyaz, çizgili, kareli, milimetrik, noktalı,
  yeşil tahta, siyah tahta.
- Ana menünün en altında "By YhySvm" imzası.
- Ayarlar → Hakkında: geliştirici bilgisi ve GitHub bağlantıları.

### Düzeltmeler (Windows)
- Geri al / yinele, perde, kütüphane ve silgi geçmişinin bozulması
  giderildi (dizi boyutlandırmaları kayboluyordu).
- "Otomatik başlat" kapatıldığında program açılışta başlamaya devam
  ediyordu; düzeltildi.
- Otomatik başlatma kaydı boşluk içeren yollarda tırnaklı yazılıyor;
  kayıt defteri anahtarı yoksa program çökmüyor.
- Çökme durumunda kullanıcıya anlaşılır mesaj gösterilip
  `%LOCALAPPDATA%\Fatih Kalem\hata.log` dosyasına günlük yazılıyor.
