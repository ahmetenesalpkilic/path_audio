import { useContext, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { useEvent } from 'expo';
import { useSQLiteContext } from 'expo-sqlite';
import { useVideoPlayer, VideoView } from 'expo-video';
import AiAsistan from '../bilesenler/AiAsistan';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import Girdi from '../bilesenler/Girdi';
import MetinDugmeleri from '../bilesenler/MetinDugmeleri';
import OynaticiCubugu from '../bilesenler/OynaticiCubugu';
import SatirListesi from '../bilesenler/SatirListesi';
import Secenekler from '../bilesenler/Secenekler';
import { aktifSatir, duzMetin, turkceMi } from '../servisler/altyazi';
import { satirlariCevir } from '../servisler/ceviri';
import { sesiYaziyaCevir } from '../servisler/deepgram';
import { kaliciYap, srtSec } from '../servisler/dosya';
import { OturumContext } from '../servisler/kimlik';
import { terimleriUygula } from '../servisler/sozluk';
import { aiCevabiniNotaEkle, kayitEkle, kayitSatirlariniGuncelle, terimleriGetir } from '../servisler/veritabani';
import { useTema } from '../stiller';

const diller = [
  { deger: 'tr', yazi: 'Türkçe' },
  { deger: 'en', yazi: 'İngilizce' },
];

// Ses ya da video kaydı: önce deşifre edilir, sonra metin kayıtla birlikte akar
export default function SesEkrani({ route }) {
  const { kayit } = route.params;
  const db = useSQLiteContext();
  const { kullanici } = useContext(OturumContext);
  const { stiller } = useTema();
  const [id, setId] = useState(kayit.id); // Geçmiş'teki sırası; henüz kaydedilmediyse undefined
  const [satirlar, setSatirlar] = useState(kayit.satirlar);
  const [dil, setDil] = useState('tr');
  const [aranan, setAranan] = useState('');
  const [islem, setIslem] = useState(''); // sürmekte olan iş: '', 'desifre', 'ceviri'
  const [hata, setHata] = useState('');
  const [asistanAcik, setAsistanAcik] = useState(false);

  const oynatici = useVideoPlayer(kayit.kaynak, (yeni) => { yeni.timeUpdateEventInterval = 0.25; });
  const { isPlaying } = useEvent(oynatici, 'playingChange', { isPlaying: false });
  const { currentTime } = useEvent(oynatici, 'timeUpdate', { currentTime: 0 });

  const bulunanlar = satirlar.filter((satir) => (
    (satir.ceviri || satir.metin).toLocaleLowerCase('tr').includes(aranan.toLocaleLowerCase('tr'))
  ));
  const soylenen = satirlar[aktifSatir(satirlar, currentTime)];

  // Uzun bir işi çalıştırır; sürdüğünü ve hatasını ekranda gösterir
  async function calistir(ad, is) {
    setIslem(ad);
    setHata('');
    try {
      await is();
    } catch (e) {
      setHata(e.message);
    } finally {
      setIslem('');
    }
  }

  async function gecmiseKaydet(yeni) {
    setSatirlar(yeni);
    setId(await kayitEkle(db, kullanici.id, { ...kayit, kaynak: kaliciYap(kayit.kaynak), satirlar: yeni }));
  }

  async function desifreEt() {
    const terimler = await terimleriGetir(db);
    const sonuc = await sesiYaziyaCevir(kayit.kaynak, dil);
    await gecmiseKaydet(sonuc.map((satir) => ({ ...satir, metin: terimleriUygula(satir.metin, terimler) })));
  }

  async function srtYukle() {
    const srt = await srtSec();
    if (srt !== null) {
      await gecmiseKaydet(srt.satirlar);
    }
  }

  async function turkceyeCevir() {
    const sonuc = await satirlariCevir(satirlar, await terimleriGetir(db), setSatirlar);
    await kayitSatirlariniGuncelle(db, id, sonuc);
  }

  const video = kayit.tur === 'Video' && <VideoView player={oynatici} style={styles.video} nativeControls={false} />;

  if (satirlar.length === 0) {
    return (
      <Ekran baslik="Transkript">
        {video}
        <ScrollView contentContainerStyle={stiller.icerik}>
          <View style={stiller.buyukKart}>
            <Text style={stiller.ortaBaslik}>Dosya Hazır</Text>
            <Text style={stiller.vurgu}>{kayit.baslik}</Text>
            <Text style={stiller.aciklama}>Kayıttaki konuşmanın dili</Text>
            <Secenekler liste={diller} secili={dil} onSec={setDil} />
            <Buton
              simge="auto-fix-high" bekliyor={islem === 'desifre'} pasif={islem !== ''}
              yazi={islem === 'desifre' ? 'Deşifre Ediliyor...' : 'Deşifreyi Başlat'}
              onPress={() => calistir('desifre', desifreEt)}
            />
            {kayit.tur === 'Video' && (
              <Buton
                tur="cizgili" simge="subtitles" yazi="SRT Yükle" pasif={islem !== ''}
                onPress={() => calistir('srt', srtYukle)}
              />
            )}
            {hata !== '' && <Text style={stiller.hata}>{hata}</Text>}
            <Text style={stiller.kucuk}>
              Kayıt, yazıya dökülmesi için Deepgram'a gönderilir. Hasta adı geçen kayıtları göndermeyin.
            </Text>
          </View>
        </ScrollView>
        <OynaticiCubugu oynatici={oynatici} saniye={currentTime} oynuyor={isPlaying} />
      </Ekran>
    );
  }

  return (
    <Ekran
      baslik="Transkript"
      sag={
        <MetinDugmeleri
          kayit={kayit} metin={duzMetin(satirlar)} pasif={islem !== ''}
          onAsistan={() => setAsistanAcik(!asistanAcik)}
        />
      }
    >
      <View style={stiller.esnek}>
        {video}
        <View style={styles.ust}>
          <Girdi simge="search" placeholder="Kayıtta arayın..." value={aranan} onChangeText={setAranan} />
          {!turkceMi(satirlar) && satirlar.some((satir) => !satir.ceviri) && (
            <Buton
              tur="tonlu" simge="translate" yazi="Türkçeye Çevir" bekliyor={islem === 'ceviri'}
              onPress={() => calistir('ceviri', turkceyeCevir)}
            />
          )}
          {hata !== '' && <Text style={stiller.hata}>{hata}</Text>}
        </View>
        <SatirListesi
          satirlar={bulunanlar}
          aktif={isPlaying ? bulunanlar.indexOf(soylenen) : -1}
          onSec={(satir) => { oynatici.currentTime = satir.baslangic / 1000; oynatici.play(); }}
        />
        <AiAsistan
          acik={asistanAcik} metin={duzMetin(satirlar)} onKapat={() => setAsistanAcik(false)}
          onNotaEkle={(cevap) => aiCevabiniNotaEkle(db, kullanici.id, cevap)}
        />
      </View>
      <OynaticiCubugu oynatici={oynatici} saniye={currentTime} oynuyor={isPlaying} />
    </Ekran>
  );
}

const styles = StyleSheet.create({
  video: { width: '100%', aspectRatio: 16 / 9, maxHeight: '45%', backgroundColor: 'black' },
  ust: { paddingHorizontal: 16, paddingTop: 10, gap: 8 },
});
