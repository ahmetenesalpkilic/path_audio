import { createContext, useContext } from 'react';
import { StyleSheet } from 'react-native';

// App.js doldurur: { renkler, stiller, temaNo, olcek, gorunumDegistir }
export const TemaContext = createContext(null);

export function useTema() {
  return useContext(TemaContext);
}

// Ortak stiller seçilen temanın renkleriyle üretilir.
// olcek: Ayarlar'daki arayüz boyutu (0.85, 1 veya 1.15)
export function stilleriOlustur(renkler, olcek) {
  const boy = (sayi) => Math.round(sayi * olcek);
  const golge = renkler.koyu ? 0 : 2; // açık temalarda kartlar gölgeyle ayrılır
  return StyleSheet.create({
    ekran: { flex: 1, backgroundColor: renkler.zemin },
    icerik: { padding: 16, gap: 12 },

    // Yazılar
    baslik: { fontSize: boy(27), fontWeight: 'bold', color: renkler.yazi },
    ortaBaslik: { fontSize: boy(20), fontWeight: 'bold', color: renkler.yazi },
    altBaslik: { fontSize: boy(16), fontWeight: 'bold', color: renkler.yazi },
    bolum: { fontSize: boy(14), fontWeight: 'bold', color: renkler.silik, marginLeft: 8, marginTop: 12 },
    yazi: { fontSize: boy(16), lineHeight: boy(23), color: renkler.yazi },
    aciklama: { fontSize: boy(14), lineHeight: boy(20), color: renkler.soluk },
    kucuk: { fontSize: boy(12), lineHeight: boy(17), color: renkler.silik },
    vurgu: { fontSize: boy(14), fontWeight: 'bold', color: renkler.ana },
    hata: { fontSize: boy(14), lineHeight: boy(20), color: renkler.hata },
    bos: { textAlign: 'center', color: renkler.silik, marginTop: 48, fontSize: boy(15) },
    dugmeYazi: { fontSize: boy(16), fontWeight: 'bold', textAlign: 'center', flexShrink: 1 },
    ortali: { textAlign: 'center' },

    // Kutular
    satir: { flexDirection: 'row', alignItems: 'center', gap: 8 },
    sarilanSatir: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
    esnek: { flex: 1, minWidth: 0 },
    kart: { backgroundColor: renkler.kart, borderRadius: 12, padding: 14, gap: 6, elevation: golge },
    buyukKart: { backgroundColor: renkler.kart, borderRadius: 32, padding: 24, gap: 12, elevation: golge },
    girdi: {
      backgroundColor: renkler.zemin, borderWidth: 1, borderColor: renkler.silik,
      borderRadius: 16, paddingHorizontal: 14, paddingVertical: 14, fontSize: boy(16), color: renkler.yazi,
    },
    cizgi: { height: 1, backgroundColor: renkler.cizgi },
  });
}
