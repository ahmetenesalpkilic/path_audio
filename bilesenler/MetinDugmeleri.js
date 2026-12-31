import { useContext } from 'react';
import { Share, StyleSheet, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';
import { useSQLiteContext } from 'expo-sqlite';
import { OturumContext } from '../servisler/kimlik';
import { notEkle } from '../servisler/veritabani';
import SimgeButon from './SimgeButon';

// Üst çubukta: metni paylaş, nota kaydet, AI Asistan'ı aç
export default function MetinDugmeleri({ kayit, metin, pasif, onAsistan }) {
  const db = useSQLiteContext();
  const navigation = useNavigation();
  const { kullanici } = useContext(OturumContext);

  async function notaKaydet() {
    const id = await notEkle(db, { kullaniciId: kullanici.id, baslik: kayit.baslik, metin, tur: kayit.tur });
    navigation.navigate('NotDetay', { id });
  }

  if (pasif) {
    return null;
  }
  return (
    <View style={styles.satir}>
      <SimgeButon simge="share" etiket="Paylaş" onPress={() => Share.share({ message: metin })} />
      <SimgeButon simge="note-add" etiket="Nota kaydet" onPress={notaKaydet} />
      <SimgeButon simge="smart-toy" etiket="AI Asistan" onPress={onAsistan} />
    </View>
  );
}

const styles = StyleSheet.create({
  satir: { flexDirection: 'row' },
});
