import { createContext } from 'react';
import { istekAt } from './ag';
import { FIREBASE_ANAHTARI } from './firebaseAyari';

// Firebase Authentication'ın REST adresi. Şifre bizde saklanmaz, Firebase denetler.
const ADRES = 'https://identitytoolkit.googleapis.com/v1/accounts:';

const HATALAR = {
  INVALID_LOGIN_CREDENTIALS: 'E-posta veya şifre yanlış.',
  EMAIL_NOT_FOUND: 'Bu e-posta ile kayıtlı hesap yok.',
  INVALID_PASSWORD: 'E-posta veya şifre yanlış.',
  INVALID_EMAIL: 'Geçerli bir e-posta yazın.',
  EMAIL_EXISTS: 'Bu e-posta zaten kayıtlı. Giriş yapın.',
  WEAK_PASSWORD: 'Şifre en az 6 karakter olmalı.',
  USER_DISABLED: 'Bu hesap kapatılmış.',
  TOO_MANY_ATTEMPTS_TRY_LATER: 'Çok fazla deneme yapıldı. Biraz bekleyip tekrar deneyin.',
};

// Açık oturum bütün ekranlarda gerekir: { kullanici, oturumDegistir }
export const OturumContext = createContext(null);

export const GIZLILIK = `Hesap: E-posta adresiniz ve adınız Google'ın Firebase Authentication hizmetinde saklanır. Şifrenizi PathAudio göremez.

Kayıtlar ve notlar: Yalnızca bu cihazda tutulur.

Deşifre ve yapay zekâ: Deşifre başlattığınızda ses Deepgram'a, çeviri veya özet istediğinizde içerik Google Gemini'ye gönderilir. Hasta bilgisi içeren kayıtları göndermeyin.`;

export const MISAFIR = { id: 'misafir', eposta: 'Misafir', ad: '' };

async function firebaseIste(islem, bilgiler) {
  const cevap = await istekAt(`${ADRES}${islem}?key=${FIREBASE_ANAHTARI}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(bilgiler),
  });
  const veri = await cevap.json();
  if (!cevap.ok) {
    const kod = veri.error.message.split(' ')[0];
    throw new Error(HATALAR[kod] ?? 'İşlem yapılamadı: ' + kod);
  }
  return veri;
}

export async function girisYap(eposta, sifre) {
  const veri = await firebaseIste('signInWithPassword', { email: eposta, password: sifre, returnSecureToken: true });
  return { id: veri.localId, eposta: veri.email, ad: veri.displayName ?? '' };
}

export async function kayitOl(eposta, sifre, ad) {
  const veri = await firebaseIste('signUp', {
    email: eposta, password: sifre, displayName: ad, returnSecureToken: true,
  });
  return { id: veri.localId, eposta: veri.email, ad };
}

export async function sifreSifirla(eposta) {
  await firebaseIste('sendOobCode', { requestType: 'PASSWORD_RESET', email: eposta });
}

// 0: boş · 1: zayıf · 2: orta · 3: güçlü. Uzunluğa ve karakter çeşidine bakar
export function sifrePuani(sifre) {
  if (sifre === '') return 0;
  if (sifre.length < 8) return 1;
  const cesit = [/[a-zçğıöşü]/, /[A-ZÇĞİÖŞÜ]/, /[0-9]/, /[^a-zA-Z0-9çğıöşüÇĞİÖŞÜ]/].filter((kalip) => kalip.test(sifre)).length;
  if (sifre.length >= 10 && cesit >= 3) return 3;
  return cesit >= 2 ? 2 : 1;
}
