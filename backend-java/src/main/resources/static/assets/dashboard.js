import {sourcesForRole,buildTasks} from "/assets/dashboard-tasks.js?v=6";

import {icon} from "/assets/icons.js?v=6";
const loading=document.querySelector("#page-loading"),dashboard=document.querySelector("#dashboard"),moduleList=document.querySelector("#module-list"),message=document.querySelector("#dashboard-message");
const names={ADMIN:"Yönetici",PROJE_UZMANI:"Proje uzmanı",DEPO_SORUMLUSU:"Depo sorumlusu",SAHA_EKIBI:"Saha ekibi"};
const modules={
 projects:["Projeler","Taslak oluşturun, müşteri seçin ve projelerinizi yönetin.","/projeler.html","folder","PROJE YÖNETİMİ"],
 workflow:["Teklif ve proje işlemleri","Kalemleri, proje durumunu ve yazdırılabilir çıktıları yönetin.","/proje-islemleri.html","file","PROJE YÖNETİMİ"],
 customers:["Müşteriler","Firma kayıtları ve iletişim bilgileri tek yerde.","/musteriler.html","users","İLİŞKİLER"],
 products:["Ürün yönetimi","Ürün, fiyat, kategori ve tedarikçi bilgilerini yönetin.","/urunler.html","box","ENVANTER"],
 master:["Kategori ve tedarikçiler","Ürün gruplarını ve tedarikçi kayıtlarını düzenleyin.","/tanimlar.html","settings","TANIMLAR"],
 stock:["Stok yönetimi","Stok girişlerini ve kritik eşik altındaki ürünleri izleyin.","/stok.html","stock","ENVANTER"],
 purchase:["Satın alma","Otomatik talepleri inceleyin, teslim alınan ürünleri onaylayın.","/satin-alma.html","cart","TEDARİK"],
 users:["Kullanıcılar","Kullanıcıları, rolleri ve hesap durumlarını yönetin.","/kullanicilar.html","shield","YÖNETİM"],
 logs:["İşlem kayıtları","Fiyat, stok ve proje işlemlerinin geçmişini inceleyin.","/islem-loglari.html","file","YÖNETİM"],
 catalog:["Ürün kataloğu","Ürünlerin fiyat ve stok durumunu inceleyin.","/urun-katalog.html","box","ENVANTER"],
 field:["Saha işlemleri","Onaylı projelerin fiyatsız listesini açın, kurulumu tamamlayın.","/proje-islemleri.html","file","SAHA OPERASYONU"]};
const menu={ADMIN:["projects","workflow","customers","products","master","stock","purchase","users","logs"],PROJE_UZMANI:["projects","workflow","customers","catalog"],DEPO_SORUMLUSU:["products","master","stock","purchase"],SAHA_EKIBI:["field"]};
function el(tag,cls,text){const e=document.createElement(tag);if(cls)e.className=cls;if(text)e.textContent=text;return e;}
async function get(path){const r=await fetch(path,{credentials:"same-origin",cache:"no-store"});if(r.status===401){location.replace("/login.html");throw Error("Oturumunuz kapandı.");}if(!r.ok)throw Error("Özet alınamadı.");return r.json();}
async function summaries(user){
 const all=x=>x.length,waiting=x=>x.filter(y=>y.durum==="BEKLIYOR").length;
 const config={
 ADMIN:[["Projeler","/api/projeler","projects",all],["Müşteriler","/api/musteriler","customers",all],["Kritik ürünler","/api/kritik-stok","stock",all],["Bekleyen talepler","/api/satin-alma-talepleri","purchase",waiting]],
 PROJE_UZMANI:[["Projelerim","/api/projeler","projects",all],["Müşteriler","/api/musteriler","customers",all],["Katalogdaki ürünler","/api/proje-katalog","catalog",all]],
 DEPO_SORUMLUSU:[["Ürün yönetimi","/api/urunler","products",all],["Kritik ürünler","/api/kritik-stok","stock",all],["Bekleyen talepler","/api/satin-alma-talepleri","purchase",waiting]],
 SAHA_EKIBI:[["Kurulum bekleyen","/api/saha/projeler","field",x=>x.filter(p=>p.durum==="ONAYLANDI").length],["Tamamlanan projeler","/api/saha/projeler","field",x=>x.filter(p=>p.durum==="TAMAMLANDI").length]]}[user.rol];
 const cache=new Map();await Promise.allSettled(config.map(async([label,path,key,count])=>{const card=el("a","summary-card"+(key==="stock"?" attention":""));card.href=modules[key][2];const glyph=el("span","summary-icon");glyph.append(icon(modules[key][3]));const value=el("strong","summary-value","—"),hint=el("span","summary-footer","Yükleniyor…");card.append(el("span","summary-label",label),glyph,value,hint);document.querySelector("#summary-grid").append(card);try{if(!cache.has(path))cache.set(path,get(path));value.textContent=String(count(await cache.get(path)));hint.textContent="Kayıtları görüntüle";}catch{hint.textContent="Özet alınamadı";}}));
}
async function start(){try{const user=await get("/api/me");if(!menu[user.rol])throw Error("Hesabın rolü tanınmadı.");document.querySelector("#welcome-heading").textContent="Merhaba, "+user.ad_soyad;document.querySelector("#user-role").textContent=names[user.rol];document.querySelector("#today-date").textContent=new Intl.DateTimeFormat("tr-TR",{day:"numeric",month:"long",year:"numeric"}).format(new Date());
 for(const key of menu[user.rol]){const [title,description,href,symbol,group]=modules[key],card=el("a","module-card");card.href=href;const top=el("div","module-top"),glyph=el("span","module-icon");glyph.append(icon(symbol));top.append(glyph,el("span","module-tag",group));const foot=el("span","module-bottom","Modülü aç");foot.append(icon("arrow"));card.append(top,el("h3","",title),el("p","",description),foot);moduleList.append(card);}
 loading.hidden=true;dashboard.hidden=false;summaries(user);if(["ADMIN","DEPO_SORUMLUSU"].includes(user.rol))taskInbox(user);if(location.hash==="#projeler")location.replace("/projeler.html");
 }catch(e){loading.textContent=e.message||"Sunucuya ulaşılamıyor.";}}
document.querySelector("#logout-button").addEventListener("click",async event=>{event.currentTarget.disabled=true;try{const r=await fetch("/api/logout",{method:"POST",credentials:"same-origin"});if(!r.ok&&r.status!==401)throw Error();location.replace("/login.html");}catch{message.textContent="Çıkış yapılamadı; tekrar deneyin.";document.querySelector("#logout-button").disabled=false;}});
start();

async function taskInbox(user) {
 const section=el("section","surface admin-inbox"),head=el("div","section-heading");
 const title=el("h2","","Yapılacaklar"),refresh=el("button","text-button","Yenile");
 refresh.type="button";head.append(title,refresh);
 const status=el("p","muted");status.setAttribute("role","status");
 const items=el("div","inbox-list");section.append(head,status,items);
 document.querySelector("#summary-grid").before(section);
 let loading=false;
 async function load() {
  if(loading)return;loading=true;refresh.disabled=true;status.textContent="Yükleniyor…";
  try {
   const sources=sourcesForRole(user.rol);
   const results=await Promise.allSettled(sources.map(([,path])=>get(path)));
   const data={};let failed=false;
   results.forEach((result,index)=>{
    if(result.status==="fulfilled")data[sources[index][0]]=result.value;else failed=true;
   });
   const summary=buildTasks(user.rol,data);items.replaceChildren();
   for(const task of summary.tasks) {
    const link=el("a","inbox-item "+task.kind);link.href=task.href;
    link.append(el("span","",task.title),el("small","",task.note),el("strong","",task.action));items.append(link);
   }
   for(const [number,label,href] of [[summary.morePurchases,"diğer satın alma talebi","/satin-alma.html"],[summary.moreProjects,"diğer taslak proje","/projeler.html"]]) {
    if(number){const link=el("a","inbox-item");link.href=href;link.append(el("span","",number+" "+label),el("small","",""),el("strong","","Tümünü gör →"));items.append(link);}
   }
   status.textContent=summary.total+" bekleyen işlem."+(failed?" Bazı kayıtlar alınamadı; yenileyebilirsiniz.":"");
   if(!summary.total&&!failed)items.append(el("p","muted","Bekleyen işlem bulunmuyor."));
  } finally {loading=false;refresh.disabled=false;}
 }
 refresh.addEventListener("click",load);load();
 const timer=setInterval(()=>{if(!document.hidden)load();},60000);
 const visible=()=>{if(!document.hidden)load();};
 document.addEventListener("visibilitychange",visible);
 window.addEventListener("pagehide",()=>{clearInterval(timer);document.removeEventListener("visibilitychange",visible);},{once:true});
}
