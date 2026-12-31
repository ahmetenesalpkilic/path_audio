import { useState } from 'react';
import { Linking, StyleSheet, Text, View } from 'react-native';
import * as Clipboard from 'expo-clipboard';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { videoKimligi } from '../servisler/altyazi';
import { srtSec } from '../servisler/dosya';
import { useTema } from '../stiller';
import Buton from './Buton';
import Girdi from './Girdi';
import { useUyari } from './Uyari';

// Linki kendisi alan site yoksa denenecek diğer siteler; link panoya kopyalanır
const digerSiteler = [
  { ad: 'NoteGPT', adres: 'https://notegpt.io/youtube-subtitle-downloader' },
  { ad: 'Seekin', adres: 'https://www.seekin.ai/youtube-subtitle-downloader/' },
];

// Video linki ve SRT dosyası hazır olunca onAc(kayit) çağrılır
export default function YoutubeBolumu({ onAc }) {
  const uyar = useUyari();
  const { renkler, stiller } = useTema();
  const [link, setLink] = useState('');
  const [hata, setHata] = useState('');
  const kimlik = videoKimligi(link);

  function digerSiteyiAc({ ad, adres }) {
    Clipboard.setStringAsync(link.trim());
    uyar('Link kopyalandı', `${ad} sayfası açılınca linki yapıştırıp SRT dosyasını indirin.`, [
      { text: 'Aç', onPress: () => Linking.openURL(adres) },
    ]);
  }

  async function srtSecVeAc() {
    setHata('');
    try {
      const srt = await srtSec();
      if (srt !== null) {
        onAc({ tur: 'YouTube', baslik: srt.ad, kaynak: kimlik, satirlar: srt.satirlar });
      }
    } catch (e) {
      setHata(e.message);
    }
  }

  return (
    <View style={styles.bolum}>
      <View style={styles.baslik}>
        <MaterialIcons name="play-arrow" size={24} color={renkler.ana} />
        <Text style={stiller.altBaslik}>YouTube Videosu (Altyazılı)</Text>
      </View>
      <Text style={[stiller.kucuk, stiller.ortali]}>
        Videoyu izlerken senkron Türkçe altyazı. Önce videonun İngilizce altyazısını (.srt) indirin.
      </Text>
      <Girdi
        simge="link" placeholder="YouTube linkini yapıştırın" autoCapitalize="none"
        value={link} onChangeText={setLink}
      />
      {link !== '' && kimlik === null && <Text style={stiller.hata}>Link tanınamadı</Text>}

      <Text style={stiller.vurgu}>1. Adım: İngilizce altyazıyı indirin</Text>
      <Buton
        tur="cizgili" simge="file-download" yazi="DownSub'da Aç" pasif={kimlik === null}
        onPress={() => Linking.openURL('https://downsub.com/?url=' + encodeURIComponent(link.trim()))}
      />
      <Text style={stiller.kucuk}>Altyazı çıkmadı mı? Diğer siteleri deneyin:</Text>
      <View style={stiller.satir}>
        {digerSiteler.map((site) => (
          <View key={site.ad} style={stiller.esnek}>
            <Buton tur="cizgili" yazi={site.ad} pasif={kimlik === null} onPress={() => digerSiteyiAc(site)} />
          </View>
        ))}
      </View>

      <Text style={stiller.vurgu}>2. Adım: İndirdiğiniz .srt dosyasını seçin</Text>
      <Buton simge="subtitles" yazi="SRT'yi Seç ve Aç" pasif={kimlik === null} onPress={srtSecVeAc} />
      {hata !== '' && <Text style={stiller.hata}>{hata}</Text>}
    </View>
  );
}

const styles = StyleSheet.create({
  bolum: { gap: 12 },
  baslik: { flexDirection: 'row', justifyContent: 'center', alignItems: 'center', gap: 6 },
});
