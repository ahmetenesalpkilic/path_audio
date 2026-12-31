import { useState } from 'react';
import { Modal, StyleSheet, Text, TextInput, View } from 'react-native';
import { useTema } from '../stiller';
import Buton from './Buton';

// Kaydın adını değiştiren küçük pencere
export default function AdPenceresi({ ilkAd, onKaydet, onKapat }) {
  const { renkler, stiller } = useTema();
  const [ad, setAd] = useState(ilkAd);
  return (
    <Modal transparent animationType="fade" onRequestClose={onKapat}>
      <View style={styles.arka}>
        <View style={[stiller.buyukKart, { backgroundColor: renkler.yuzey }]}>
          <Text style={stiller.ortaBaslik}>Kaydı İsimlendir</Text>
          <TextInput
            style={stiller.girdi} placeholder="Örn: Patoloji Dersi 1" placeholderTextColor={renkler.soluk}
            autoFocus selectTextOnFocus value={ad} onChangeText={setAd}
          />
          <View style={styles.dugmeler}>
            <Buton tur="sade" yazi="Vazgeç" onPress={onKapat} />
            <Buton tur="sade" yazi="Kaydet" pasif={ad.trim() === ''} onPress={() => onKaydet(ad.trim())} />
          </View>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  arka: { flex: 1, justifyContent: 'center', padding: 24, backgroundColor: 'rgba(0, 0, 0, 0.6)' },
  dugmeler: { flexDirection: 'row', justifyContent: 'flex-end' },
});
