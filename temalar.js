// Uygulamanın sekiz teması; adları patolojideki boyama yöntemlerinden gelir.
// ana: düğme ve vurgu · zemin: ekran · kart: kutular · yazi/soluk/silik: metin tonları
// kap: seçili öğe · tonlu: ikincil düğme · alan: hafif dolgu
export const temalar = [
  {
    ad: 'H&E', koyu: true,
    ana: '#FF6B8B', anaYazi: '#1A0826', zemin: '#1A0826', yuzey: '#2C123D',
    kart: '#392049', yazi: '#FFFFFF', soluk: '#D1CBD4', silik: '#B3AAB9',
    cizgi: '#5A4668', kap: '#3D1B4D', kapYazi: '#FFFFFF', tonlu: '#5F2750',
    tonluYazi: '#FFFFFF', alan: '#4A3358', hata: '#F2B8B5', hataKap: '#8C1D18',
    hataYazi: '#F9DEDC',
  },
  {
    ad: 'Prusya Mavisi', koyu: true,
    ana: '#30A2FF', anaYazi: '#0A192F', zemin: '#0A192F', yuzey: '#172A45',
    kart: '#243650', yazi: '#F1F5F9', soluk: '#C1C8D1', silik: '#A3ACB8',
    cizgi: '#47576D', kap: '#1E3A5F', kapYazi: '#FFFFFF', tonlu: '#1D4772',
    tonluYazi: '#F1F5F9', alan: '#36465E', hata: '#F2B8B5', hataKap: '#8C1D18',
    hataYazi: '#F9DEDC',
  },
  {
    ad: 'Kongo Kırmızısı', koyu: true,
    ana: '#4EFE31', anaYazi: '#000000', zemin: '#1A0A0A', yuzey: '#2D1414',
    kart: '#392121', yazi: '#FCE7E7', soluk: '#CEB9B9', silik: '#B19B9B',
    cizgi: '#5B4242', kap: '#3D1A1A', kapYazi: '#FFFFFF', tonlu: '#354C1B',
    tonluYazi: '#FCE7E7', alan: '#4A3232', hata: '#F2B8B5', hataKap: '#8C1D18',
    hataYazi: '#F9DEDC',
  },
  {
    ad: 'Karbon', koyu: true,
    ana: '#D1D5DB', anaYazi: '#000000', zemin: '#0C0C0C', yuzey: '#1A1A1A',
    kart: '#272727', yazi: '#F5F5F5', soluk: '#C5C5C5', silik: '#A6A6A6',
    cizgi: '#4A4A4A', kap: '#262626', kapYazi: '#FFFFFF', tonlu: '#464748',
    tonluYazi: '#F5F5F5', alan: '#393939', hata: '#F2B8B5', hataKap: '#8C1D18',
    hataYazi: '#F9DEDC',
  },
  {
    ad: 'Lam & Lamel', koyu: false,
    ana: '#007878', anaYazi: '#FFFFFF', zemin: '#F4F7F6', yuzey: '#FFFFFF',
    kart: '#F2F8F8', yazi: '#111827', soluk: '#43534F', silik: '#647570',
    cizgi: '#BDC8C5', kap: '#E0F2F2', kapYazi: '#004D4D', tonlu: '#D9ECEB',
    tonluYazi: '#0B3F3F', alan: '#E3ECEA', hata: '#B3261E', hataKap: '#F9DEDC',
    hataYazi: '#410E0B',
  },
  {
    ad: 'PAS Pembesi', koyu: false,
    ana: '#C2185B', anaYazi: '#FFFFFF', zemin: '#FDF5F8', yuzey: '#FFFFFF',
    kart: '#FCF3F7', yazi: '#3D1024', soluk: '#5C4350', silik: '#836774',
    cizgi: '#D1BEC7', kap: '#F8DCE8', kapYazi: '#7A1240', tonlu: '#F3E0E9',
    tonluYazi: '#5C1735', alan: '#F3E4EB', hata: '#B3261E', hataKap: '#F9DEDC',
    hataYazi: '#410E0B',
  },
  {
    ad: 'Alcian Mavisi', koyu: false,
    ana: '#0E7490', anaYazi: '#FFFFFF', zemin: '#F0F8FA', yuzey: '#FFFFFF',
    kart: '#F3F8F9', yazi: '#0C2A33', soluk: '#41565E', silik: '#5B727B',
    cizgi: '#BAC9CE', kap: '#D2EDF4', kapYazi: '#075064', tonlu: '#DCEBF0',
    tonluYazi: '#123F4E', alan: '#E2EEF2', hata: '#B3261E', hataKap: '#F9DEDC',
    hataYazi: '#410E0B',
  },
  {
    ad: 'Kolloid Ambarı', koyu: false,
    ana: '#A16207', anaYazi: '#FFFFFF', zemin: '#FFFBF0', yuzey: '#FFFFFF',
    kart: '#FAF7F3', yazi: '#3B2A08', soluk: '#57503F', silik: '#736A56',
    cizgi: '#CCC4B2', kap: '#F9EBC8', kapYazi: '#6B4405', tonlu: '#F4E8D0',
    tonluYazi: '#54390B', alan: '#F2EADA', hata: '#B3261E', hataKap: '#F9DEDC',
    hataYazi: '#410E0B',
  },
];
