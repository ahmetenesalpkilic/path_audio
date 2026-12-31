import { useState } from 'react';
import { StyleSheet, Text, TextInput, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { useTema } from '../stiller';
import SimgeButon from './SimgeButon';

// Solunda simge olan yazı kutusu; doluyken adı üst kenarında görünür.
// gizli: şifre ve anahtarlar için, göz düğmesiyle açılır
export default function Girdi({ simge, gizli, style, ...ozellikler }) {
  const { renkler, stiller } = useTema();
  const [gorunur, setGorunur] = useState(false);
  return (
    <View style={[stiller.girdi, styles.kutu, style]}>
      {ozellikler.value !== '' && (
        <Text style={[stiller.kucuk, styles.etiket, { backgroundColor: renkler.zemin }]}>{ozellikler.placeholder}</Text>
      )}
      {simge && <MaterialIcons name={simge} size={22} color={renkler.soluk} />}
      <TextInput
        {...ozellikler}
        style={[stiller.yazi, styles.yazi]}
        placeholderTextColor={renkler.soluk}
        secureTextEntry={gizli && !gorunur}
      />
      {gizli && (
        <SimgeButon
          simge={gorunur ? 'visibility-off' : 'visibility'} etiket={gorunur ? 'Gizle' : 'Göster'}
          renk={renkler.soluk} onPress={() => setGorunur(!gorunur)}
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  kutu: { flexDirection: 'row', alignItems: 'center', gap: 10, minHeight: 56, paddingVertical: 0 },
  etiket: { position: 'absolute', top: -10, left: 14, paddingHorizontal: 5, borderRadius: 5 },
  yazi: { flex: 1, minWidth: 0, lineHeight: undefined, paddingVertical: 12 },
});
