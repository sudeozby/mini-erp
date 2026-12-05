import { openProjects } from "/assets/projects.js";
const loading = document.querySelector("#page-loading");
const dashboard = document.querySelector("#dashboard");
const welcomeHeading = document.querySelector("#welcome-heading");
const userRole = document.querySelector("#user-role");
const moduleList = document.querySelector("#module-list");
const logoutButton = document.querySelector("#logout-button");
const message = document.querySelector("#dashboard-message");

const menus = {
  ADMIN: {
    title: "Yönetici",
    modules: ["Projeler", "Müşteriler", "Ürünler", "Satın Alma", "Kullanıcılar", "Sistem Logları"]
  },
  PROJE_UZMANI: {
    title: "Proje uzmanı",
    modules: ["Projeler", "Müşteriler", "Ürün Kataloğu", "Fiyatlı Teklif"]
  },
  DEPO_SORUMLUSU: {
    title: "Depo sorumlusu",
    modules: ["Ürünler", "Kategoriler", "Tedarikçiler", "Satın Alma"]
  },
  SAHA_EKIBI: {
    title: "Saha ekibi",
    modules: ["Onaylı Projeler", "Fiyatsız Malzeme Listesi", "Kurulum"]
  }
};

function showMenu(user) {
  const menu = menus[user.rol];
  if (!menu) {
    loading.textContent = "Bu hesabın rolü tanınmadı. Yöneticiyle görüşün.";
    return;
  }
  welcomeHeading.textContent = "Merhaba, " + user.ad_soyad;
  userRole.textContent = menu.title;
  for (const title of menu.modules) {
    const card = document.createElement("article");
    card.className = "module-card";
    if (title === "Projeler") {
      const open = document.createElement("button");
      open.type = "button";
      open.className = "text-button";
      open.textContent = "Projeleri aç";
      open.addEventListener("click", () => openProjects(user));
      card.append(open);
    } else {
      card.setAttribute("aria-disabled", "true");
    }
    const heading = document.createElement("h3");
    heading.textContent = title;
    const detail = document.createElement("p");
    detail.textContent = title === "Projeler" ? "Projelerinizi listeleyin ve yeni taslak oluşturun." : "Bu modül hazırlanıyor.";
    if (title === "Müşteriler") {
      card.removeAttribute("aria-disabled");
      const link = document.createElement("a");
      link.href = "/musteriler.html";
      link.textContent = title;
      heading.replaceChildren(link);
      detail.textContent = "Firma kayıtlarını yönetin.";
    }
    if (["Onaylı Projeler", "Fiyatsız Malzeme Listesi", "Kurulum", "Fiyatlı Teklif"].includes(title)) {
      card.removeAttribute("aria-disabled");
      const link = document.createElement("a"); link.href="/proje-islemleri.html"; link.textContent=title;
      heading.replaceChildren(link); detail.textContent="Proje işlemlerini açın.";
    }
    if (title === "Projeler") {
      const link=document.createElement("a"); link.href="/proje-islemleri.html"; link.textContent="Ürünler, durum ve çıktılar"; card.append(link);
    }
    card.append(heading, detail);
    moduleList.append(card);
  }
  loading.hidden = true;
  dashboard.hidden = false;
}

async function loadSession() {
  try {
    const response = await fetch("/api/me", {
      credentials: "same-origin",
      cache: "no-store"
    });
    if (response.status === 401) {
      window.location.replace("/login.html");
      return;
    }
    if (!response.ok) {
      loading.textContent = "Oturum kontrol edilemedi. Sayfayı yeniden yükleyin.";
      return;
    }
    showMenu(await response.json());
  } catch {
    loading.textContent = "Sunucuya ulaşılamıyor. Sayfayı yeniden yükleyin.";
  }
}

logoutButton.addEventListener("click", async () => {
  message.textContent = "";
  logoutButton.disabled = true;
  try {
    const response = await fetch("/api/logout", {
      method: "POST",
      credentials: "same-origin"
    });
    if (response.ok || response.status === 401) {
      window.location.replace("/login.html");
      return;
    }
    message.textContent = "Çıkış yapılamadı. Lütfen tekrar deneyin.";
  } catch {
    message.textContent = "Sunucuya ulaşılamıyor. Lütfen tekrar deneyin.";
  } finally {
    logoutButton.disabled = false;
  }
});

loadSession();