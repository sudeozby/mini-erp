export async function loadRates() {
  const response=await fetch('/api/kurlar',{credentials:'same-origin',cache:'no-store'});
  if(!response.ok)throw Error('Kur bilgisi alınamıyor; TL tutarları geçerlidir.');
  return response.json();
}
export function equivalent(value,rates) {
  const amount=Number(value);
  if(!rates||!Number.isFinite(amount))return '';
  const format=(rate,code)=>new Intl.NumberFormat('tr-TR',{style:'currency',currency:code}).format(amount/Number(rate));
  return '≈ '+format(rates.usd_tl,'USD')+' / '+format(rates.eur_tl,'EUR');
}
export function rateNotice(rates) {
  return 'Bilgi amaçlı · '+rates.kaynak+' · '+rates.kur_tarihi+' · 1 USD = '+Number(rates.usd_tl).toLocaleString('tr-TR',{maximumFractionDigits:4})+' TL · 1 EUR = '+Number(rates.eur_tl).toLocaleString('tr-TR',{maximumFractionDigits:4})+' TL'+(rates.eski_veri?' · Kaynağa ulaşılamadı; son alınan kur gösteriliyor.':'');
}
