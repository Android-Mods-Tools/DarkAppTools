# Dark App Tools

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · Bahasa Indonesia · [Türkçe](README.tr.md) · [Español](README.es.md)

Dark App Tools adalah modul Xposed tidak resmi yang menambahkan mode gelap pada Sesame, povo, dan UgreenConnect. Untuk setiap aplikasi, Anda dapat mengaktifkan atau menonaktifkan perubahan tampilan serta memilih tema **Ikuti tema perangkat**, **Selalu gelap**, atau **Tampilan terang asli**.

**Persyaratan:** Android 15 (API 35) atau lebih baru, perangkat ARM 64-bit (`arm64-v8a`), serta framework yang mendukung Xposed API 102 seperti Vector atau NPatch. Tidak perlu memasang aplikasi Android Mods Tools lainnya.

## Instalasi dan pembaruan

Pasang atau perbarui menggunakan APK rilis bertanda tangan dari [GitHub Releases](https://github.com/Android-Mods-Tools/DarkAppTools/releases) atau melalui [Android Mods Manager](https://github.com/Android-Mods-Tools/AndroidModsManager). Mulai versi 0.3.0 ke atas, pembaruan normal dapat dipasang menimpa versi sebelumnya tanpa menghapus setelan Anda. Jika Anda masih menggunakan 0.2.x atau versi lebih lama, baca panduan migrasi di bawah sebelum menghapus versi lama.

### Menggunakan dengan Vector

1. Aktifkan Dark App Tools di Vector dan tambahkan aplikasi yang ingin diubah tampilannya ke dalam cakupan (scope) modul.
2. Buka tab masing-masing aplikasi target di Dark App Tools, aktifkan perubahan tampilan, lalu pilih tema.
3. Ketuk **Info aplikasi target**, paksa berhenti aplikasi target, lalu buka kembali. Tidak perlu memulai ulang perangkat atau SystemUI.

Anda tidak perlu mengaktifkan ulang modul setelah pembaruan normal. Setiap kali mengubah setelan tampilan aplikasi target atau tema perangkat, paksa berhenti lalu buka kembali aplikasi target. Untuk mengembalikan warna asli, nonaktifkan perubahan tampilan atau pilih **Tampilan terang asli**.

### Menggunakan dengan NPatch (tanpa root)

Telah diuji pada [NPatch 1.1.0](https://github.com/7723mod/NPatch/releases/tag/v1.1.0) (API 102). Tidak memerlukan root maupun Shizuku.

**Android menolak pembaruan timpa untuk APK yang ditandatangani dengan sertifikat berbeda.** Jika Anda perlu menghapus aplikasi asli terlebih dahulu, cadangkan setelan penting dan informasi perangkat sebelumnya. [Panduan pemasangan NPatch](https://npatch.nkbe.top/en/guide/usage)

1. Pasang versi bertanda tangan dari Dark App Tools.
2. Patch aplikasi target menggunakan mode Local di NPatch lalu tambahkan Dark App Tools ke cakupan modulnya. Pada mode Integrated, sematkan versi Dark App Tools yang sama.
3. Pasang aplikasi hasil patch, pilih tema di Dark App Tools, lalu buka kembali aplikasi target.

Layar pertama kali dijalankan pada Sesame 3.0.266 dan povo 1.72.0-JP telah diverifikasi dalam mode Local. Versi Google Play dari UgreenConnect 1.6.0.6 berhasil memuat modul dalam mode Integrated, tetapi aplikasi berhenti pada pemeriksaan lisensi bawaannya di emulator.

## Aplikasi yang didukung dan perubahan tampilan

Modul menyesuaikan latar belakang, teks, ikon monokrom, serta ikon UI bawaan yang telah terverifikasi agar sesuai dengan mode gelap. Warna yang memiliki arti khusus tetap dipertahankan, seperti indikator merah dan biru kehijauan untuk status perangkat pada Sesame serta aksen kuning pada povo.

| Aplikasi | Versi terverifikasi | Penyesuaian utama |
| --- | --- | --- |
| Sesame | 3.0.266 (versionCode 906, 951, 956, 978) | Kolom pencarian, bilah sistem atas dan bawah, serta layar pembuka. Di WebView, bilah status dan latar belakang jendela hingga tepi layar diselaraskan dengan latar halaman. |
| povo | 1.71.0-JP, 1.72.0-JP | Latar belakang profil dibuat tidak transparan agar setiap item, panah putih, serta ikon edit alamat dan metode pembayaran lebih mudah dilihat. Pada daftar notifikasi, baris yang muncul saat digulir diwarnai ulang sebelum ditampilkan. |
| UgreenConnect | 1.6.0.6 (69), 1.7.0.9 (78) | Daftar perangkat, output port pengisi daya, Halaman Saya, serta layar bahasa, manajemen izin, privasi, masukan, dan info aplikasi yang dibuka dari Halaman Saya. |

Pengujian pada perangkat fisik Android 17 mencakup layar beranda Sesame dan povo 1.71.0-JP, daftar paket tambahan (topping) dan profil povo, pengguliran daftar notifikasi, serta pemulihan warna asli saat dinonaktifkan. Pada perangkat yang sama juga diuji daftar perangkat, Halaman Saya, dan output port pengisi daya UgreenConnect 1.6.0.6. Kode perenderan povo 1.72.0-JP dicocokkan dengan APK resmi.

**Layar pembuka Sesame dan UgreenConnect** digambar oleh Android sebelum aplikasi mulai berjalan. Setelah mengganti tema, buka aplikasi sekali agar warna layar pembuka yang baru terlihat pada peluncuran berikutnya. Sebelum menghapus UgreenConnect dari cakupan Vector, nonaktifkan perubahan tampilan lalu buka sekali agar layar pembuka kembali ke warna aslinya.

## Layar setelan dan lisensi

Layar setelan Dark App Tools mendukung seluruh 10 bahasa dan menggunakan tema biru standar Material 3 (DayNight) yang beralih antara mode terang dan gelap. Tab **Penyiapan / Tentang** menyediakan opsi dan informasi berikut:

- **Material You** (aktif secara default pada perangkat yang mendukung) menerapkan warna wallpaper melalui Dynamic Color pada layar setelan dan pratinjau warna di tiap tab aplikasi. Saat nonaktif atau pada perangkat yang tidak mendukung, tema biru standar digunakan. Pratinjau hanya berupa contoh warna.
- **Lisensi sumber terbuka** membuka katalog layar penuh dengan pengelompokan terpisah antara aplikasi utama dan pustaka sumber terbuka. Gunakan bilah pencarian untuk menyaring berdasarkan nama, ID, jenis lisensi, atau versi. Pada tampilan detail, Anda dapat beralih antara **Teks lisensi** dan **Atribusi** apabila pemberitahuan tersedia. Ketuk **Salin** untuk menyalin teks yang sedang ditampilkan.
- **Mulai otomatis setelah perangkat menyala** (aktif secara default) menyiapkan setelan setelah buka kunci pertama. Status nonaktif yang tersimpan tetap dipertahankan; saat nonaktif pun, setelan tetap tersedia sesuai permintaan ketika aplikasi target dibuka. Mulai otomatis hanya memulihkan fitur yang sudah dikonfigurasi tanpa mengubah tombol, izin, atau pembatasan saat layar terkunci.

Inisialisasi yang memakai setelan atau hasil pemindaian tersimpan menunggu buka kunci pertama setelah perangkat menyala. Mengunci layar kembali tidak mengulang inisialisasi. Pembukaan kunci dideteksi lewat peristiwa sistem tanpa menambah layanan persisten maupun pemantauan berkala. Perilaku penghematan daya dan keamanan saat layar mati tetap terjaga.

## Bahasa yang didukung

Aplikasi ini mendukung 10 bahasa:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

Anda dapat mengganti bahasa tampilan baik dari pemilih bahasa di dalam aplikasi (bahasa sistem ditambah seluruh 10 bahasa) maupun melalui setelan bahasa per aplikasi pada Android 13 ke atas (`locales_config.xml`).

## Kompatibilitas setelah pembaruan dan perlindungan crash

**Setelah memperbarui aplikasi target**, buka Dark App Tools sekali untuk menyelesaikan persiapan, lalu buka kembali aplikasi target. Anda dapat memeriksa **Status modul** di tab aplikasi yang bersangkutan.

- **Pemeriksaan kompatibilitas** menggunakan DexKit untuk memeriksa kode perenderan di APK dasar dan Split APK. Dark App Tools menyimpan cache hasil per aplikasi target di penyimpanan internalnya dan menggunakannya kembali selama konfigurasi tidak berubah.
- **Pada versi baru aplikasi target**, penyesuaian untuk layar seperti WebView pada Sesame dan Halaman Saya pada UgreenConnect tetap diterapkan selama struktur layarnya cocok. UgreenConnect memulihkan koneksi ke setelan setelah pembaruan dan menerapkan warna pilihan ke layar standar. Tidak ada batas atas tetap untuk versi Android, namun modul akan menonaktifkan fitur apa pun yang targetnya tidak dapat diidentifikasi secara unik. Kompatibilitas dengan setiap pembaruan OS atau aplikasi tidak dijamin.

### Perlindungan crash (CrashGuard)

Setelah terjadi **tiga crash terkonfirmasi dalam dua menit** pada aplikasi yang sama, CrashGuard hanya menghentikan perubahan tampilan untuk aplikasi tersebut. Penutupan normal dan muat ulang manual tidak dihitung.

- Untuk **menghapus perlindungan secara manual**, ketuk **Hapus perlindungan** di tab aplikasi yang terdampak, lalu buka kembali aplikasinya.
- Perlindungan akan **terhapus secara otomatis** ketika versi modul atau aplikasi target berubah, atau saat pembaruan OS mengubah `Build.FINGERPRINT`.

## Migrasi dari 0.2.x atau Sesame UI Tools lama

Mulai versi 0.3.0, nama paket berubah menjadi `net.ryuya_dev.darkapps`. Android memasangnya terpisah dari `dev.ryuya.sesameui` yang digunakan hingga versi 0.2.x, sehingga setelan perlu dipindahkan.

1. Pasang APK rilis bertanda tangan yang baru sembari tetap mempertahankan versi lama.
2. Pindahkan secara manual status aktif dan tema untuk Sesame dan povo serta setelan bahasa Dark App Tools. Jika tersedia root dan ADB, Anda juga dapat memakai skrip bantu pada [panduan migrasi (bahasa Jepang)](migration.md) untuk mencadangkan, memindahkan, dan memverifikasi setelan.
3. Nonaktifkan modul lama di Vector, lalu aktifkan modul Dark App Tools yang baru.
4. Paksa berhenti dan buka kembali Sesame dan povo, lalu periksa tampilannya serta **Status modul**.
5. Setelah memastikan versi baru berfungsi dengan baik, hapus instalasi modul lama saja. Aplikasi Sesame dan povo yang asli tetap diperlukan.

## Keterbatasan dan privasi

Modul ini tidak mencakup semua layar maupun setiap implementasi penggambaran kustom. Modul tidak membalikkan warna foto, video, spanduk iklan, atau kode QR secara sembarangan. Foto dan konten web mungkin masih menyisakan area terang. Warna halaman web juga bergantung pada Android System WebView serta dukungan halaman itu sendiri. Peramban eksternal dan aplikasi lain berada di luar cakupan modul.

Aplikasi setelan tidak memiliki izin jaringan, tidak mengirimkan data penggunaan, dan bebas iklan. Setelan, hasil pemeriksaan kompatibilitas, dan status perlindungan crash disimpan secara lokal di perangkat. Modul tidak menambah atau mengubah kendali perangkat, pembelian, maupun pengelolaan kontrak. Ini adalah proyek tidak resmi yang tidak berafiliasi dengan CANDY HOUSE maupun KDDI.

## Berkas rilis dan spesifikasi build

Setiap rilis di GitHub menyertakan APK rilis bertanda tangan, ZIP kode sumber untuk commit terkait, SHA256SUMS, dan hasil verifikasi tanda tangan. Dark App Tools didistribusikan di bawah lisensi [MIT License](../LICENSE).

- Konfigurasi build: `minSdk 35`, `targetSdk 37`, `compileSdk 37.2`, dan Android SDK Build Tools `37.0.0`.
- **Untuk memperkecil ukuran APK**, build hanya menyertakan pustaka native untuk `arm64-v8a` dan terjemahan hanya untuk 10 bahasa yang didukung. R8 mengecilkan kode, serta menghapus resource yang tidak terpakai dan metadata yang tidak diperlukan.
- **Pustaka JNI** disimpan tanpa kompresi agar dapat dimuat langsung dari APK. DexKit terlebih dahulu mencoba pemuat standar (`System.loadLibrary`), lalu `nativeLibraryDir` milik modul, dan terakhir `lib/<abi>/libdexkit.so` di dalam APK.

[Arsitektur dan catatan pengujian (bahasa Jepang)](development.md) · [Lingkungan build](build-environment.md) · [Prosedur rilis (bahasa Jepang)](releasing.md)
