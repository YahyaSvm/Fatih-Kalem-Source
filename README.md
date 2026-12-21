<div align="center">

<img src="linux/data/icons/256.png" width="110" alt="Fatih Kalem logosu">

# Fatih Kalem 2.4

### Etkileşimli tahtalar için ekran kalemi

Ekranda ne açıksa (e-kitap, sunum, video, tarayıcı) üzerine yazın, çizin, vurgulayın.
**Pardus ETAP**, **Windows** ve **Android** kullanan etkileşimli tahtalar için geliştirildi.

[![Son sürüm](https://img.shields.io/github/v/release/YahyaSvm/Fatih-Kalem-Source?label=son%20s%C3%BCr%C3%BCm&color=f05a28)](https://github.com/YahyaSvm/Fatih-Kalem-Source/releases/latest)
[![Derleme](https://github.com/YahyaSvm/Fatih-Kalem-Source/actions/workflows/release.yml/badge.svg)](https://github.com/YahyaSvm/Fatih-Kalem-Source/actions/workflows/release.yml)
[![İndirmeler](https://img.shields.io/github/downloads/YahyaSvm/Fatih-Kalem-Source/total?label=indirme&color=1e90ff)](https://github.com/YahyaSvm/Fatih-Kalem-Source/releases)
[![Pardus](https://img.shields.io/badge/Pardus-ETAP%20%C2%B7%2023%20%C2%B7%2025-1f8dd6)](#platform-desteği)
[![Windows](https://img.shields.io/badge/Windows-7%20%C2%B7%2010%20%C2%B7%2011-0078d4)](#platform-desteği)
[![Android](https://img.shields.io/badge/Android-4.0%2B-3ddc84)](#android)

**[⬇ İndir](https://github.com/YahyaSvm/Fatih-Kalem-Source/releases/latest)** &nbsp;·&nbsp;
[Kurulum](#kurulum) &nbsp;·&nbsp;
[Kullanım](#kullanım) &nbsp;·&nbsp;
[Pardus Rehberi](linux/README.md) &nbsp;·&nbsp;
[Hata Bildir](https://github.com/YahyaSvm/Fatih-Kalem-Source/issues/new)

<br>

<img src="docs/images/simgeler.png" width="860" alt="Fatih Kalem 2.2 menüleri ve Araçlar simgeleri">

</div>

<br>

## İçindekiler

- [Son sürümlerde neler var?](#son-sürümlerde-neler-var)
- [Neden Fatih Kalem 2?](#neden-fatih-kalem-2)
- [Özellikler](#özellikler)
- [Platform desteği](#platform-desteği)
- [Kurulum](#kurulum)
- [Kullanım](#kullanım)
- [Sık sorulan sorular](#sık-sorulan-sorular)
- [Okul BT yöneticileri için](#okul-bt-yöneticileri-için)
- [Kaynaktan derleme](#kaynaktan-derleme)
- [Proje yapısı](#proje-yapısı)
- [Yol haritası](#yol-haritası)
- [Katkıda bulunma](#katkıda-bulunma)
- [Haklar ve teşekkür](#haklar-ve-teşekkür)

---

## Son sürümlerde neler var?

**2.4: akıllı tahtalarda büyük menü.** Menü boyutu artık otomatik: 4K ve büyük
(45 inç ve üzeri) tahtalarda menü kendiliğinden büyük açılır. İsteyen %100 ile %300
arasında elle seçebilir: Pardus ve Android'de **Ayarlar → Görünüm → Menü boyutu**,
Windows'ta **Ayarlar → Hızlı Erişim → Menü boyutu**.

**2.3: Android sürümü.** Fatih Kalem artık Android tahtalarda ve tabletlerde de çalışıyor:
tek paket, Android 4.0'dan en yeni sürüme kadar, Araçlar menüsü dahil. Menü ve ders
dosyaları Pardus sürümüyle ortak. Ayrıntılar: [Android](#android).

**2.2: yeni görünüm ve hız.**

**Yeni görünüm.** Bütün menü simgeleri baştan çizildi: sade çizgi simgeler, tek bir
turuncu vurgu rengi, 4K ekranlarda da keskin görünüm. Menülerin yerleşimi ve dokunma
noktaları **hiç değişmedi**; öğretmenlerin alışkanlıkları aynen geçerli.

**Daha hızlı.** Dolma kalemle yazmak yaklaşık 30 kat, silgi yaklaşık 8 kat hızlandı.
Otomatik kayıt artık arka planda yapılıyor, yazarken takılma olmuyor. Eski (Faz-1)
tahtalarda menü sürüklemek akıcılaştı.

**Daha güvenilir.**
- Bir düğmeyi basılı tuttuktan sonra ana menünün tepki vermemesi düzeltildi.
- Otomatik kayıt her dersi ayrı dosyaya yazar; yeni ders eskisinin üzerine yazmaz.
- Başka bir ders açarken tahtadaki çizimler kaybolmaz.
- Windows'ta beklenmeyen bir hata programı kapatmaz, çizimler yerinde kalır.
- Windows'ta ayarlar (sık kullanılanlar, kalem, renk) güncellemeden sonra korunur.

Tüm değişiklikler için [Değişiklik Günlüğü](CHANGELOG.md)'ne bakın.

## Neden Fatih Kalem 2?

Okullardaki etkileşimli tahtalar artık büyük ölçüde **Pardus ETAP** ile çalışıyor,
ama öğretmenlerin alıştığı Fatih Kalem yalnızca Windows'ta vardı. Fatih Kalem 2 bu
boşluğu kapatıyor ve tahtaya yeni ders araçları getiriyor:

- **Aynı arayüz, iki sistemde.** Menü, renkler ve dokunma noktaları Windows'ta da
  Pardus'ta da aynı; yeniden öğrenilecek bir şey yok.
- **Ek kurulum gerekmez.** Pardus sürümü sistemde hazır gelen Python 3 ve GTK3 ile
  çalışır; internet olmadan tek paketle kurulur.
- **Tahta için tasarlandı.** İki parmak jestleri, kalem basıncı, silgi ucu, büyük
  dokunma alanları ve 4K ekran desteği.
- **Ders kaybolmaz.** Çok sayfalı tahta, otomatik kayıt, PDF ve ders dosyası olarak
  kaydetme.

## Özellikler

<table>
<tr>
<td width="50%" valign="top">

#### ✏️ Yazma ve çizme
- **3 kalem tipi:** keçeli, dolma, fosforlu
- **6 hazır renk** ve **24 renklik kartela**
- **6 kalınlık**, basınca duyarlı kalem desteği
- Fosforlu kalem yazının **altında** kalır, üst üste geçince koyulaşmaz

#### 📐 Şekiller
- Çizgi, kesikli çizgi, ok
- Dikdörtgen, elips, üçgen

#### 🧽 Silgi ve geçmiş
- **4 boyutta silgi**; çizginin yalnızca değdiği kısmını siler
- Kalemin **silgi ucu** otomatik olarak silgi olur
- Çok adımlı **geri al / yinele**

</td>
<td width="50%" valign="top">

#### 🖐️ Tahta deneyimi
- **İki parmak jestleri:** çekilen yöne göre renk ya da silgi
- **Kısa çekiş:** menü parmağınızın yanına gelir
- **El modu:** menü küçülür, masaüstü normal kullanılır
- **Kalemsiz mod:** çizimler kalır, dokunuşlar alttaki uygulamaya geçer
- Sürüklenip fırlatılabilen menü, ekran kenarında **çağırma okları**

#### 🎓 Ders araçları
- **Perde:** ekranın yalnızca seçilen kısmını gösterir
- **Görsel kütüphanesi:** taşı, büyüt, döndür
- **Arka plan sayfaları:** beyaz, çizgili, kareli, milimetrik,
  noktalı, yeşil tahta, siyah tahta
- **Sık kullanılanlar:** en çok kullandığınız 20 komut ana menüde

</td>
</tr>
</table>

#### 🧰 Araçlar menüsü (Pardus / Linux)

| | |
|---|---|
| **Kalem çeşitleri** | Normal, kesikli, noktalı ve oklu kalem · el yazısını yumuşatma |
| **Şekil tanıma** | Elle çizilen çizgi, daire, üçgen ve dikdörtgen düzgün şekle dönüşür |
| **Seç ve düzenle** | Kementle seç; taşı, büyüt, kopyala, sil |
| **Metin** | Ekrana yazı ekleme ve düzenleme |
| **Lazer ve kaybolan kalem** | Anlatırken iz bırakmadan gösterme |
| **Dolgu** | Kapalı şekillerin içini boyama |
| **Ölçme araçları** | Cetvel, gönye, iletki, pergel; kalem cetvelin kenarına yapışır |
| **Sınıf araçları** | Spot ışığı, büyüteç, sayaç / kronometre, kura çekme |
| **Sayfalar** | Çok sayfalı tahta; ekran görüntüsünü sayfa yapıp üzerine yazma |
| **Kaydet ve paylaş** | PNG, çok sayfalı PDF, `.fkalem` ders dosyası; QR kodla telefona gönderme |
| **Şablonlar** | Dört çizgili defter, müzik portesi, koordinat düzlemi, sayı doğrusu, izometrik kâğıt |
| **Renkler** | Son kullanılan renkler, kendi paletiniz, renk körlüğüne uygun palet |

## Platform desteği

| Sistem | Masaüstü | Durum | Paket |
|---|---|:---:|---|
| **Pardus ETAP 23** | ETAP | ✅ Birincil hedef | `.deb` |
| Pardus 25 / 23 | GNOME (Wayland / X11), XFCE | ✅ Destekleniyor | `.deb` |
| Pardus 21 / ETAP 19–21 | XFCE | 🧪 Deneysel | `.deb` |
| Debian 11+ / Ubuntu 22.04+ | GNOME, XFCE, Cinnamon, MATE | 🧪 Deneysel | `.deb` |
| Windows 10 / 11 | — | ✅ Destekleniyor | `.exe` kurulum · `.zip` |
| Windows 7 / 8.1 | — | ⚠️ .NET Framework 4.8 gerekir | `.exe` kurulum · `.zip` |
| **Android 4.0 – 15** | Android tahtalar, tabletler | 🧪 Yeni | `.apk` |

> **Wayland:** GNOME Wayland oturumlarında program kendiliğinden XWayland üzerinden
> açılır, ek ayar gerekmez. Bu oturumlarda ekran görüntüsü alma desteklenmiyorsa
> program bunu bir uyarıyla bildirir. <br>
> **Saydamlığı kapalı masaüstleri:** Bileşikleştiricisi (compositor) olmayan eski
> tahtalarda program ekran görüntüsü kipine geçerek çalışmaya devam eder.

## Kurulum

En güncel dosyalar **[Releases](https://github.com/YahyaSvm/Fatih-Kalem-Source/releases/latest)** sayfasındadır.

### Pardus / ETAP

**Grafik arayüzle:** `fatih-kalem_2.4.0_all.deb` dosyasına çift tıklayıp **Yükle**'ye basın.

**Uçbirimle:**

```bash
sudo apt install ./fatih-kalem_2.4.0_all.deb
```

**İnternete bağlı tahtada tek komutla:**

```bash
wget https://github.com/YahyaSvm/Fatih-Kalem-Source/releases/download/v2.4.0/fatih-kalem_2.4.0_all.deb \
  && sudo apt install ./fatih-kalem_2.4.0_all.deb
```

Program kurulumdan sonra **Uygulamalar → Eğitim → Fatih Kalem** altında yer alır.
Eski bir sürüm kuruluysa aynı komut onu günceller; ayarlarınız korunur.

<details>
<summary><b>Kaldırma</b></summary>

<br>

```bash
sudo apt remove fatih-kalem
```

Kullanıcı ayarları `~/.config/fatih-kalem/`, kaydedilen dersler `~/.local/share/fatih-kalem/`
klasöründe kalır.

</details>

Wayland, saydamlık, dokunmatik kalibrasyon ve sorun giderme ayrıntıları
**[Pardus Rehberi](linux/README.md)**'nde.

### Android

Sürüm sayfasındaki `FatihKalem-<sürüm>-android.apk` dosyasını tahtaya ya da tablete indirip açın. Bilinmeyen
kaynaklardan yüklemeye izin vermeniz istenebilir. İlk açılışta program **diğer
uygulamaların üzerinde gösterme** izni ister; bu izin kalemin her uygulamanın üzerine
çizebilmesi içindir.

Tek paket Android 4.0'dan en yeni sürüme kadar bütün cihazlarda çalışır. Menü, araçlar
ve `.fkalem` ders dosyaları Pardus sürümüyle aynıdır: Pardus'ta kaydedilen ders
Android'de açılır, Android'de kaydedilen ders Pardus'ta. Ekran görüntüsünü sayfa yapma
Android 5.0 ve üzerinde çalışır. Program bildirim alanındaki **Kapat** düğmesiyle de
kapatılabilir.

### Windows

**Kurulum sihirbazıyla (önerilen):** `FatihKalem-2.4.0-kurulum.exe` dosyasını çalıştırın.
Yönetici yetkisi gerekmez; masaüstü kısayolu ve açılışta başlatma isteğe bağlıdır.
Yönetici olarak "tüm kullanıcılar" için kurarsanız açılışta başlatma her hesapta çalışır.

**Taşınabilir:** `FatihKalem-2.4.0-windows.zip` dosyasını bir klasöre açıp
`Fatih Kalem.exe` dosyasını çalıştırın.

.NET Framework 4.8 gerekir (Windows 10 ve 11'de hazır gelir). Yeni sürüm çıktığında
program sizi bilgilendirir.

## Kullanım

| Menü öğesi | Ne yapar? |
|---|---|
| **Tutamaç (⋮⋮)** | Basılı tutup sürükleyin; fırlatırsanız kayarak ilerler. |
| **Kalem / El** | Kalem ile el modu arasında geçiş yapar. El moduna dönerken tahta temizlenir ve ders otomatik kaydedilir; kalemi tekrar açıp **Geri Al** ile çizimleri geri getirebilirsiniz. |
| **Kalem** | Kalem tipi, renk, kartela, kalemsiz mod ve kalınlık. |
| **Silgi** | Geri al, yinele, perde ve dört silgi boyutu. |
| **Şekiller** | Altı şekil, görsel kütüphanesi ve arka plan sayfaları. |
| **Araçlar** | Ölçme araçları, seçme, metin, lazer, sayfalar, kaydetme ve paylaşma (Pardus / Linux). |
| **⚙ Ayarlar** | Başlangıç kalemi ve konumu, sık kullanılanlar, hızlı erişim, otomatik başlatma, görünüm (dil, menü boyutu, sol el), gelişmiş. |
| **✕ Kapat** | Programı kapatır (isteğe bağlı onayla). |

**İki parmak jestleri:** bir parmak tahtadayken ikinci parmağı koyup çekin.

| Yön | Sonuç |
|:---:|---|
| ⬅️ Sol | Kırmızı kalem |
| ➡️ Sağ | Mavi kalem |
| ⬆️ Yukarı | Siyah kalem (fosforluda sarı) |
| ⬇️ Aşağı | Silgi (tekrar çekince kaleme döner) |
| Kısa çekiş | Menü parmağınızın yanına gelir |

Farede aynı jestler **sağ tuşa basılı tutarak** yapılır. Alt menüdeki bir öğeye
**uzun basmak** (farede sağ tık) onu ana menüye sık kullanılan olarak ekler.

## Sık sorulan sorular

<details>
<summary><b>Kurulum için internet gerekir mi?</b></summary>
<br>
Hayır. Pardus'ta gereken bütün kitaplıklar hazır gelir; <code>.deb</code> dosyasını USB bellekle taşımanız yeterli.
</details>

<details>
<summary><b>Yönetici parolam yok, kurabilir miyim?</b></summary>
<br>
Pardus'ta paket kurmak yönetici (sudo) yetkisi ister. Bu parola genellikle okulun bilişim
rehber öğretmeninde ya da ilçe teknik ekibindedir. Windows'ta kurulum sihirbazı yönetici
yetkisi olmadan da çalışır.
</details>

<details>
<summary><b>El moduna geçince çizimlerim silindi, geri gelir mi?</b></summary>
<br>
Evet. Kalemi tekrar açıp <b>Silgi → Geri Al</b>'a basın; ders bütün sayfalarıyla geri gelir.
Pardus'ta ders ayrıca otomatik olarak kaydedilir: <b>Araçlar → Ders aç</b> ile son 30 derse ulaşabilirsiniz.
</details>

<details>
<summary><b>Kalem modunda ekran kararıyor ya da donmuş görünüyor.</b></summary>
<br>
Masaüstünde saydamlık (bileşikleştirici) kapalı olabilir. Program bu durumda ekran
görüntüsü kipinde çalışır. XFCE'de <i>Pencere Yöneticisi İnce Ayarları → Birleştirici</i>
bölümünden saydamlığı açabilirsiniz. Durumu <b>Ayarlar → Hakkında</b> bölümünde görebilirsiniz.
</details>

<details>
<summary><b>İki parmak jesti çalışmıyor.</b></summary>
<br>
<b>Ayarlar → Hızlı Erişim</b> bölümünde jest seçeneğinin açık olduğundan emin olun.
Bazı eski kızılötesi tahtalar çoklu dokunmayı desteklemez; bu tahtalarda menüyü ya da sağ tıkı kullanabilirsiniz.
</details>

<details>
<summary><b>Windows'ta bir hata uyarısı gördüm.</b></summary>
<br>
Program çalışmaya devam eder, çizimleriniz kaybolmaz. Hata ayrıntıları
<code>%LOCALAPPDATA%\Fatih Kalem\hata.log</code> dosyasına yazılır. Bu dosyayı
<a href="https://github.com/YahyaSvm/Fatih-Kalem-Source/issues/new">yeni bir hata kaydına</a> eklerseniz sorunu hızlıca çözebiliriz.
</details>

## Okul BT yöneticileri için

**Pardus: tüm kullanıcılarda açılışta başlatma**

```bash
sudo cp /usr/share/applications/fatih-kalem.desktop /etc/xdg/autostart/
```

Eski (Faz-1) tahtalarda daha hızlı açılış için **Ayarlar → Otomatik Başlatma** bölümündeki
**ön yükleme** seçeneği önerilir.

**Pardus: ortak ayarlar.** `/etc/fatih-kalem/ayarlar.json` dosyasındaki değerler bütün
kullanıcılar için varsayılan olur. Örnek dosya: [`linux/data/ayarlar-ornek.json`](linux/data/ayarlar-ornek.json).

**Windows: güncelleme denetimini kapatma.** Okul ağında güncelleme bildirimini kapatmak için:

```
HKLM\SOFTWARE\Policies\Fatih Kalem
  DisableUpdateCheck (DWORD) = 1
```

Aynı ayar `FATIHKALEM_NO_UPDATE_CHECK=1` ortam değişkeniyle de yapılabilir.

## Kaynaktan derleme

**Pardus / Linux**

```bash
cd linux
python3 -m fatihkalem      # kurmadan çalıştır
make test                  # birim testleri (python3-pytest)
make deb                   # ../dist/fatih-kalem_<sürüm>_all.deb
```

**Android** (Android SDK, JDK 17 veya üzeri)

```bash
cd android
./gradlew testDebugUnitTest      # birim testleri
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
```

Menü görselleri derleme sırasında `linux/data/images` klasöründen alınır; sürüm numarası
`linux/fatihkalem/__init__.py` dosyasından okunur.

**Windows** (.NET SDK 8 veya üzeri)

```powershell
dotnet build "Fatih Kalem.csproj" -c Release
```

**Simgeler.** Menü görselleri `design/ikonlar/` altındaki kaynak çizimlerden üretilir.
Görselleri değiştirdikten sonra:

```bash
python design/ikonlar/kes.py       # kaynak sayfaları tek tek simgelere böler
python design/ikonlar/olustur.py   # linux/data/images ve resources klasörlerini yeniden üretir
```

`olustur.py` her görseli eski adı ve boyutuyla yazar; alt menülerdeki simgeler dokunma
bölgeleriyle aynı yerde durur.

**Sürüm yayınlama.** Sürüm numarası `Properties/AssemblyInfo.cs`, `app.manifest`,
`linux/fatihkalem/__init__.py` ve `linux/debian/changelog` dosyalarında aynı olmalıdır;
GitHub Actions bunu denetler. `v*` biçiminde bir etiket gönderildiğinde Windows paketi
derlenir, Linux testleri çalışır, `.deb` paketi üretilir ve sürüm sayfası oluşturulur:

```bash
git tag v2.4.0 && git push origin v2.4.0
```

## Proje yapısı

```
Fatih-Kalem-Source/
├── canvas/                 Windows sürümü (WPF, C#)
├── Properties/             derleme bilgileri ve sürüm numarası
├── resources/              Windows menü görselleri
├── linux/                  Pardus / Linux sürümü
│   ├── fatihkalem/         uygulama (Python 3 + GTK3)
│   │   ├── window.py       tam ekran kalem penceresi, dokunma ve jestler
│   │   ├── toolbar.py      menü yerleşimi ve dokunma bölgeleri
│   │   ├── ink.py          mürekkep, kalem uçları, noktasal silgi
│   │   ├── scene.py        sahne, sayfalar ve geri al / yinele
│   │   ├── features.py     Araçlar menüsünün komutları
│   │   ├── tools.py        cetvel, gönye, iletki, pergel, spot, büyüteç, sayaç
│   │   ├── recognize.py    şekil tanıma, yumuşatma, kesikli / oklu kalem
│   │   ├── lesson.py       ders dosyası, PNG / PDF, otomatik kayıt
│   │   ├── qr.py           QR kod üretici
│   │   └── ...
│   ├── data/images/        menü görselleri
│   ├── debian/             Debian / Pardus paket tanımı
│   ├── packaging/          .deb üretim betiği
│   └── tests/              birim testleri
├── design/ikonlar/         simge kaynakları ve üretim betikleri
├── android/                Android sürümü (Java, ek kitaplık yok)
├── installer/              Windows kurulum sihirbazı (Inno Setup)
├── docs/images/            ekran görüntüleri
└── .github/workflows/      otomatik derleme ve sürüm yayınlama
```

## Yol haritası

### ✅ 2.0
- [x] Pardus / ETAP sürümü ve `.deb` paketi
- [x] İki parmak jestleri, kalem basıncı, silgi ucu
- [x] HiDPI / 4K ekran desteği ve yeni arka plan sayfaları
- [x] Otomatik derleme ve sürüm yayınlama

### ✅ 2.1
- [x] Araçlar menüsü: metin, seçme, şekil tanıma, dolgu, lazer, kaybolan kalem
- [x] Cetvel, gönye, iletki, pergel; spot ışığı, büyüteç, sayaç, kura
- [x] Çok sayfalı tahta; PNG, PDF ve `.fkalem` ders dosyası; QR kodla paylaşma
- [x] Yeni şablonlar, renk körlüğü paleti, İngilizce arayüz
- [x] Windows kurulum sihirbazı, güncelleme bildirimi, ekran başına yüksek DPI

### ✅ 2.2
- [x] Yeni, sade simge seti ve logo
- [x] Dolma kalem ve silgide büyük hızlanma; arka planda otomatik kayıt
- [x] Ders dosyalarında güvenli açma, otomatik kayıtta ders başına dosya
- [x] Windows'ta çökmeye karşı koruma, ayarların güncellemede korunması
- [x] Okul yöneticileri için güncelleme denetimini kapatma

### ✅ 2.3
- [x] Android sürümü: tek paket, Android 4.0 ve üzeri, Araçlar menüsü dahil
- [x] Pardus ve Android arasında ortak ders dosyası

### ✅ 2.4
- [x] Akıllı tahtalarda otomatik büyük menü
- [x] Menü boyutu %100–%300; Windows sürümüne de geldi

### 🔜 Sırada
- [ ] Pardus Yazılım Merkezi'nde yer alma ve Pardus deposuna girme (`apt install fatih-kalem`)
- [ ] ETAP ekran klavyesi ve tahta araçlarıyla uyumun farklı tahtalarda doğrulanması
- [ ] Wayland'de XWayland olmadan doğrudan çalışma
- [ ] Araçlar menüsünün Windows sürümüne de gelmesi (tek kod tabanı)
- [ ] Hazır harita şablonları
- [ ] Daha fazla dil

Öneriniz mi var? [Bir öneri kaydı açın](https://github.com/YahyaSvm/Fatih-Kalem-Source/issues/new).

## Katkıda bulunma

Hata bildirimleri, öneriler ve kod katkıları memnuniyetle karşılanır.

1. Depoyu çatallayın (fork) ve yeni bir dal açın.
2. Değişikliğinizi yapın; Linux tarafında `make test` ile testlerin geçtiğinden emin olun.
3. Ne yaptığınızı kısaca anlatan bir çekme isteği (pull request) gönderin.

Hata bildirirken lütfen sistem bilgisini (Pardus sürümü, masaüstü ortamı) ve
**Ayarlar → Hakkında** bölümündeki oturum bilgisini ekleyin.

## Haklar ve teşekkür

**Fatih Kalem 2**: [Yahya Eren Sevim](https://github.com/YahyaSvm) (YhySvm)

İlk Fatih Kalem (1.0), Fizik Öğretmeni **Hasan Yunus ATEŞ** tarafından Milli Eğitim
Bakanlığı YEĞİTEK için yazılmıştır; Windows sürümü bu programın üzerine kuruludur ve
o sürümün hakları Milli Eğitim Bakanlığına aittir. 2.2 ile birlikte menü görselleri ve
logo yeniden tasarlanmıştır. Ayrıntılar için [LICENSE](LICENSE) dosyasına bakın.

<div align="center">
<br>
<sub>Fatih Projesi etkileşimli tahtalarında kullanılmak üzere geliştirilmiştir.</sub>
</div>
