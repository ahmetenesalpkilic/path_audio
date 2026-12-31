import { useContext, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { SafeAreaView } from 'react-native-safe-area-context';
import Buton from '../bilesenler/Buton';
import { useKlavye } from '../bilesenler/Ekran';
import Girdi from '../bilesenler/Girdi';
import SesDalgasi from '../bilesenler/SesDalgasi';
import SifreGucu from '../bilesenler/SifreGucu';
import { useUyari } from '../bilesenler/Uyari';
import { girisYap, GIZLILIK, kayitOl, MISAFIR, OturumContext, sifreSifirla } from '../servisler/kimlik';
import { useTema } from '../stiller';

export default function GirisEkrani() {
  const uyar = useUyari();
  const { oturumDegistir } = useContext(OturumContext);
  const { renkler, stiller } = useTema();
  const klavye = useKlavye();
  const [yeniHesap, setYeniHesap] = useState(false);
  const [ad, setAd] = useState('');
  const [eposta, setEposta] = useState('');
  const [sifre, setSifre] = useState('');
  const [okundu, setOkundu] = useState(false); // gizlilik kutusu
  const [bekliyor, setBekliyor] = useState(false);
  const [hata, setHata] = useState('');
  const [bilgi, setBilgi] = useState('');

  // islem: kullanıcıyı döndüren fonksiyon (giriş, kayıt ya da hesapsız devam)
  async function oturumAc(islem) {
    setHata('');
    setBilgi('');
    setBekliyor(true);
    try {
      await oturumDegistir(await islem());
    } catch (e) {
      setHata(e.message);
      setBekliyor(false);
    }
  }

  function gonder() {
    if (eposta.trim() === '' || sifre === '') {
      setHata('E-posta ve şifre yazın.');
    } else if (!yeniHesap) {
      oturumAc(() => girisYap(eposta.trim(), sifre));
    } else if (!okundu) {
      setHata('Devam etmek için gizlilik kutusunu işaretleyin.');
    } else {
      oturumAc(() => kayitOl(eposta.trim(), sifre, ad.trim()));
    }
  }

  async function sifremiUnuttum() {
    setBilgi('');
    if (eposta.trim() === '') {
      setHata('Önce e-posta adresinizi yazın.');
      return;
    }
    setHata('');
    try {
      await sifreSifirla(eposta.trim());
      setBilgi('Şifre yenileme bağlantısı e-postanıza gönderildi.');
    } catch (e) {
      setHata(e.message);
    }
  }

  function sayfaDegistir() {
    setYeniHesap(!yeniHesap);
    setHata('');
    setBilgi('');
  }

  return (
    <SafeAreaView style={[stiller.ekran, { marginBottom: klavye }]}>
      <ScrollView contentContainerStyle={styles.kap} keyboardShouldPersistTaps="handled">
        <SesDalgasi bekliyor={bekliyor} hatali={hata !== ''} />
        <View style={styles.marka}>
          <MaterialIcons name="graphic-eq" size={28} color={renkler.ana} />
          <Text style={stiller.baslik}>PathAudio</Text>
        </View>
        <Text style={[stiller.aciklama, stiller.ortali]}>Patoloji ses kayıtların, yazıya dökülmüş halde.</Text>

        <View style={[styles.lam, { backgroundColor: renkler.yuzey, borderColor: renkler.cizgi }]}>
          <View style={[styles.etiket, { backgroundColor: renkler.kap }]}>
            <Text style={[stiller.ortaBaslik, { color: renkler.kapYazi }]}>{yeniHesap ? 'Hesap oluştur' : 'Giriş yap'}</Text>
          </View>

          <View style={styles.form}>
            {hata !== '' && (
              <View style={[stiller.satir, styles.hata, { backgroundColor: renkler.hataKap }]}>
                <MaterialIcons name="error-outline" size={24} color={renkler.hataYazi} />
                <Text style={[stiller.aciklama, stiller.esnek, { color: renkler.hataYazi }]}>{hata}</Text>
              </View>
            )}
            {bilgi !== '' && <Text style={stiller.vurgu}>{bilgi}</Text>}

            {yeniHesap && (
              <Girdi simge="person-outline" placeholder="Ad soyad (isteğe bağlı)" value={ad} onChangeText={setAd} />
            )}
            <Girdi
              simge="mail-outline" placeholder="E-posta" keyboardType="email-address" autoCapitalize="none"
              value={eposta} onChangeText={setEposta}
            />
            <Girdi
              simge="lock-outline" placeholder="Şifre" gizli autoCapitalize="none"
              value={sifre} onChangeText={setSifre} onSubmitEditing={gonder}
            />

            {yeniHesap ? (
              <>
                <SifreGucu sifre={sifre} />
                <Pressable style={[stiller.satir, styles.kutu]} onPress={() => setOkundu(!okundu)}>
                  <MaterialIcons name={okundu ? 'check-box' : 'check-box-outline-blank'} size={24} color={renkler.ana} />
                  <Text style={[stiller.aciklama, stiller.esnek]}>Gizlilik bilgilendirmesini okudum.</Text>
                </Pressable>
                <Buton tur="sade" yazi="Bilgilendirmeyi oku" onPress={() => uyar('Gizlilik bilgilendirmesi', GIZLILIK)} />
              </>
            ) : (
              <View style={styles.saga}>
                <Buton tur="sade" yazi="Şifremi unuttum" onPress={sifremiUnuttum} />
              </View>
            )}
            <Buton yazi={yeniHesap ? 'Hesap oluştur' : 'Giriş yap'} onPress={gonder} bekliyor={bekliyor} />
          </View>
        </View>

        <View style={styles.altSatir}>
          <Text style={stiller.aciklama}>{yeniHesap ? 'Zaten hesabın var mı?' : 'Hesabın yok mu?'}</Text>
          <Buton tur="sade" yazi={yeniHesap ? 'Girişe dön' : 'Kayıt ol'} onPress={sayfaDegistir} />
        </View>
        <Buton tur="sade" yazi="Hesapsız devam et" onPress={() => oturumAc(() => MISAFIR)} />
        <Text style={[stiller.kucuk, stiller.ortali]}>
          Kayıtların bu cihazda tutulur. Hesabı sonra Ayarlar'dan açabilirsin.
        </Text>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  kap: {
    flexGrow: 1, justifyContent: 'center', padding: 20, gap: 6,
    width: '100%', maxWidth: 480, alignSelf: 'center',
  },
  marka: { flexDirection: 'row', justifyContent: 'center', alignItems: 'center', gap: 8, marginTop: 6 },
  lam: { borderRadius: 28, borderWidth: 1, overflow: 'hidden', marginTop: 18 },
  etiket: { paddingHorizontal: 24, paddingVertical: 16 },
  form: { padding: 20, gap: 12 },
  hata: { borderRadius: 16, padding: 14 },
  kutu: { minHeight: 44 },
  saga: { alignItems: 'flex-end' },
  altSatir: { flexDirection: 'row', justifyContent: 'center', alignItems: 'center', marginTop: 6 },
});
