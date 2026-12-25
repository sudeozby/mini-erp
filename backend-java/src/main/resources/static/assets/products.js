const loading = document.querySelector("#page-loading");
const page = document.querySelector("#products-page");
const roleBadge = document.querySelector("#user-role");
const form = document.querySelector("#product-form");
const formTitle = document.querySelector("#product-form-title");
const saveButton = document.querySelector("#save-button");
const cancelButton = document.querySelector("#cancel-button");
const rows = document.querySelector("#product-rows");
const count = document.querySelector("#product-count");
const empty = document.querySelector("#product-empty");
const message = document.querySelector("#product-message");

let products = [];
let editingId = null;

// HTTP hatasinin sunucudan gelen aciklamasini gosterir; oturum bittiyse girise doner.
async function apiError(response) {
  if (response.status === 401) {
    window.location.replace("/login.html");
    return "Oturum süresi doldu. Tekrar giriş yapın.";
  }
  try {
    const body = await response.json();
    if (typeof body.detail === "string") return body.detail;
  } catch {
    // JSON olmayan yanitta genel hata mesaji kullanilir.
  }
  return "İşlem tamamlanamadı. Lütfen tekrar deneyin.";
}

function showMessage(text, isError = false) {
  message.textContent = text;
  message.classList.toggle("is-success", !isError);
}

function field(name) {
  return form.elements.namedItem(name);
}

function resetForm() {
  editingId = null;
  form.reset();
  formTitle.textContent = "Yeni ürün";
  saveButton.textContent = "Ürün ekle";
  cancelButton.hidden = true;
}

function editProduct(product) {
  window.dispatchEvent(new CustomEvent("workspace:edit"));
  editingId = product.id;
  field("urun_kodu").value = product.urun_kodu;
  field("urun_adi").value = product.urun_adi;
  field("kategori_id").value = product.kategori_id ?? "";
  field("tedarikci_id").value = product.tedarikci_id ?? "";
  field("birim_fiyat").value = product.birim_fiyat;
  field("kritik_esik").value = product.kritik_esik;
  formTitle.textContent = "Ürünü düzenle";
  saveButton.textContent = "Değişiklikleri kaydet";
  cancelButton.hidden = false;
  field("urun_kodu").focus();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function addCell(row, value) {
  const cell = document.createElement("td");
  // Sunucudan gelen urun adlari HTML olarak yorumlanmaz.
  cell.textContent = value ?? "—";
  row.append(cell);
  return cell;
}

const priceFormat = new Intl.NumberFormat("tr-TR", {
  style: "currency", currency: "TRY"
});

function renderProducts() {
  rows.replaceChildren();
  count.textContent = products.length + " ürün";
  empty.hidden = products.length !== 0;
  for (const product of products) {
    const row = document.createElement("tr");
    addCell(row, product.urun_kodu);
    addCell(row, product.urun_adi);
    addCell(row, product.kategori_adi);
    addCell(row, product.tedarikci_adi);
    addCell(row, priceFormat.format(product.birim_fiyat));
    const stock = addCell(row, product.mevcut_stok + " / " + product.kritik_esik);
    if (product.mevcut_stok < product.kritik_esik) {
      stock.classList.add("low-stock");
      stock.title = "Stok kritik eşik altında";
    }

    const actions = document.createElement("td");
    actions.className = "product-actions";
    const edit = document.createElement("button");
    edit.type = "button";
    edit.className = "text-button";
    edit.textContent = "Düzenle";
    edit.addEventListener("click", () => editProduct(product));
    const remove = document.createElement("button");
    remove.type = "button";
    remove.className = "text-button danger-button";
    remove.textContent = "Sil";
    remove.addEventListener("click", () => deleteProduct(product));
    actions.append(edit, remove);
    row.append(actions);
    rows.append(row);
  }
}

async function loadProducts() {
  const response = await fetch("/api/urunler", {
    credentials: "same-origin", cache: "no-store"
  });
  if (!response.ok) {
    showMessage(await apiError(response), true);
    return false;
  }
  products = await response.json();
  renderProducts();
  return true;
}

function fillSelect(select, options) {
  // Ilk bos secenek korunur; gercek kategori/tedarikci id'leri API'den gelir.
  select.replaceChildren(select.options[0]);
  for (const option of options) {
    const element = document.createElement("option");
    element.value = String(option.id);
    element.textContent = option.ad;
    select.append(element);
  }
}

async function loadOptions() {
  const response = await fetch("/api/urunler/secenekler", {
    credentials: "same-origin", cache: "no-store"
  });
  if (!response.ok) {
    showMessage(await apiError(response), true);
    return false;
  }
  const options = await response.json();
  fillSelect(field("kategori_id"), options.kategoriler);
  fillSelect(field("tedarikci_id"), options.tedarikciler);
  return true;
}

async function deleteProduct(product) {
  if (!window.confirm(product.urun_adi + " ürününü silmek istiyor musunuz?")) return;
  try {
    const response = await fetch("/api/urunler/" + product.id, {
      method: "DELETE", credentials: "same-origin"
    });
    if (!response.ok) {
      showMessage(await apiError(response), true);
      return;
    }
    if (editingId === product.id) resetForm();
    if (await loadProducts()) showMessage("Ürün silindi.");
  } catch {
    showMessage("Sunucuya ulaşılamıyor.", true);
  }
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (!form.reportValidity()) return;
  const category = field("kategori_id").value;
  const supplier = field("tedarikci_id").value;
  const input = {
    urun_kodu: field("urun_kodu").value.trim(),
    urun_adi: field("urun_adi").value.trim(),
    kategori_id: category ? Number(category) : null,
    tedarikci_id: supplier ? Number(supplier) : null,
    birim_fiyat: Number(field("birim_fiyat").value),
    kritik_esik: Number(field("kritik_esik").value)
  };
  // mevcut_stok gonderilmez; stok yalnizca sunucudaki ayri is akisiyla degisir.
  saveButton.disabled = true;
  try {
    const creating = editingId === null;
    const response = await fetch(creating ? "/api/urunler" : "/api/urunler/" + editingId, {
      method: creating ? "POST" : "PUT",
      headers: { "Content-Type": "application/json" },
      credentials: "same-origin",
      body: JSON.stringify(input)
    });
    if (!response.ok) {
      showMessage(await apiError(response), true);
      return;
    }
    resetForm();
    if (await loadProducts()) {
      window.workspaceList?.();
      showMessage(creating ? "Ürün eklendi." : "Ürün güncellendi.");
    }
  } catch {
    showMessage("Sunucuya ulaşılamıyor.", true);
  } finally {
    saveButton.disabled = false;
  }
});

cancelButton.addEventListener("click", resetForm);

async function start() {
  try {
    const response = await fetch("/api/me", {
      credentials: "same-origin", cache: "no-store"
    });
    if (response.status === 401) {
      window.location.replace("/login.html");
      return;
    }
    if (!response.ok) {
      loading.textContent = await apiError(response);
      return;
    }
    const user = await response.json();
    if (user.rol !== "ADMIN" && user.rol !== "DEPO_SORUMLUSU") {
      loading.textContent = "Ürün yönetimi yetkiniz yok.";
      return;
    }
    roleBadge.textContent = user.rol === "ADMIN" ? "Yönetici" : "Depo sorumlusu";
    loading.hidden = true;
    page.hidden = false;
    const optionsLoaded = await loadOptions();
    if (!optionsLoaded) {
      saveButton.disabled = true;
      return;
    }
    await loadProducts();
  } catch {
    if (page.hidden) {
      loading.textContent = "Sunucuya ulaşılamıyor. Sayfayı yeniden yükleyin.";
    } else {
      showMessage("Ürün bilgileri yüklenemedi. Sayfayı yeniden yükleyin.", true);
    }
  }
}

start();
