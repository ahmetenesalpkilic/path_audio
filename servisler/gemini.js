import { bekle, istekAt } from './ag';
import { ayarOku, VARSAYILAN_MODEL } from './ayarlar';

const ADRES = 'https://generativelanguage.googleapis.com/v1beta/models/';
const DENEME_SAYISI = 3;

function hataMesaji(durum, ayrinti) {
  if (durum === 401 || durum === 403 || ayrinti.includes('API key')) {
    return 'Gemini anahtarı kabul edilmedi. Ayarlar ekranından kontrol edin.';
  }
  if (durum === 404) return 'Gemini model adı geçersiz. Ayarlar ekranından kontrol edin.';
  if (durum === 429) return 'Gemini kullanım sınırı doldu. Birkaç dakika sonra tekrar deneyin.';
  if (durum >= 500) return 'Gemini şu an yoğun. Biraz sonra tekrar deneyin.';
  return 'Gemini hatası: ' + ayrinti;
}

// Gemini'ye istek gönderir, cevabın metnini döndürür.
// dosya isteğe bağlıdır: { tur: 'image/jpeg', base64: '...' }
export async function geminiyeSor(istek, dosya) {
  const anahtar = await ayarOku('geminiAnahtari');
  if (anahtar === '') {
    throw new Error('Önce Ayarlar ekranında Gemini anahtarınızı girin.');
  }
  const model = (await ayarOku('geminiModeli')) || VARSAYILAN_MODEL;
  const parcalar = [{ text: istek }];
  if (dosya) {
    parcalar.unshift({ inline_data: { mime_type: dosya.tur, data: dosya.base64 } });
  }

  for (let deneme = 1; ; deneme++) {
    const cevap = await istekAt(`${ADRES}${model}:generateContent`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': anahtar },
      body: JSON.stringify({ contents: [{ parts: parcalar }] }),
    });
    if (cevap.ok) {
      const veri = await cevap.json();
      const metin = (veri.candidates?.[0]?.content?.parts ?? []).map((parca) => parca.text ?? '').join('');
      if (metin.trim() === '') {
        throw new Error('Gemini boş cevap verdi. Tekrar deneyin.');
      }
      return metin.trim();
    }
    // Sınır dolduysa ya da sunucu yoğunsa biraz bekleyip yeniden denenir
    const gecici = cevap.status === 429 || cevap.status >= 500;
    if (!gecici || deneme === DENEME_SAYISI) {
      throw new Error(hataMesaji(cevap.status, await cevap.text()));
    }
    await bekle(deneme * 8000);
  }
}
