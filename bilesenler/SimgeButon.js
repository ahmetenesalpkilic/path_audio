import { Pressable, StyleSheet } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { useTema } from '../stiller';

// Yalnızca simgeden oluşan küçük düğme. etiket: ekran okuyucunun söylediği ad
export default function SimgeButon({ simge, etiket, onPress, renk, boyut = 24 }) {
  const { renkler } = useTema();
  return (
    <Pressable onPress={onPress} accessibilityRole="button" accessibilityLabel={etiket} style={styles.dugme}>
      <MaterialIcons name={simge} size={boyut} color={renk ?? renkler.ana} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  dugme: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
});
