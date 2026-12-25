const projectStates={TASLAK:"Onay bekleyen (taslak)",ONAYLANDI:"Onaylandı",TAMAMLANDI:"Tamamlandı",IPTAL:"İptal"};
const panel = document.querySelector("#projects-panel");
const rows = document.querySelector("#projects-rows");
const message = document.querySelector("#projects-message");
const formMessage = document.querySelector("#project-form-message");
const refresh = document.querySelector("#projects-refresh");
const form = document.querySelector("#project-form");
const save = document.querySelector("#project-save");
const cancel = document.querySelector("#project-cancel");
const formHeading = document.querySelector("#project-form-heading");
const customerSelect = document.querySelector("#project-customer");
const customerRefresh = document.querySelector("#customers-refresh");
const customerMessage = document.querySelector("#project-customer-message");
let customersReady = false;
async function loadCustomers() {
  const selected = customerSelect.value;
  customersReady = false;
  customerSelect.disabled = true;
  customerRefresh.disabled = true;
  customerMessage.textContent = "Müşteriler yükleniyor…";
  try {
    const customers = await checked(await fetch("/api/musteriler", {credentials: "same-origin", cache: "no-store"}));
    customerSelect.replaceChildren();
    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = "Müşteri seçin";
    customerSelect.append(placeholder);
    for (const customer of customers) {
      const option = document.createElement("option");
      option.value = String(customer.id);
      option.textContent = customer.firma_adi;
      customerSelect.append(option);
    }
    customerSelect.value = selected;
    customersReady = customers.length > 0;
    customerSelect.disabled = !customersReady;
    customerMessage.textContent = customersReady ? "" : "Önce Müşteriler bölümünden müşteri ekleyin.";
  } catch (error) { customerMessage.textContent = error.message; }
  finally { customerRefresh.disabled = false; }
}
customerRefresh.addEventListener("click", loadCustomers);
let editingId = null;
let listing = false;

function resetEditor() {
  editingId = null;
  form.reset();
  formHeading.textContent = "Yeni taslak proje";
  save.textContent = "Taslak oluştur";
  cancel.hidden = true;
}

cancel.addEventListener("click", () => {
  if (save.disabled) return;
  resetEditor();
  formMessage.textContent = "Düzenlemeden vazgeçildi; kayıt değiştirilmedi.";
});

async function checked(response) {
  if (response.status === 401) {
    window.location.replace("/login.html");
    throw new Error("Oturumunuz kapandı. Tekrar giriş yapın.");
  }
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    throw new Error(data.detail || "İşlem tamamlanamadı. Lütfen tekrar deneyin.");
  }
  return response.json();
}

async function loadProjects() {
  if (listing) return;
  listing = true;
  refresh.disabled = true;
  message.textContent = "Projeler yükleniyor…";
  rows.replaceChildren();
  try {
    const projects = await checked(await fetch("/api/projeler", {
      credentials: "same-origin", cache: "no-store"
    }));
    for (const project of projects) {
      const row = document.createElement("tr");
      row.dataset.projectStatus=project.durum;
      for (const value of [project.referans_no, project.proje_adi, project.musteri_id,
          (projectStates[project.durum]||project.durum), Number(project.toplam_tutar ?? 0).toLocaleString("tr-TR", {minimumFractionDigits: 2, maximumFractionDigits: 2})]) {
        const cell = document.createElement("td");
        cell.textContent = value ?? "—";
        if(row.cells.length===3){const badge=document.createElement("span");badge.className="status-badge "+(project.durum==="TASLAK"?"warning":project.durum==="IPTAL"?"danger":"success");badge.textContent=value;cell.replaceChildren(badge);}
        row.append(cell);
      }
      const actions = document.createElement("td");
      const detail=document.createElement("a");detail.className="text-button";detail.href="/proje-islemleri.html?proje="+project.id;detail.textContent="Proje detayı";actions.append(detail);
      if (project.durum === "TASLAK") {
        const edit = document.createElement("button");
        edit.type = "button";
        edit.className = "text-button";
        edit.textContent = "Düzenle";
        edit.addEventListener("click", () => {
          if (save.disabled) return;
          editingId = project.id;
          document.querySelector("#project-name").value = project.proje_adi;
          document.querySelector("#project-customer").value = project.musteri_id ?? "";
          formHeading.textContent = `Taslağı düzenle: ${project.referans_no}`;
          save.textContent = "Değişiklikleri kaydet";
          cancel.hidden = false;
          formMessage.textContent = "Yalnızca proje adı ve müşteri değiştirilebilir.";
          window.dispatchEvent(new CustomEvent("workspace:edit"));
          form.scrollIntoView({behavior: "smooth", block: "center"});
        });
        actions.append(edit);
        const remove = document.createElement("button");
        remove.type = "button";
        remove.className = "text-button danger-button";
        remove.textContent = "Boş taslağı sil";
        remove.addEventListener("click", async () => {
          if (save.disabled || !window.confirm(`${project.referans_no} taslağı silinsin mi? Yalnızca ürün içermiyorsa silinebilir.`)) return;
          remove.disabled = true;
          try {
            const response = await fetch(`/api/projeler/${project.id}`, {method: "DELETE", credentials: "same-origin"});
            if (response.status !== 204) await checked(response);
            if (editingId === project.id) resetEditor();
            formMessage.textContent = "Boş taslak silindi.";
            await loadProjects();
          } catch (error) { formMessage.textContent = error.message; }
          finally { remove.disabled = false; }
        });
        actions.append(remove);
      } else {
        const closed = document.createElement("span");
        closed.className = "muted"; closed.textContent = " Düzenlenemez"; actions.append(closed);
      }
      row.append(actions);
      rows.append(row);
    }
    message.textContent = projects.length ? `${projects.length} proje listelendi.` : "Henüz proje bulunmuyor.";
  } catch (error) {
    message.textContent = error.message;
  } finally {
    listing = false;
    refresh.disabled = false;
  }
}

export function openProjects(user) {
  if (!["ADMIN", "PROJE_UZMANI"].includes(user.rol)) return;
  panel.hidden = false;
  document.querySelector("#projects-scope").textContent = user.rol === "ADMIN"
    ? "Tüm projeleri görüyorsunuz." : "Yalnızca kendi projelerinizi görüyorsunuz.";
  panel.scrollIntoView({behavior: "smooth", block: "start"});
  loadProjects();
  loadCustomers();
}

refresh.addEventListener("click", loadProjects);
form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (save.disabled || !form.reportValidity()) return;
  if (!customersReady) { formMessage.textContent = "Önce müşteri listesini yükleyin."; return; }
  const name = document.querySelector("#project-name").value.trim();
  const customer = Number(document.querySelector("#project-customer").value);
  if (!name || !Number.isSafeInteger(customer) || customer <= 0) {
    formMessage.textContent = "Proje adı ve geçerli müşteri numarası gereklidir.";
    return;
  }
  const targetId = editingId;
  save.disabled = true;
  cancel.disabled = true;
  formMessage.textContent = "Kaydediliyor…";
  try {
    const project = await checked(await fetch(targetId === null ? "/api/projeler" : `/api/projeler/${targetId}`, {
      method: targetId === null ? "POST" : "PUT", credentials: "same-origin",
      headers: {"Content-Type": "application/json"},
      body: JSON.stringify({proje_adi: name, musteri_id: customer})
    }));
    resetEditor();
    formMessage.textContent = targetId === null
      ? `Taslak oluşturuldu: ${project.referans_no}` : `Taslak güncellendi: ${project.referans_no}`;
    await loadProjects();
    window.workspaceList?.();
  } catch (error) {
    formMessage.textContent = error.message;
  } finally {
    save.disabled = false;
    cancel.disabled = false;
  }
});

document.querySelector("#project-status").addEventListener("change",()=>window.dispatchEvent(new Event("workspace:view")));
