import { createContext, useContext, useState } from 'react';
import { Modal, StyleSheet, Text, View } from 'react-native';
import { useTema } from '../stiller';
import Buton from './Buton';

const UyariContext = createContext(null);

// Kullanımı: const uyar = useUyari();
// uyar('Not silinsin mi?', baslik, [{ text: 'Vazgeç' }, { text: 'Sil', onPress: sil }]);
export function useUyari() {
  return useContext(UyariContext);
}

// Uygulamanın temasına uyan uyarı penceresi; App.js'te bütün ekranları sarar
export function UyariSaglayici({ children }) {
  const { renkler, stiller } = useTema();
  const [uyari, setUyari] = useState(null); // { baslik, metin, dugmeler }

  function uyar(baslik, metin, dugmeler = [{ text: 'Tamam' }]) {
    setUyari({ baslik, metin, dugmeler });
  }

  function basildi(dugme) {
    setUyari(null);
    dugme.onPress?.();
  }

  return (
    <UyariContext.Provider value={uyar}>
      {children}
      {uyari !== null && (
        <Modal transparent animationType="fade" onRequestClose={() => setUyari(null)}>
          <View style={styles.arka}>
            <View style={[stiller.buyukKart, { backgroundColor: renkler.yuzey }]}>
              <Text style={stiller.ortaBaslik}>{uyari.baslik}</Text>
              <Text style={stiller.aciklama}>{uyari.metin}</Text>
              <View style={styles.dugmeler}>
                {uyari.dugmeler.map((dugme) => (
                  <Buton key={dugme.text} tur="sade" yazi={dugme.text} onPress={() => basildi(dugme)} />
                ))}
              </View>
            </View>
          </View>
        </Modal>
      )}
    </UyariContext.Provider>
  );
}

const styles = StyleSheet.create({
  arka: { flex: 1, justifyContent: 'center', padding: 24, backgroundColor: 'rgba(0, 0, 0, 0.6)' },
  dugmeler: { flexDirection: 'row', justifyContent: 'flex-end' },
});
