import { AppRegistry } from 'react-native';
import { File } from 'expo-file-system';
import * as SQLite from 'expo-sqlite';
import EkranCeviri from '../modules/ekran-ceviri';
import { kullaniciOku } from './ayarlar';
import { dosyayiCevir } from './ceviri';
import { MISAFIR } from './kimlik';
import { notEkle, tarihYaz, terimleriGetir, VERITABANI_ADI } from './veritabani';

async function notaKaydet(db, resim, metin) {
  const kullanici = (await kullaniciOku()) ?? MISAFIR;
  await notEkle(db, {
    kullaniciId: kullanici.id, baslik: 'Ekran çevirisi - ' + tarihYaz(), metin, tur: 'Ekran', resim,
  });
}

// Kullanıcı başka bir uygulamada alan seçince çalışır.
// islem: 'cevir' | 'cevirKaydet' | 'kaydet' · resim: seçilen alanın dosya adresi
async function alaniIsle({ islem, resim, metin }) {
  // Ayrı bağlantı: iş bitince kapatılır, açık ekranların bağlantısı etkilenmez
  const db = await SQLite.openDatabaseAsync(VERITABANI_ADI, { useNewConnection: true });
  try {
    if (islem === 'kaydet') {
      await notaKaydet(db, resim, metin);
      EkranCeviri.notEklendi();
      return;
    }
    const base64 = await new File(resim).base64();
    const ceviri = await dosyayiCevir({ tur: 'image/jpeg', base64 }, await terimleriGetir(db));
    if (islem === 'cevirKaydet') {
      await notaKaydet(db, resim, ceviri);
    }
    EkranCeviri.sonucGoster(ceviri, islem === 'cevirKaydet');
  } catch (e) {
    EkranCeviri.hataGoster(e.message);
  } finally {
    await db.closeAsync();
  }
}

// Headless JS: uygulama arka plandayken de çalışabilen görev
export function ekranCevirisiniKaydet() {
  AppRegistry.registerHeadlessTask('EkranCeviri', () => alaniIsle);
}
