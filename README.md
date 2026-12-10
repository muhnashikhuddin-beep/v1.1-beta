# Kalender Falak v1.0 - Audit pembaruan aman

**Belum dirilis sebagai v1.1.** Pengujian browser dan simulasi data tidak menggantikan uji Android. Package ID tetap `com.kalender.falak`; versionName 1.0, versionCode 92. Semua nama penyimpanan dan alamat `file:///android_asset/index.html` tetap. Rilis v1.1 akan memakai code 93 setelah uji perangkat dan sertifikat asli dipastikan.

## Build dan pembaruan di GitHub

1. Ekstrak isi ZIP ini ke root repository yang sama (folder `app`, `.github`, `tests`, serta file Gradle). Hapus workflow lama yang menghasilkan APK dengan kunci debug acak; jangan simpan beberapa proyek/ZIP di root. Jangan menghapus aplikasi di HP. Buat cadangan agenda dari Pengaturan terlebih dahulu.
2. Jalankan Actions > Build Kalender Falak APK > Run workflow, mode `audit`. Mode ini menjalankan regresi browser dan astronomi, kompilasi Android release tanpa tanda tangan, serta lint. Tidak mengunggah APK instalasi.
3. Untuk APK pembaruan, gunakan **keystore ASLI yang menandatangani APK yang sekarang terpasang**. File APK lama saja tidak memuat private key. Jangan membuat kunci baru dengan harapan bisa menimpa instalasi lama. Jangan memasukkan keystore/password ke kode atau chat.
4. Repository Settings > Secrets and variables > Actions: tambahkan repository secrets `FALAK_KEYSTORE_BASE64` (isi keystore asli di-encode Base64), `FALAK_KEYSTORE_PASSWORD`, `FALAK_KEY_ALIAS`, `FALAK_KEY_PASSWORD`. Untuk keystore debug ASLI, alias lazimnya `androiddebugkey` dan password lazimnya `android`, tetapi harus sesuai keystore tersebut. Jangan menebak sidik jari.
5. Tambahkan repository variables `FALAK_OLD_CERT_SHA256` (digest SHA-256 sertifikat penanda tangan dari APK lama, gunakan `apksigner verify --print-certs APK_LAMA.apk`) dan `FALAK_OLD_VERSION_CODE` (lihat `aapt dump badging APK_LAMA.apk`). Ambil dari APK yang benar-benar terpasang. Workflow membandingkan sertifikat APK baru, package ID, versi dan keberadaan artefak; gagal jika tidak cocok.
6. Jalankan mode `candidate`. Jika sukses, unduh artefak `Kalender-Falak-APK-candidate`, berisi `Kalender-Falak-v1.0-Uji.apk` dengan versi 1.0/code 92 dan tanda tangan lama. Uji di perangkat cadangan dengan APK lama dan data contoh: instal timpa tanpa uninstall, cek agenda/markaz/koreksi isbat/tampilan, agenda malam/siang, Google 2 arah, alarm dengan izin dan restart HP, widget, GPS, notifikasi dan navigasi kembali. Jika gagal, jangan lanjut.
7. Setelah seluruh uji perangkat yang diperlukan lulus, jalankan mode `release_v11` dengan checkbox `device_tests_passed` disetujui. Workflow mengubah versi untuk build tersebut menjadi 1.1/code 93, menjalankan lagi tes dan lint, dan mengunggah APK hanya jika verifikasi kunci/identitas lulus. Checkbox merupakan konfirmasi manusia, bukan bukti otomatis bahwa tes perangkat sudah dijalankan.

Jika kunci lama hilang (misalnya hanya dibuat pada GitHub runner sementara dan tidak pernah disimpan), update in-place tidak dapat dijamin dan biasanya tidak memungkinkan. Jangan uninstall versi lama hanya untuk memaksa instalasi. Pertahankan data dan cari kunci asli; migrasi melalui cadangan merupakan opsi terpisah yang memerlukan persetujuan.

## Perbaikan audit
- Data agenda tidak dihapus hanya karena respons kalender Android kosong akibat error, tidak lengkap, rusak, atau terpotong pada 600 acara.
- Pencocokan instance agenda berulang mendahulukan kunci instance persis; dua event Google berbeda yang judul/jamnya sama tidak digabung. Kunci upload yang sukses tetap disimpan jika pull berikutnya gagal.
- Lingkaran coretan pada susunan kiri/kanan memakai garis ganda asimetris tanpa rotasi agar tidak keluar dari kotak tanggal. Uji ulang 320 kombinasi pada lima lebar layar lulus.
- Tidak mengubah rumus hisab, 178 markaz, pilihan tampilan kustom, package ID atau penyimpanan pengguna.
- Lihat `HASIL_AUDIT.txt` untuk log pengujian.
- Build nyata tidak dapat dilakukan dalam lingkungan audit ini (Android SDK/Gradle tidak tersedia, DNS eksternal tidak berfungsi). Workflow baru diverifikasi sintaks dan gate-nya secara simulasi; belum dijalankan di GitHub atau Android asli.

## Riwayat versi lama (referensi historis)


Proyek Android *Kalender Falak* siap build otomatis melalui **GitHub Actions** (tanpa perlu install Android Studio).

## Riwayat penyempurnaan sebelum rilis v1.0
- **Penyempurnaan Bahasa & Tampilan Normal:**
  - Menghapus banner notifikasi *Ba'da Ghurub* di atas kalender sehingga pergantian hari Hijriyah sejak Maghrib berjalan alami tanpa spanduk tambahan.
  - Merapikan seluruh kalimat antarmuka, label panel per halaman, notifikasi simpan/edit/hapus agenda, pencegahan jadwal bentrok, dan pengaturan Google Kalender agar ringkas dan nyaman dibaca.
- **Seluruh fitur v87–v90 tetap utuh:** Pergantian hari Hijriyah sejak Maghrib + agenda Malam/Siang, pencegahan jadwal bentrok, sinkronisasi Google Kalender 2 arah (Android Calendar Provider + Google Apps Script), isolasi panel kontrol per halaman, widget tunggal 3 gaya, dan audio Adzan Subuh bawaan.

## Rilis v1.0: audit regresi dan perbaikan bug
- `versionName` Android menjadi `1.0`, dengan `versionCode` 92 (bukan 1) agar lebih besar dari versi pengembangan 91. `applicationId`, nama aplikasi, kunci penyimpanan dan data pengguna tidak diubah. Pembaruan APK tetap memerlukan tanda tangan yang sama dengan APK terpasang.
- Memperbaiki pemetaan agenda Malam/Siang berdasarkan ghurub setempat: pukul 00:00 sampai sebelum ghurub menggunakan tanggal Masehi hari tersebut, dan ba'da ghurub masuk malam hari berikutnya. Pilihan malam/siang menggunakan ghurub sebenarnya, bukan batas jam 17:00 tetap. Data tanggal/jam kosong ditolak, tidak diganti secara diam-diam dengan nilai default. Konflik jadwal diperiksa ulang setelah pemilihan periode.
- Penutupan modal dalam mode Android tidak lagi menjalankan `history.back()` yang tidak sesuai dengan riwayat internal bridge. Panduan hisab diperbarui dari 134 menjadi 178 titik Ephemeris. Versi tercantum di judul HTML, Pedoman, Pengaturan > Reset Awal, serta nama artefak APK.
- Hasil uji: `node tests/ephemeris-kemenag.cjs` lulus (12/12 prediksi kalender, contoh Cibeas, 178 titik nasional); `python tests/ephemeris-ui.py` lulus (48 skenario HP/desktop); `python tests/app-regression.py` lulus (43 pemeriksaan x 3 viewport = 129 pemeriksaan, 360/411/1280 px). Tidak ditemukan kesalahan JavaScript pada skenario yang diuji. Rumus Ephemeris dan data markaz tidak diubah pada rilis ini.
- Keterbatasan: Chromium headless menjalankan konten HTML offline dengan penyimpanan in-memory pengganti bila origin diblokir; simulasi bridge bukan pengujian perangkat Android. SDK/Gradle tidak tersedia, sehingga build APK, notifikasi/alarm, GPS, widget native, izin Android, dan sinkronisasi Google Kalender langsung belum diuji. Tidak ada klaim bebas bug secara menyeluruh.

## v1.0 - Panel Hari Besar yang dapat dilipat
- Di layar HP (kurang dari 768 px), daftar Hari Besar & Acara Bulan Ini tertutup saat aplikasi dibuka. Ketuk judul atau panah untuk membuka/menutup daftar ke bawah; jumlah acara tetap terlihat. Tablet/desktop terbuka secara default dan dapat dilipat.
- Pilihan pengguna bertahan ketika berpindah tanggal, bulan, mode dan tab selama sesi aplikasi; tidak mengubah data acara maupun penanda kalender.
- Uji Chromium: `python tests/holiday-collapse.py` (360/411/1280 px), `python tests/app-regression.py` (129 pemeriksaan), `node tests/ephemeris-kemenag.cjs` lulus. Build Android belum diuji. Workflow GitHub dan versi Android tidak diubah.

## v1.0 - Kalender memanjang di HP
- Tinggi kotak tanggal di HP (lebar di bawah 768 px) ditingkatkan dari 48 px menjadi 66-84 px menyesuaikan tinggi layar. Tujuh kolom tetap, pada mode Hijriyah maupun Masehi. Tampilan tablet/desktop tidak diubah selain penghapusan tombol pintasan.
- Tombol Gerhana Tahun Ini dan Hari Besar Islam di bawah kisi tanggal dihapus. Menu Gerhana, penanda acara, serta panel Hari Besar & Acara Bulan Ini yang dapat dilipat tetap tersedia. Data agenda, algoritma hisab, versi Android dan workflow GitHub tidak diubah.
- Uji `python tests/calendar-layout.py`: 15 kombinasi tampilan pada lebar 320/360/411/768/1280 px, termasuk bulan dengan 5/6 minggu, seleksi tanggal, panel acara, dan pemeriksaan overflow kotak tanggal. Uji `python tests/holiday-collapse.py`, `python tests/app-regression.py` (129 pemeriksaan), `python tests/ephemeris-ui.py` (48 skenario), dan `node tests/ephemeris-kemenag.cjs` (12 tanggal, 178 titik) lulus. APK/WebView Android belum diuji.

## v1.0 - Tanggal utama besar dan tanggal pendamping di bawah
- Mode Hijriyah: angka Arab Hijriyah besar di atas, Masehi lebih kecil tepat di bawah; mode Masehi: angka Masehi besar di atas, angka Arab Hijriyah lebih kecil di bawah. Pasaran tetap paling bawah. Angka utama 23-26 px dan pendamping 11-12 px. Tanggal luar bulan tetap samar; penanda agenda, warna Jumat/Ahad dan panel lipat acara tetap tersedia.
- Uji Chromium `python tests/calendar-layout.py`: 15 kombinasi pada layar 320/360/411/768/1280 px, kedua mode, urutan vertikal, ukuran huruf, angka Arab, kecocokan tanggal Masehi, tidak overflow, navigasi, panel acara. `python tests/app-regression.py` (129), `python tests/holiday-collapse.py` (3), `python tests/ephemeris-ui.py` (48), `node tests/ephemeris-kemenag.cjs` (12 tanggal, 178 markaz) lulus. APK/WebView Android belum diuji. Versi Android, workflow GitHub dan mesin hisab tidak diubah.


## Revisi Ephemeris - acuan Kemenag 2026
- Acuan rumus: *Ephemeris Hisab Rukyat 2026*, Direktorat Urusan Agama Islam dan Bina Syariah, Kementerian Agama RI, hlm. 444–454 (contoh POB Cibeas). [Katalog resmi](https://simbi.kemenag.go.id/eliterasi/portal-web/buku-digital/ephemeris-hisab-rukyat-2026-69566ee622db8); [salinan buku](https://id.scribd.com/document/976231056/Ephemeris-Hisab-Rukyat-2026).
- Acuan kriteria: [PMA Nomor 1 Tahun 2026, Pasal 4](https://jdih.kemenag.go.id/yzxkthpo/regulation/peraturan-menteri-agama-1-2026_260427.pdf). Tinggi toposentrik >= 3 derajat, elongasi geosentrik >= 6,4 derajat. Implementasi menggunakan tinggi mar'i pusat sebagai representasi toposentrik, dengan tepi atas/bawah ditampilkan terpisah. Pilihan 2 derajat/8 jam adalah alternatif, bukan PMA.
- Ghurub: semidiameter Matahari aktual, refraksi horizon 34'30", Dip = 0,0293 × sqrt(elevasi). Refraksi hilal dihitung dari tepi atas geometrik sesuai contoh buku, lalu tinggi pusat dan tepi bawah diturunkan dari semidiameter. Elevasi aplikasi tetap 10 m (asumsi aplikasi, bukan ketetapan Kemenag).
- Mukts menggunakan pencarian numerik waktu Bulan terbenam; nilai negatif ditampilkan apabila Bulan terbenam lebih dulu. Kalender dan menu ijtimak Ephemeris memakai evaluasi yang sama, termasuk pemindaian titik markaz Indonesia dan keputusan 29/30 hari.
- Mesin posisi Matahari/Bulan dan ijtimak tetap algoritmik Jean Meeus, bukan salinan tabel resmi Kemenag per jam. Prediksi hisab bukan ketetapan sidang isbat. Pilihan Al Anwar dan pengaturan metode awal yang sudah ada tetap dipertahankan. Waktu salat dan modul native Android tidak dirombak pada revisi ini.
- Pengujian: `node tests/ephemeris-kemenag.cjs` membandingkan 12 tanggal prediksi dalam buku (hlm. 15–16) dan contoh Cibeas (elevasi 137 m), serta memeriksa sintaks JS. Build APK/ujicoba WebView Android belum dilakukan. Uji browser headless dijalankan secara offline pada revisi selanjutnya (lihat bagian di bawah).

## Perbaikan HTML Ephemeris sebelum v1.0
- Memperbaiki kegagalan tanggal rukyat setelah integrasi mesin kalender: `day29JD` tersedia pada entri kalender dan tanggal ke-29 dihitung dari `startJD + 28`. Input yang tidak valid ditolak sebelum perhitungan.
- Menampilkan tinggi toposentrik geometrik terpisah dari hakiki dan mar'i; menyelaraskan pilihan WIB/WIS pada rincian dengan halaman ijtimak. Rumus astronomi dan kriteria revisi Kemenag sebelumnya tidak diubah.
- Uji browser `python tests/ephemeris-ui.py` lulus pada Chromium headless (411 dan 1280 piksel): 12 awal bulan 2026 x 2 mathla x 2 viewport, rincian sore 29/30, pergantian metode Al Anwar dan Meeus, serta kesesuaian tanggal dengan mesin kalender. Uji menggunakan konten HTML offline dan fallback localStorage in-memory bila origin tidak mendukungnya. Belum diuji pada WebView Android atau build APK.

## Uji Markaz Rukyatul Hilal Indonesia
- Buka menu Ijtimak > metode Ephemeris > **Uji Markaz Rukyatul Hilal Indonesia**. Tabel menampilkan semua 178 titik pembanding (19 lokasi rukyat dengan koordinat terdokumentasi, 69 kota uji dan 90 wilayah preset lain), termasuk yang tidak memenuhi kriteria. Pilih sore 29/30 (atau simulasi H+1), WIB/WITA/WIT, jenis markaz, status, dan cari nama. Ketuk nama untuk mengganti lokasi khusus halaman Ijtimak, tanpa mengganti markaz global.
- Satu mesin Ephemeris menghitung ghurub setempat, hakiki, toposentrik geometrik, mar'i pusat, elongasi geosentrik, umur Bulan dan status untuk semua titik. Daftar ini juga dipakai keputusan mathla Indonesia pada kalender. Elevasi tetap 10 m seragam agar sesuai mesin keputusan yang sudah ada; ketinggian lokasi asli yang terdokumentasi hanya metadata, bukan nilai yang digunakan pada pemindaian ini. Waktu tabel menggunakan zona sipil masing-masing lokasi.
- Koordinat 82 lokasi dari PDF pengguna *Peta Ketinggian Hilal pada Setiap Awal Bulan Qamariah 1447/1448 H (2026 M)*, halaman cetak 39-40 (69 kota uji, 13 menara/POB/pantai). Enam lokasi tambahan dari laporan Kemenag wilayah, Lajnah Falakiyah Lamongan, dan penelitian UIN Sunan Ampel. Sumber per titik dan koordinat DMS lengkap tersedia di `tests/markaz-nasional-data.json`. Daftar lokasi bukan klaim bahwa seluruh 178 titik merupakan lokasi resmi Kemenag; daftar resmi kegiatan rukyat dapat berubah tiap bulan (contoh: [88 titik Zulhijah 1447 H](https://kemenag.go.id/nasional/ini-88-titik-pemantauan-hilal-awal-zulhijah-1447-h-pada-17-mei-2026-W2QaI)). Acuan rumus dan kriteria tetap Ephemeris Kemenag 2026 sebagaimana diuraikan di atas. Tidak ada penamaan lembaga lain pada antarmuka sebagai standar hisab.
- Uji numerik: 17 Februari 2026 0/178; 18 Februari 2026 178/178; 17 Mei 2026 178/178; 9 Desember 2026 4/178. Seluruh 12 tanggal referensi Kemenag 2026 tetap cocok dan contoh numerik Cibeas tetap lulus. Uji browser headless 411 dan 1280 piksel memeriksa tabel, filter, sore berikutnya, pemilihan lokasi khusus, perpindahan metode dan 48 skenario sebelumnya. Ini adalah validasi regresi program, bukan verifikasi 178 koordinat atau data hisab terhadap seluruh tabel resmi Kemenag. Build APK belum diuji.

## v1.0 - Kalender HP ringkas dan pop-up agenda

- Layar di bawah 768 CSS px: daftar bulanan, sinkronisasi Google, agenda terpilih, dan pengaturan alarm tidak ditampilkan di halaman Kalender. Banner untuk mematikan alarm yang sedang berbunyi tetap tersedia.
- Ketuk tanggal untuk menampilkan hari besar/acara dan agenda pada tanggal tersebut. Tambah/edit/hapus agenda dan lihat rincian hari besar dari dialog. Tekan lama (480 ms) langsung membuka formulir tambah agenda. Mode Hijriyah mempertahankan pengelompokan berdasarkan ghurub; mode Masehi berdasarkan tanggal sipil.
- Sinkronisasi, impor/ekspor cadangan agenda, dan alarm dapat dikelola dari Pengaturan. Tampilan tablet/desktop tetap seperti sebelumnya.
- Widget native dengan tujuan `agenda` membuka dialog tanggal di HP; tombol kembali Android diuji melalui simulasi bridge, bukan perangkat fisik.
- Uji ulang: `python tests/day-popup.py`, `python tests/app-regression.py`, `python tests/calendar-layout.py`, `python tests/holiday-collapse.py`, `node tests/ephemeris-kemenag.cjs`, `python tests/ephemeris-ui.py`. Pengujian browser memakai Chromium dengan konten HTML offline dan penyimpanan cadangan dalam memori jika dibatasi sandbox. Build APK dan sinkronisasi Google/alarm native belum diuji secara langsung.


## v1.0 - Pengaturan bertingkat dan tanggal regular

- Tanggal utama Hijriyah dan Masehi memakai font-weight 400. Ukuran dan susunan vertikal tetap.
- Pengaturan: 7 kategori utama, 23 submenu; hanya satu formulir aktif. Kontrol lama tetap memakai ID dan handler semula.
- Navigasi: tombol kembali, browser Back/Forward, dan simulasi back Android; pintasan isbat dan acara tahunan diarahkan ke submenu terkait.
- Cadangan agenda .ics memakai fungsi yang sudah tersedia (bukan cadangan seluruh pengaturan).
- Tes: 150 pemeriksaan navigasi pada masing-masing layar 320, 411, 768; uji desktop 23 submenu; regresi aplikasi, kalender, agenda dan ephemeris. Tes HTML melalui Chromium offline. Native Android belum diuji.
- Build GitHub Actions, versionName 1.0 dan versionCode tetap.

## v1.0 - Personalisasi tampilan kalender
- Pengaturan > Tampilan & Widget: Ukuran & font tanggal, Susunan kalender, Penanda agenda & hari besar. Pratinjau Hijriyah/Masehi langsung pada tiap submenu. Tanggal utama Regular (400) tetap bawaan; pilihan Medium, Semibold, Bold, Extra bold. Ukuran tanggal utama, pendamping, dan pasaran dapat disetel terpisah, dengan batas responsif untuk mencegah angka terpotong.
- Pilihan susunan vertikal tengah/kiri/kanan atau berdampingan, tinggi kotak otomatis/ringkas/normal/ekstra lega, serta visibilitas tanggal pendamping dan pasaran.
- Penanda agenda dan hari besar terpisah: kotak bulat, kotak siku, lingkaran garis, lingkaran coretan (CSS), lingkaran isi, titik, garis bawah, tanpa bentuk. Pilihan jumlah agenda dan nama agenda pertama; popup lengkap/ringkas (ringkas menyembunyikan lokasi). Agenda tetap diprioritaskan pada tanggal yang bertepatan dengan hari besar, kedua informasi tetap tersedia melalui popup tanggal. Pilihan disimpan dalam data kalender yang sama; reset tampilan tidak menghapus agenda. Widget native tidak diubah.
- Uji Chromium offline: `python tests/calendar-appearance.py` 320 kombinasi tata letak/penanda pada 5 ukuran layar, kontrol, penyimpanan/pemulihan (simulasi penyimpanan jika origin diblokir), reset dan akses agenda; `python tests/calendar-layout.py` 15 kombinasi bawaan; `python tests/settings-navigation.py` 632 pemeriksaan (158 x 4 ukuran); `python tests/app-regression.py` 129 pemeriksaan; `python tests/day-popup.py` lulus; `python tests/ephemeris-ui.py` 48 skenario; `node tests/ephemeris-kemenag.cjs` lulus 12 prediksi dan pemindaian nasional. Build APK, penyimpanan dan fitur native pada perangkat nyata belum diuji.
