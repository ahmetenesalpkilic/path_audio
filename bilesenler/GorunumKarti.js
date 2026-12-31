import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTema } from '../stiller';
import { temalar } from '../temalar';
import Secenekler from './Secenekler';

const boyutlar = [
  { deger: 0.85, yazi: 'Küçük' },
  { deger: 1, yazi: 'Orta' },
  { deger: 1.15, yazi: 'Büyük' },
];

export default function GorunumKarti() {
  const { renkler, stiller, temaNo, olcek, gorunumDegistir } = useTema();
  return (
    <View style={stiller.buyukKart}>
      <Text style={stiller.vurgu}>Arayüz Boyutu</Text>
      <Secenekler liste={boyutlar} secili={olcek} onSec={(yeni) => gorunumDegistir({ temaNo, olcek: yeni })} />

      <Text style={stiller.vurgu}>Tema Seçimi</Text>
      <View style={styles.temalar}>
        {temalar.map((tema, sira) => {
          const seciliMi = sira === temaNo;
          return (
            <Pressable
              key={tema.ad}
              onPress={() => gorunumDegistir({ temaNo: sira, olcek })}
              style={[styles.tema, { backgroundColor: seciliMi ? renkler.ana : renkler.alan }]}
            >
              <View style={[styles.daire, { backgroundColor: tema.zemin }]}>
                <View style={[styles.nokta, { backgroundColor: tema.ana }]} />
              </View>
              <Text style={[stiller.aciklama, styles.ad, { color: seciliMi ? renkler.anaYazi : renkler.yazi }]}>
                {tema.ad}
              </Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  temalar: { flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'space-between', gap: 10 },
  tema: { width: '48%', minHeight: 76, borderRadius: 20, padding: 10, flexDirection: 'row', alignItems: 'center', gap: 10 },
  daire: {
    width: 38, height: 38, borderRadius: 19, borderWidth: 2, borderColor: 'rgba(255, 255, 255, 0.5)',
    alignItems: 'flex-end', justifyContent: 'flex-end',
  },
  nokta: { width: 18, height: 18, borderRadius: 9 },
  ad: { flex: 1, fontWeight: 'bold' },
});
