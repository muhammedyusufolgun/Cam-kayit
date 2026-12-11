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





- v2.9: Drive düğmesi, klasör ayarları, OAuth, otomatik yükleme işçisi, ağ izinleri ve ilgili bağımlılıklar kaldırıldı. Önceki Drive ayarları ve aktarım bildirimi uygulama açılırken temizlenir. Yerel MP4 kayıtları ve Android genel paylaşım/kaydetme seçenekleri korunur. Daha önce Google Drive'a yüklenmiş dosyalar silinmez.

- v3.0: Pil tasarruflu bekleme: ekran kapandığında kamera ve analiz akışı serbest bırakılır, varsa kayıt tamamlanır. Ekran açıldığında kullanıcı tarafından başlatılmış görünür izleme oturumu devam eder ve yeni kamera başlangıç dengelenmesi uygulanır. Ekran kapalıyken kayıt alınmaz. Süresiz PARTIAL_WAKE_LOCK ve sürekli yön sensörü kaldırıldı; kullanılmayan canlı önizleme bitmap işlemleri kaldırıldı; durağan analiz örnekleme aralığı 400 ms, hareket/kayıt sırasında 180 ms; izin/bildirim kontrolü seyrekleştirildi. Fiziksel cihazda pil ve kamera açılış gecikmesi ölçülmelidir. Yerel MP4, ön kamera, çift onay ve mevcut görünüm korunur.

- v3.1: İlk açılışta gerekli kamera ve Android 13+ bildirim izinleri istenir. Kurulum izinleri izlemeyi başlatmaz; açık kullanıcı onayı ve beş saniyelik geri sayım korunur. Önceden verilmiş izinler yeniden istenmez. Reddedilen izinler izlemeyi başlatma sırasında yeniden kontrol edilir. Ek ağ, mikrofon, ekran kaydı veya depolama izinleri eklenmedi.

- v3.2: Görünür Güvenlik olay günlüğü. Kullanıcı tarafından başlatılmış izleme oturumu içinde ekran açılma/kapanma, sistem USER_PRESENT kilit geçişi, ekran açık kalma süresi, ön kamera kayıt başlangıcı/sonu, MP4 adı ve kayıt süresi tarih-saat ile yerel olarak saklanır. En son 500 olay gösterilir; izleme kapalıyken onayla temizlenebilir. Süre ekranın açık kaldığı süreyi ifade eder, gerçek aktif kullanım veya kullanıcı kimliği değildir. Uygulama adları, ekran içeriği, parolalar ve mesajlar toplanmaz. Ek izin, ağ, sürekli sorgulama veya uyandırma kilidi yoktur. Android olay teslimi ve gerçek cihaz testi gereklidir.

- v3.3: Güvenlik ayarları; düşük/orta/yüksek kamera hareket hassasiyeti, cihaz destekliyorsa ekran kapalı beklemede bir defalık wake-up önemli hareket sensörü (kamera açılmaz), isteğe bağlı Android biyometrik veya cihaz kilidi ile uygulama içi arşiv/oynatıcı/günlük koruması, yerel CSV olay raporu (Android dosya seçici). Ortak Download dizinindeki MP4'ler ve dışa aktarılan dosyalar şifrelenmez; sistem dosya yöneticisine karşı koruma değildir. Sensörün donanım eşiği ayarlanamaz, her bekleme aralığında ilk önemli hareket kaydedilir; destek yoksa mevcut ekran bazlı bekleme sürer. Fiziksel cihazda pil, sensör ve biyometri testi gerekir.
