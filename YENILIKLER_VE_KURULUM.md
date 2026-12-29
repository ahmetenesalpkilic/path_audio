# PathAudioTranscriber — Yenilikler ve Kurulum

## Bu Sürümdeki Değişiklikler

### 1. YouTube özelliği tamamen kaldırıldı
- YouTube link deşifresi (hem altyazı hem Deepgram yolu) kaldırıldı.
- Silinen dosyalar: `YoutubeService.kt`, `YoutubePlayerScreen.kt`.
- `build.gradle.kts`'den YouTube IFrame Player bağımlılığı çıkarıldı.
- Ana ekranda artık yalnızca **"Ses Dosyası Seç"** var.
- Neden: YouTube'un 2025'teki PoToken/imza kısıtlamaları nedeniyle altyazı ve
  ses akışı güvenilir şekilde alınamıyordu (400 / 403 / boş altyazı hataları).
- Not: Eski YouTube geçmiş kayıtları (yt://) uygulamayı çökertmez; açıldığında
  yalnızca metin transkripti gösterilir, ses oynatıcı açılmaz.

### 2. Ekran döndürme hatası düzeltildi (ÖNEMLİ)
- Önceki sorun: tablet döndürülünce Activity yeniden yaratılıyor, devam eden
  deşifre işi iptal oluyordu (%70'te kesilme).
- Çözüm: `AndroidManifest.xml`'de activity'ye
  `android:configChanges="orientation|screenSize|screenLayout|keyboardHidden|smallestScreenSize|density|uiMode"`
  eklendi. Artık döndürmede Activity yeniden yaratılmaz, deşifre kesintisiz devam eder.

### 3. Ses formatı desteği ve otomatik sıkıştırma iyileştirildi
- **Desteklenen formatlar:** MP3, M4A, WAV, AAC, OGG, FLAC ve cihazın çözebildiği
  diğer tüm ses formatları (dosya seçici `audio/*` filtresiyle açılır).
- **Otomatik sıkıştırma:** Artık format fark etmeksizin (MP3 dahil) dosya
  **15 MB**'ı aşarsa Media3 Transformer ile **M4A (AAC)** formatına çevrilip
  sıkıştırılır. Önceden MP3 dosyaları sıkıştırma dışı bırakılıyordu — bu kaldırıldı.
- Küçük dosyalar (≤15 MB) olduğu gibi, dönüştürülmeden gönderilir.
- Büyük dosyalar için sıkıştırma zaman aşımı 90 sn'den 5 dk'ya çıkarıldı.

## Kurulum

1. Android Studio'yu kapatın.
2. Bu zip'i açın ve içindeki tüm proje dosyalarını mevcut projenizin üzerine
   yazın (veya zip'ten çıkan projeyi doğrudan Android Studio'da açın).
   - Özellikle şu dosyaların güncel olduğundan emin olun:
     `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`,
     `app/src/main/java/com/example/pathaudiotranscriber/MainActivity.kt`,
     `gradle/libs.versions.toml`.
   - Silinen dosyalar `YoutubeService.kt` ve `YoutubePlayerScreen.kt` sizde
     hâlâ varsa elle silin (yoksa derleme hatası olmaz ama gereksiz kalır).
3. Android Studio'yu açın, **Sync Now** (Gradle Sync) yapın, ardından derleyin.

## Test Önerileri
- Bir ses dosyası (MP3/M4A/WAV) seçip deşifre edin.
- Deşifre sırasında tableti döndürün — işlemin kesilmediğini doğrulayın.
- 15 MB'tan büyük bir dosya seçip "M4A'ya sıkıştırılıyor" mesajını ve sonucu görün.
