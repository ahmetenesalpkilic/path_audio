# PathAudioJS

Patoloji öğrencileri için React Native (JavaScript) uygulaması. Ders kaydını yazıya döker,
YouTube videosunu Türkçe altyazıyla oynatır, görsel ve PDF çevirir, notları saklar.

## Çalıştırma

```
npm install
npx expo start
```

Telefonda Expo Go ile QR kodu okutun ya da emülatör açıkken `a` tuşuna basın.
"Ekrandan çevir" Expo Go'da çalışmaz; onun için APK gerekir:

```
npx expo run:android --variant release
```

E-posta ile giriş için `servisler/firebaseAyari.js` dosyasına Firebase "Web API Key" değerini yazın.
Anahtar yazılmadan da "Hesapsız devam et" ile uygulama denenebilir.

Gemini ve Deepgram anahtarları uygulamanın Ayarlar sekmesinde girilir.

## Klasörler

| Klasör | İçinde ne var? |
| --- | --- |
| `App.js` | Sekmeler, navigasyon, oturum, tema ve veritabanı bağlantısı |
| `stiller.js`, `temalar.js` | Ortak stiller ve sekiz temanın renkleri |
| `ekranlar/` | Her ekran bir dosya |
| `bilesenler/` | Birden çok ekranın kullandığı parçalar |
| `servisler/` | Ekrandan bağımsız işler: veritabanı, giriş, Gemini, Deepgram, altyazı |
| `modules/ekran-ceviri/` | "Ekrandan çevir" penceresi için küçük Android modülü |
