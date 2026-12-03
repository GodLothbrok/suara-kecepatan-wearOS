# CebongSpeed Wear (Galaxy Watch 4 Classic, Wear OS)

Speedometer GPS, hanya tampilan (tanpa TTS). Kotlin murni, tanpa library tambahan.
Pelacakan GPS berjalan di foreground service, jadi tetap aktif saat layar jam mati.

## Build (GitHub Actions)
1. Upload seluruh isi folder ini ke repo GitHub (branch main).
2. Tab Actions -> "Build CebongSpeed Wear" -> Run workflow.
3. Unduh artifact `CebongSpeedWear` -> `CebongSpeedWear.apk`.

## Pasang ke jam (ADB Wi-Fi)
Jam: Pengaturan -> Tentang jam -> Versi perangkat lunak -> ketuk "Versi Wear OS" 7x
-> Opsi pengembang -> ADB debugging + Debug over Wi-Fi.
PC: `adb connect <IP-jam>:<port>` lalu `adb install CebongSpeedWear.apk`.

## Kontrol
- Tap: pause / lanjut
- Putar bezel atau geser kiri-kanan: ganti halaman (kecepatan / statistik)
- Tahan lama di halaman statistik: reset perjalanan
- Notifikasi "CebongSpeed" -> tombol Stop: hentikan pelacakan (sama dengan pause)
