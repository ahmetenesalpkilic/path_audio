import * as DocumentPicker from 'expo-document-picker';
import { File, Paths } from 'expo-file-system';
import { parcalariBirlestir, srtOku } from './altyazi';

// Dosya seçme penceresini açar; vazgeçilirse null döner. Dosya: { uri, name, mimeType, size }
export async function dosyaSec(tur) {
  const secim = await DocumentPicker.getDocumentAsync({ type: tur });
  return secim.canceled ? null : secim.assets[0];
}

// SRT dosyası seçtirir ve satırlarını okur: { ad, satirlar }; vazgeçilirse null döner
export async function srtSec() {
  const dosya = await dosyaSec('*/*');
  if (dosya === null) {
    return null;
  }
  const satirlar = parcalariBirlestir(srtOku(await new File(dosya.uri).text()));
  if (satirlar.length === 0) {
    throw new Error('Bu dosyada altyazı bulunamadı. Uzantısı .srt olan dosyayı seçin.');
  }
  return { ad: dosya.name.replace(/\.srt$/i, ''), satirlar };
}

// Seçilen dosya geçici klasördedir; Geçmiş'ten de açılsın diye kalıcı klasöre kopyalanır
export function kaliciYap(adres) {
  const dosya = new File(adres);
  const kopya = new File(Paths.document, `kayit-${Date.now()}${dosya.extension}`);
  dosya.copy(kopya);
  return kopya.uri;
}

export function dosyaSil(adres) {
  const dosya = new File(adres);
  if (dosya.exists) {
    dosya.delete();
  }
}
