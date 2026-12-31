// fetch, internet yokken İngilizce hata verir; burada anlaşılır bir mesaja çevrilir
export async function istekAt(adres, secenekler) {
  try {
    return await fetch(adres, secenekler);
  } catch (e) {
    throw new Error('Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edin.');
  }
}

export function bekle(ms) {
  return new Promise((devam) => setTimeout(devam, ms));
}
