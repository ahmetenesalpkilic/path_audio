// YouTube linki ve SRT altyazı işlemleri.
// Bir satır: { baslangic: milisaniye, metin: 'İngilizce', ceviri: 'Türkçe' (varsa) }

// Linkin içindeki 11 karakterlik video kimliğini bulur; bulamazsa null döndürür
export function videoKimligi(link) {
  const bulunan = link.trim().match(/(?:youtu\.be\/|[?&]v=|embed\/|shorts\/|live\/)([\w-]{11})/);
  return bulunan ? bulunan[1] : null;
}

// '00:01:05,250' → 65250
function milisaniye(zaman) {
  const [saat, dakika, saniye] = zaman.replace(',', '.').split(':').map(Number);
  return Math.round((saat * 3600 + dakika * 60 + saniye) * 1000);
}

// SRT dosyasının metnini satırlara çevirir
export function srtOku(dosyaMetni) {
  const bloklar = dosyaMetni.replace(/\r\n?/g, '\n').split(/\n\s*\n/);
  const satirlar = [];
  for (const blok of bloklar) {
    const bulunan = blok.match(/(\d+:\d+:\d+[,.]\d+)\s*-->.*\n([\s\S]+)/);
    if (bulunan) {
      const metin = bulunan[2].replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim();
      if (metin !== '') {
        satirlar.push({ baslangic: milisaniye(bulunan[1]), metin });
      }
    }
  }
  return satirlar.sort((a, b) => a.baslangic - b.baslangic);
}

// Otomatik altyazılar cümleyi parça parça verir. Parçalar, çeviri anlamlı olsun diye
// cümle bitene ya da satır uzayana kadar birleştirilir.
export function parcalariBirlestir(satirlar) {
  const sonuc = [];
  for (const satir of satirlar) {
    const son = sonuc[sonuc.length - 1];
    const eklenebilir = son && !/[.?!]$/.test(son.metin)
      && son.metin.length + satir.metin.length < 110
      && satir.baslangic - son.baslangic < 7000;
    if (eklenebilir) {
      sonuc[sonuc.length - 1] = { ...son, metin: son.metin + ' ' + satir.metin };
    } else {
      sonuc.push(satir);
    }
  }
  return sonuc;
}

// Verilen anda söylenen satırın sırası; ilk satırdan önceyse -1
export function aktifSatir(satirlar, saniye) {
  return satirlar.findLastIndex((satir) => satir.baslangic <= saniye * 1000);
}

// 65000 → '01:05'
export function zamanYaz(ms) {
  const toplam = Math.floor(ms / 1000);
  const parcalar = [Math.floor(toplam / 60) % 60, toplam % 60];
  if (toplam >= 3600) {
    parcalar.unshift(Math.floor(toplam / 3600));
  }
  return parcalar.map((parca) => String(parca).padStart(2, '0')).join(':');
}

// Satırlar zaten Türkçeyse çevrilmez: ğ, ş, ı harfleri başka dillerde neredeyse hiç geçmez
export function turkceMi(satirlar) {
  const metin = satirlar.map((satir) => satir.metin).join(' ');
  const turkceHarf = metin.match(/[ğşıİĞŞ]/g) ?? [];
  return turkceHarf.length / metin.length > 0.02;
}

// Satırları not olarak kaydedilecek düz metne çevirir
export function duzMetin(satirlar) {
  return satirlar.map((satir) => `[${zamanYaz(satir.baslangic)}] ${satir.ceviri || satir.metin}`).join('\n');
}
