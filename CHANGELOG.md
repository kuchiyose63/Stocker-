
## v1.0.73 (05 Des 2026)
- **Proteksi & Keamanan Rilis:** Migrasi ke release signing keystore privat melalui GitHub Secrets, pengacakan & pemadatan kode (R8 Obfuscation & Resource Shrinking), serta verifikasi tanda tangan SHA-256 anti-modifikasi APK.
- **Ekspor Laporan Gambar & Dokumen:** Menambahkan fitur Save / Share **JPG** dan **PDF** pada menu `+ Aksi ▾` yang otomatis mencetak tabel sesuai tab, urutan, dan filter aktif.
- **Filter Rentang Tanggal:** Menambahkan filter periode tanggal (Dari Tanggal – Sampai Tanggal) di sebelah kolom pencarian pada tab Transaksi.
- **Sortir Kolom & Seleksi Sel OtoMax:** Header kolom pada seluruh tab kini dapat diklik untuk mengurutkan data naik/turun (`▲ / ▼`), serta klik sel menyorot sel spesifik secara eksklusif.
- **Perapian Tabel & Menu Aksi:** Menghapus kolom `No` pada tab Transaksi dan Reseller, memindahkan opsi **Rincian Sales** ke urutan teratas menu *long-press* Reseller, serta meringkas daftar menu di tombol `+ Aksi ▾`.

## v1.0.64 - Simpan Struk PDF Otomatis Buka Dialog Kirim File
- Memperbarui menu cetak struk agar opsi Simpan PDF langsung membuat dokumen PDF ukuran struk dan otomatis membuka dialog Kirim / Bagikan file ke WhatsApp maupun aplikasi lain
- Mendukung cetak langsung ke Printer Thermal Bluetooth (58mm ESC/POS) untuk Pengambilan, Setoran, dan Retur

## v1.0.40 - Proteksi Histori, Kode Tanpa Tanda Hubung (RS01/BRG01), Maintenance & Ekspor/Impor
- Mengunci histori transaksi dari penghapusan langsung di tabel utama; penghapusan hanya dapat dilakukan lewat menu Maintenance / Hapus Data
- Mengubah format kode otomatis menjadi RS01, RS02 dan BRG01, BRG02 tanpa tanda '-' agar pencarian di kolom filter lebih cepat
- Menambahkan menu Ekspor / Impor Data mendukung file Excel (.xlsx) 4-sheet dan Backup JSON (.json)
