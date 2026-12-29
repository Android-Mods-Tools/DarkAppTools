# Dark App Tools

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · Türkçe · [Español](README.es.md)

Dark App Tools, Sesame, povo ve UgreenConnect uygulamalarına koyu mod ekleyen resmî olmayan bir Xposed modülüdür. Her uygulama için görünüm değişikliklerini ayrı ayrı açıp kapatabilir; **Cihaz temasını izle**, **Her zaman koyu** veya **Özgün açık görünüm** temalarından birini seçebilirsiniz.

**Gereksinimler:** Android 15 (API 35) veya üzeri, 64 bit ARM (`arm64-v8a`) cihaz ve Vector ya da NPatch gibi Xposed API 102 destekli bir çerçeve. Başka bir Android Mods Tools uygulamasını yüklemeniz gerekmez.

## Kurulum ve güncellemeler

[GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) üzerinden imzalı sürüm APK’sını indirerek veya [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager) aracılığıyla kurulum ve güncelleme yapabilirsiniz. 0.3.0 sürümünden itibaren normal güncellemeler ayarlarınızı koruyarak mevcut kurulumun üzerine yüklenir. 0.2.x veya daha eski bir sürüm kullanıyorsanız eski sürümü kaldırmadan önce aşağıdaki geçiş adımlarını okuyun.

### Vector ile kullanım

1. Vector içinde Dark App Tools modülünü etkinleştirin ve temasını değiştirmek istediğiniz uygulamaları kapsama (scope) ekleyin.
2. Dark App Tools içinde hedef uygulamanın sekmesini açın, görünüm değişikliklerini etkinleştirin ve bir tema seçin.
3. **Hedef uygulama bilgileri** seçeneğine dokunun, hedef uygulamayı durmaya zorlayın ve yeniden açın. Cihazı veya SystemUI’ı yeniden başlatmanız gerekmez.

Normal bir güncellemeden sonra modülü yeniden etkinleştirmeniz gerekmez. Hedef uygulamanın görünüm ayarlarını veya cihaz temasını her değiştirdiğinizde hedef uygulamayı durmaya zorlayıp yeniden açın. Özgün renklere dönmek için görünüm değişikliklerini kapatın veya **Özgün açık görünüm** seçeneğini seçin.

### NPatch ile kullanım (root gerektirmez)

[NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0) (API 102) ile test edilmiştir. Root veya Shizuku gerekmez.

**Android, farklı sertifikayla imzalanmış APK’ların üzerine kurulum yapılmasına izin vermez.** Özgün uygulamayı kaldırmanız gerekiyorsa önce önemli ayarları ve cihaz bilgilerini yedekleyin. [NPatch kurulum kılavuzu](https://npatch.nkbe.top/en/guide/usage)

1. Dark App Tools’un imzalı sürümünü yükleyin.
2. NPatch’in Yerel (Local) modunda hedef uygulamayı yamalayın ve Dark App Tools’u modül kapsamına ekleyin. Bütünleşik (Integrated) modda aynı sürümdeki Dark App Tools’u gömün.
3. Yamalanmış uygulamayı yükleyin, Dark App Tools içinde bir tema seçin ve hedef uygulamayı yeniden açın.

Yerel modda Sesame 3.0.266 ve povo 1.72.0-JP’nin ilk açılış ekranları doğrulanmıştır. UgreenConnect 1.6.0.6’nın Google Play sürümü Bütünleşik modda modülü yükleyebilmiş, ancak emülatörde uygulamanın kendi lisans kontrolünde durmuştur.

## Desteklenen uygulamalar ve görünüm değişiklikleri

Modül; arka planları, metinleri, tek renkli simgeleri ve doğrulanmış yerleşik arayüz simgelerini koyu moda uyarlar. Sesame’nin kırmızı ve camgöbeği cihaz durumu renkleri ile povo’nun sarı vurguları gibi anlam taşıyan renkleri korur.

| Uygulama | Doğrulanan sürümler | Başlıca uyarlamalar |
| --- | --- | --- |
| Sesame | 3.0.266 (versionCode 906, 951, 956, 978) | Arama alanı, üst ve alt sistem çubukları, açılış ekranı. WebView’da durum çubuğu ve uçtan uca pencere arka planı sayfa arka planıyla eşleştirilir. |
| povo | 1.71.0-JP, 1.72.0-JP | Opak profil arka planı sayesinde öğeler, beyaz oklar ile adres ve ödeme düzenleme simgeleri daha okunaklı olur. Bildirim listesinde kaydırma sırasında yeni beliren satırlar görüntülenmeden önce yeniden renklendirilir. |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) | Cihaz listesi, şarj cihazı bağlantı noktası çıkışı, Sayfam (My Page) ve buradan açılan dil, izin yönetimi, gizlilik, geri bildirim ve uygulama bilgileri ekranları. |

Fiziksel bir Android 17 cihazında yapılan testler; Sesame ve povo 1.71.0-JP ana ekranlarını, povo’nun ek paket (topping) listesi ve profilini, bildirim listesinde kaydırmayı ve devre dışı bırakıldığında özgün renklerin geri gelmesini kapsadı. Aynı cihazda UgreenConnect 1.6.0.6’nın cihaz listesi, Sayfam ve şarj cihazı bağlantı noktası çıkışı ekranları da doğrulandı. povo 1.72.0-JP’nin çizim kodu orijinal APK ile karşılaştırılarak kontrol edildi.

**Sesame ve UgreenConnect açılış ekranları**, uygulamalar başlamadan önce Android tarafından çizilir. Tema değişikliğinden sonra yeni açılış ekranı renklerinin bir sonraki başlatmada görünmesi için uygulamayı bir kez açın. UgreenConnect’i Vector kapsamından çıkarmadan önce görünüm değişikliklerini kapatıp uygulamayı bir kez açarsanız açılış ekranı da özgün renklerine döner.

## Ayarlar ekranı ve lisanslar

Dark App Tools ayarlar ekranı tüm 10 dili destekler ve standart mavi Material 3 (DayNight) teması üzerinden açık/koyu görünüm arasında geçiş yapar. **Kurulum / Hakkında** sekmesinde şu seçenekler ve bilgiler yer alır:

- **Material You** (desteklenen cihazlarda varsayılan olarak açık), Dinamik Renk (Dynamic Color) aracılığıyla duvar kâğıdı renklerini ayarlar ekranına ve her uygulama sekmesindeki renk önizlemelerine yansıtır. Anahtar kapalıyken veya cihaz Dinamik Renk desteklemiyorsa standart mavi tema kullanılır. Önizlemeler yalnızca renk örneğidir.
- **Açık kaynak lisansları**, uygulamayı ve açık kaynak kitaplıklarını ayrı bölümlerde gösteren tam ekran bir katalog açar. Arama çubuğunu kullanarak ad, kimlik, lisans türü veya sürüme göre filtreleme yapabilirsiniz. Ayrıntı görünümünde bildirim mevcutsa **Lisans metni** ile **Atıflar** arasında geçiş yapabilir, **Kopyala** seçeneğine dokunarak görüntülenen metni kopyalayabilirsiniz.
- **Cihaz açıldıktan sonra otomatik başlat** (varsayılan olarak açık), ilk kilit açıldıktan sonra ayarları hazırlar. Kaydedilmiş kapalı durumu korunur; kapalı olsa bile desteklenen bir hedef uygulama açıldığında ayarlar isteğe bağlı olarak alınabilir. Otomatik başlatma yalnızca yapılandırılmış özellikleri geri yükler; anahtarları, izinleri veya kilitli ekran kısıtlamalarını değiştirmez.

Ayarları veya önbelleğe alınmış analiz sonuçlarını kullanan başlatma işlemleri, cihaz açıldıktan sonraki ilk kilit açılmasını bekler. Ekranı yeniden kilitlemek başlatmayı tekrarlamaz. Kilit açma işlemi sistem olayı üzerinden algılanır; kalıcı bir servis veya periyodik yoklama eklenmez. Ekran kapalıyken güç tasarrufu ve güvenlik davranışları korunur.

## Desteklenen diller

Uygulama 10 dili destekler:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Görüntüleme dilini hem uygulama içi dil seçiciden (sistem dili + tüm 10 dil) hem de Android 13 ve üzeri sürümlerdeki uygulama başına dil ayarlarından (`locales_config.xml`) değiştirebilirsiniz.

## Güncelleme sonrası uyumluluk ve çökme koruması

**Bir hedef uygulamayı güncelledikten sonra**, hazırlığın tamamlanması için Dark App Tools’u bir kez açın ve ardından hedef uygulamayı yeniden açın. İlgili uygulamanın sekmesinde **Modül durumu** bölümünü kontrol edebilirsiniz.

- **Uyumluluk kontrolleri**, temel APK ve bölünmüş APK’lardaki (Split APK) çizim kodunu incelemek için DexKit kullanır. Dark App Tools, sonuçları her hedef uygulama için kendi depolamasında ayrı ayrı önbelleğe alır ve yapılandırma değişmediği sürece yeniden kullanır.
- **Hedef uygulamaların yeni sürümlerinde**, ekran yapısı eşleştiği sürece Sesame’nin WebView’ı ve UgreenConnect’in Sayfam ekranı gibi bölümlerin renkleri ayarlanmaya devam eder. UgreenConnect güncelleme sonrasında ayarlara yeniden bağlanır ve seçilen renkleri standart ekranlara uygular. Sabit bir üst Android sürüm sınırı yoktur; ancak hedefi benzersiz şekilde belirlenemeyen özellikler otomatik olarak durdurulur. Her işletim sistemi veya uygulama güncellemesiyle uyumluluk garanti edilmez.

### Çökme koruması (CrashGuard)

Aynı uygulamada **iki dakika içinde doğrulanan üç çökme** gerçekleşirse CrashGuard yalnızca o uygulama için görünüm değişikliklerini durdurur. Normal çıkışlar ve elle yeniden yüklemeler sayılmaz.

- **Korumayı elle kaldırmak** için etkilenen uygulamanın sekmesinde **Korumayı temizle** seçeneğine dokunun ve uygulamayı yeniden açın.
- Modülün veya hedef uygulamanın sürümü değiştiğinde ya da bir işletim sistemi güncellemesi `Build.FINGERPRINT` değerini değiştirdiğinde koruma **otomatik olarak temizlenir**.

## 0.2.x veya eski Sesame UI Tools sürümünden geçiş

0.3.0 ve sonraki sürümler `net.ryuya_dev.darkapps` paket adını kullanır. Android bu sürümü 0.2.x’e kadar kullanılan `dev.ryuya.sesameui` paketinden ayrı bir uygulama olarak yükler; bu nedenle ayarlarınızı aktarmanız gerekir.

1. Eski sürümü kaldırmadan yeni imzalı sürüm APK’sını yükleyin.
2. Sesame ve povo için etkinleştirme durumunu ve temayı, ayrıca Dark App Tools dil ayarını elle aktarın. Root ve ADB erişiminiz varsa ayarları yedeklemek, aktarmak ve doğrulamak için [geçiş kılavuzundaki (Japonca)](migration.md) yardımcı aracı da kullanabilirsiniz.
3. Vector içinde eski modülü devre dışı bırakın ve yeni Dark App Tools modülünü etkinleştirin.
4. Sesame ve povo uygulamalarını durmaya zorlayıp yeniden açın; görünümlerini ve **Modül durumu** bilgisini kontrol edin.
5. Yeni sürümün düzgün çalıştığını doğruladıktan sonra yalnızca eski modülü kaldırın. Özgün Sesame ve povo uygulamaları hâlâ gereklidir.

## Sınırlamalar ve gizlilik

Modül her ekranı veya özel çizim uygulamasını kapsamaz. Fotoğrafları, videoları, reklam afişlerini veya QR kodlarını ayrım gözetmeksizin ters çevirme özelliği yoktur. Fotoğraflarda ve web içeriklerinde açık renkli alanlar kalabilir. Web renkleri Android System WebView’a ve sayfanın kendi desteğine de bağlıdır. Harici tarayıcılar ve diğer uygulamalar modül kapsamı dışındadır.

Ayarlar uygulamasının ağ izni yoktur; kullanım verisi göndermez ve reklam içermez. Ayarlar, uyumluluk sonuçları ve çökme koruması durumu cihaz içinde saklanır. Modül; cihaz kontrolleri, satın almalar veya sözleşme değişiklikleri eklemez ya da bunları değiştirmez. CANDY HOUSE veya KDDI ile bağlantısı olmayan resmî olmayan bir projedir.

## Sürüm dosyaları ve derleme özellikleri

GitHub üzerindeki her sürüm; imzalı sürüm APK’sını, ilgili commit için kaynak kodu ZIP arşivini, SHA256SUMS dosyasını ve imza doğrulama sonuçlarını içerir. Dark App Tools, [MIT License](../LICENSE) altında dağıtılmaktadır.

- Derleme yapılandırması: `minSdk 35`, `targetSdk 37`, `compileSdk 37.2` ve Android SDK Build Tools `37.0.0`.
- **APK boyutunu küçültmek için** derleme yalnızca `arm64-v8a` mimarisine ait yerel kitaplıkları ve yalnızca desteklenen 10 dilin çevirilerini içerir. R8 kodu küçültür, kullanılmayan kaynakları ve gereksiz üst verileri kaldırır.
- **JNI kitaplıkları**, APK’dan doğrudan yüklenebilmeleri için sıkıştırılmadan saklanır. DexKit sırasıyla standart yükleyiciyi (`System.loadLibrary`), modülün `nativeLibraryDir` dizinini ve son olarak APK içindeki `lib/<abi>/libdexkit.so` dosyasını dener.

[Mimari ve doğrulama kayıtları (Japonca)](development.md) · [Derleme ortamı](build-environment.md) · [Yayınlama prosedürleri (Japonca)](releasing.md)
