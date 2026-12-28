<div align="center">

# Vezir Konum Alarmı

**Otobüste, metroda, trende uyuyakalma — durağına yaklaşınca zamanında uyan.**

Sıfır harici kütüphaneli (`%100 Saf Java 8 + Android SDK`), ultra hafif (**~147 KB APK / ~202 KB AAB**), gizlilik odaklı ve çok dilli (**EN / TR**) Android konum alarmı.

[![Platform](https://img.shields.io/badge/Android-5.0%20–%2016%20(API%2021–36)-166534)](https://developer.android.com/)
[![Zero Dependencies](https://img.shields.io/badge/Dependencies-0%20external%20libs-0F4C81)](app/build.gradle)
[![Privacy](https://img.shields.io/badge/Ads%20%2F%20Trackers-None-1E40AF)](PRIVACY_POLICY.md)
[![Version](https://img.shields.io/badge/Version-v1.0.0%20(vc1)-334155)](app/build.gradle)

[Gizlilik Politikası](PRIVACY_POLICY.md) · [Play Store Kontrol Listesi](PLAY_STORE_CHECKLIST.md) · [Sorun Bildir](https://github.com/devezir/vezir-konum-alarmi/issues)

</div>

---

## Öne Çıkanlar

| Özellik | Açıklama |
|---|---|
| **Sıfır Harici Kütüphane** | `androidx`, `appcompat`, `play-services`, `material`, `gson`, `retrofit` yok; `dependencies {}` tamamen boş. |
| **Arka Plan Konum İzni Yok** | `ACCESS_BACKGROUND_LOCATION` istenmez; takip şeffaf bir `ForegroundService` (`location`) ile yürür. |
| **Saf Native OpenStreetMap** | Kendi `Canvas` + Web Mercator harita motoru (`20 MB` LRU bellek + `30 MB` `ETag`/`Cache-Control` uyumlu disk önbelleği, DPI ölçekleme) ve yalnızca **Ara** butonuna basınca çalışan adres arama. |
| **Akıllı Konum & Pil Motoru** | Sınıra olan mesafeye (`\|d - R\|`) göre 4 kademeli adaptif örnekleme (`60s / 30s / 12s / 3s`), teleport/eski fix filtresi, 2 ardışık doğrulama, histerezis ve canlı kural güncelleme. |
| **Tutarlı Alarm Kuralları** | Bölgeye Giriş (sabit `100 m – 2 km`, **Ön uyarı `R + X`** `+100 m – +2 km` toplam mesafe gösterimi, Hız/ETA veya Hibrit) ve Bölgeden Çıkış modu (sabit yarıçap). |
| **Ses & Kulaklık Güvenliği** | Çelişkisiz **Bildirim Türü** (Ses+Titreşim / Sadece Ses / Sadece Titreşim) ve **Ses Çıkışı** (Hoparlör / Kulaklık Öncelikli — `BLUETOOTH_CONNECT` izni yok!), güvenlik ağı süre sürgüsü (`10–60 sn`), fade-in (`5–60 sn`) ve özel MP3 (`RingtoneStore`). |
| **Kilit Ekranı Alarmı** | 3 erişilebilir kapatma modu (Tek Dokunuş / 2 sn Basılı Tut / Kaydırarak Kapat + TalkBack), *"İndim / Hedefi Kapat"* kısayolu, Erteleme (`Snooze`) / *"Sonraki yaklaşmada tekrar çal"* ve FIFO kuyruk. |
| **Sağlık & Güven Araçları** | Kritik/Uyarı seviyeli izin kontrolleri, OEM pil rehberi (Xiaomi/Samsung/Huawei/Oppo), **10/30/60 sn Alarm Testi** ve son 50 olaylık **Yerel Tanılama Günlüğü**. |
| **Widget & Erişilebilirlik** | `4×1` Aktif Durum ve `2×1` Hızlı Hedef ana ekran kutucukları, `48dp` dokunma hedefleri, merkezi `colors.xml`. |
| **Çoklu Dil & Yedekleme** | İngilizce (varsayılan) ve Türkçe (`supportsRtl="true"`), Metrik/Emperyal birim, Açık/Koyu/Sistem tema ve SAF JSON yedekleme (`v1→v2` uyumlu). |

---

## Mimari

```text
app/src/main/java/com/vezir/locationalarm/
├── domain/      # %100 Saf Java (Android bağımlılığı yok) — modeller, GeoMath, ETA, durum makinesi, TileProjection
├── data/        # SQLite (v2), SharedPreferences, SAF JSON codec (v1→v2), RingtoneStore, OSM karo & adres arama
├── platform/    # AdaptiveLocationEngine, ForegroundService, AlarmPlaybackController, AudioRouteHelper, Widget'lar
└── ui/          # MainActivity, AlarmEditorActivity, NativeTileMapView, AlarmRingActivity, HealthActivity, SettingsActivity, AboutActivity
```

---

## Derleme ve Test

> `AGP 8.10.1` + `Gradle 8.11.1` için **JDK 17 veya JDK 21** gerekir.

```powershell
$env:JAVA_HOME = 'C:\Users\Vezir\tools\jdk-21'
$env:PATH = "C:\Users\Vezir\tools\jdk-21\bin;$env:PATH"

# Lint + Debug APK + İmzalı Release APK + İmzalı Google Play AAB
.\gradlew.bat clean :app:lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease --no-daemon

# Saf Java domain + EN/TR anahtar eşitliği testi
javac -encoding UTF-8 -d app\build\domain_test_classes (Get-ChildItem app\src\main\java\com\vezir\locationalarm\domain -Recurse -Filter '*.java').FullName app\src\test\java\com\vezir\locationalarm\domain\DomainSelfTest.java
java -cp app\build\domain_test_classes com.vezir.locationalarm.domain.DomainSelfTest
```

İmzalama yapılandırması için [keystore.properties.example](keystore.properties.example) dosyasını `keystore.properties` olarak kopyalayıp kendi upload keystore bilgilerinizi girin (`keystore/` ve `keystore.properties` `.gitignore` ile korunur).

---

## Harita Telif Hakkı & Gizlilik
* Harita verileri ve karoları Open Database License (ODbL) kapsamında **© OpenStreetMap contributors** (https://www.openstreetmap.org/copyright) tarafından sağlanmaktadır.
* Reklam, hesap veya analitik yoktur; konumunuz cihazınızdan çıkmaz. Detaylar: [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## İletişim
* **Geliştirici:** Vezir (`devezir`)
* **E-posta:** devezir88@gmail.com
* **Sorun Bildirimi:** https://github.com/devezir/vezir-konum-alarmi/issues
