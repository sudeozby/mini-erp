const test=require("node:test");
const assert=require("node:assert/strict");
const fs=require("node:fs");
const vm=require("node:vm");
const path=require("node:path");
const {pathToFileURL}=require("node:url");
const assets=path.resolve(__dirname,"../../main/resources/static/assets");
const tasksModule=import(pathToFileURL(path.join(assets,"dashboard-tasks.js")).href);

test("pending purchase is a task for both manager and warehouse, without price fields",async()=>{
 const {buildTasks}=await tasksModule;
 const purchases=[{id:3,urun_adi:"Ürün",talep_edilen_adet:11,mevcut_stok:9,durum:"BEKLIYOR"},{id:4,durum:"ONAYLANDI"},{id:5,durum:"IPTAL"}];
 for(const role of ["ADMIN","DEPO_SORUMLUSU"]){
  const result=buildTasks(role,{purchases});
  assert.equal(result.total,1);assert.equal(result.tasks.length,1);
  assert.equal(result.tasks[0].href,"/satin-alma.html?talep=3");
  assert.match(result.tasks[0].title,/11 adet/);
  assert.match(result.tasks[0].note,/Stok: 9/);
 }
});
test("warehouse requests only its allowed source; other roles receive no tasks",async()=>{
 const {sourcesForRole,buildTasks}=await tasksModule;
 assert.deepEqual(sourcesForRole("DEPO_SORUMLUSU"),[["purchases","/api/satin-alma-talepleri"]]);
 assert.equal(sourcesForRole("ADMIN").length,3);
 for(const role of ["PROJE_UZMANI","SAHA_EKIBI"]){
  assert.deepEqual(sourcesForRole(role),[]);
  assert.equal(buildTasks(role,{purchases:[{id:3,durum:"BEKLIYOR"}]}).total,0);
 }
 const warehouse=buildTasks("DEPO_SORUMLUSU",{passwordRequests:[{kullanici_id:9}],projects:[{id:7,durum:"TASLAK"}]});
 assert.equal(warehouse.tasks.length,0);
});
test("task count includes overflow and excludes already processed items",async()=>{
 const {buildTasks}=await tasksModule;
 const result=buildTasks("ADMIN",{
  passwordRequests:[{kullanici_id:2,ad_soyad:"Test",kullanici_adi:"test"}],
  projects:Array.from({length:7},(_,i)=>({id:i+1,proje_adi:"Proje",durum:"TASLAK"})),
  purchases:Array.from({length:8},(_,i)=>({id:i+1,urun_adi:"Ürün",talep_edilen_adet:1,mevcut_stok:0,durum:"BEKLIYOR"}))
 });
 assert.equal(result.total,16);assert.equal(result.moreProjects,2);assert.equal(result.morePurchases,3);
 assert.equal(result.tasks.length,11);
 assert.equal(result.tasks[1].href,"/satin-alma.html?talep=8");
});
test("a failed or empty source does not generate a phantom task",async()=>{
 const {buildTasks}=await tasksModule;
 assert.deepEqual(buildTasks("ADMIN",{}),{tasks:[],total:0,morePurchases:0,moreProjects:0});
});

async function passwordPage({mustChange=false,status=200,badJson=false}={}) {
 const elements=new Map(),calls=[],redirects=[];
 function node(selector){
  if(!elements.has(selector))elements.set(selector,{value:"",disabled:false,hidden:false,textContent:"",events:{},
   addEventListener(name,fn){this.events[name]=fn;},reportValidity(){return true;},
   querySelector(){return node("submit");},reset(){for(const [key,item] of elements)if(key.includes("password"))item.value="";}});
  return elements.get(selector);
 }
 const context={
  document:{querySelector:node},
  location:{replace:u=>redirects.push(u),assign:u=>redirects.push(u)},
  fetch:async(url,options={})=>{
   calls.push({url,options});
   if(url==="/api/me")return{ok:true,json:async()=>({sifre_degistirmeli:mustChange})};
   return{ok:status===200,status,json:async()=>{
    if(badJson)throw Error("JSON error");
    return status===200?{mesaj:"Şifreniz değişti."}:{detail:"Mevcut şifre hatalı."};
   }};
  }
 };
 vm.createContext(context);
 vm.runInContext(fs.readFileSync(path.join(assets,"passwords.js"),"utf8"),context);
 await new Promise(setImmediate);
 node("#current-password").value="OldPassword12";
 node("#new-password").value="NewPassword34";
 node("#repeat-password").value="NewPassword34";
 return{node,calls,redirects,submit:()=>node("#password-form").events.submit({preventDefault(){}})};
}
test("password mismatch is rejected before a write request",async()=>{
 const page=await passwordPage();page.node("#repeat-password").value="DifferentPassword";
 await page.submit();assert.equal(page.calls.filter(x=>x.options.method==="POST").length,0);
 assert.match(page.node("#password-message").textContent,/eşleşmiyor/);
});
test("successful mocked password change redirects to login and clears existing password",async()=>{
 const page=await passwordPage();await page.submit();
 const call=page.calls.find(x=>x.url==="/api/hesap/sifre");
 assert.equal(call.options.method,"POST");
 assert.deepEqual(Object.keys(JSON.parse(call.options.body)).sort(),["mevcut_sifre","tekrar","yeni_sifre"]);
 assert.deepEqual(page.redirects,["/login.html?sifre=degisti"]);
 assert.equal(page.node("#current-password").value,"");assert.equal(page.node("submit").disabled,false);
});
test("wrong current password keeps the form visible and does not redirect",async()=>{
 const page=await passwordPage({status:403});await page.submit();
 assert.match(page.node("#password-message").textContent,/Mevcut şifre hatalı/);
 assert.deepEqual(page.redirects,[]);assert.equal(page.node("#current-password").value,"");
});
test("mandatory change hides reset request and explains the temporary password",async()=>{
 const page=await passwordPage({mustChange:true});
 assert.equal(page.node("#password-request-panel").hidden,true);
 assert.match(page.node("#password-notice").textContent,/Geçici şifre/);
});
test("non-JSON server failure is shown as a friendly error",async()=>{
 const page=await passwordPage({status:503,badJson:true});await page.submit();
 assert.match(page.node("#password-message").textContent,/İşlem tamamlanamadı/);
 assert.deepEqual(page.redirects,[]);
});
test("browser validation prevents incomplete password form submission",async()=>{
 const page=await passwordPage();page.node("#password-form").reportValidity=()=>false;
 await page.submit();assert.equal(page.calls.filter(x=>x.options.method==="POST").length,0);
});
