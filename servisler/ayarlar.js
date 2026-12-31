import * as SecureStore from 'expo-secure-store';

// Küçük ayarlar (API anahtarları, açık oturum) telefonda şifreli saklanır.
// Anahtarlar kodun içinde değildir; kullanıcı Ayarlar ekranında girer.
export const VARSAYILAN_MODEL = 'gemini-3.5-flash-lite';

export async function ayarOku(ad) {
  return (await SecureStore.getItemAsync(ad)) ?? '';
}

export async function ayarYaz(ad, deger) {
  await SecureStore.setItemAsync(ad, deger.trim());
}

export async function kullaniciOku() {
  const kayit = await ayarOku('kullanici');
  return kayit ? JSON.parse(kayit) : null;
}

export async function kullaniciYaz(kullanici) {
  await ayarYaz('kullanici', kullanici ? JSON.stringify(kullanici) : '');
}
