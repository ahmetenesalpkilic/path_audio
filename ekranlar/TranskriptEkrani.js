import { ScrollView, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import Buton from '../bilesenler/Buton';
import Ekran from '../bilesenler/Ekran';
import EkranCeviriButonu from '../bilesenler/EkranCeviriButonu';
import YoutubeBolumu from '../bilesenler/YoutubeBolumu';
import { dosyaSec } from '../servisler/dosya';
import { useTema } from '../stiller';

// İlk sekme: ses, video, ekran, belge ve YouTube çevirilerinin başladığı yer
export default function TranskriptEkrani({ navigation }) {
  const { renkler, stiller } = useTema();

  // tur: 'Ses' veya 'Video'
  async function kayitSec(tur) {
    const dosya = await dosyaSec(tur === 'Ses' ? 'audio/*' : 'video/*');
    if (dosya !== null) {
      navigation.navigate('Ses', { kayit: { tur, baslik: dosya.name, kaynak: dosya.uri, satirlar: [] } });
    }
  }

  return (
    <Ekran>
      <ScrollView contentContainerStyle={stiller.icerik} keyboardShouldPersistTaps="handled">
        <View style={stiller.buyukKart}>
          <View style={[styles.simge, { backgroundColor: renkler.tonlu }]}>
            <MaterialIcons name="graphic-eq" size={44} color={renkler.ana} />
          </View>
          <Text style={[stiller.baslik, stiller.ortali]}>Analize Başla</Text>
          <Text style={[stiller.aciklama, stiller.ortali]}>Deşifre etmek için bir ses dosyası yükleyin</Text>

          <Buton simge="audio-file" yazi="Ses Dosyası Seç" onPress={() => kayitSec('Ses')} />
          <Text style={[stiller.kucuk, stiller.ortali]}>MP3, M4A, WAV, AAC, OGG ve FLAC desteklenir.</Text>

          <Buton tur="cizgili" simge="video-file" yazi="Video Seç (Toplantı/Ders)" onPress={() => kayitSec('Video')} />
          <Text style={[stiller.kucuk, stiller.ortali]}>
            Videodaki konuşma Deepgram ile deşifre edilir veya hazır SRT yüklersiniz. Video, metinle birlikte oynar.
          </Text>

          <EkranCeviriButonu />
          <Text style={[stiller.kucuk, stiller.ortali]}>
            PDF, web sayfası veya başka bir uygulamada alan seçip Türkçeye çevirir, isterseniz notlara ekler.
          </Text>

          <Buton
            tur="cizgili" simge="image" yazi="Görsel veya PDF Çevir"
            onPress={() => navigation.navigate('Belge')}
          />
          <Text style={[stiller.kucuk, stiller.ortali]}>
            Seçtiğiniz içerik çeviri için Google'a gönderilir, hasta bilgisi içeren alanları seçmeyin.
          </Text>

          <View style={[stiller.cizgi, styles.ayrac]} />
          <YoutubeBolumu onAc={(kayit) => navigation.navigate('Oynatici', { kayit })} />
        </View>
      </ScrollView>
    </Ekran>
  );
}

const styles = StyleSheet.create({
  simge: { alignSelf: 'center', padding: 22, borderRadius: 28 },
  ayrac: { marginVertical: 12 },
});
