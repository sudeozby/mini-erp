const loading = document.querySelector("#page-loading");
const page = document.querySelector("#master-page");
const roleBadge = document.querySelector("#user-role");

async function apiError(response) {
  if (response.status === 401) {
    window.location.replace("/login.html");
    return "Oturum süresi doldu. Tekrar giriş yapın.";
  }
  try {
    const body = await response.json();
    if (typeof body.detail === "string") return body.detail;
  } catch {
    // JSON olmayan yanıtlar için ortak mesaj kullanılır.
  }
  return "İşlem tamamlanamadı. Lütfen tekrar deneyin.";
}

function addCell(row, value) {
  const cell = document.createElement("td");
  // Veritabanından gelen firma ve kategori adları HTML olarak yorumlanmaz.
  cell.textContent = value ?? "—";
  row.append(cell);
}

// İki tablo aynı CRUD akışını kullanır; alan ve API adresleri yapılandırmadan gelir.
function setupSection(config) {
  const section = document.querySelector(config.section);
  const form = document.querySelector(config.form);
  const rows = document.querySelector(config.rows);
  const title = document.querySelector(config.title);
  const saveButton = document.querySelector(config.save);
  const cancelButton = document.querySelector(config.cancel);
  const message = document.querySelector(config.message);
  const count = document.querySelector(config.count);
  const empty = document.querySelector(config.empty);
  let items = [];
  let editingId = null;

  function field(name) {
    return form.elements.namedItem(name);
  }

  function showMessage(text, isError = false) {
    message.textContent = text;
    message.classList.toggle("is-success", !isError);
  }

  function resetForm() {
    editingId = null;
    form.reset();
    title.textContent = config.titleText;
    saveButton.textContent = config.addText;
    cancelButton.hidden = true;
  }

  function editItem(item) {
    editingId = item.id;
    field(config.nameField).value = item[config.nameField];
    if (config.contactField) {
      field(config.contactField).value = item[config.contactField] ?? "";
    }
    title.textContent = config.editText;
    saveButton.textContent = "Değişiklikleri kaydet";
    cancelButton.hidden = false;
    section.scrollIntoView({ behavior: "smooth", block: "start" });
    field(config.nameField).focus();
  }

  function render() {
    rows.replaceChildren();
    count.textContent = items.length + " kayıt";
    empty.hidden = items.length !== 0;
    for (const item of items) {
      const row = document.createElement("tr");
      addCell(row, item[config.nameField]);
      if (config.contactField) addCell(row, item[config.contactField]);
      const actions = document.createElement("td");
      actions.className = "master-actions";
      const edit = document.createElement("button");
      edit.type = "button";
      edit.className = "text-button";
      edit.textContent = "Düzenle";
      edit.addEventListener("click", () => editItem(item));
      const remove = document.createElement("button");
      remove.type = "button";
      remove.className = "text-button danger-button";
      remove.textContent = "Sil";
      remove.addEventListener("click", () => deleteItem(item));
      actions.append(edit, remove);
      row.append(actions);
      rows.append(row);
    }
  }

  async function load() {
    try {
      const response = await fetch(config.endpoint, {
        credentials: "same-origin", cache: "no-store"
      });
      if (!response.ok) {
        showMessage(await apiError(response), true);
        return false;
      }
      items = await response.json();
      render();
      return true;
    } catch {
      showMessage("Sunucuya ulaşılamıyor. Sayfayı yeniden yükleyin.", true);
      return false;
    }
  }

  async function deleteItem(item) {
    if (!window.confirm(item[config.nameField] + " kaydını silmek istiyor musunuz?")) return;
    try {
      const response = await fetch(config.endpoint + "/" + item.id, {
        method: "DELETE", credentials: "same-origin"
      });
      if (!response.ok) {
        showMessage(await apiError(response), true);
        return;
      }
      if (editingId === item.id) resetForm();
      if (await load()) showMessage(config.singular + " silindi.");
    } catch {
      showMessage("Sunucuya ulaşılamıyor.", true);
    }
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) return;
    const data = { [config.nameField]: field(config.nameField).value.trim() };
    if (config.contactField) {
      data[config.contactField] = field(config.contactField).value.trim() || null;
    }
    const creating = editingId === null;
    saveButton.disabled = true;
    try {
      const response = await fetch(creating ? config.endpoint : config.endpoint + "/" + editingId, {
        method: creating ? "POST" : "PUT",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify(data)
      });
      if (!response.ok) {
        showMessage(await apiError(response), true);
        return;
      }
      resetForm();
      if (await load()) {
        showMessage(config.singular + (creating ? " eklendi." : " güncellendi."));
      }
    } catch {
      showMessage("Sunucuya ulaşılamıyor.", true);
    } finally {
      saveButton.disabled = false;
    }
  });

  cancelButton.addEventListener("click", resetForm);
  return { load };
}

const categories = setupSection({
  section: "#kategoriler", form: "#category-form", rows: "#category-rows",
  title: "#category-title", save: "#category-save", cancel: "#category-cancel",
  message: "#category-message", count: "#category-count", empty: "#category-empty",
  endpoint: "/api/kategoriler", nameField: "kategori_adi",
  titleText: "Kategoriler", addText: "Kategori ekle", editText: "Kategoriyi düzenle",
  singular: "Kategori"
});

const suppliers = setupSection({
  section: "#tedarikciler", form: "#supplier-form", rows: "#supplier-rows",
  title: "#supplier-title", save: "#supplier-save", cancel: "#supplier-cancel",
  message: "#supplier-message", count: "#supplier-count", empty: "#supplier-empty",
  endpoint: "/api/tedarikciler", nameField: "tedarikci_adi", contactField: "iletisim",
  titleText: "Tedarikçiler", addText: "Tedarikçi ekle", editText: "Tedarikçiyi düzenle",
  singular: "Tedarikçi"
});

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
      loading.textContent = "Ürün tanımlarını yönetme yetkiniz yok.";
      return;
    }
    roleBadge.textContent = user.rol === "ADMIN" ? "Yönetici" : "Depo sorumlusu";
    loading.hidden = true;
    page.hidden = false;
    await Promise.all([categories.load(), suppliers.load()]);
    if (window.location.hash === "#kategoriler" || window.location.hash === "#tedarikciler") {
      document.querySelector(window.location.hash).scrollIntoView({ block: "start" });
    }
  } catch {
    loading.textContent = "Oturum kontrol edilemedi. Sayfayı yeniden yükleyin.";
  }
}

start();
