const panel = document.querySelector("#projects-panel");
const rows = document.querySelector("#projects-rows");
const message = document.querySelector("#projects-message");
const formMessage = document.querySelector("#project-form-message");
const refresh = document.querySelector("#projects-refresh");
const form = document.querySelector("#project-form");
const save = document.querySelector("#project-save");
let listing = false;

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
      for (const value of [project.referans_no, project.proje_adi, project.musteri_id,
          project.durum, Number(project.toplam_tutar ?? 0).toLocaleString("tr-TR", {minimumFractionDigits: 2, maximumFractionDigits: 2})]) {
        const cell = document.createElement("td");
        cell.textContent = value ?? "—";
        row.append(cell);
      }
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
}

refresh.addEventListener("click", loadProjects);
form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (save.disabled || !form.reportValidity()) return;
  const name = document.querySelector("#project-name").value.trim();
  const customer = Number(document.querySelector("#project-customer").value);
  if (!name || !Number.isSafeInteger(customer) || customer <= 0) {
    formMessage.textContent = "Proje adı ve geçerli müşteri numarası gereklidir.";
    return;
  }
  save.disabled = true;
  formMessage.textContent = "Kaydediliyor…";
  try {
    const project = await checked(await fetch("/api/projeler", {
      method: "POST", credentials: "same-origin",
      headers: {"Content-Type": "application/json"},
      body: JSON.stringify({proje_adi: name, musteri_id: customer})
    }));
    form.reset();
    formMessage.textContent = `Taslak oluşturuldu: ${project.referans_no}`;
    await loadProjects();
  } catch (error) {
    formMessage.textContent = error.message;
  } finally {
    save.disabled = false;
  }
});
