# LapaQu APK (build lewat GitHub)

Proyek ini membungkus aplikasi web LapaQu (Google Apps Script) menjadi aplikasi Android (APK).
APK dibuat **otomatis oleh GitHub Actions**: Anda hanya mengunggah file, lalu mengunduh APK-nya.

## Langkah singkat

1. **Pasang pembaruan Web App dulu.** Tempel `Code.gs` dan `Index.html` versi **1.4.0 (build 18)** ke Apps Script, lalu *Deploy > Manage deployments > Edit > Version: New version*. Notifikasi dan pembuatan ikon bergantung pada versi ini.
2. **Siapkan repositori GitHub** `takmirulmasjidaluswah-ai/LapaQu` (boleh *Private*).
3. **Unggah seluruh isi folder ini** ke repositori (*Add file > Upload files*, seret semua isi, termasuk folder `app`, `tools`, `keystore`, `docs`, dan `.github`).
   - Jika folder tersembunyi `.github` tidak ikut terunggah: *Add file > Create new file*, ketik nama `.github/workflows/build-apk.yml`, lalu tempel isi dari `docs/build-apk.yml.txt`.
4. **Alamat aplikasi dan ID paket sudah terisi** di `lapaqu.properties` (`url=` alamat `/exec` Anda, `paket=id.lapaqu.sid`). Ubah hanya bila alamat Web App berganti. **Nama, versi, dan logo ikon** diambil otomatis dari alamat itu saat build.
5. Buka tab **Actions**. Build berjalan otomatis setiap ada unggahan baru (atau tekan *Build APK LapaQu > Run workflow*). Tunggu sekitar 5-10 menit sampai tanda centang hijau.
6. Klik hasil build tersebut, turun ke **Artifacts**, unduh **LapaQu** (berkas zip), ekstrak, dan pasang `LapaQu.apk` di HP (izinkan *pasang dari sumber tidak dikenal*).

## Ikon dan logo (60 persen)

- Saat build, `tools/ambil_info.py` mengambil **logo yang diatur admin di aplikasi** (Pengaturan > Logo), nama aplikasi, dan versi.
- `tools/make_icons.py` membuat semua ikon peluncur dari logo itu. **Logo ditampilkan 60 persen dari lebar/tinggi ikon**, di tengah, sehingga aman pada bentuk ikon bulat, kotak membulat, maupun tetesan.
- Jika logo aplikasi belum diatur atau alamat tidak terjangkau, dipakai `logo.png` di folder utama. Anda bisa menggantinya dengan logo sendiri (PNG, sebaiknya persegi 512 piksel atau lebih, latar transparan).
- Warna latar ikon: `warna_ikon=auto` (otomatis dari logo) atau isi kode warna, misalnya `#FFFFFF`.

## Notifikasi melayang

Di aplikasi: menu **Notifikasi** (akun Lapak dan Kurir) serta kartu **Notifikasi Pesanan Saya** di Dasbor Pelanggan.
Yang bisa diatur: aktif/nonaktif, melayang, suara, getar, seberapa sering memeriksa (30 detik sampai 5 menit), jam tenang, dan jenis kejadian yang ditampilkan.

| Peran | Jenis kejadian |
|---|---|
| Lapak | pesanan baru, kurir mengambil pesanan, pembayaran dari kurir diterima, pesanan sedang diantar, pesanan selesai, orderan tidak diambil kurir, versi terbaru aplikasi |
| Kurir | orderan baru, permintaan khusus, lapak menyerahkan pesanan, pesanan dibatalkan, top-up, penarikan saldo, versi terbaru aplikasi |
| Pelanggan | pesanan diproses, kurir mengambil, sedang diantar, selesai, ditolak, versi terbaru aplikasi |

Catatan penting:
- Notifikasi dikirim oleh layanan latar belakang yang memeriksa Web App secara berkala. Setelah login pertama, izinkan notifikasi dan tekan **Agar notifikasi tidak tertunda** di menu Notifikasi.
- Sesi Lapak dan Kurir berlaku sampai 23.59 WITA. Setelah itu login lagi agar notifikasi berlanjut.
- Pemeriksaan berkala memakai kuota waktu eksekusi Apps Script. Untuk banyak perangkat pilih interval 60 detik atau lebih, atau pakai akun Google Workspace (kuota lebih besar).
- Pesan versi: bila admin mengisi **Versi Terbaru** di Pengaturan (atau server lebih baru dari APK), muncul *"Segera Update Aplikasinya, versi terinstall saat ini [versi], versi terbaru [versi]"* di notifikasi dan running teks.

## Fitur bawaan APK

Layar penuh, pemindai QR memakai kamera aplikasi (tombol QR), unggah foto dan kamera, GPS, printer thermal Bluetooth klasik (Pengaturan Printer > Printer Bluetooth aplikasi APK; pasangkan dulu printer di Bluetooth Android), tombol kembali, simpan gambar ke folder Download, dan tautan WhatsApp/telepon.

## Kapan perlu build ulang APK?

Perubahan di Apps Script (setelah Deploy versi baru) langsung tampil di APK, karena APK memuat halaman web Anda. Build ulang hanya perlu bila mengganti logo, nama, atau ikon, atau saat ada pembaruan fitur APK.

## Tanda tangan APK

`keystore/lapaqu.jks` (sandi `lapaqu123`, alias `lapaqu`) dipakai untuk menandatangani APK sehingga pembaruan bisa menimpa pemasangan lama. Kunci ini bersifat umum di repositori Anda: cukup untuk dipasang langsung ke HP. Untuk Google Play, buat keystore sendiri dan ganti file ini beserta sandinya di `app/build.gradle`.

## Jika build gagal

Buka run yang gagal di tab Actions, klik langkah yang bertanda merah, salin 20-30 baris terakhir, dan kirimkan untuk diperbaiki. Masalah umum: `url=` salah ketik, Web App belum di-deploy untuk *Anyone*, atau berkas `.github` tidak terunggah.
