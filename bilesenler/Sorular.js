import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { useTema } from '../stiller';

const sorular = [
  {
    baslik: 'Deepgram API Key Nasıl Alınır?',
    adimlar: [
      'Tarayıcıda console.deepgram.com adresini açın, hesap oluşturun veya giriş yapın.',
      'Tanıtım sorularını "Skip" ile geçin, amaç olarak Speech to Text\'i seçin.',
      'API Keys sayfasında anahtara bir ad verip "Create Key"e dokunun.',
      'Anahtarı kopyalayıp yukarıdaki Deepgram API Key alanına yapıştırın.',
    ],
  },
  {
    baslik: 'Gemini API Key Nasıl Alınır?',
    adimlar: [
      'Tarayıcıda aistudio.google.com adresini açın, Google hesabınızla giriş yapın.',
      'API Keys sayfasında "Create API key" düğmesine dokunun.',
      'Projeyi seçip onaylayın, oluşan anahtarı kopyalayın.',
      'Yukarıdaki Gemini API Key alanına yapıştırın. Anahtarınızı kimseyle paylaşmayın.',
    ],
  },
  {
    baslik: 'Uygulama Nasıl Kullanılır?',
    adimlar: [
      'Önce Deepgram ve Gemini anahtarlarını girin.',
      'Transkript sekmesinde ses ya da video seçip Deşifreyi Başlat\'a dokunun.',
      'YouTube için linki yapıştırın, indirdiğiniz SRT dosyasını seçin.',
      'Satırlara dokunarak kaydı o ana sarın; AI Asistan ile özet çıkarın.',
      'Kayıtlar Geçmiş\'e eklenir, notlarınız Notlar sekmesinde durur.',
    ],
  },
];

export default function Sorular() {
  const { renkler, stiller } = useTema();
  const [acik, setAcik] = useState(null); // açık sorunun sırası
  return sorular.map((soru, sira) => (
    <Pressable key={soru.baslik} style={stiller.kart} onPress={() => setAcik(acik === sira ? null : sira)}>
      <View style={stiller.satir}>
        <Text style={[stiller.altBaslik, stiller.esnek]}>{soru.baslik}</Text>
        <MaterialIcons
          name={acik === sira ? 'keyboard-arrow-up' : 'keyboard-arrow-down'} size={24} color={renkler.soluk}
        />
      </View>
      {acik === sira && soru.adimlar.map((adim, i) => (
        <View key={adim} style={styles.adim}>
          <View style={[styles.daire, { backgroundColor: renkler.ana }]}>
            <Text style={[stiller.kucuk, styles.sayi, { color: renkler.anaYazi }]}>{i + 1}</Text>
          </View>
          <Text style={[stiller.aciklama, stiller.esnek]}>{adim}</Text>
        </View>
      ))}
    </Pressable>
  ));
}

const styles = StyleSheet.create({
  adim: { flexDirection: 'row', gap: 10, paddingTop: 8 },
  daire: { width: 26, height: 26, borderRadius: 13, alignItems: 'center', justifyContent: 'center' },
  sayi: { fontWeight: 'bold' },
});
