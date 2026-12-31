import { useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { metneSor } from '../servisler/ceviri';
import { useTema } from '../stiller';
import Buton from './Buton';
import Girdi from './Girdi';
import Secenekler from './Secenekler';
import SimgeButon from './SimgeButon';

const hazirSorular = [
  { yazi: 'Özetle', deger: 'Bu metni kısaca özetle.' },
  { yazi: 'Bulgular', deger: 'Metindeki tıbbi bulguları listele.' },
  { yazi: 'Tanı', deger: 'Metinde geçen tanı ve ayırıcı tanıları nedenleriyle yaz.' },
];

// Üstten açılan sohbet paneli; verilen metin hakkındaki soruları yanıtlar.
// onNotaEkle(cevap): bir cevabı nota ekler
export default function AiAsistan({ acik, metin, onKapat, onNotaEkle }) {
  const { renkler, stiller } = useTema();
  const [mesajlar, setMesajlar] = useState([]); // { soru, cevap, hata, eklendi }
  const [soru, setSoru] = useState('');
  const [bekliyor, setBekliyor] = useState(false);

  // Panel kapalıyken de bileşen durur; sohbet açılınca kaldığı yerden sürer
  if (!acik) {
    return null;
  }

  async function sor(yeniSoru) {
    if (yeniSoru.trim() === '' || bekliyor) {
      return;
    }
    const oncekiler = mesajlar;
    setSoru('');
    setBekliyor(true);
    setMesajlar([...oncekiler, { soru: yeniSoru }]);
    try {
      const cevap = await metneSor(yeniSoru, metin);
      setMesajlar([...oncekiler, { soru: yeniSoru, cevap }]);
    } catch (e) {
      setMesajlar([...oncekiler, { soru: yeniSoru, hata: e.message }]);
    } finally {
      setBekliyor(false);
    }
  }

  async function notaEkle(sira) {
    await onNotaEkle(mesajlar[sira].cevap);
    setMesajlar(mesajlar.map((mesaj, i) => (i === sira ? { ...mesaj, eklendi: true } : mesaj)));
  }

  return (
    <View style={[styles.panel, { backgroundColor: renkler.yuzey, borderColor: renkler.cizgi }]}>
      <View style={stiller.satir}>
        <MaterialIcons name="smart-toy" size={24} color={renkler.ana} />
        <Text style={[stiller.altBaslik, stiller.esnek]}>AI Asistan</Text>
        <SimgeButon simge="keyboard-arrow-up" etiket="Kapat" onPress={onKapat} boyut={30} />
      </View>
      <Secenekler liste={hazirSorular} onSec={sor} />

      <ScrollView style={stiller.esnek} contentContainerStyle={styles.sohbet} keyboardShouldPersistTaps="handled">
        {mesajlar.length === 0 && (
          <Text style={[stiller.aciklama, stiller.ortali]}>Bu metin hakkında özet, bulgu veya tanı isteyin.</Text>
        )}
        {mesajlar.map((mesaj, i) => (
          <View key={i} style={styles.mesaj}>
            <Text style={[stiller.aciklama, styles.balon, styles.soru, { backgroundColor: renkler.kap, color: renkler.kapYazi }]}>
              {mesaj.soru}
            </Text>
            {mesaj.hata && <Text style={stiller.hata}>{mesaj.hata}</Text>}
            {mesaj.cevap && (
              <>
                <Text selectable style={[stiller.aciklama, styles.balon, { backgroundColor: renkler.alan, color: renkler.yazi }]}>
                  {mesaj.cevap}
                </Text>
                <Buton
                  tur="sade" yazi={mesaj.eklendi ? 'Nota eklendi ✓' : 'Nota ekle'}
                  pasif={mesaj.eklendi} onPress={() => notaEkle(i)}
                />
              </>
            )}
          </View>
        ))}
        {bekliyor && <ActivityIndicator color={renkler.ana} />}
      </ScrollView>

      <View style={stiller.satir}>
        <Girdi
          style={stiller.esnek} placeholder="Sorunuz..." value={soru}
          onChangeText={setSoru} onSubmitEditing={() => sor(soru)}
        />
        <SimgeButon simge="send" etiket="Gönder" onPress={() => sor(soru)} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  panel: {
    position: 'absolute', top: 0, left: 0, right: 0, height: '70%', zIndex: 1, elevation: 16,
    borderBottomLeftRadius: 32, borderBottomRightRadius: 32, borderBottomWidth: 1, padding: 16, gap: 10,
  },
  sohbet: { gap: 12, paddingVertical: 8 },
  mesaj: { gap: 6, alignItems: 'flex-start' },
  balon: { borderRadius: 16, overflow: 'hidden', padding: 12 },
  soru: { alignSelf: 'flex-end' },
});
