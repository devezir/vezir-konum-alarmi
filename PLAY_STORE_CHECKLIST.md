# Google Play Store Yayın Kontrol Listesi — Vezir Konum Alarmı

## 1. İmzalı Yayın Dosyaları
* **Upload Keystore:** `keystore/vezir-location-alarm-upload.jks` *(yerelde üretildi, `.gitignore` ile korunuyor — **yedekleyin ve asla paylaşmayın**)*
* **Yapılandırma:** `keystore.properties` *(yerelde, `.gitignore` içinde)*
* **Play Store paketi:** `app/build/outputs/bundle/release/VezirLocationAlarm-v1.0.0-vc1-release.aab`

Yeniden üretmek için:
```powershell
$env:JAVA_HOME = 'C:\Users\Vezir\tools\jdk-21'
$env:PATH = "C:\Users\Vezir\tools\jdk-21\bin;$env:PATH"
.\gradlew.bat clean :app:lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease --no-daemon
```

---

## 2. Play Console Beyan Taslakları

### Ön Plan Servisi (`FOREGROUND_SERVICE_LOCATION`)
> Kullanıcı tarafından başlatılan bir yolculuk sırasında seçili durağa/hedefe varış veya ayrılış alarmını ekran kapalıyken güvenle tetiklemek için görünür ön plan servisi kullanılır. Bildirimde kalan mesafe ve **Takibi Durdur** butonu sürekli gösterilir. `ACCESS_BACKGROUND_LOCATION` kullanılmaz.

### Tam Ekran Bildirim (`USE_FULL_SCREEN_INTENT`)
> Uygulamanın temel işlevi, uyuyakalan veya telefonuyla ilgilenen yolcuları duraklarına yaklaştıklarında uyandıran bir **alarm** uygulamasıdır. Kilit ekranında yüksek öncelikli uyanma ekranını açmak için `USE_FULL_SCREEN_INTENT` kullanılır.

### Kesin Alarm (`SCHEDULE_EXACT_ALARM`)
> Yalnızca **10/30/60 sn alarm güvenilirlik testi** ve kullanıcının seçtiği **erteleme (snooze)** hatırlatmalarının Doze gecikmesi olmadan tam zamanında çalması için kullanılır. İzin verilmezse uygulama yaklaşık zamanlayıcı ile çalışmaya devam eder ve Sağlık ekranında uyarı gösterir.

### Data Safety (Veri Güvenliği) Özeti
* **Geliştirici sunucusuna toplanan / paylaşılan kullanıcı verisi:** Yok (Konum, hedefler ve tanılama günlüğü cihaz içinde işlenir).
* **Reklam / Analitik / Hesap:** Yok.
* **Şifreleme:** Tüm isteğe bağlı ağ istekleri (OpenStreetMap harita karoları ve butonla adres arama) HTTPS üzerinden yapılır.
* **Gizlilik Politikası URL'si:** `https://github.com/devezir/vezir-konum-alarmi/blob/main/PRIVACY_POLICY.md`

---

## 3. Mağaza Metinleri (Taslak)

### Türkçe (`tr-TR`)
* **Uygulama Adı:** Vezir Konum Alarmı
* **Kısa Açıklama (≤80 karakter):** Otobüste, metroda uyuyakalma; durağına yaklaşınca tam zamanında uyandırsın.
* **Öne Çıkanlar:** Sıfır reklam • Sıfır harici kütüphane • Arka plan konum izni yok • Çevrimdışı önbellekli OpenStreetMap harita • 100 m–2 km yarıçap + ön uyarı (R+X toplam mesafe) • 10/30/60 sn alarm testi • Çelişkisiz ses/titreşim + kulaklık güvenlik ağı sürgüsü • Ana ekran widget'ları.

### İngilizce (`en-US`)
* **App Name:** Vezir Location Alarm
* **Short Description (≤80 chars):** Never miss your stop on bus or train. Ultra-light, private GPS wake-up alarm.
* **Highlights:** Zero ads • Zero third-party libraries • No background location permission • OpenStreetMap tile map • 100 m–2 km radius + R+X pre-alert with total distance • 10/30/60s reliability drill • Clean sound/vibrate & headset safety net controls • Home screen widgets.

---

## 4. Görseller ve Hesap Şartı
* `512×512` uygulama ikonu PNG
* `1024×500` özellik grafiği (Feature Graphic)
* En az 2 telefon ekran görüntüsü (Ana ekran + Haritalı Yeni Hedef + Alarm/Sağlık önerilir)
* Yeni kişisel geliştirici hesabında üretime geçmeden önce **12 test kullanıcısıyla 14 gün kapalı test** zorunludur.
