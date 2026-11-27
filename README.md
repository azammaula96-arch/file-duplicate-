# Music Duplicate Cleaner (Android)

Proyek Android native sederhana untuk memindai folder yang dipilih pengguna melalui Storage Access Framework.

## Build APK secara online dengan GitHub Actions
1. Buat repository GitHub baru.
2. Upload seluruh isi folder proyek ini ke repository (pastikan `.github/workflows/build-apk.yml` ikut terunggah).
3. Buka tab **Actions** dan jalankan workflow **Build Android APK** (atau push ke branch `main`).
4. Setelah workflow selesai, buka hasil run dan unduh artifact `MusicDuplicateCleaner-debug`.
5. Ekstrak ZIP artifact, lalu instal `app-debug.apk` di Android. Jika diminta, izinkan instalasi dari sumber tersebut.

## Cara pakai
1. Buka aplikasi.
2. Pilih folder musik melalui pemilih folder Android.
3. Aplikasi memindai folder dan subfolder, lalu mencocokkan ukuran dan SHA-256.
4. Satu file pertama dari tiap grup ditandai SIMPAN; sisanya ditandai DUPLIKAT.
5. Periksa pilihan, lalu tekan Hapus yang dipilih dan konfirmasi.

## Catatan
- Ini mendeteksi file yang identik byte demi byte. Lagu sama yang dikodekan dengan format/bitrate berbeda tidak dianggap duplikat.
- Penghapusan melalui Storage Access Framework dan izin folder yang dipilih.
- APK hasil workflow adalah debug APK, bukan rilisan Play Store.
- Uji pada salinan folder musik terlebih dahulu. Penghapusan bersifat permanen pada penyedia dokumen yang digunakan.
