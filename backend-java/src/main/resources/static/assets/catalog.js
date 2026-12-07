const search=document.getElementById("catalog-search");
const refresh=document.getElementById("catalog-refresh");
const rows=document.getElementById("catalog-rows");
const message=document.getElementById("catalog-message");
let products=[],allowed=false,busy=false;
async function read(path){
 const response=await fetch(path,{credentials:"same-origin",cache:"no-store"});
 if(response.status===401){location.replace("/login.html");throw Error("Tekrar giriş yapın.");}
 if(!response.ok){const error=await response.json().catch(()=>({}));throw Error(error.detail||"Ürün listesi alınamadı.");}
 return response.json();
}
function render(){
 rows.replaceChildren();
 const query=search.value.trim().toLocaleLowerCase("tr-TR");
 const filtered=products.filter(p=>`${p.urun_kodu} ${p.urun_adi}`.toLocaleLowerCase("tr-TR").includes(query));
 for(const product of filtered){const row=document.createElement("tr");for(const value of [product.urun_kodu,product.urun_adi,Number(product.birim_fiyat).toLocaleString("tr-TR",{minimumFractionDigits:2,maximumFractionDigits:2}),product.mevcut_stok]){const cell=document.createElement("td");cell.textContent=value??"—";row.append(cell);}rows.append(row);}
 if(!filtered.length){const row=document.createElement("tr"),cell=document.createElement("td");cell.colSpan=4;cell.textContent="Gösterilecek ürün yok.";row.append(cell);rows.append(row);}
}
async function load(){if(busy||!allowed)return;busy=true;refresh.disabled=true;message.textContent="Ürünler yükleniyor…";products=[];render();try{products=await read("/api/proje-katalog");render();message.textContent=`${products.length} ürün yüklendi.`;}catch(error){message.textContent=error.message;}finally{busy=false;refresh.disabled=!allowed;}}
search.addEventListener("input",render);
refresh.addEventListener("click",load);
(async()=>{try{const user=await read("/api/me");allowed=["ADMIN","PROJE_UZMANI"].includes(user.rol);if(!allowed)throw Error("Ürün kataloğunu görme yetkiniz yok.");await load();}catch(error){message.textContent=error.message;}})();
