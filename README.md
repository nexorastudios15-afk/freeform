# Smart Panel (freeform monokrom)

## Build
    pkg install nodejs unzip
    unzip SmartPanel.zip && cd SmartPanel
    node upload.js

Buka tab Actions di repo, tunggu hijau, unduh artifact `SmartPanel-apk`.
`upload.js` mengganti isi branch utama repo tujuan; pakai repo baru atau khusus proyek ini.

## Pakai
1. Pasang dan jalankan Shizuku (wireless debugging).
2. Buka Smart Panel, beri izin 1, 2, 3, lalu Nyalakan Panel.
3. Ketuk garis tepi, pilih aplikasi.

Kontrol: `−` jadi gelembung, `×` tutup, `━` geser, `◢` ubah ukuran.

## Catatan
- Memakai freeform bawaan Android; bar monokrom ditempel di atasnya.
- Setelah pertama kali dipakai, restart HP jika aplikasi masih terbuka penuh.
- Teknik pemindahan jendela terinspirasi FreeformShell (c) 2026 Ayush, Apache 2.0: https://github.com/bravoyush/FreeformShell
