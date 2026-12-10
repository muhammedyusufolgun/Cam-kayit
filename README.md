# Cep Guvenlik

Android 10+; Kotlin gerektirmeyen Java/CameraX uygulaması. Uygulama adı **Cep Guvenlik**, APK adı **Cep-Guvenlik.apk**.

## Kullanım
- İzinli alanda kamerayı seçin ve **İzlemeyi başlat** düğmesine basın. Kamera ve görünür bildirim izinleri gereklidir. Ana ekrana geçebilirsiniz. Cihaz açılışında kendiliğinden uygulama veya kamera başlatılmaz.
- Android kamera göstergesi ve durdurulabilir izleme bildirimi korunur. İzlemeyi sonlandırmak için uygulama ya da bildirimde Durdur seçeneğini kullanın.
- Başlat sonrası iptal edilebilir 5 saniye geri sayım çalışır. Kameralar geri sayım bitince açılır; yaklaşık 1,2 saniye görüntü dengelenir ve bu aşamada kayıt yoktur. Her kamera ayrı hareket analizi yapar. Yaklaşık iki saniye hareket görülmediğinde o kameranın kaydı durur; yeni hareket yeni kayıt açar. Mikrofon kullanılmaz, internet izni yoktur.
- Çift kamera yalnızca CameraX ve cihaz donanımı birlikte destekliyorsa çalışır; bağlama reddedilirse arka kamera kullanılır ve durum gösterilir. Ön kamera tek başına seçilebilir. Ekran kilitliyken/kapalıyken çalışma ve çift kayıt gerçek cihazda ayrıca sınanmalıdır.
- Videolar Download/Cep Guvenlik altında MP4 olarak kaydedilir; uygulama listesinde örneğin `ÖnCam--Kayıt-10.12.2026--20:15:10.mp4` ve `ArkaCam--Kayıt-10.12.2026--20:15:10.mp4` görünür. Android ortak depolama ve Windows uyumluluğu için fiziksel dosya adındaki saat ayraçları `-` olur. Çakışma halinde MediaStore benzersiz ek ad üretebilir. Başlatıcı etiketi Guvenlik, ikon beyaz zeminli kamera merceğidir.
- Uygulamada en yeni kayıt ilk sıradadır. Uzun basınca kısa sistem dokunsal uyarısı (telefonun titreşim ayarına bağlı), Paylaş/Sil seçenekleri, silmede iki onay. Kaydet ile başka konuma kopyalanabilir.
- Canlı önizleme, ek kamera akışı tüketmemek için analiz görüntüsünden gri tonlu hazırlanır. Kayıt renkli videodur.
- Video oynatıcı ekran dönüşüne uyum sağlar; orijinal en-boy oranı korunur. Algılama basit görüntü değişimi analizidir, insan tanıma değildir; ortam ışığı, telefon hareketi ve kamera kısıtları yanlış algılamaya neden olabilir.

## Derleme
JDK 17, Android SDK 35, Gradle 8.9: `gradle :app:assembleDebug`. Debug APK test içindir. Fiziksel cihazda ön/arka kamera, kilit ekranı, MP4 ve silme/paylaşma senaryolarını test edin.
