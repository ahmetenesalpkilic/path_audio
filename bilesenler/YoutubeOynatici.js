import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { WebView } from 'react-native-webview';

// YouTube, videoyu açan uygulamayı bu adresten tanır; adres boş kalırsa video açılmaz
const ADRES = 'https://com.pathaudio.js';

// YouTube'un resmî oynatıcısını (IFrame API) açan küçük sayfa.
// Saniyede 4 kez o anki süreyi uygulamaya bildirir.
function sayfa(kimlik) {
  return `<!doctype html><html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>body{margin:0;background:#000}#video{position:fixed;width:100vw;height:100vh;border:0}</style>
</head><body><div id="video"></div>
<script>
var oynatici;
function bildir(mesaj) { window.ReactNativeWebView.postMessage(JSON.stringify(mesaj)); }
function onYouTubeIframeAPIReady() {
  oynatici = new YT.Player('video', {
    videoId: '${kimlik}',
    playerVars: { playsinline: 1, rel: 0, fs: 0, origin: '${ADRES}' },
    events: {
      onReady: function () {
        oynatici.playVideo();
        setInterval(function () { bildir({ saniye: oynatici.getCurrentTime() }); }, 250);
      },
      onError: function (olay) { bildir({ hata: olay.data }); }
    }
  });
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="bildir({ hata: 'internet' })"></script>
</body></html>`;
}

function hataMesaji(kod) {
  if (kod === 'internet') return 'Video yüklenemedi. İnternet bağlantınızı kontrol edin.';
  if (kod === 100) return 'Bu video silinmiş veya gizli.';
  if (kod === 101 || kod === 150) return 'Videonun sahibi başka uygulamalarda oynatmaya izin vermiyor.';
  return `Video açılamadı (YouTube hatası ${kod}).`;
}

// yatay: telefon yan çevrildiyse video kalan yüksekliği doldurur
export default function YoutubeOynatici({ ref, kimlik, yatay, onZaman, onHata }) {
  // useState: ekran yeniden çizilince sayfa değişmesin, video baştan başlamasın
  const [kaynak] = useState({ html: sayfa(kimlik), baseUrl: ADRES });

  function mesajGeldi(olay) {
    const mesaj = JSON.parse(olay.nativeEvent.data);
    if (mesaj.hata) {
      onHata(hataMesaji(mesaj.hata));
    } else {
      onZaman(mesaj.saniye);
    }
  }

  return (
    <View style={yatay ? styles.yatay : styles.dikey}>
      <WebView
        ref={ref}
        source={kaynak}
        originWhitelist={['*']}
        mediaPlaybackRequiresUserAction={false}
        onMessage={mesajGeldi}
        style={styles.video}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  dikey: { width: '100%', aspectRatio: 16 / 9, backgroundColor: 'black' },
  yatay: { flex: 1, backgroundColor: 'black' },
  video: { flex: 1, backgroundColor: 'black' },
});
