# Gizlilik Politikası — Vezir Konum Alarmı

**Son Güncelleme:** 28.12.2026  
**Paket Adı:** `com.vezir.locationalarm`  
**Geliştirici:** Vezir (`devezir`)  
**İletişim / Destek:** devezir88@gmail.com | https://github.com/devezir/vezir-konum-alarmi/issues

Bu gizlilik politikası, **Vezir Konum Alarmı** Android uygulamasının hangi verilere eriştiğini ve bunları nasıl işlediğini açıkça belirtir.

## 1. Veri Toplama ve Yerel İşleme
Vezir Konum Alarmı **kullanıcı hesabı istemez, reklam göstermez, analitik/izleme SDK'sı içermez** ve geliştiriciye ait hiçbir sunucuya veri göndermez.

* **Konum Verisi (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`):**
  * Yalnızca kullanıcı tarafından başlatılan aktif yolculuk sırasında hedefe olan mesafeyi ve yaklaşma süresini hesaplamak için **cihaz üzerinde** işlenir.
  * Konum veriniz geliştirici sunucularına veya reklam ağlarına asla gönderilmez ve kalıcı konum geçmişi tutulmaz.
  * **`ACCESS_BACKGROUND_LOCATION` ("Her zaman konum") izni istenmez.** Takip yalnızca şeffaf bir ön plan servisi bildirimi ile çalışır.
* **Kayıtlı Hedefler, Özel Ses ve Ayarlar:** Hedef adları, koordinatlar, alarm kuralları, seçtiğiniz özel ses dosyaları ve tercihler yalnızca cihazınızda (`SQLite`, `SharedPreferences` ve uygulama özel depolama alanı) saklanır. Bulut yedeği kapalıdır (`android:allowBackup="false"`).
* **Yerel Tanılama Günlüğü:** Tetikleme kararlarını açıklayan son 50 olay yalnızca mevcut oturumda cihaz belleğinde tutulur; siz **"Paylaş"** demediğiniz sürece cihaz dışına çıkmaz.
* **JSON Yedekleme:** Dışa aktardığınız yedek dosyaları şifresiz düz metin olup yalnızca sizin seçtiğiniz konuma kaydedilir.

## 2. İsteğe Bağlı Üçüncü Taraf Ağ İstekleri
Aşağıdaki standart HTTPS istekleri yalnızca ilgili özelliği kullandığınızda gerçekleşir (HTTP `Referer` gönderilmez):
* **OpenStreetMap Harita Karoları (`tile.openstreetmap.org`):** Hedef düzenleyicide haritayı görüntülediğinizde ilgili harita bölgesine ait görselleri indirmek için standart HTTPS isteği gider (IP adresiniz ve görüntülenen karo koordinatları sunucu günlüğünde geçici olarak yer alabilir).
* **Adres Arama (`Android Geocoder` / `nominatim.openstreetmap.org`):** Yalnızca **"Ara"** butonuna bastığınızda girdiğiniz arama metni konum çözümlemesi için Android Geocoder veya yedek olarak OpenStreetMap Nominatim servisine gönderilir (otomatik tamamlama/tuş takibi yapılmaz).

## 3. İzinlerin Kullanım Amacı
* `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`: Hedefe olan mesafeyi doğru hesaplamak.
* `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`: Ekran kapalıyken aktif yolculuk takibini sürdürmek.
* `POST_NOTIFICATIONS`: Canlı takip bildirimi, ön uyarı ve alarm bildirimlerini göstermek.
* `USE_FULL_SCREEN_INTENT`: Kilit ekranı üzerinde alarm ekranını göstermek.
* `VIBRATE` / `WAKE_LOCK`: Titreşimli uyarı ve alarm tetiklendiğinde cihazı uyandırmak.
* `SCHEDULE_EXACT_ALARM`: İsteğe bağlı **10/30/60 sn güvenilirlik testi** ve **erteleme (snooze)** özelliğinin Doze gecikmesi olmadan tam zamanında çalışmasını sağlamak.
* `RECEIVE_BOOT_COMPLETED`: Telefon yeniden başlatıldığında yarım kalan takip durumunu güvenle kapatmak ve bildirim göstermek.
* `INTERNET` / `ACCESS_NETWORK_STATE`: Harita karolarını ve isteğe bağlı adres arama sonuçlarını almak.

## 4. Çocukların Gizliliği
Uygulama hesap oluşturmaz ve çocuklardan bilerek kişisel veri toplamaz.

## 5. Değişiklikler
Bu politika güncellendiğinde en güncel sürüm bu sayfada yayınlanır.

---

# Privacy Policy — Vezir Location Alarm

**Last Updated:** 2026-12-28  
**Package Name:** `com.vezir.locationalarm`  
**Developer:** Vezir (`devezir`)  
**Contact / Support:** devezir88@gmail.com | https://github.com/devezir/vezir-konum-alarmi/issues

This privacy policy honestly explains what data **Vezir Location Alarm** accesses and how it is processed.

## 1. Data Collection and On-Device Processing
Vezir Location Alarm **requires no account, shows no ads, includes no analytics or tracking SDKs**, and operates no developer servers.

* **Location Data (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`):**
  * Processed strictly **on your device** only during an active trip started by the user to measure distance and trigger arrival/departure alarms.
  * Your location is never sent to developer servers or third-party ad networks, and no location history is recorded.
  * **`ACCESS_BACKGROUND_LOCATION` ("Allow all the time") is NOT requested.** Active tracking runs solely through a visible foreground service notification.
* **Saved Targets, Custom Audio & Preferences:** Target names, coordinates, alarm rules, user-picked custom audio files, and preferences are stored locally (`SQLite`, `SharedPreferences`, and app-private storage). Cloud backup is disabled (`android:allowBackup="false"`).
* **Local Diagnostic Log:** The last 50 trigger decisions are kept strictly in RAM for the current session and never leave your device unless you explicitly tap **Share**.
* **JSON Backup:** Exported backup files are plain text written only to the location you choose via Android's Storage Access Framework.

## 2. Optional Network Requests
The following standard HTTPS requests happen only when you actively use the corresponding feature (no HTTP `Referer` is sent):
* **OpenStreetMap Tiles (`tile.openstreetmap.org`):** When you view the map in the target editor, tile images for the visible area are fetched over HTTPS (standard network logs may transiently see your IP address and visible tile coordinates).
* **Address Search (`Android Geocoder` / `nominatim.openstreetmap.org`):** Only when you explicitly tap **Search**, your search query is sent to Android Geocoder or (as a fallback) OpenStreetMap Nominatim to resolve coordinates. No autocomplete requests are made.

## 3. Permissions Used
* `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`: Accurately compute distance to your stop.
* `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION`: Keep active trip monitoring alive with the screen off.
* `POST_NOTIFICATIONS`: Show live tracking, pre-alert, and alarm notifications.
* `USE_FULL_SCREEN_INTENT`: Display the alarm UI over the lock screen.
* `VIBRATE` / `WAKE_LOCK`: Vibrate and briefly wake the device when an alarm fires.
* `SCHEDULE_EXACT_ALARM`: Trigger the **10/30/60s reliability drill** and **snooze** reminders on time without Doze delay.
* `RECEIVE_BOOT_COMPLETED`: Safely close stale tracking state after device restart and notify the user.
* `INTERNET` / `ACCESS_NETWORK_STATE`: Load map tiles and optional address search results.

## 4. Children's Privacy
This app creates no accounts and does not knowingly collect personal information from children.

## 5. Changes
Any updates to this policy will be posted on this page.
