import { useEffect, useState } from 'react';
import { Image, ScrollView, Share, StyleSheet, TextInput, View } from 'react-native';
import { useSQLiteContext } from 'expo-sqlite';
import AiAsistan from '../bilesenler/AiAsistan';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import SimgeButon from '../bilesenler/SimgeButon';
import { useUyari } from '../bilesenler/Uyari';
import { notGetir, notGuncelle, notSil } from '../servisler/veritabani';
import { useTema } from '../stiller';

export default function NotDetayEkrani({ navigation, route }) {
  const uyar = useUyari();
  const { id } = route.params;
  const db = useSQLiteContext();
  const { renkler, stiller } = useTema();
  const [baslik, setBaslik] = useState('');
  const [metin, setMetin] = useState('');
  const [resim, setResim] = useState(null);
  const [kaydedildi, setKaydedildi] = useState(true);
  const [asistanAcik, setAsistanAcik] = useState(false);

  useEffect(() => {
    async function yukle() {
      const not = await notGetir(db, id);
      setBaslik(not.baslik);
      setMetin(not.metin);
      setResim(not.resim);
    }
    yukle();
  }, [db, id]);

  async function kaydet(yeniMetin) {
    await notGuncelle(db, id, baslik.trim() || 'Adsız not', yeniMetin);
    setKaydedildi(true);
  }

  function silmeyiSor() {
    uyar('Not silinsin mi?', baslik, [
      { text: 'Vazgeç' },
      { text: 'Sil', onPress: async () => { await notSil(db, id); navigation.goBack(); } },
    ]);
  }

  function asistaniAc() {
    if (metin.trim() === '') {
      uyar('Not boş', 'AI Asistan için önce nota bir metin yazın.');
      return;
    }
    setAsistanAcik(!asistanAcik);
  }

  async function cevabiEkle(cevap) {
    const yeniMetin = metin + '\n\n' + cevap;
    setMetin(yeniMetin);
    await kaydet(yeniMetin);
  }

  return (
    <Ekran
      baslik="Not"
      sag={
        <>
          <SimgeButon simge="smart-toy" etiket="AI Asistan" onPress={asistaniAc} />
          <SimgeButon simge="share" etiket="Paylaş" onPress={() => Share.share({ message: baslik + '\n\n' + metin })} />
          <SimgeButon simge="delete" etiket="Notu sil" renk={renkler.hata} onPress={silmeyiSor} />
        </>
      }
    >
      <View style={stiller.esnek}>
        <ScrollView contentContainerStyle={stiller.icerik} keyboardShouldPersistTaps="handled">
          <TextInput
            style={[stiller.girdi, styles.baslik]} placeholder="Başlık" placeholderTextColor={renkler.soluk}
            value={baslik} onChangeText={(yeni) => { setBaslik(yeni); setKaydedildi(false); }}
          />
          {resim !== null && <Image source={{ uri: resim }} style={styles.resim} resizeMode="contain" />}
          <TextInput
            style={[stiller.girdi, styles.metin]} placeholder="Notunuz" placeholderTextColor={renkler.soluk}
            multiline value={metin} onChangeText={(yeni) => { setMetin(yeni); setKaydedildi(false); }}
          />
          <Buton
            simge={kaydedildi ? 'check-circle' : 'save'} yazi={kaydedildi ? 'Kaydedildi' : 'Kaydet'}
            onPress={() => kaydet(metin)} pasif={kaydedildi}
          />
        </ScrollView>
        <AiAsistan
          acik={asistanAcik} metin={metin} onKapat={() => setAsistanAcik(false)} onNotaEkle={cevabiEkle}
        />
      </View>
    </Ekran>
  );
}

const styles = StyleSheet.create({
  baslik: { fontWeight: 'bold' },
  metin: { minHeight: 260, textAlignVertical: 'top', lineHeight: 23 },
  resim: { width: '100%', height: 200 },
});
