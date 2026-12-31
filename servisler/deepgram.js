import { istekAt } from './ag';
import { ayarOku } from './ayarlar';

const ADRES = 'https://api.deepgram.com/v1/';

function hataMesaji(durum, ayrinti) {
  if (durum === 401) return 'Deepgram anahtarı geçersiz. Ayarlar ekranından kontrol edin.';
  if (durum === 402) return 'Deepgram krediniz bitmiş.';
  if (durum === 403) return 'Deepgram anahtarının bu işlem için izni yok. Yeni bir anahtar oluşturun.';
  if (durum === 400) return 'Deepgram bu dosyayı okuyamadı. MP3, M4A veya WAV dosyası deneyin.';
  if (durum === 413) return 'Dosya çok büyük. Kaydı bölerek deneyin.';
  if (durum === 429) return 'Deepgram şu an yoğun. Biraz sonra tekrar deneyin.';
  return `Deepgram hatası (${durum}): ${ayrinti}`;
}

async function anahtarBasligi() {
  const anahtar = await ayarOku('deepgramAnahtari');
  if (anahtar === '') {
    throw new Error('Önce Ayarlar ekranında Deepgram anahtarınızı girin.');
  }
  return { Authorization: 'Token ' + anahtar };
}

// Deepgram cevabındaki cümleleri satırlara çevirir
export function cevabiSatirlaraCevir(veri) {
  return (veri.results?.utterances ?? []).map((parca) => ({
    baslangic: Math.round(parca.start * 1000),
    konusmaci: `Konuşmacı ${(parca.speaker ?? 0) + 1}`,
    metin: parca.transcript,
  }));
}

// Ses dosyasını Deepgram'a gönderir, zamanlı satırlar döndürür. dil: 'tr' veya 'en'
export async function sesiYaziyaCevir(dosyaAdresi, dil) {
  const baslik = await anahtarBasligi();
  const dosya = await (await fetch(dosyaAdresi)).blob();
  const cevap = await istekAt(
    `${ADRES}listen?model=nova-3&language=${dil}&smart_format=true&diarize=true&utterances=true`,
    { method: 'POST', headers: { ...baslik, 'Content-Type': 'audio/*' }, body: dosya }
  );
  if (!cevap.ok) {
    throw new Error(hataMesaji(cevap.status, await cevap.text()));
  }
  const satirlar = cevabiSatirlaraCevir(await cevap.json());
  if (satirlar.length === 0) {
    throw new Error('Kayıtta konuşma bulunamadı. Doğru dili seçtiğinizden emin olun.');
  }
  return satirlar;
}

// Anahtarı dener. 403, anahtarın doğru olduğunu ama proje bilgisini okuma izni olmadığını
// gösterir; ses çözmeye engel değildir.
export async function deepgramDene() {
  const cevap = await istekAt(ADRES + 'projects', { headers: await anahtarBasligi() });
  if (!cevap.ok && cevap.status !== 403) {
    throw new Error(hataMesaji(cevap.status, await cevap.text()));
  }
}
