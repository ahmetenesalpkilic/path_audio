import { useEffect, useState } from 'react';
import { Keyboard, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { useNavigation } from '@react-navigation/native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useTema } from '../stiller';
import SimgeButon from './SimgeButon';

// Açık klavyenin yüksekliği, kapalıyken 0
export function useKlavye() {
  const [yukseklik, setYukseklik] = useState(0);
  useEffect(() => {
    const acildi = Keyboard.addListener('keyboardDidShow', (olay) => setYukseklik(olay.endCoordinates.height));
    const kapandi = Keyboard.addListener('keyboardDidHide', () => setYukseklik(0));
    return () => {
      acildi.remove();
      kapandi.remove();
    };
  }, []);
  return yukseklik;
}

// Her ekranın dış kutusu ve üst çubuğu.
// baslik verilmezse sekme ekranıdır: PathAudio adı görünür. Verilirse geri düğmesi çıkar.
// sag: üst çubuğun sağındaki düğmeler
export default function Ekran({ baslik, sag, children }) {
  const { renkler, stiller } = useTema();
  const navigation = useNavigation();
  const klavye = useKlavye();
  const kenarlar = baslik ? ['top', 'left', 'right', 'bottom'] : ['top', 'left', 'right'];

  return (
    <SafeAreaView edges={kenarlar} style={[stiller.ekran, { marginBottom: klavye }]}>
      <View style={styles.cubuk}>
        {baslik ? (
          <View style={[styles.geri, { backgroundColor: renkler.kap }]}>
            <SimgeButon simge="arrow-back" etiket="Geri" renk={renkler.kapYazi} onPress={navigation.goBack} />
          </View>
        ) : (
          <MaterialIcons name="graphic-eq" size={26} color={renkler.ana} />
        )}
        <Text style={[stiller.ortaBaslik, stiller.esnek]} numberOfLines={1}>{baslik ?? 'PathAudio'}</Text>
        {sag}
      </View>
      {children}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  cubuk: { flexDirection: 'row', alignItems: 'center', gap: 8, minHeight: 60, paddingHorizontal: 16 },
  geri: { borderRadius: 22 },
});
