import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { zamanYaz } from '../servisler/altyazi';
import { useTema } from '../stiller';
import SimgeButon from './SimgeButon';

const hizlar = [1, 1.25, 1.5, 2, 0.75];

// Ses kaydının altındaki çubuk. oynatici: expo-video'nun oynatıcısı · saniye: o anki süre
export default function OynaticiCubugu({ oynatici, saniye, oynuyor }) {
  const { renkler, stiller } = useTema();
  const [genislik, setGenislik] = useState(1);
  const [hiz, setHiz] = useState(1);
  const toplam = oynatici.duration || 1;

  function hizDegistir() {
    const yeni = hizlar[(hizlar.indexOf(hiz) + 1) % hizlar.length];
    oynatici.playbackRate = yeni;
    setHiz(yeni);
  }

  function oynat() {
    if (saniye > toplam - 0.5) {
      oynatici.currentTime = 0; // kayıt bittiyse baştan başlar
    }
    oynatici.play();
  }

  return (
    <View style={[styles.kutu, { backgroundColor: renkler.yuzey }]}>
      <Pressable
        accessibilityLabel="Kayıtta ilerle"
        style={styles.dokunma}
        onLayout={(olay) => setGenislik(olay.nativeEvent.layout.width)}
        onPress={(olay) => { oynatici.currentTime = (olay.nativeEvent.locationX / genislik) * toplam; }}
      >
        <View style={[styles.yol, { backgroundColor: renkler.alan }]}>
          <View style={[styles.gecen, { backgroundColor: renkler.ana, width: `${(saniye / toplam) * 100}%` }]} />
        </View>
      </Pressable>
      <View style={styles.dugmeler}>
        <Text style={stiller.kucuk}>{zamanYaz(saniye * 1000)} / {zamanYaz(toplam * 1000)}</Text>
        <SimgeButon simge="replay-10" etiket="10 saniye geri" renk={renkler.yazi} onPress={() => oynatici.seekBy(-10)} />
        <View style={[styles.oynat, { backgroundColor: renkler.ana }]}>
          <SimgeButon
            simge={oynuyor ? 'pause' : 'play-arrow'} etiket={oynuyor ? 'Duraklat' : 'Oynat'} boyut={34}
            renk={renkler.anaYazi} onPress={() => (oynuyor ? oynatici.pause() : oynat())}
          />
        </View>
        <SimgeButon simge="forward-10" etiket="10 saniye ileri" renk={renkler.yazi} onPress={() => oynatici.seekBy(10)} />
        <Pressable onPress={hizDegistir} accessibilityLabel="Oynatma hızı" style={[styles.hiz, { backgroundColor: renkler.tonlu }]}>
          <Text style={[stiller.kucuk, { color: renkler.tonluYazi, fontWeight: 'bold' }]}>{hiz}x</Text>
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  kutu: { borderTopLeftRadius: 32, borderTopRightRadius: 32, paddingHorizontal: 20, paddingTop: 8, paddingBottom: 12 },
  dokunma: { height: 36, justifyContent: 'center' },
  yol: { height: 8, borderRadius: 4, overflow: 'hidden' },
  gecen: { height: 8, borderRadius: 4 },
  dugmeler: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  oynat: { borderRadius: 20, padding: 6 },
  hiz: { minWidth: 48, minHeight: 40, borderRadius: 12, alignItems: 'center', justifyContent: 'center' },
});
