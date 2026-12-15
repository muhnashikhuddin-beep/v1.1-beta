# Kalender Falak v1.2 - Signed Release

Versi 1.2 (versionCode 100), package `com.kalender.falak`.

## Pembaruan aplikasi mulai build 100

- Instal build 100 bertanda tangan tetap satu kali. Pengaturan > Aplikasi > Pembaruan aplikasi: pemeriksaan otomatis setiap 24 jam saat aplikasi terbuka aktif secara default, dapat dimatikan. Periksa manual kapan saja.
- Setiap rilis resmi dengan versionCode lebih tinggi dan tag `build-N` dapat diunduh langsung dari aplikasi. Android tetap meminta izin instalasi dari sumber ini dan konfirmasi pemasangan; tidak ada instalasi diam-diam. APK diverifikasi ukuran, SHA-256 bila tersedia, package ID, versionCode, dan sertifikat tetap sebelum installer dibuka.
- Workflow cabang `revisi-alamat-kalkulator` dan `main` membangun, menguji, menandatangani, memeriksa database Overture bawaan, lalu menerbitkan APK resmi di GitHub Releases. Naikkan versionCode, meta application-build, dan riwayat pembaruan setiap rilis berikutnya. Rilis lama tidak ditimpa.
- Data agenda dan pengaturan dipertahankan jika Android menerima update dengan package dan sertifikat yang sama. Uji instalasi fisik tetap diperlukan.

## Build APK di GitHub

1. Tambahkan repository Actions Secrets `KEYSTORE_B64` dan `KEYSTORE_PASSWORD` dari paket signing privat yang disimpan di luar GitHub.
2. Buka Actions > Build Kalender Falak APK > Run workflow. Push ke main/master juga memicu build otomatis.
3. Unduh artifact `Kalender-Falak-APK-v1.2-release` dari run sukses. APK memakai sertifikat tetap yang diperiksa melalui SHA-256 di `signing/release-cert.sha256`.

Jangan commit keystore atau password. Setiap update wajib memakai sertifikat yang sama, package ID yang sama dan versionCode lebih tinggi. Peralihan dari debug ke release memerlukan cadangan data dan instalasi ulang bila Android menolak tanda tangan berbeda.

## Data lama

**Jangan uninstall versi sebelumnya sebelum APK v1.2 tersedia dan cadangan agenda sudah tersimpan.**

Di aplikasi lama buka Kalender > Sinkronisasi Google Kalender & Cadangan Agenda, lalu pilih **Simpan Cadangan** (.ics). Pastikan file dapat ditemukan di Download dan simpan salinan terpisah. Cadangan .ics hanya mencakup agenda, bukan semua pengaturan dan alarm. Catat pengaturan penting atau ambil screenshot.

Coba instal APK v1.2 terlebih dahulu. Jika Android menolak karena tanda tangan berbeda, pembaruan langsung tidak bisa dilakukan. Setelah memastikan cadangan aman, uninstall versi lama satu kali, instal v1.2, lalu buka Pengaturan > Sinkronisasi & Cadangan > Cadangan & Pulihkan dan impor agenda (.ics). Jangan impor dua kali. Jika memiliki cadangan lengkap JSON, pulihkan itu sebagai alternatif, bukan bersama .ics. Izin Android, widget, alarm, dan pengaturan yang tidak dicadangkan perlu diatur kembali.

**Catatan:** APK release menggunakan kunci tetap; jangan menghapus kunci privat dan cadangannya.

## Validasi

v1.2 menggunakan HTML hasil audit kelayakan dan revisi DMS/pembaruan terakhir. Nomor versi di judul, metadata, panduan, pengaturan, dan teks berbagi diselaraskan. Ekspor ijtima menampilkan irtifa dalam DMS dan elongasi desimal; penghubung Android mendukung penyimpanan XLSX biner. Package ID, data lokal, dan sertifikat rilis tetap dipertahankan. Uji sintaks JavaScript lokal telah lulus; GitHub Actions menjalankan uji Ephemeris dan verifikasi APK bertanda tangan. Instalasi fisik belum diverifikasi.

## Stabilitas widget v1.2 (97)

- Refresh rutin hanya memperbarui teks countdown jika isi widget tidak berubah. Render penuh hanya saat data, konfigurasi, tanggal, atau jadwal berubah, setelah proses dimulai kembali, atau saat refresh manual.
- Layout diberi resource baru untuk memaksa launcher memuat ulang sekali saat pembaruan; bitmap latar dibatasi menjadi 360 × 220 piksel dan jadwal menit hanya menggunakan satu batas countdown. Alarm/watchdog widget dihentikan jika tidak ada widget aktif. Kegagalan render dicatat di logcat dengan tag FalakWidget.
- Tidak mengubah perhitungan hisab, format WIS, applicationId, atau sertifikat permanen. Belum diuji pada launcher perangkat fisik; pembatasan baterai Android tetap dapat menunda alarm.

## Perbaikan widget v1.2 (96)

- Countdown tetap HH:mm tanpa angka negatif, dengan pembaruan pada batas menit dan perpindahan sholat. Alarm menit tidak membangunkan perangkat; bila Android membatasi alarm, pembaruan dapat tertunda. WIS tetap memakai siklus 12 jam sebagaimana panduan, tanpa mengubah rumus hisab.
- Agenda berakhir disaring secara native setelah waktunya lewat; payload memuat waktu selesai dan hingga 30 agenda cadangan. Payload lama tetap kompatibel dan disinkron ulang saat aplikasi dibuka.
- Tambahkan uji Java mandiri untuk batas countdown dan agenda. Pengujian fisik Android belum dilakukan.

## Riwayat v1.1 (arsip)

## Revisi Gerhana (v1.1, tetap rilis biasa)

- Tabel No. 16 halaman 79 ditranskripsi dari foto kitab yang disediakan pengguna. Majmu'ah memakai tahun Hijriyah yang sedang diuji; Mabsuthah adalah sisanya. Harakat Istiqbal berbeda dengan Ijtimak akhir bulan. Seluruh nilai dihitung dalam menit busur, dinormalisasi modulo 360, dan batas dicocokkan dengan bagian derajat bulat sebagaimana kolom tabel. Ini adalah interpretasi batas menit karena foto tidak mencantumkan batas pecahan derajat.
- Panel Uji kemungkinan gerhana menampilkan dua hasil untuk tiap bulan. Hisab rinci yang tidak lolos saringan tetap dapat diperiksa dari panel, tetapi tidak dimasukkan daftar utama Taqribi. Perbedaan bukan bukti bahwa seluruh rumus kitab asli salah.
- Hasil Qath'i/Taqribi diberi label perkiraan dan pembanding algoritmik Meeus berdasarkan jenis dan tanggal (jendela pencocokan +/-3 hari; Bulan kini mencakup penumbra dan umbra). Keterlihatan markaz berbeda dari keberadaan global.
- Ephemeris: perbaikan zona waktu pada override lokasi, konsistensi uji wilayah menggunakan perhitungan lokal, dan label 7 titik uji (bukan jaminan cakupan geografis seluruh Indonesia). Kontak global Matahari yang dahulu memakai durasi tetap 135/65/3 menit tidak lagi ditampilkan; kontak lokal tetap dihitung. Mesin astronomi utama tidak dikalibrasi ulang.
- Uji browser Chromium: 28 pemeriksaan x 3 ukuran layar (360,411,1280); 10.104 kombinasi tahun-bulan-jenis validasi tabel pada masing-masing ukuran; 129 pemeriksaan regresi aplikasi; 12/12 tanggal Ephemeris Kemenag tetap sesuai. Tes Android native dan build APK tidak dijalankan di lingkungan ini.
- Acuan eksternal: https://eclipse.gsfc.nasa.gov/SEdecade/SEdecade2011.html ; https://eclipse.gsfc.nasa.gov/phase/phase2001gmt.html ; https://theskylive.com/lunar-eclipses/2011-12-10?cc=ID ; https://theskylive.com/solar-eclipse?geoid=1643776&id=2016-03-09 .
- Kasus kitab: Muharram 1433 Bulan 5 derajat 43 menit (mungkin), Matahari 21 derajat 10 menit (tidak mungkin); Jumadil Ula 1416 Matahari 6 derajat 56 menit (mungkin).
- Catatan historis: pengujian tersebut dilakukan sebelum migrasi ke signing release.

## Koreksi gerhana penumbra Ramadan 1448 (v1.1)

- Bug: `magU <= 0` mengeluarkan seluruh gerhana penumbra. Sekarang magnitudo penumbra dihitung dari `(1.5573 + u - abs(gamma)) / 0.5450`; kejadian diterima jika positif. Jenis total/sebagian/penumbra ditentukan terpisah dari magU.
- Semua jenis ditampilkan. Penumbra tidak mempunyai fase U1/U4; kontak P1/P4 ditampilkan bersama puncak global. Visibilitas lokal dihitung pada fase P1-P4 dengan ambang terbenam/terbit Bulan standar (paralaks, semidiameter, refraksi). Fase umbra yang di atas ufuk disajikan terpisah bila ada. Perhitungan ini tidak menjamin keterlihatan mata telanjang dan tidak memasukkan elevasi/halangan horizon lokal.
- Uji 21 Februari 2027: P1 04:14:17 WIB, puncak 06:13:32 WIB, P4 08:12:46 WIB; mag penumbra 0.91981, mag umbra -0.06373. Markaz Sarang (koordinat aplikasi) fase geometris di atas ufuk hingga sekitar 05:38 WIB, puncak di bawah ufuk. Pembanding NASA: https://eclipse.gsfc.nasa.gov/LEplot/LEplot2001/LE2027Feb20N.pdf (P1 04:12:20, puncak 06:12:50.5, P4 08:13:19 WIB, mag penumbra 0.9266).
- Uji browser: 75/75 pemeriksaan baru (25 per layar 360,411,1280); 84/84 pemeriksaan gerhana terdahulu; 129/129 regresi; uji sintaks dan 12/12 prediksi Kemenag. Tidak ada error runtime pada skenario tersebut.
- Keterbatasan: pendekatan Meeus masih melewatkan gerhana penumbra marginal 18 Juli 2027 pada katalog NASA; kasus batas sangat tipis memerlukan ephemeris lebih presisi atau katalog. Koreksi ini bukan validasi lengkap seluruh abad. Waktu gerhana adalah pendekatan, bukan data katalog resmi.
- Catatan historis: pengujian tersebut dilakukan sebelum migrasi ke signing release.

### v1.1 - Status sholat gerhana
- Judul ketiga metode tidak lagi memuat nomor urut atau jumlah gerhana.
- Kartu dan detail gerhana menonjolkan status sunnah/tidak disunnahkan sholat gerhana sesuai prediksi markaz. Penumbra saja tidak disunnahkan menurut LF PBNU. Untuk Qath'i/Taqribi, status ini mengacu pada pembanding Ephemeris; tanpa pasangan peristiwa, status belum terkonfirmasi. Data hisab kitab tidak diubah.
- Rujukan: https://jombang.nu.or.id/nasional/gerhana-bulan-penumbra-tak-disunnahkan-shalat-ini-penjelasannya-pFYso dan https://www.nu.or.id/nasional/begini-tata-cara-shalat-gerhana-bulan-EsmLr
- Detail fase astronomis tetap tersedia. Status hanya prediksi model; bukan jaminan pengamatan aktual atau fatwa baru. Keterbatasan kasus gerhana penumbra sangat tipis masih sama seperti versi sebelumnya.
- Uji Chromium: tests/eclipse-prayer.py 72 pemeriksaan, eclipse-penumbra.py 75, eclipse-audit.py 84, app-regression.py 129; ephemeris-kemenag.cjs lulus 12 tanggal prediksi. Build APK belum diuji di lingkungan ini.
- Catatan historis: pengujian tersebut dilakukan sebelum migrasi ke signing release.

## Default metode Ephemeris (v1.1)
- Pada setiap pembukaan ulang aplikasi, Ijtima' dimulai dengan Ephemeris Jean Meeus dan Gerhana dimulai dengan Ephemeris. Pilihan Qath'i/Taqribi tetap tersedia dan bertahan selama sesi aplikasi. Pilihan lama tidak menimpa default; data lokasi, agenda, jam, dan standar kalender tidak diubah.
- Reset pengaturan juga mengembalikan kedua metode ke Ephemeris.
- Pengujian Chromium offline (localStorage simulasi): default-ephemeris.py 78/78; app-regression.py 129/129; eclipse-prayer.py 72/72; ephemeris-ui.py 48 skenario. ephemeris-kemenag.cjs lulus 12/12 prediksi, Cibeas, 178 titik dan sintaks JavaScript.
- Catatan historis: pengujian tersebut dilakukan sebelum migrasi ke signing release.

## v1.1 - Detail gerhana di kalender dan kategori warna
- Ketuk tanggal bertanda gerhana di HP untuk membuka pop-up tanggal. Kartu gerhana memuat jenis, status sunnah sholat berdasarkan markaz aktif, waktu puncak global, dan tombol Detail yang membuka rincian fase serta titik uji Indonesia. Tutup detail atau gunakan tombol kembali untuk kembali ke pop-up tanggal. Desktop tetap menggunakan detail tanggal dan tombol gerhana yang telah tersedia. Tanggal gerhana tetap mengikuti tanggal lokal puncak global, seperti versi sebelumnya; mesin hisab tidak diubah.
- Warna agenda tidak lagi diambil dari hash judul. Pilih kategori ketika menambah atau mengedit agenda: umum hijau, ibadah/kajian emas, pendidikan biru, pekerjaan/rapat jingga, keluarga/pribadi merah muda, kesehatan toska, sosial/organisasi indigo. Hari besar Islam emas, nasional merah, gerhana ungu, acara tahunan abu kebiruan. Legenda ada di Pengaturan > Tampilan & Widget > Penanda Kalender. Penanda bentuk pilihan pengguna tetap berlaku.
- Jika beberapa jenis peristiwa jatuh pada tanggal yang sama, prioritas bingkai: gerhana, nasional, Islam, tahunan, lalu agenda pertama menurut waktu. Titik kecil untuk warna tambahan (maksimal tiga titik dan indikator + jika lebih banyak). Seluruh peristiwa tetap tersedia di rincian tanggal. Warna peringatan bentrok tetap merah. Warna manual lama dipertahankan sebagai pilihan lama; agenda otomatis lama dan agenda impor tanpa kategori menjadi hijau umum. Kategori memakai field color lama, sehingga tidak perlu migrasi skema. Impor lama yang mengirim warna auto tidak menimpa kategori yang telah dipilih.
- Uji Chromium offline: tests/calendar-eclipse-colors.py 101/101 (320,411,1280), termasuk penumbra 21 Februari 2027, gerhana Matahari 9 Maret 2016, gerhana Bulan 10 Desember 2011, tanggal dengan beberapa jenis peristiwa, kategori dan penyimpanan, browser back dan simulasi Android back. Regresi: app-regression 129, day-popup 96, eclipse-prayer 72, calendar-appearance 320 kombinasi, sync-safety 14 (simulasi), full-backup 25 (data sintetis), default-ephemeris 78; ephemeris-kemenag 12/12 prediksi dan uji sintaks lulus. Tidak ada kesalahan runtime pada skenario yang lulus. Android native, build APK dan sinkron akun Google sesungguhnya belum diuji.
- Catatan historis: pengujian tersebut dilakukan sebelum migrasi ke signing release.

## Pembaruan kalender dan widget
- Kotak kalender tipis, warna kategori agenda dan pop-up gerhana; HTML identik dengan file uji Kotak Tipis.
- Countdown widget tidak lagi menggunakan penghitung negatif; pembaruan melalui alarm dan jadwal refresh Android. Uji perangkat asli tetap diperlukan.
