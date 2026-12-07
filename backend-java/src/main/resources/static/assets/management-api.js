export async function api(path,method="GET",data) {
 const res=await fetch(path,{method,credentials:"same-origin",cache:"no-store",headers:{"Content-Type":"application/json"},body:data===undefined?undefined:JSON.stringify(data)});
 if(res.status===401){location.replace("/login.html");throw Error("Tekrar giriş yapın.");}
 if(!res.ok){const error=await res.json().catch(()=>({}));throw Error(error.detail||"İşlem tamamlanamadı.");}
 return res.status===204?null:res.json();
}
export function cell(row,value){const td=document.createElement("td");td.textContent=value??"—";row.append(td);return td;}
export function action(parent,label,callback){const b=document.createElement("button");b.type="button";b.className="text-button";b.textContent=label;b.addEventListener("click",callback);parent.append(b);return b;}
export function showError(error){document.getElementById("management-message").textContent=error.message||"İşlem tamamlanamadı.";}
