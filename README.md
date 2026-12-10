# Kalender Falak v1.1 - build biasa

Versi 1.1 (versionCode 93), package `com.kalender.falak`.

## Build APK di GitHub

1. Ekstrak ZIP ini. Unggah isi folder proyek ke root repository (termasuk folder tersembunyi `.github`, `app`, `tests`, dan file Gradle). Jangan hanya unggah ZIP mentah. Ganti file lama dengan file terbaru.
2. Di GitHub buka Actions > Build Kalender Falak APK > Run workflow. Tidak perlu memilih mode atau menyiapkan Secrets. Push ke main/master juga menjalankan build otomatis.
3. Buka run terbaru yang sukses. Pada Artifacts unduh `Kalender-Falak-APK-v1.1`, ekstrak, lalu gunakan `Kalender-Falak-v1.1.apk`.

Workflow menggunakan Gradle `assembleDebug`, sehingga Android memberi tanda tangan debug otomatis. APK bisa dipasang sebagai aplikasi biasa. Tidak memerlukan ADB, USB debugging, atau keystore manual untuk build. Workflow memeriksa tanda tangan, package, versi, dan keberadaan APK sebelum upload; file tidak ditemukan menyebabkan build gagal.

## Data lama

**Jangan uninstall v1.0 sebelum APK v1.1 tersedia dan cadangan agenda sudah tersimpan.**

Di aplikasi lama buka Kalender > Sinkronisasi Google Kalender & Cadangan Agenda, lalu pilih **Simpan Cadangan** (.ics). Pastikan file dapat ditemukan di Download dan simpan salinan terpisah. Cadangan .ics hanya mencakup agenda, bukan semua pengaturan dan alarm. Catat pengaturan penting atau ambil screenshot.

Coba instal APK v1.1 terlebih dahulu. Jika Android menolak karena tanda tangan berbeda, pembaruan langsung tidak bisa dilakukan. Setelah memastikan cadangan aman, uninstall v1.0 satu kali, instal v1.1, lalu buka Pengaturan > Sinkronisasi & Cadangan > Cadangan & Pulihkan dan impor agenda (.ics). Jangan impor dua kali. Jika memiliki cadangan lengkap JSON, pulihkan itu sebagai alternatif, bukan bersama .ics. Izin Android, widget, alarm, dan pengaturan yang tidak dicadangkan perlu diatur kembali.

**Catatan:** keystore debug otomatis GitHub dapat berbeda pada build mendatang. Karena itu build sederhana ini tidak menjamin pembaruan langsung dari v1.0 atau ke versi selanjutnya. Keystore permanen dapat disiapkan nanti jika diperlukan. Folder migration berisi alat opsional saja, bukan syarat build.

## Validasi

Kode HTML dan Java identik dengan calon v1.1 Migrasi; hanya workflow dan README yang diubah. Rumus hisab, 178 titik uji, agenda, pengaturan, dan fungsi cadangan lengkap dipertahankan. Uji JavaScript/Ephemeris dijalankan otomatis. Build Android langsung dan instalasi di HP belum diuji oleh pembuat paket; laporan audit lama tidak membuktikan build APK ini.
