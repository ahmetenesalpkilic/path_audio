import { requireOptionalNativeModule } from 'expo';

// Diğer uygulamaların üzerinde pencere açmak ve ekranı okumak React Native'de hazır
// gelmez; bu küçük Android modülü yalnızca bu işi yapar. Expo Go'da bulunmaz (null olur).
export default requireOptionalNativeModule('EkranCeviri');
