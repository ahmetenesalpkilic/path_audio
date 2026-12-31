import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTema } from '../stiller';

// Yan yana seçenekler; seçili olan renkli görünür. liste: [{ deger, yazi }]
export default function Secenekler({ liste, secili, onSec }) {
  const { renkler, stiller } = useTema();
  return (
    <View style={stiller.sarilanSatir}>
      {liste.map(({ deger, yazi }) => {
        const seciliMi = deger === secili;
        return (
          <Pressable
            key={deger}
            onPress={() => onSec(deger)}
            style={[styles.secenek, { backgroundColor: seciliMi ? renkler.tonlu : renkler.alan }]}
          >
            <Text style={[stiller.aciklama, seciliMi && { color: renkler.tonluYazi, fontWeight: 'bold' }]}>{yazi}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  secenek: { minHeight: 40, justifyContent: 'center', paddingHorizontal: 14, borderRadius: 12 },
});
