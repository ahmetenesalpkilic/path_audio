import { useEffect, useRef } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { zamanYaz } from '../servisler/altyazi';
import { useTema } from '../stiller';

// Zamanlı satırlar. aktif: o an söylenen satırın sırası · onSec: dokunulan satır
export default function SatirListesi({ satirlar, aktif, onSec }) {
  const { renkler, stiller } = useTema();
  const liste = useRef(null);

  // Söylenen satır değişince liste ona kayar
  useEffect(() => {
    if (aktif >= 0) {
      liste.current?.scrollToIndex({ index: aktif, viewPosition: 0.3 });
    }
  }, [aktif]);

  // Satır henüz çizilmediyse yaklaşık yerine kaydırılır
  function yaklasikKaydir({ index, averageItemLength }) {
    liste.current?.scrollToOffset({ offset: index * averageItemLength });
  }

  function satirCiz({ item, index }) {
    const aktifMi = index === aktif;
    return (
      <Pressable
        onPress={() => onSec(item)}
        style={[
          styles.satir,
          aktifMi ? { backgroundColor: renkler.kap, borderColor: renkler.ana } : { backgroundColor: renkler.yuzey },
        ]}
      >
        <View style={stiller.satir}>
          <Text
            style={[
              stiller.kucuk, styles.zaman,
              aktifMi
                ? { backgroundColor: renkler.ana, color: renkler.anaYazi }
                : { backgroundColor: renkler.tonlu, color: renkler.tonluYazi },
            ]}
          >
            {zamanYaz(item.baslangic)}
          </Text>
          <Text style={stiller.vurgu}>{item.konusmaci}</Text>
        </View>
        <Text style={[stiller.yazi, aktifMi && styles.kalin]}>{item.ceviri || item.metin}</Text>
        {item.ceviri && <Text style={stiller.kucuk}>{item.metin}</Text>}
      </Pressable>
    );
  }

  return (
    <FlatList
      ref={liste}
      data={satirlar}
      extraData={aktif}
      keyExtractor={(item, index) => index.toString()}
      onScrollToIndexFailed={yaklasikKaydir}
      contentContainerStyle={styles.liste}
      renderItem={satirCiz}
      ListEmptyComponent={<Text style={stiller.bos}>Aramaya uyan satır yok.</Text>}
    />
  );
}

const styles = StyleSheet.create({
  liste: { padding: 16, gap: 12 },
  satir: { borderRadius: 24, padding: 18, gap: 10, borderWidth: 2, borderColor: 'transparent' },
  zaman: { borderRadius: 8, overflow: 'hidden', paddingHorizontal: 8, paddingVertical: 3, fontWeight: 'bold' },
  kalin: { fontWeight: '600' },
});
