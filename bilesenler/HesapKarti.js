import { useContext } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { GIZLILIK, MISAFIR, OturumContext, sifreSifirla } from '../servisler/kimlik';
import { useTema } from '../stiller';
import Buton from './Buton';
import { useUyari } from './Uyari';

function basHarfler({ ad, eposta }) {
  const kelimeler = (ad || eposta).split(' ');
  return kelimeler.slice(0, 2).map((kelime) => kelime.charAt(0)).join('').toLocaleUpperCase('tr');
}

export default function HesapKarti() {
  const uyar = useUyari();
  const { kullanici, oturumDegistir } = useContext(OturumContext);
  const { renkler, stiller } = useTema();

  if (kullanici.id === MISAFIR.id) {
    return (
      <View style={stiller.buyukKart}>
        <Text style={stiller.altBaslik}>Hesapsız kullanıyorsun</Text>
        <Text style={stiller.aciklama}>
          Hesapsızken eklenen not ve kayıtlar bu cihazda kalır; hesapla girince ayrı bir liste açılır.
        </Text>
        <Buton yazi="Giriş yap veya kayıt ol" onPress={() => oturumDegistir(null)} />
      </View>
    );
  }

  async function sifreDegistir() {
    try {
      await sifreSifirla(kullanici.eposta);
      uyar('E-posta gönderildi', 'Şifrenizi gelen bağlantıdan değiştirebilirsiniz.');
    } catch (e) {
      uyar('Gönderilemedi', e.message);
    }
  }

  const islemler = [
    { simge: 'lock-outline', yazi: 'Şifre değiştir', yap: sifreDegistir },
    { simge: 'privacy-tip', yazi: 'Gizlilik bilgilendirmesi', yap: () => uyar('Gizlilik bilgilendirmesi', GIZLILIK) },
    { simge: 'logout', yazi: 'Çıkış yap', yap: () => oturumDegistir(null) },
  ];

  return (
    <View style={stiller.buyukKart}>
      <View style={[stiller.satir, styles.kisi]}>
        <View style={[styles.daire, { backgroundColor: renkler.ana }]}>
          <Text style={[stiller.ortaBaslik, { color: renkler.anaYazi }]}>{basHarfler(kullanici)}</Text>
        </View>
        <View style={stiller.esnek}>
          {kullanici.ad !== '' && <Text style={stiller.altBaslik} numberOfLines={1}>{kullanici.ad}</Text>}
          <Text style={stiller.aciklama} numberOfLines={1}>{kullanici.eposta}</Text>
        </View>
      </View>
      <View style={stiller.cizgi} />
      {islemler.map((islem) => (
        <Pressable key={islem.yazi} style={[stiller.satir, styles.islem]} onPress={islem.yap}>
          <MaterialIcons name={islem.simge} size={24} color={renkler.yazi} />
          <Text style={[stiller.yazi, stiller.esnek]}>{islem.yazi}</Text>
          <MaterialIcons name="keyboard-arrow-right" size={24} color={renkler.soluk} />
        </Pressable>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  kisi: { gap: 16 },
  daire: { width: 56, height: 56, borderRadius: 28, alignItems: 'center', justifyContent: 'center' },
  islem: { minHeight: 48, gap: 16 },
});
