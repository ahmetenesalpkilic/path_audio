const HARF = 'A-Za-z0-9ÇĞİÖŞÜçğıöşü';

// Yanlış tanınan terimleri sözlükteki doğrularıyla değiştirir.
// Kısa terimler (5 harften az) yalnızca tek başına bir kelimeyse değişir, yoksa başka
// kelimelerin içini bozar. Uzun terimlerin sonundaki Türkçe ekler korunur.
export function terimleriUygula(metin, terimler) {
  let sonuc = metin;
  for (const { yanlis, dogru } of terimler) {
    const aranan = yanlis.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const kelimeSonu = yanlis.length < 5 ? `(?![${HARF}])` : '';
    const kalip = new RegExp(`(?<![${HARF}])${aranan}${kelimeSonu}`, 'gi');
    sonuc = sonuc.replace(kalip, () => dogru);
  }
  return sonuc;
}
