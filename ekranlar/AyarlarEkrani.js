import { ScrollView, Text } from 'react-native';
import AnahtarKarti from '../bilesenler/AnahtarKarti';
import Ekran from '../bilesenler/Ekran';
import GorunumKarti from '../bilesenler/GorunumKarti';
import HesapKarti from '../bilesenler/HesapKarti';
import Sorular from '../bilesenler/Sorular';
import SozlukKarti from '../bilesenler/SozlukKarti';
import { useTema } from '../stiller';

export default function AyarlarEkrani() {
  const { stiller } = useTema();
  return (
    <Ekran>
      <ScrollView contentContainerStyle={stiller.icerik} keyboardShouldPersistTaps="handled">
        <Text style={stiller.baslik}>Ayarlar</Text>
        <Text style={stiller.bolum}>Hesap</Text>
        <HesapKarti />
        <Text style={stiller.bolum}>Görünüm ve Tema</Text>
        <GorunumKarti />
        <Text style={stiller.bolum}>Terim Sözlüğü</Text>
        <SozlukKarti />
        <Text style={stiller.bolum}>API Bağlantıları</Text>
        <AnahtarKarti />
        <Text style={stiller.bolum}>Sıkça Sorulan Sorular (SSS)</Text>
        <Sorular />
      </ScrollView>
    </Ekran>
  );
}
