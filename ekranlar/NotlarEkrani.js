import { useCallback, useContext, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useSQLiteContext } from 'expo-sqlite';
import { useFocusEffect } from '@react-navigation/native';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import Girdi from '../bilesenler/Girdi';
import Secenekler from '../bilesenler/Secenekler';
import SimgeButon from '../bilesenler/SimgeButon';
import { useUyari } from '../bilesenler/Uyari';
import { OturumContext } from '../servisler/kimlik';
import { notEkle, notlariGetir, notSil } from '../servisler/veritabani';
import { useTema } from '../stiller';

const klasorler = [
  { deger: '', yazi: 'Tümü' },
  { deger: 'Not', yazi: 'Genel' },
  { deger: 'AI', yazi: 'AI Notları' },
  { deger: 'Ekran', yazi: 'Ekran' },
  { deger: 'Belge', yazi: 'Belge' },
  { deger: 'Ses', yazi: 'Ses' },
  { deger: 'Video', yazi: 'Video' },
  { deger: 'YouTube', yazi: 'YouTube' },
];

export default function NotlarEkrani({ navigation }) {
  const uyar = useUyari();
  const db = useSQLiteContext();
  const { kullanici } = useContext(OturumContext);
  const { renkler, stiller } = useTema();
  const [notlar, setNotlar] = useState([]);
  const [klasor, setKlasor] = useState('');
  const [aranan, setAranan] = useState('');

  const yenile = useCallback(async () => {
    setNotlar(await notlariGetir(db, kullanici.id, aranan.trim(), klasor));
  }, [db, kullanici, aranan, klasor]);

  // Ekran her görünür olduğunda, arama ve klasör değiştiğinde liste tablodan yeniden okunur
  useFocusEffect(useCallback(() => { yenile(); }, [yenile]));

  async function yeniNot() {
    const id = await notEkle(db, { kullaniciId: kullanici.id, baslik: 'Yeni not', metin: '', tur: 'Not' });
    navigation.navigate('NotDetay', { id });
  }

  function silmeyiSor(not) {
    uyar('Not silinsin mi?', not.baslik, [
      { text: 'Vazgeç' },
      { text: 'Sil', onPress: async () => { await notSil(db, not.id); yenile(); } },
    ]);
  }

  return (
    <Ekran>
      <View style={styles.ust}>
        <Secenekler liste={klasorler} secili={klasor} onSec={setKlasor} />
        <Girdi simge="search" placeholder="Notlarda arayın..." value={aranan} onChangeText={setAranan} />
      </View>
      <FlatList
        data={notlar}
        keyExtractor={(item) => item.id.toString()}
        contentContainerStyle={styles.liste}
        renderItem={({ item }) => (
          <Pressable
            style={[stiller.kart, styles.kart]}
            onPress={() => navigation.navigate('NotDetay', { id: item.id })}
          >
            <View style={styles.yazilar}>
              <Text style={stiller.altBaslik} numberOfLines={1}>{item.baslik}</Text>
              <Text style={stiller.kucuk}>{item.tarih} · {item.tur}</Text>
              {item.metin !== '' && <Text style={stiller.aciklama} numberOfLines={3}>{item.metin}</Text>}
            </View>
            <SimgeButon simge="delete" etiket="Notu sil" renk={renkler.hata} onPress={() => silmeyiSor(item)} />
          </Pressable>
        )}
        ListEmptyComponent={
          <Text style={stiller.bos}>{aranan === '' ? 'Bu klasörde not yok' : 'Aramaya uyan not yok'}</Text>
        }
      />
      <View style={styles.yeni}>
        <Buton simge="add" yazi="Yeni Not" onPress={yeniNot} />
      </View>
    </Ekran>
  );
}

const styles = StyleSheet.create({
  ust: { paddingHorizontal: 16, gap: 10 },
  liste: { padding: 16, paddingBottom: 96, gap: 12 },
  kart: { flexDirection: 'row', paddingRight: 4 },
  yazilar: { flex: 1, gap: 4 },
  yeni: { position: 'absolute', right: 20, bottom: 20, elevation: 6 },
});
