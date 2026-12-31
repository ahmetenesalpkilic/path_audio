import { useCallback, useContext, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useSQLiteContext } from 'expo-sqlite';
import { useFocusEffect } from '@react-navigation/native';
import AdPenceresi from '../bilesenler/AdPenceresi';
import Ekran from '../bilesenler/Ekran';
import SimgeButon from '../bilesenler/SimgeButon';
import { useUyari } from '../bilesenler/Uyari';
import { dosyaSil } from '../servisler/dosya';
import { OturumContext } from '../servisler/kimlik';
import { kayitAdlandir, kayitlariGetir, kayitSil } from '../servisler/veritabani';
import { useTema } from '../stiller';

// Deşifre edilen kayıtlar ve altyazılı videolar
export default function GecmisEkrani({ navigation }) {
  const uyar = useUyari();
  const db = useSQLiteContext();
  const { kullanici } = useContext(OturumContext);
  const { renkler, stiller } = useTema();
  const [kayitlar, setKayitlar] = useState([]);
  const [adlandirilan, setAdlandirilan] = useState(null); // adı değiştirilen kayıt

  const yenile = useCallback(async () => {
    setKayitlar(await kayitlariGetir(db, kullanici.id));
  }, [db, kullanici]);

  useFocusEffect(useCallback(() => { yenile(); }, [yenile]));

  async function adiKaydet(ad) {
    await kayitAdlandir(db, adlandirilan.id, ad);
    setAdlandirilan(null);
    yenile();
  }

  async function sil(kayit) {
    await kayitSil(db, kayit.id);
    if (kayit.tur !== 'YouTube') {
      dosyaSil(kayit.kaynak);
    }
    yenile();
  }

  function silmeyiSor(kayit) {
    uyar('Kayıt silinsin mi?', kayit.baslik, [
      { text: 'Vazgeç' },
      { text: 'Sil', onPress: () => sil(kayit) },
    ]);
  }

  return (
    <Ekran>
      <FlatList
        data={kayitlar}
        keyExtractor={(item) => item.id.toString()}
        contentContainerStyle={styles.liste}
        renderItem={({ item }) => (
          <Pressable
            style={[stiller.kart, stiller.satir]}
            onPress={() => navigation.navigate(item.tur === 'YouTube' ? 'Oynatici' : 'Ses', { kayit: item })}
          >
            <View style={stiller.esnek}>
              <Text style={stiller.altBaslik} numberOfLines={1}>{item.baslik}</Text>
              <Text style={stiller.kucuk}>{item.tarih} · {item.tur} · {item.satirlar.length} satır</Text>
            </View>
            <SimgeButon simge="edit" etiket="İsimlendir" onPress={() => setAdlandirilan(item)} />
            <SimgeButon simge="delete" etiket="Sil" renk={renkler.hata} onPress={() => silmeyiSor(item)} />
          </Pressable>
        )}
        ListEmptyComponent={<Text style={stiller.bos}>Geçmiş boş.</Text>}
      />
      {adlandirilan !== null && (
        <AdPenceresi ilkAd={adlandirilan.baslik} onKaydet={adiKaydet} onKapat={() => setAdlandirilan(null)} />
      )}
    </Ekran>
  );
}

const styles = StyleSheet.create({
  liste: { padding: 16, gap: 12 },
});
