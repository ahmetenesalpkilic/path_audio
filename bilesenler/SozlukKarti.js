import { useCallback, useEffect, useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useSQLiteContext } from 'expo-sqlite';
import { terimEkle, terimGuncelle, terimleriGetir, terimSil } from '../servisler/veritabani';
import { useTema } from '../stiller';
import Buton from './Buton';
import SimgeButon from './SimgeButon';

// Yanlış tanınan terimler ve doğruları; deşifre ve çeviride kendiliğinden düzeltilir
export default function SozlukKarti() {
  const db = useSQLiteContext();
  const { renkler, stiller } = useTema();
  const [terimler, setTerimler] = useState([]);
  const [yanlis, setYanlis] = useState('');
  const [dogru, setDogru] = useState('');
  const [duzenlenen, setDuzenlenen] = useState(null); // düzenlenen terimin id'si

  const yenile = useCallback(async () => {
    setTerimler(await terimleriGetir(db));
  }, [db]);

  useEffect(() => { yenile(); }, [yenile]);

  async function kaydet() {
    if (duzenlenen === null) {
      await terimEkle(db, yanlis.trim(), dogru.trim());
    } else {
      await terimGuncelle(db, duzenlenen, yanlis.trim(), dogru.trim());
    }
    temizle();
    yenile();
  }

  function duzenle(terim) {
    setDuzenlenen(terim.id);
    setYanlis(terim.yanlis);
    setDogru(terim.dogru);
  }

  function temizle() {
    setDuzenlenen(null);
    setYanlis('');
    setDogru('');
  }

  async function sil(id) {
    await terimSil(db, id);
    temizle();
    yenile();
  }

  return (
    <View style={stiller.buyukKart}>
      <Text style={stiller.aciklama}>Deşifre ve çeviride yanlış çıkan kelimeleri düzeltir.</Text>
      <View style={stiller.satir}>
        <TextInput
          style={[stiller.girdi, stiller.esnek]} placeholder="Hatalı" placeholderTextColor={renkler.soluk}
          value={yanlis} onChangeText={setYanlis}
        />
        <TextInput
          style={[stiller.girdi, stiller.esnek]} placeholder="Doğru" placeholderTextColor={renkler.soluk}
          value={dogru} onChangeText={setDogru}
        />
      </View>
      <Buton
        yazi={duzenlenen === null ? 'Sözlüğe Ekle' : 'Güncelle'}
        pasif={yanlis.trim() === '' || dogru.trim() === ''} onPress={kaydet}
      />
      {duzenlenen !== null && <Buton tur="sade" yazi="Vazgeç" onPress={temizle} />}

      {terimler.length > 0 && <Text style={stiller.kucuk}>{terimler.length} kayıt — düzenlemek için dokunun</Text>}
      {terimler.map((terim) => (
        <Pressable
          key={terim.id} onPress={() => duzenle(terim)}
          style={[stiller.satir, styles.terim, { backgroundColor: renkler.alan }]}
        >
          <Text style={[stiller.yazi, stiller.esnek]}>{terim.yanlis} → {terim.dogru}</Text>
          <SimgeButon simge="delete" etiket="Terimi sil" renk={renkler.hata} onPress={() => sil(terim.id)} />
        </Pressable>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  terim: { borderRadius: 12, paddingLeft: 14, paddingVertical: 4 },
});
