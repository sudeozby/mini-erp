export function sourcesForRole(role) {
  const sources = [];
  if (role === "ADMIN") {
    sources.push(["passwordRequests", "/api/sifre-talepleri"], ["projects", "/api/projeler"]);
  }
  if (["ADMIN", "DEPO_SORUMLUSU"].includes(role)) {
    sources.push(["purchases", "/api/satin-alma-talepleri"]);
  }
  return sources;
}

export function buildTasks(role, data) {
  const tasks = [];
  const manager = role === "ADMIN";
  const passwordRequests = manager ? (data.passwordRequests || []) : [];
  const drafts = manager ? (data.projects || []).filter(p => p.durum === "TASLAK").sort((a,b) => b.id-a.id) : [];
  const purchases = ["ADMIN", "DEPO_SORUMLUSU"].includes(role)
    ? (data.purchases || []).filter(p => p.durum === "BEKLIYOR").sort((a,b) => b.id-a.id) : [];
  for (const request of passwordRequests) tasks.push({
    kind:"password-task", title:"Şifre sıfırlama: "+request.ad_soyad+" ("+request.kullanici_adi+")",
    note:"Bekliyor", action:"Kullanıcıya git →", href:"/kullanicilar.html?talep="+request.kullanici_id
  });
  for (const purchase of purchases.slice(0,5)) tasks.push({
    kind:"purchase-task", title:"Satın alma #"+purchase.id+": "+purchase.urun_adi+" — "+purchase.talep_edilen_adet+" adet",
    note:"Teslim alma onayı bekliyor · Stok: "+purchase.mevcut_stok,
    action:"Talebi incele →", href:"/satin-alma.html?talep="+purchase.id
  });
  for (const project of drafts.slice(0,5)) tasks.push({
    kind:"project-task", title:project.proje_adi, note:"Onay bekleyen (taslak)",
    action:"İncele →", href:"/proje-islemleri.html?proje="+project.id
  });
  return {tasks,total:passwordRequests.length+drafts.length+purchases.length,
    morePurchases:Math.max(0,purchases.length-5),moreProjects:Math.max(0,drafts.length-5)};
}
