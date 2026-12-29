# PathAudio

Patoloji ses ve video kayıtlarını yazıya döken Android uygulaması.

## Çalıştırma
1. Bu klasörü Android Studio'da aç (**File > Open**).
2. Gradle Sync bitince cihaz veya emülatör seçip **Run**'a bas.
3. Uygulamada giriş yap ya da **Hesapsız devam et**'e dokun.
4. **Ayarlar > API Bağlantıları** bölümüne kendi Deepgram ve Gemini anahtarlarını gir. Nasıl alınacağı aynı ekrandaki rehberde anlatılıyor.

## Bilinmesi gerekenler
- İmza anahtarı ve şifreleri bu pakette yok. Yayın sürümü için `app/build.gradle.kts` içindeki `signingConfigs` bölümünü doldur.
- Google ile giriş, yalnızca parmak izi Firebase'e eklenmiş bilgisayarda derlenen sürümde çalışır. Yeni bilgisayarda `gradlew signingReport` ile SHA-1 değerini alıp Firebase'e ekle.
- `app/google-services.json` bu depoda yok, dosya olmadan proje derlenmez. Firebase Console > Proje ayarları bölümünden indirip `app/` klasörüne koy.
