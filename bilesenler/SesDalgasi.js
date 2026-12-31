import { useEffect, useRef } from 'react';
import { Animated, StyleSheet, View } from 'react-native';
import { useTema } from '../stiller';

const CUBUK_SAYISI = 23;

// Çubukların boyu: ortada yüksek, kenarlara doğru alçalan bir ses dalgası
const boylar = Array.from({ length: CUBUK_SAYISI }, (_, i) => {
  const x = i / (CUBUK_SAYISI - 1);
  const dalga = Math.abs(Math.sin(x * 13.7 + 0.6) * 0.65 + Math.sin(x * 5.1) * 0.35);
  return 8 + 46 * Math.sin(Math.PI * x) * dalga;
});

// Giriş ekranındaki dalga: boşta yavaş nefes alır, beklerken hızlanır, hatada düzleşir
export default function SesDalgasi({ bekliyor, hatali }) {
  const { renkler } = useTema();
  const nefes = useRef(new Animated.Value(0)).current;

  useEffect(() => {
    const sure = bekliyor ? 350 : 1800;
    const dongu = Animated.loop(
      Animated.sequence([
        Animated.timing(nefes, { toValue: 1, duration: sure, useNativeDriver: true }),
        Animated.timing(nefes, { toValue: 0, duration: sure, useNativeDriver: true }),
      ])
    );
    dongu.start();
    return () => dongu.stop();
  }, [bekliyor, nefes]);

  return (
    <View style={styles.dalga}>
      {boylar.map((boy, i) => {
        // Komşu çubuklar ters yönde hareket eder
        const aralik = i % 2 === 0 ? [0.75, 1] : [1, 0.75];
        const olcek = hatali ? 0.15 : nefes.interpolate({ inputRange: [0, 1], outputRange: aralik });
        return (
          <Animated.View
            key={i}
            style={[
              styles.cubuk,
              { height: boy, backgroundColor: hatali ? renkler.hata : renkler.ana, transform: [{ scaleY: olcek }] },
            ]}
          />
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  dalga: { height: 56, flexDirection: 'row', justifyContent: 'center', alignItems: 'center', gap: 5 },
  cubuk: { width: 4, borderRadius: 2 },
});
