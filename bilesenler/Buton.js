import { ActivityIndicator, Pressable, StyleSheet, Text } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { useTema } from '../stiller';

// tur: boş (renkli) | 'cizgili' | 'tonlu' | 'sade' (yalnızca yazı)
// bekliyor: iş sürerken dönen simge gösterir
export default function Buton({ yazi, simge, tur, onPress, bekliyor, pasif }) {
  const { renkler, stiller } = useTema();
  const kapali = pasif || bekliyor;

  let zemin = renkler.ana;
  let yaziRengi = renkler.anaYazi;
  if (tur === 'tonlu') {
    zemin = renkler.tonlu;
    yaziRengi = renkler.tonluYazi;
  } else if (tur) {
    zemin = 'transparent';
    yaziRengi = renkler.ana;
  }

  return (
    <Pressable
      onPress={onPress}
      disabled={kapali}
      accessibilityRole="button"
      style={({ pressed }) => [
        styles.buton,
        { backgroundColor: zemin, borderColor: tur === 'cizgili' ? renkler.silik : zemin },
        tur === 'sade' && styles.sade,
        (kapali || pressed) && styles.soluk,
      ]}
    >
      {bekliyor && <ActivityIndicator color={yaziRengi} />}
      {simge && !bekliyor && <MaterialIcons name={simge} size={24} color={yaziRengi} />}
      <Text style={[stiller.dugmeYazi, { color: yaziRengi }]}>{yazi}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  buton: {
    flexDirection: 'row', justifyContent: 'center', alignItems: 'center', gap: 12,
    minHeight: 56, paddingHorizontal: 16, paddingVertical: 10, borderRadius: 20, borderWidth: 1,
  },
  sade: { minHeight: 44, paddingVertical: 4 },
  soluk: { opacity: 0.5 },
});
