# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · Türkçe · [Español](README.es.md)

Android Mods Manager, Android Mods Tools uygulamalarını tek bir ekrandan aramanıza, yüklemenize ve güncellemenize olanak tanıyan bir Android yönetim uygulamasıdır.

- **Gereksinimler** — Yalnızca ARM64 (`arm64-v8a`) cihazlarda Android 15 (API 35) veya üzeri. Normal kullanım için root veya Vector gerekmez.
- **İndirme** — APK dosyasını [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) sayfasından indirebilirsiniz.

## Herkese açık katalog

Uygulama çalışırken [herkese açık kataloğu](../catalog/apps.json) yenileyebilirsiniz. Derleme sırasında aynı dosyadan üretilen bir kopya APK içine dahil edildiği için uygulama listesine çevrimdışı olarak da göz atabilirsiniz.

Katalogda şu anda dokuz uygulama yer almaktadır:

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## Temel özellikler

- **Arama** — Uygulama adına, açıklamasına veya paket adına göre arama yapabilir, yüklü ya da yüklü değil durumuna göre filtreleyebilirsiniz.
- **Sürüm denetimi** — Herkese açık GitHub sürümlerini paralel olarak denetler: kimlik doğrulaması olmadan en fazla 4, isteğe bağlı GitHub kişisel erişim belirteciyle en fazla 6 sürümü aynı anda kontrol eder. Değişiklikleri ETag ile denetler, HTTP 304 yanıtlarında önbellekteki veriyi yeniden kullanır ve yeniden deneme zamanlamasını istek sınırlarına göre ayarlar.
- **Güncellemeler** — **Güncellemeler** sekmesinde güncellemeleri toplu olarak indirebilir ve hazır APK dosyalarını sırayla yükleyebilirsiniz. **Ayarlar** altındaki **Önizleme sürümlerini dahil et** seçeneğiyle ön sürümlerin güncelleme adayı olarak gösterilip gösterilmeyeceğini belirleyebilirsiniz.
- **APK doğrulama** — Yüklemeden önce indirilen her APK’nin paket adını, imzalama sertifikasını, SHA-256 özet değerini, sürümünü ve cihazın Android sürümüyle uyumluluğunu (`minSdk`) doğrular. Hata ayıklanabilir (`debuggable`) ve yalnızca test amaçlı (`test-only`) APK dosyalarını reddeder.
- **Geçiş** — Paket adı değişen desteklenen uygulamalarda, önceki paket algılandığında uygulama ayrıntıları ekranında geçiş yönergeleri gösterilir.
- **Görünüm ve dil** — Material 3 arayüzü açık ve koyu temaları destekler; desteklenen 10 dil arasında kolayca geçiş yapmanızı sağlar.
- **Lisanslar** — **Ayarlar → Lisanslar** bölümünde bileşen listesinde arama yapabilir ve her öğenin lisans metni ile telif hakkı bildirimlerini görüntüleyebilirsiniz.

## Yükleyici seçimi

**Ayarlar → Yükleyici** bölümünden Android’in varsayılan yükleyicisini, Shizuku, root, Sui veya üçüncü taraf bir APK yükleyiciyi seçebilirsiniz. Üçüncü taraf yükleyiciler için belirli bir uygulama tanımlayabilir ya da her seferinde seçim yapabilirsiniz.

- Shizuku ve Sui yalnızca algılandıklarında seçenek olarak görünür. Önceden seçilmiş bir yükleyici artık algılanmıyorsa listede “kullanılamıyor” olarak kalır.
- root, Shizuku veya Sui seçildiğinde izinler anında denetlenir ve seçim yalnızca erişim izni verildiyse kaydedilir.

## Desteklenen diller

Uygulama 10 dili destekler:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Görüntüleme dilini hem uygulama içi dil seçicisinden (sistem dili ve tüm 10 dil) hem de Android 13+ işletim sisteminin uygulama bazlı dil ayarlarından (`locales_config.xml`) değiştirebilirsiniz.

## Sürüm derlemeleri

Sürüm derlemeleri kodu optimize etmek (`minifyEnabled`) ve kullanılmayan kaynakları kaldırmak (`shrinkResources`) için R8 kullanır. APK boyutunu küçük tutmak amacıyla derlemeler yalnızca `arm64-v8a` ABI’sini hedefler, yalnızca desteklenen 10 dilin kaynaklarını tutar ve gereksiz derleme ile kitaplık meta verilerini hariç tutar.

[Derleme ve imzalama yönergeleri](releasing.md) · [MIT License](../LICENSE)

## Geliştirmeye destek olun

Bu projeyi yararlı bulduysanız çalışmalarıma [GitHub Sponsors](https://github.com/sponsors/ryuya0124) üzerinden destek olabilirsiniz.

[![Geliştirmeye destek olun](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
