# Cep Guvenlik

Android 10+; Kotlin gerektirmeyen Java/CameraX uygulaması. Uygulama adı **Cep Guvenlik**, APK adı **Cep-Guvenlik.apk**.

## Kullanım
- İzinli alanda ön kamerayı kullanmak için **İzlemeyi başlat** düğmesine basın. Kamera ve görünür bildirim izinleri gereklidir. Android izni sakladığı sürece tekrar istenmez; her izleme oturumu kullanıcı tarafından onaylanır. Ana ekrana geçebilirsiniz. Cihaz açılışında kendiliğinden uygulama veya kamera başlatılmaz.
- Android kamera göstergesi ve durdurulabilir izleme bildirimi korunur. İzlemeyi sonlandırmak için uygulama ya da bildirimde Durdur seçeneğini kullanın.
- Başlat sonrası iptal edilebilir 5 saniye geri sayım çalışır. Kameralar geri sayım bitince açılır; yaklaşık 1,2 saniye görüntü dengelenir ve bu aşamada kayıt yoktur. Her kamera ayrı hareket analizi yapar. Yaklaşık iki saniye hareket görülmediğinde o kameranın kaydı durur; yeni hareket yeni kayıt açar. Mikrofon kullanılmaz, internet izni yoktur.
- Arayüz yalnızca ön kamerayı başlatır. Kamera kullanımı ve izleme durumu görünür kalır. Ekran kilitliyken çalışma gerçek cihazda sınanmalıdır.
- Videolar Download/Cep Guvenlik altında `Cam Kayıt-10, 12, 2026 20-15.mp4` biçiminde saklanır. Aynı dakika içindeki çakışmalarda MediaStore benzersiz ek ad oluşturabilir. Eski ad biçimleri listelenmeye devam eder.
- Uygulamada en yeni kayıt ilk sıradadır. Uzun basınca kısa sistem dokunsal uyarısı (telefonun titreşim ayarına bağlı), Paylaş/Sil seçenekleri, silmede iki onay. Kaydet ile başka konuma kopyalanabilir.
- Canlı önizleme alanı kaldırıldı, görünür ön kamera durumu ve kullanım açıklaması korundu. Tüm kayıtları silme işlemi başlıkta belirtilen 3 saniyelik basılı tutma hareketiyle, kısa dokunsal uyarıyla, izleme kapalıyken ve iki onayla yapılır.
- Video oynatıcı ekran dönüşüne uyum sağlar; orijinal en-boy oranı korunur. Algılama basit görüntü değişimi analizidir, insan tanıma değildir; ortam ışığı, telefon hareketi ve kamera kısıtları yanlış algılamaya neden olabilir.

## Derleme
JDK 17, Android SDK 35, Gradle 8.9: `gradle :app:assembleDebug`. Debug APK test içindir. Fiziksel cihazda ön/arka kamera, kilit ekranı, MP4 ve silme/paylaşma senaryolarını test edin.

- v1.5: Video oynatıcı başlık ve dosya adı, görünür sistem durum/gezinme çubukları, alt gezinme çubuğundan 24 dp boşluk ve oynatma/ilerleme kontrolleri içerir. Kayıt listesi gerçek MP4 süresini dakika:saniye biçiminde sağda gösterir (okunamayan süre --:--).

- v1.6: Ana ekrandaki kırmızı toplu silme düğmesi kaldırıldı. İmza, kaydırılabilir içerikten bağımsız olarak ekran altında, sistem gezinme alanından 40 dp yukarıda sabitlendi.

- v1.7: Arşiv sorgusu ve MP4 süre/kapak okuma işlemleri kullanıcı arayüzü iş parçacığından ayrıldı; bozuk veya erişilemeyen videolarda varsayılan simge ve --:-- gösterilir. Ekran kapanırken bekleyen arşiv görevleri temizlenir. Kamera/izleme davranışı değiştirilmedi.

- v1.8: Üç nokta menüsü kaldırıldı. Başlıkta görünür kayıt yönetimi açıklaması ile 3 saniyelik basılı tutma, kısa dokunsal uyarı ve iki onaylı toplu silme eklendi. Erken bırakma veya ekran değişimi işlemi iptal eder; izleme açıkken silme yapılamaz.

- v1.9: Başlıkta yalnızca Kayıt yönetimi ibaresi görünür. Üç saniyelik basılı tutma ve iki onay korunur. v1.8 derlemesindeki Java alan başlatma sırası hatası giderildi.

- v2.0: CameraX 1.4.2 → 1.5.3 (Android 17 kamera çökme düzeltmesini içeren kararlı seri). Kamera başlatma, kayıt sonlandırma, ekran dönüşü ve oynatıcı yaşam döngüsündeki hata kontrolleri güçlendirildi. Hatalar Android Logcat üzerinde CepGuvenlik etiketiyle kaydedilir. Görünür kamera bildirimi, kullanıcı başlatma onayı ve önceki arayüz korunur. Fiziksel cihaz doğrulaması gereklidir.

- v2.1: VideoView yerine AndroidX Media3 ExoPlayer 1.6.1 kullanılır. Kamera ve oynatıcı aynı anda açılmaz; kayıt izlemeyi durdurduktan sonra oynatılır. Oynatıcı ekran kapanınca kaynaklarını bırakır. Android 11+ cihazlarda önceki Java/native çökme veya ANR bilgisi bir kez yerel olarak gösterilir ve kullanıcı isterse kopyalanabilir; otomatik veri gönderilmez. Kayıt biçimi ve mevcut arayüz korunur.

- v2.2: Yerel Java çökme teşhisi: istisna sınıfı, stack trace, sürüm, tarih, son işlem ve iş parçacığı özel uygulama depolamasına yazılır; sonraki açılışta kopyalanabilir. Android'in normal çökme işleyicisi korunur; veri otomatik paylaşılmaz. Bildirim kanalı yoksa kamera başlatılmaz. Kesin cihaz hatası henüz doğrulanmadı.

- v2.3: Cihazdan alınan Java hata izinde doğrulanan PlayerActivity açılış NPE'si düzeltildi. PhoneWindow.getInsetsController() erken çağrısı kaldırıldı; sistem çubukları yalnızca pencereye bağlanmış View üzerinden, null ve yaşam döngüsü kontrolleriyle ayarlanır. 24 dp alt boşluk, başlık, navigasyon ve Media3 oynatıcı korunur. Android 17 fiziksel cihaz doğrulaması gerekir.

- v2.4: Başlıkta üç saniyelik basılı tutma tamamlandığında ilk toplu silme onayından önce 45 ms tek titreşim uygulanır; desteklenmeyen cihazlarda sistem dokunsal uyarısı kullanılır. Çift onay ve mevcut görünüm korunur. Ağ izni veya otomatik bulut aktarımı eklenmedi.

- v2.5: Görünür Drive düğmesi ile HTTPS Google Drive klasör adresi kaydetme, düzenleme, silme ve kullanıcı tarafından seçilen MP4'ü Google Drive uygulamasına onayla aktarma akışı eklendi. Klasör adresi sadece referanstır; gerçek hedef ve hesap Drive ekranında seçilir. Adres yoksa bu aktarım kapalıdır. Otomatik arka plan yüklemesi, gizli ayar, PIN veya ağ izni eklenmedi. Yerel kayıtlar korunur.

- v2.6: Opt-in, görünür otomatik Drive yedekleme. Google Identity OAuth `drive.file`, hedef klasör yazma izni ve hesap doğrulaması; yeni MP4'ler için WorkManager ağ kuyruğu, görünür aktarım bildirimi, Drive generateIds ve kalıcı başarılı aktarım kaydı. Adres değişikliği veya silme yedeklemeyi kapatır; mevcut videolar geriye dönük gönderilmez. Yerel kayıt silinmez. Google Cloud Console'da Drive API etkinleştirme, OAuth onay ekranı, Android istemcisi `com.olgun.cepguvenlik` ve gerçek APK imza SHA-1 kaydı gerekir. `drive.file` mevcut rastgele paylaşılan klasöre otomatik yetki vermez; uygulamanın oluşturduğu klasör seçeneği vardır. Debug APK imza parmak izi her CI imzası değiştiğinde yeniden kaydedilmeli; üretimde sabit imza kullanılmalı. Gerçek hesap ve fiziksel cihazla doğrulanmadı.

- v2.7: Drive durum penceresinde URL yerine klasör adı/kayıt durumu gösterilir. Google Picker ile mevcut hedef klasör için kullanıcıdan dosya bazlı yetki alınır, seçilen kimlik kayıtlı hedefle eşleşmelidir. Google Identity auth 21.5.0; Google Cloud'da Drive API yanında Picker API ve Android OAuth istemcisi gerekir. OAuth hata kodu ve cihazdaki gerçek APK imza SHA-1 değeri ayarlarda gösterilir. Okuma izni aktarım için yeterli değildir. Fiziksel cihaz ve Google hesabı testi gereklidir.

- v2.8: v2.7 derleme hatası (PICKER_ALLOW_FOLDER_SELECTION sabiti) düzeltildi; Google Auth 22.0.0 kullanılır. Klasör seçme parametresi çalışma zamanında doğrulanır; yoksa kullanıcıya hata gösterilir ve otomatik aktarım başlatılmaz. Yeni klasör oluşturma seçeneği korunur. Google OAuth yapılandırması ve cihaz testi halen gereklidir.
