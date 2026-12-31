import { useContext, useEffect, useMemo, useState } from 'react';
import { Appearance, View } from 'react-native';
import { StatusBar } from 'expo-status-bar';
import { SQLiteProvider } from 'expo-sqlite';
import MaterialIcons from '@expo/vector-icons/MaterialIcons';
import { DarkTheme, NavigationContainer } from '@react-navigation/native';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { UyariSaglayici } from './bilesenler/Uyari';
import GirisEkrani from './ekranlar/GirisEkrani';
import TranskriptEkrani from './ekranlar/TranskriptEkrani';
import NotlarEkrani from './ekranlar/NotlarEkrani';
import GecmisEkrani from './ekranlar/GecmisEkrani';
import AyarlarEkrani from './ekranlar/AyarlarEkrani';
import OynaticiEkrani from './ekranlar/OynaticiEkrani';
import SesEkrani from './ekranlar/SesEkrani';
import BelgeEkrani from './ekranlar/BelgeEkrani';
import NotDetayEkrani from './ekranlar/NotDetayEkrani';
import { ayarOku, ayarYaz, kullaniciOku, kullaniciYaz } from './servisler/ayarlar';
import { ekranCevirisiniKaydet } from './servisler/ekranCeviri';
import { OturumContext } from './servisler/kimlik';
import { VERITABANI_ADI, veritabaniHazirla } from './servisler/veritabani';
import { stilleriOlustur, TemaContext, useTema } from './stiller';
import { temalar } from './temalar';

const Stack = createNativeStackNavigator();
const Tab = createBottomTabNavigator();

ekranCevirisiniKaydet();

// Alttaki dört sekme; seçili olanın simgesi renkli bir zeminde durur
function Sekmeler() {
  const { renkler } = useTema();
  const { bottom } = useSafeAreaInsets(); // telefonun kendi alt çubuğu

  function sekme(baslik, simge) {
    return {
      title: baslik,
      tabBarIcon: ({ focused, color }) => (
        <View style={{ paddingHorizontal: 16, borderRadius: 16, backgroundColor: focused ? renkler.tonlu : 'transparent' }}>
          <MaterialIcons name={simge} size={26} color={focused ? renkler.tonluYazi : color} />
        </View>
      ),
    };
  }

  return (
    <Tab.Navigator
      screenOptions={{
        headerShown: false,
        tabBarHideOnKeyboard: true,
        tabBarActiveTintColor: renkler.ana,
        tabBarInactiveTintColor: renkler.soluk,
        tabBarIconStyle: { width: 64 },
        tabBarStyle: {
          height: 64 + bottom, paddingTop: 6, backgroundColor: renkler.zemin, borderTopColor: renkler.cizgi,
        },
        tabBarLabelStyle: { fontSize: 12, fontWeight: 'bold' },
      }}
    >
      <Tab.Screen name="Transkript" component={TranskriptEkrani} options={sekme('Transkript', 'mic')} />
      <Tab.Screen name="Notlar" component={NotlarEkrani} options={sekme('Notlar', 'edit-note')} />
      <Tab.Screen name="Gecmis" component={GecmisEkrani} options={sekme('Geçmiş', 'history')} />
      <Tab.Screen name="Ayarlar" component={AyarlarEkrani} options={sekme('Ayarlar', 'settings')} />
    </Tab.Navigator>
  );
}

// Giriş yapılmadıysa yalnızca Giriş ekranı, yapıldıysa diğer ekranlar vardır
function Ekranlar() {
  const { kullanici } = useContext(OturumContext);
  const { renkler } = useTema();
  const gezinmeTemasi = { ...DarkTheme, colors: { ...DarkTheme.colors, background: renkler.zemin } };
  return (
    <NavigationContainer theme={gezinmeTemasi}>
      <Stack.Navigator screenOptions={{ headerShown: false }}>
        {kullanici === null ? (
          <Stack.Screen name="Giris" component={GirisEkrani} />
        ) : (
          <>
            <Stack.Screen name="Sekmeler" component={Sekmeler} />
            <Stack.Screen name="Oynatici" component={OynaticiEkrani} />
            <Stack.Screen name="Ses" component={SesEkrani} />
            <Stack.Screen name="Belge" component={BelgeEkrani} />
            <Stack.Screen name="NotDetay" component={NotDetayEkrani} />
          </>
        )}
      </Stack.Navigator>
    </NavigationContainer>
  );
}

export default function App() {
  const [kullanici, setKullanici] = useState(null);
  const [gorunum, setGorunum] = useState({ temaNo: 0, olcek: 1 });
  const [hazir, setHazir] = useState(false);

  // Açılışta: kayıtlı oturum ve görünüm okunur
  useEffect(() => {
    async function yukle() {
      setKullanici(await kullaniciOku());
      const kayitli = await ayarOku('gorunum');
      if (kayitli !== '') {
        setGorunum(JSON.parse(kayitli));
      }
      setHazir(true);
    }
    yukle();
  }, []);

  const tema = useMemo(() => {
    const renkler = temalar[gorunum.temaNo];
    return { ...gorunum, renkler, stiller: stilleriOlustur(renkler, gorunum.olcek), gorunumDegistir };
  }, [gorunum]);

  // Android'in alt çubuğu ve metin menüleri de temaya uysun
  useEffect(() => {
    Appearance.setColorScheme(tema.renkler.koyu ? 'dark' : 'light');
  }, [tema]);

  function gorunumDegistir(yeni) {
    setGorunum(yeni);
    ayarYaz('gorunum', JSON.stringify(yeni));
  }

  async function oturumDegistir(yeniKullanici) {
    await kullaniciYaz(yeniKullanici);
    setKullanici(yeniKullanici);
  }

  if (!hazir) {
    return null;
  }

  return (
    <OturumContext.Provider value={{ kullanici, oturumDegistir }}>
      <TemaContext.Provider value={tema}>
        <StatusBar style={tema.renkler.koyu ? 'light' : 'dark'} />
        <SQLiteProvider databaseName={VERITABANI_ADI} onInit={veritabaniHazirla}>
          <UyariSaglayici>
            <Ekranlar />
          </UyariSaglayici>
        </SQLiteProvider>
      </TemaContext.Provider>
    </OturumContext.Provider>
  );
}
