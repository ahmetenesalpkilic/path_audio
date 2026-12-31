import { useEffect, useState } from 'react';
import { AppState, PermissionsAndroid } from 'react-native';
import EkranCeviri from '../modules/ekran-ceviri';
import Buton from './Buton';
import { useUyari } from './Uyari';

// Başka uygulamaların üzerinde duran sarı Çevir düğmesini açar ve kapatır
export default function EkranCeviriButonu() {
  const uyar = useUyari();
  const [acik, setAcik] = useState(false);

  // Düğme bildirimden de kapatılabilir; uygulamaya dönünce durum yeniden okunur
  useEffect(() => {
    function durumuOku() {
      setAcik(EkranCeviri?.acikMi() ?? false);
    }
    durumuOku();
    const dinleyici = AppState.addEventListener('change', durumuOku);
    return () => dinleyici.remove();
  }, []);

  function izinIste() {
    uyar(
      'Ekranda gösterme izni',
      'Çevir düğmesinin diğer uygulamaların üzerinde durması için açılan listede PathAudioJS iznini açın, '
        + 'sonra geri dönüp Ekrandan Çevir\'e yeniden basın.',
      [{ text: 'Vazgeç' }, { text: 'İzin ver', onPress: () => EkranCeviri.izinEkraniniAc() }]
    );
  }

  async function basildi() {
    if (!EkranCeviri) {
      uyar('Expo Go\'da çalışmaz', 'Bu özellik için PathAudio APK\'sını kurup oradan açın.');
      return;
    }
    if (acik) {
      EkranCeviri.kapat();
      setAcik(false);
      return;
    }
    if (!EkranCeviri.izinVarMi()) {
      izinIste();
      return;
    }
    try {
      // Bildirim izni verilmese de özellik çalışır, yalnızca bildirimi görünmez
      await PermissionsAndroid.request('android.permission.POST_NOTIFICATIONS');
      await EkranCeviri.ac();
      setAcik(true);
    } catch (e) {
      uyar('Açılamadı', e.message);
    }
  }

  return (
    <Buton
      tur={acik ? 'tonlu' : 'cizgili'} simge="crop" onPress={basildi}
      yazi={acik ? 'Ekrandan Çevir\'i Kapat' : 'Ekrandan Çevir'}
    />
  );
}
