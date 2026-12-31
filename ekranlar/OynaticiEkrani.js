import { useContext, useEffect, useRef, useState } from 'react';
import { AppState, Linking, Pressable, StyleSheet, Text, useWindowDimensions, View } from 'react-native';
import { useSQLiteContext } from 'expo-sqlite';
import AiAsistan from '../bilesenler/AiAsistan';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import MetinDugmeleri from '../bilesenler/MetinDugmeleri';
import SatirListesi from '../bilesenler/SatirListesi';
import YoutubeOynatici from '../bilesenler/YoutubeOynatici';
import { aktifSatir, duzMetin, turkceMi } from '../servisler/altyazi';
import { satirlariCevir } from '../servisler/ceviri';
import { OturumContext } from '../servisler/kimlik';
import { aiCevabiniNotaEkle, kayitEkle, terimleriGetir } from '../servisler/veritabani';
import { useTema } from '../stiller';

const atlamalar = [-10, -5, 5, 10]; // saniye

// YouTube videosu, altında o an söylenen cümle ve bütün satırlar
export default function OynaticiEkrani({ route }) {
  const { kayit } = route.params;
  const db = useSQLiteContext();
  const { kullanici } = useContext(OturumContext);
  const { renkler, stiller } = useTema();
  const { width, height } = useWindowDimensions();
  const yatay = width > height; // telefon yan çevrilince yalnızca video ve altyazı görünür
  const oynatici = useRef(null);
  const [satirlar, setSatirlar] = useState(kayit.satirlar);
  const [aktif, setAktif] = useState(-1); // o an söylenen satırın sırası
  const [videoHatasi, setVideoHatasi] = useState('');
  const [ceviriHatasi, setCeviriHatasi] = useState('');
  const [cevriliyor, setCevriliyor] = useState(false);
  const [deneme, setDeneme] = useState(0);
  const [asistanAcik, setAsistanAcik] = useState(false);

  const altyazi = satirlar[aktif];

  // Ekran açılınca altyazı blok blok çevrilir; ilk blok gelince Türkçe altyazı başlar.
  // Biten altyazı Geçmiş'e kaydedilir.
  useEffect(() => {
    let acik = true;
    async function cevir() {
      if (kayit.id) {
        return; // Geçmiş'ten açıldı, çevirisi hazır
      }
      let sonuc = satirlar;
      if (!turkceMi(satirlar)) {
        setCevriliyor(true);
        setCeviriHatasi('');
        try {
          sonuc = await satirlariCevir(satirlar, await terimleriGetir(db), (yeni) => {
            if (acik) {
              setSatirlar(yeni);
            }
            return acik;
          });
        } catch (e) {
          if (acik) {
            setCeviriHatasi(e.message);
            setCevriliyor(false);
          }
          return;
        }
      }
      if (acik) {
        setCevriliyor(false);
        await kayitEkle(db, kullanici.id, { ...kayit, satirlar: sonuc });
      }
    }
    cevir();
    return () => { acik = false; };
  }, [deneme]);

  // Uygulama arka plana geçince video durur
  useEffect(() => {
    const dinleyici = AppState.addEventListener('change', (durum) => {
      if (durum === 'background') {
        videoyaSoyle('pauseVideo()');
      }
    });
    return () => dinleyici.remove();
  }, []);

  // Sayfadaki YouTube oynatıcısının bir işlevini çalıştırır
  function videoyaSoyle(komut) {
    oynatici.current?.injectJavaScript(`oynatici.${komut}; true;`);
  }

  return (
    <Ekran
      baslik="Altyazı"
      sag={
        <MetinDugmeleri
          kayit={kayit} metin={duzMetin(satirlar)} pasif={cevriliyor}
          onAsistan={() => setAsistanAcik(!asistanAcik)}
        />
      }
    >
      <View style={stiller.esnek}>
        {videoHatasi === '' ? (
          <YoutubeOynatici
            ref={oynatici} kimlik={kayit.kaynak} yatay={yatay} onHata={setVideoHatasi}
            onZaman={(saniye) => setAktif(aktifSatir(satirlar, saniye))}
          />
        ) : (
          <View style={stiller.icerik}>
            <Text style={stiller.hata}>{videoHatasi}</Text>
            <Buton yazi="YouTube'da aç" onPress={() => Linking.openURL('https://youtu.be/' + kayit.kaynak)} />
          </View>
        )}
        <View style={[styles.altyazi, { backgroundColor: renkler.kap }]}>
          <Text style={[stiller.ortaBaslik, stiller.ortali, { color: renkler.kapYazi }]}>
            {altyazi ? altyazi.ceviri || altyazi.metin : 'Altyazı başlıyor...'}
          </Text>
        </View>
        {videoHatasi === '' && !yatay && (
          <View style={styles.kontroller}>
            {atlamalar.map((sure) => (
              <Pressable
                key={sure}
                style={[styles.atla, { backgroundColor: renkler.tonlu }]}
                onPress={() => videoyaSoyle(`seekTo(oynatici.getCurrentTime() + ${sure}, true)`)}
              >
                <Text style={[stiller.altBaslik, { color: renkler.tonluYazi }]}>{sure > 0 ? '+' + sure : sure}</Text>
              </Pressable>
            ))}
          </View>
        )}

        {cevriliyor && <Text style={[stiller.vurgu, stiller.ortali]}>Gemini Türkçeye çeviriyor...</Text>}
        {ceviriHatasi !== '' && (
          <View style={styles.hata}>
            <Text style={stiller.hata}>{ceviriHatasi}</Text>
            <Buton tur="sade" simge="translate" yazi="Çeviriyi tekrar dene" onPress={() => setDeneme(deneme + 1)} />
          </View>
        )}
        {!yatay && (
          <SatirListesi
            satirlar={satirlar} aktif={aktif}
            onSec={(satir) => videoyaSoyle(`seekTo(${satir.baslangic / 1000}, true)`)}
          />
        )}
        <AiAsistan
          acik={asistanAcik} metin={duzMetin(satirlar)} onKapat={() => setAsistanAcik(false)}
          onNotaEkle={(cevap) => aiCevabiniNotaEkle(db, kullanici.id, cevap)}
        />
      </View>
    </Ekran>
  );
}

const styles = StyleSheet.create({
  altyazi: { minHeight: 64, justifyContent: 'center', paddingHorizontal: 14, paddingVertical: 10 },
  kontroller: { flexDirection: 'row', justifyContent: 'center', gap: 10, paddingVertical: 10 },
  atla: { minWidth: 62, height: 46, borderRadius: 12, alignItems: 'center', justifyContent: 'center' },
  hata: { paddingHorizontal: 16 },
});
