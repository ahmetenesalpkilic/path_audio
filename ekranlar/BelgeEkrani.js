import { useContext, useState } from 'react';
import { Image, ScrollView, StyleSheet, Text, View } from 'react-native';
import { File } from 'expo-file-system';
import { useSQLiteContext } from 'expo-sqlite';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import MetinDugmeleri from '../bilesenler/MetinDugmeleri';
import AiAsistan from '../bilesenler/AiAsistan';
import { dosyayiCevir } from '../servisler/ceviri';
import { dosyaSec } from '../servisler/dosya';
import { OturumContext } from '../servisler/kimlik';
import { aiCevabiniNotaEkle, terimleriGetir } from '../servisler/veritabani';
import { useTema } from '../stiller';

const EN_BUYUK = 14 * 1024 * 1024; // Gemini isteğe eklenen dosyada yaklaşık 20 MB'a izin verir

export default function BelgeEkrani() {
  const db = useSQLiteContext();
  const { kullanici } = useContext(OturumContext);
  const { stiller } = useTema();
  const [dosya, setDosya] = useState(null);
  const [ceviri, setCeviri] = useState('');
  const [bekliyor, setBekliyor] = useState(false);
  const [hata, setHata] = useState('');
  const [asistanAcik, setAsistanAcik] = useState(false);

  async function belgeSec() {
    const secilen = await dosyaSec(['image/*', 'application/pdf']);
    if (secilen === null) {
      return;
    }
    setCeviri('');
    if (secilen.size > EN_BUYUK) {
      setDosya(null);
      setHata('Dosya çok büyük. En fazla 14 MB olabilir.');
      return;
    }
    setHata('');
    setDosya(secilen);
  }

  async function cevir() {
    setBekliyor(true);
    setHata('');
    try {
      const base64 = await new File(dosya.uri).base64();
      setCeviri(await dosyayiCevir({ tur: dosya.mimeType, base64 }, await terimleriGetir(db)));
    } catch (e) {
      setHata(e.message);
    } finally {
      setBekliyor(false);
    }
  }

  return (
    <Ekran
      baslik="Görsel ve PDF"
      sag={
        <MetinDugmeleri
          kayit={{ baslik: dosya?.name, tur: 'Belge' }} metin={ceviri} pasif={ceviri === ''}
          onAsistan={() => setAsistanAcik(!asistanAcik)}
        />
      }
    >
      <View style={stiller.esnek}>
        <ScrollView contentContainerStyle={stiller.icerik}>
          <Buton
            tur="cizgili" simge="image" yazi={dosya ? dosya.name : 'Görsel veya PDF Seç'}
            onPress={belgeSec} pasif={bekliyor}
          />
          {dosya?.mimeType.startsWith('image/') && (
            <Image source={{ uri: dosya.uri }} style={styles.resim} resizeMode="contain" />
          )}
          {dosya !== null && <Buton simge="translate" yazi="Türkçeye Çevir" onPress={cevir} bekliyor={bekliyor} />}
          {hata !== '' && <Text style={stiller.hata}>{hata}</Text>}
          {ceviri === '' ? (
            <Text style={stiller.kucuk}>
              Seçtiğiniz dosya çeviri için Google Gemini'ye gönderilir. Hasta bilgisi içeren dosyaları seçmeyin.
            </Text>
          ) : (
            <View style={stiller.buyukKart}>
              <Text style={stiller.yazi} selectable>{ceviri}</Text>
            </View>
          )}
        </ScrollView>
        <AiAsistan
          acik={asistanAcik} metin={ceviri} onKapat={() => setAsistanAcik(false)}
          onNotaEkle={(cevap) => aiCevabiniNotaEkle(db, kullanici.id, cevap)}
        />
      </View>
    </Ekran>
  );
}

const styles = StyleSheet.create({
  resim: { width: '100%', height: 260 },
});
