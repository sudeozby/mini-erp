const loading = document.querySelector("#page-loading");
const page = document.querySelector("#customers-page");
const form = document.querySelector("#customer-form");
const rows = document.querySelector("#customer-rows");
const message = document.querySelector("#customer-message");
const title = document.querySelector("#customer-form-title");
const saveButton = document.querySelector("#save-button");
const cancelButton = document.querySelector("#cancel-button");

let customers = [];
let editingId = null;
let role = null;

// API hata yanıtını kullanıcı mesajına çevirir; oturum bittiyse girişe döner.
async function apiError(response) {
  if (response.status === 401) {
    window.location.replace("/login.html");
    return "Oturum süresi doldu.";
  }
  try {
    const body = await response.json();
    if (body.detail) return body.detail;
  } catch {
    // Sunucunun JSON dönmediği durumlarda genel mesaj kullanılır.
  }
  return "İşlem tamamlanamadı. Lütfen tekrar deneyin.";
}

function showMessage(text, error = false) {
  message.textContent = text;
  message.classList.toggle("is-success", !error);
}

function resetForm() {
  editingId = null;
  form.reset();
  title.textContent = "Yeni müşteri";
  saveButton.textContent = "Müşteri ekle";
  cancelButton.hidden = true;
}

function addCell(row, value) {
  const cell = document.createElement("td");
  cell.textContent = value ?? "—";
  row.append(cell);
}

function editCustomer(customer) {
  window.dispatchEvent(new CustomEvent("workspace:edit"));
  editingId = customer.id;
  for (const field of ["firma_adi", "yetkili_kisi", "telefon", "eposta", "sehir"]) {
    form.elements.namedItem(field).value = customer[field] ?? "";
  }
  title.textContent = "Müşteriyi düzenle";
  saveButton.textContent = "Değişiklikleri kaydet";
  cancelButton.hidden = false;
  form.elements.namedItem("firma_adi").focus();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

async function deleteCustomer(customer) {
  if (!window.confirm(customer.firma_adi + " kaydını silmek istiyor musunuz?")) return;
  try {
    const response = await fetch("/api/musteriler/" + customer.id, {
      method: "DELETE",
      credentials: "same-origin"
    });
    if (!response.ok) {
      showMessage(await apiError(response), true);
      return;
    }
    if (editingId === customer.id) resetForm();
    if (await loadCustomers()) showMessage("Müşteri silindi.");
  } catch {
    showMessage("Sunucuya ulaşılamıyor.", true);
  }
}

// Veriyi HTML olarak birleştirmek yerine textContent ile güvenli biçimde yerleştirir.
function renderCustomers() {
  rows.replaceChildren();
  if (customers.length === 0) {
    const row = document.createElement("tr");
    const cell = document.createElement("td");
    cell.colSpan = 6;
    cell.textContent = "Henüz müşteri kaydı yok.";
    row.append(cell);
    rows.append(row);
    return;
  }
  for (const customer of customers) {
    const row = document.createElement("tr");
    for (const field of ["firma_adi", "yetkili_kisi", "telefon", "eposta", "sehir"]) {
      addCell(row, customer[field]);
    }
    const actions = document.createElement("td");
    actions.className = "customer-actions";
    const edit = document.createElement("button");
    edit.type = "button";
    edit.className = "text-button";
    edit.textContent = "Düzenle";
    edit.addEventListener("click", () => editCustomer(customer));
    actions.append(edit);
    if (role === "ADMIN") {
      const remove = document.createElement("button");
      remove.type = "button";
      remove.className = "text-button danger-button";
      remove.textContent = "Sil";
      remove.addEventListener("click", () => deleteCustomer(customer));
      actions.append(remove);
    }
    row.append(actions);
    rows.append(row);
  }
}

// Listeyi her işlemden sonra sunucudan yeniden alır; PostgreSQL verisi ekrana yansır.
async function loadCustomers() {
  const response = await fetch("/api/musteriler", {
    credentials: "same-origin",
    cache: "no-store"
  });
  if (!response.ok) {
    showMessage(await apiError(response), true);
    return false;
  }
  customers = await response.json();
  renderCustomers();
  return true;
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const data = Object.fromEntries(new FormData(form));
  saveButton.disabled = true;
  try {
    const response = await fetch(editingId === null
      ? "/api/musteriler" : "/api/musteriler/" + editingId, {
      method: editingId === null ? "POST" : "PUT",
      headers: { "Content-Type": "application/json" },
      credentials: "same-origin",
      body: JSON.stringify(data)
    });
    if (!response.ok) {
      showMessage(await apiError(response), true);
      return;
    }
    const saved = editingId === null ? "Müşteri eklendi." : "Müşteri güncellendi.";
    resetForm();
    if (await loadCustomers()) { showMessage(saved); window.workspaceList?.(); }
  } catch {
    showMessage("Sunucuya ulaşılamıyor.", true);
  } finally {
    saveButton.disabled = false;
  }
});

cancelButton.addEventListener("click", resetForm);

// Ekran rolü kontrol eder; asıl işlem yetkileri ayrıca Java API'sinde uygulanır.
async function start() {
  try {
    const response = await fetch("/api/me", {
      credentials: "same-origin",
      cache: "no-store"
    });
    if (response.status === 401) {
      window.location.replace("/login.html");
      return;
    }
    if (!response.ok) throw new Error("Oturum kontrol edilemedi.");
    const user = await response.json();
    role = user.rol;
    if (role !== "ADMIN" && role !== "PROJE_UZMANI") {
      loading.textContent = "Müşteri yönetimi yetkiniz yok.";
      return;
    }
    loading.hidden = true;
    page.hidden = false;
    await loadCustomers();
  } catch {
    if (page.hidden) {
      loading.textContent = "Sunucuya ulaşılamıyor. Sayfayı yeniden yükleyin.";
    } else {
      showMessage("Müşteri listesi yüklenemedi. Sayfayı yeniden yükleyin.", true);
    }
  }
}

start();
