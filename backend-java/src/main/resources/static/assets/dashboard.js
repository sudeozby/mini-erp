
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
 loading.hidden=true;dashboard.hidden=false;summaries(user);if(user.rol==="ADMIN")adminInbox();if(location.hash==="#projeler")location.replace("/projeler.html");
 }catch(e){loading.textContent=e.message||"Sunucuya ulaşılamıyor.";}}
document.querySelector("#logout-button").addEventListener("click",async event=>{event.currentTarget.disabled=true;try{const r=await fetch("/api/logout",{method:"POST",credentials:"same-origin"});if(!r.ok&&r.status!==401)throw Error();location.replace("/login.html");}catch{message.textContent="Çıkış yapılamadı; tekrar deneyin.";document.querySelector("#logout-button").disabled=false;}});
start();

async function adminInbox(){
 const section=el('section','surface admin-inbox'),head=el('div','section-heading');
 const title=el('h2','','Yapılacaklar'),refresh=el('button','text-button','Yenile');refresh.type='button';
 head.append(title,refresh);const status=el('p','muted');status.setAttribute('role','status');const items=el('div','inbox-list');section.append(head,status,items);document.querySelector('#summary-grid').before(section);
 async function load(){refresh.disabled=true;status.textContent='Yükleniyor…';items.replaceChildren();
  const result=await Promise.allSettled([get('/api/sifre-talepleri'),get('/api/projeler')]);let count=0,failed=false;
  if(result[0].status==='fulfilled'){for(const request of result[0].value){count++;const link=el('a','inbox-item password-task');link.href='/kullanicilar.html?talep='+request.kullanici_id;link.append(el('span','','Şifre sıfırlama: '+request.ad_soyad+' ('+request.kullanici_adi+')'),el('small','','Bekliyor'),el('strong','','Kullanıcıya git →'));items.append(link);}}else failed=true;
  if(result[1].status==='fulfilled'){const drafts=result[1].value.filter(p=>p.durum==='TASLAK').sort((a,b)=>b.id-a.id);count+=drafts.length;for(const project of drafts.slice(0,5)){const link=el('a','inbox-item');link.href='/proje-islemleri.html?proje='+project.id;link.append(el('span','',project.proje_adi),el('small','','Onay bekleyen (taslak)'),el('strong','','İncele →'));items.append(link);}}else failed=true;
  status.textContent=count+' bekleyen işlem.'+(failed?' Bazı kayıtlar alınamadı; yenileyebilirsiniz.':'');if(!count&&!failed)items.append(el('p','muted','Bekleyen şifre talebi veya taslak proje bulunmuyor.'));refresh.disabled=false;
 }
 refresh.addEventListener('click',load);load();const timer=setInterval(()=>{if(!document.hidden)load();},60000);window.addEventListener('pagehide',()=>clearInterval(timer),{once:true});
}
