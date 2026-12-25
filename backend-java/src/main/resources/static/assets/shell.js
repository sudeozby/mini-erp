import {brandMark,refreshBrand} from "/assets/brand.js?v=6";
import {icon} from "/assets/icons.js?v=6";
const roles={ADMIN:"Yönetici",PROJE_UZMANI:"Proje uzmanı",DEPO_SORUMLUSU:"Depo sorumlusu",SAHA_EKIBI:"Saha ekibi"};
const routes=[
 ["Genel bakış","/index.html","grid",null,"ÇALIŞMA ALANI"],
 ["Projeler","/projeler.html","folder",["ADMIN","PROJE_UZMANI"]],
 ["Proje işlemleri","/proje-islemleri.html","file",["ADMIN","PROJE_UZMANI"]],
 ["Saha işlemleri","/proje-islemleri.html","file",["SAHA_EKIBI"]],
 ["Müşteriler","/musteriler.html","users",["ADMIN","PROJE_UZMANI"]],
 ["Ürün kataloğu","/urun-katalog.html","box",["ADMIN","PROJE_UZMANI"]],
 ["Ürün yönetimi","/urunler.html","box",["ADMIN","DEPO_SORUMLUSU"],"ENVANTER & TEDARİK"],
 ["Stok yönetimi","/stok.html","stock",["ADMIN","DEPO_SORUMLUSU"]],
 ["Satın alma","/satin-alma.html","cart",["ADMIN","DEPO_SORUMLUSU"]],
 ["Kategori ve tedarikçiler","/tanimlar.html","settings",["ADMIN","DEPO_SORUMLUSU"]],
 ["Kullanıcılar","/kullanicilar.html","shield",["ADMIN"],"YÖNETİM"],
 ["İşlem kayıtları","/islem-loglari.html","file",["ADMIN"]]
];
function node(tag,cls,text){const e=document.createElement(tag);if(cls)e.className=cls;if(text)e.textContent=text;return e;}
async function init(){
 const response=await fetch("/api/me",{credentials:"same-origin",cache:"no-store"});if(!response.ok)return;const user=await response.json();if(user.sifre_degistirmeli&&location.pathname!=="/hesabim.html"){location.replace("/hesabim.html");return;}if(!roles[user.rol])return;
 document.body.dataset.role=user.rol;document.body.classList.add("app-shell");const aside=node("aside","app-sidebar no-print");aside.id="app-sidebar";
 const brand=node("a","sidebar-brand");brand.href="/index.html";brand.append(node("span","sidebar-emblem","M"));const text=node("div");text.append(node("strong","","Mini-ERP"),node("small","","PROJE & STOK YÖNETİMİ"));brand.append(text);aside.append(brand);
 refreshBrand();
 const nav=node("nav","sidebar-nav");nav.setAttribute("aria-label","Ana gezinme");
 for(const [label,href,symbol,allowed,group]of routes){if(allowed&&!allowed.includes(user.rol))continue;if(group)nav.append(node("p","sidebar-label",group));const a=node("a","sidebar-link");a.href=href;a.append(icon(symbol),node("span","",label));nav.append(a);}
 const account=node("a","sidebar-link","Şifremi değiştir");account.href="/hesabim.html";nav.append(account);aside.append(nav);const footer=node("div","sidebar-footer"),avatar=node("span","user-avatar",user.ad_soyad.trim().split(/\s+/).slice(0,2).map(x=>x[0]).join("").toLocaleUpperCase("tr-TR")),identity=node("div","sidebar-user");identity.append(node("strong","",user.ad_soyad),node("small","",roles[user.rol]));const logout=node("button","sidebar-logout");logout.type="button";logout.setAttribute("aria-label","Çıkış yap");logout.title="Çıkış yap";logout.append(icon("logout"));logout.addEventListener("click",async()=>{logout.disabled=true;try{const r=await fetch("/api/logout",{method:"POST",credentials:"same-origin"});if(r.ok||r.status===401)location.assign("/login.html");else throw Error();}catch{logout.disabled=false;logout.title="Çıkış yapılamadı; tekrar deneyin.";}});footer.append(avatar,identity,logout);aside.append(footer);document.body.prepend(aside);
 const topbar=document.querySelector(".topbar");if(topbar){const existing=topbar.querySelector(".brand");if(existing){const mark=node("span","brand-mark","M"),copy=node("span","","Mini-ERP");mark.setAttribute("aria-hidden","true");copy.append(node("small","brand-caption","Proje ve stok yönetimi"));existing.replaceChildren(mark,copy);}const toggle=node("button","nav-toggle");toggle.type="button";toggle.setAttribute("aria-label","Menüyü aç");toggle.setAttribute("aria-controls","app-sidebar");toggle.setAttribute("aria-expanded","false");toggle.append(icon("menu"));topbar.prepend(toggle);new ResizeObserver(()=>{document.documentElement.style.setProperty("--topbar-height",topbar.getBoundingClientRect().height+"px");}).observe(topbar);const overlay=node("button","nav-overlay no-print");overlay.type="button";overlay.tabIndex=-1;overlay.setAttribute("aria-label","Menüyü kapat");document.body.prepend(overlay);
 function close(){document.body.classList.remove("nav-open");toggle.setAttribute("aria-expanded","false");toggle.setAttribute("aria-label","Menüyü aç");}toggle.addEventListener("click",()=>{const open=document.body.classList.toggle("nav-open");toggle.setAttribute("aria-expanded",String(open));toggle.setAttribute("aria-label",open?"Menüyü kapat":"Menüyü aç");if(open)nav.querySelector("a")?.focus();});overlay.addEventListener("click",close);nav.addEventListener("click",close);document.addEventListener("keydown",e=>{if(e.key==="Escape"&&document.body.classList.contains("nav-open")){close();toggle.focus();}});}
 refreshBrand();function active(){for(const a of nav.querySelectorAll("a")){const u=new URL(a.href),selected=u.pathname===location.pathname&&(u.pathname!=="/index.html"||u.hash===(location.hash==="#projeler"?"#projeler":""));a.classList.toggle("is-active",selected);if(selected)a.setAttribute("aria-current","page");else a.removeAttribute("aria-current");}}active();window.addEventListener("hashchange",active);
 const content=document.querySelector(".dashboard-content");if(content){content.id ||= "main-content";const skip=node("a","skip-link no-print","İçeriğe geç");skip.href="#"+content.id;document.body.prepend(skip);}
 const labels={TASLAK:["Taslak",""],BEKLIYOR:["Bekliyor","warning"],ONAYLANDI:["Onaylandı","success"],TAMAMLANDI:["Tamamlandı","success"],IPTAL:["İptal","danger"],ADMIN:["Yönetici",""],PROJE_UZMANI:["Proje uzmanı",""],DEPO_SORUMLUSU:["Depo sorumlusu",""],SAHA_EKIBI:["Saha ekibi",""]};
 function badges(){for(const td of document.querySelectorAll("td")){const style=labels[td.textContent.trim()];if(style&&!td.childElementCount)td.replaceChildren(node("span","status-badge "+style[1],style[0]));}}badges();new MutationObserver(badges).observe(document.body,{childList:true,subtree:true});
}
init().catch(()=>{});
