import { StyleSheet, Text, View } from 'react-native';
import { sifrePuani } from '../servisler/kimlik';
import { useTema } from '../stiller';

const adlar = ['En az 8 karakter kullan', '1+  Zayıf', '2+  Orta', '3+  Güçlü'];

// Şifre gücü, patolojideki boyanma skoru gibi gösterilir: 1+, 2+, 3+
export default function SifreGucu({ sifre }) {
  const { renkler, stiller } = useTema();
  const puan = sifrePuani(sifre);
  const dolu = puan === 1 ? renkler.hata : renkler.ana;
  return (
    <View style={stiller.satir}>
      {[1, 2, 3].map((sira) => (
        <View key={sira} style={[styles.cubuk, { backgroundColor: sira <= puan ? dolu : renkler.cizgi }]} />
      ))}
      <Text style={stiller.kucuk}>{adlar[puan]}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  cubuk: { flex: 1, height: 8, borderRadius: 4 },
});
