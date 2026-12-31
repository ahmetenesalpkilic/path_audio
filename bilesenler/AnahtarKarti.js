import { useEffect, useState } from 'react';
import { Text, View } from 'react-native';
import { ayarOku, ayarYaz, VARSAYILAN_MODEL } from '../servisler/ayarlar';
import { deepgramDene } from '../servisler/deepgram';
import { geminiyeSor } from '../servisler/gemini';
import { useTema } from '../stiller';
import Buton from './Buton';
import Girdi from './Girdi';

// Bir servisi dener, ekranda gösterilecek cümleyi döndürür
async function dene(ad, islem) {
  try {
    await islem();
    return `${ad}: çalışıyor ✓`;
  } catch (e) {
    return `${ad}: ${e.message}`;
  }
}

export default function AnahtarKarti() {
  const { stiller } = useTema();
  const [deepgram, setDeepgram] = useState('');
  const [gemini, setGemini] = useState('');
  const [model, setModel] = useState('');
  const [bekliyor, setBekliyor] = useState(false);
  const [sonuclar, setSonuclar] = useState([]);

  useEffect(() => {
    async function yukle() {
      setDeepgram(await ayarOku('deepgramAnahtari'));
      setGemini(await ayarOku('geminiAnahtari'));
      setModel(await ayarOku('geminiModeli'));
    }
    yukle();
  }, []);

  async function kaydetVeDene() {
    setBekliyor(true);
    setSonuclar([]);
    await ayarYaz('deepgramAnahtari', deepgram);
    await ayarYaz('geminiAnahtari', gemini);
    await ayarYaz('geminiModeli', model);
    setSonuclar([
      await dene('Deepgram', deepgramDene),
      await dene('Gemini', () => geminiyeSor('Yalnızca "tamam" yaz.')),
    ]);
    setBekliyor(false);
  }

  return (
    <View style={stiller.buyukKart}>
      <Girdi placeholder="Deepgram API Key" gizli autoCapitalize="none" value={deepgram} onChangeText={setDeepgram} />
      <Girdi placeholder="Gemini API Key" gizli autoCapitalize="none" value={gemini} onChangeText={setGemini} />
      <Girdi placeholder="Gemini Model Adı" autoCapitalize="none" value={model} onChangeText={setModel} />
      <Text style={stiller.kucuk}>
        Özet, sohbet ve çeviri bu modelle yapılır. Boş bırakılırsa {VARSAYILAN_MODEL} kullanılır.
      </Text>
      <Buton yazi="Kaydet ve Dene" onPress={kaydetVeDene} bekliyor={bekliyor} />
      {sonuclar.map((sonuc) => (
        <Text key={sonuc} style={stiller.aciklama}>{sonuc}</Text>
      ))}
    </View>
  );
}
