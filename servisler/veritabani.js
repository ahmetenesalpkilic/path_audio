export const VERITABANI_ADI = 'pathaudio.db';

// SQLiteProvider'ın onInit özelliğine verilir: ekranlar çizilmeden önce tabloları kurar
export async function veritabaniHazirla(db) {
  await db.execAsync(`
    CREATE TABLE IF NOT EXISTS notlar (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      kullanici TEXT NOT NULL,
      baslik TEXT NOT NULL,
      metin TEXT NOT NULL,
      tur TEXT NOT NULL,
      resim TEXT,
      tarih TEXT NOT NULL
    );
    CREATE TABLE IF NOT EXISTS terimler (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      yanlis TEXT NOT NULL,
      dogru TEXT NOT NULL
    );
    CREATE TABLE IF NOT EXISTS kayitlar (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      kullanici TEXT NOT NULL,
      baslik TEXT NOT NULL,
      tur TEXT NOT NULL,
      kaynak TEXT NOT NULL,
      satirlar TEXT NOT NULL,
      tarih TEXT NOT NULL
    );
  `);
}

export function tarihYaz() {
  const t = new Date();
  const iki = (sayi) => String(sayi).padStart(2, '0');
  return `${iki(t.getDate())}.${iki(t.getMonth() + 1)}.${t.getFullYear()} ${iki(t.getHours())}:${iki(t.getMinutes())}`;
}

// ---- Notlar ----

// tur boşsa bütün türler gelir
export function notlariGetir(db, kullaniciId, aranan, tur = '') {
  const kalip = '%' + aranan + '%';
  return db.getAllAsync(
    `SELECT * FROM notlar WHERE kullanici = ? AND (baslik LIKE ? OR metin LIKE ?)
     AND (tur = ? OR ? = '') ORDER BY id DESC`,
    kullaniciId, kalip, kalip, tur, tur
  );
}

export function notGetir(db, id) {
  return db.getFirstAsync('SELECT * FROM notlar WHERE id = ?', id);
}

export async function notEkle(db, { kullaniciId, baslik, metin, tur, resim = null }) {
  const sonuc = await db.runAsync(
    'INSERT INTO notlar (kullanici, baslik, metin, tur, resim, tarih) VALUES (?, ?, ?, ?, ?, ?)',
    kullaniciId, baslik, metin, tur, resim, tarihYaz()
  );
  return sonuc.lastInsertRowId;
}

export function aiCevabiniNotaEkle(db, kullaniciId, cevap) {
  return notEkle(db, { kullaniciId, baslik: 'AI Sohbet - ' + tarihYaz(), metin: cevap, tur: 'AI' });
}

export function notGuncelle(db, id, baslik, metin) {
  return db.runAsync('UPDATE notlar SET baslik = ?, metin = ? WHERE id = ?', baslik, metin, id);
}

export function notSil(db, id) {
  return db.runAsync('DELETE FROM notlar WHERE id = ?', id);
}

// ---- Terim sözlüğü ----

export function terimleriGetir(db) {
  return db.getAllAsync('SELECT * FROM terimler ORDER BY yanlis');
}

export function terimEkle(db, yanlis, dogru) {
  return db.runAsync('INSERT INTO terimler (yanlis, dogru) VALUES (?, ?)', yanlis, dogru);
}

export function terimGuncelle(db, id, yanlis, dogru) {
  return db.runAsync('UPDATE terimler SET yanlis = ?, dogru = ? WHERE id = ?', yanlis, dogru, id);
}

export function terimSil(db, id) {
  return db.runAsync('DELETE FROM terimler WHERE id = ?', id);
}

// ---- Geçmiş: yazıya dökülen kayıtlar ve altyazılı videolar ----
// tur: 'Ses' | 'Video' | 'YouTube' · kaynak: dosyanın adresi ya da YouTube video kimliği

export async function kayitlariGetir(db, kullaniciId) {
  const kayitlar = await db.getAllAsync('SELECT * FROM kayitlar WHERE kullanici = ? ORDER BY id DESC', kullaniciId);
  return kayitlar.map((kayit) => ({ ...kayit, satirlar: JSON.parse(kayit.satirlar) }));
}

export async function kayitEkle(db, kullaniciId, { baslik, tur, kaynak, satirlar }) {
  const sonuc = await db.runAsync(
    'INSERT INTO kayitlar (kullanici, baslik, tur, kaynak, satirlar, tarih) VALUES (?, ?, ?, ?, ?, ?)',
    kullaniciId, baslik, tur, kaynak, JSON.stringify(satirlar), tarihYaz()
  );
  return sonuc.lastInsertRowId;
}

export function kayitAdlandir(db, id, baslik) {
  return db.runAsync('UPDATE kayitlar SET baslik = ? WHERE id = ?', baslik, id);
}

export function kayitSatirlariniGuncelle(db, id, satirlar) {
  return db.runAsync('UPDATE kayitlar SET satirlar = ? WHERE id = ?', JSON.stringify(satirlar), id);
}

export function kayitSil(db, id) {
  return db.runAsync('DELETE FROM kayitlar WHERE id = ?', id);
}
