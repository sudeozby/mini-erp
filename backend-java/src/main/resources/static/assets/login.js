const form = document.querySelector("#login-form");
const usernameInput = document.querySelector("#username");
const passwordInput = document.querySelector("#password");
const submitButton = document.querySelector("#login-button");
const loading = document.querySelector("#session-loading");
const message = document.querySelector("#login-message");

function loginError(status) {
  switch (status) {
    case 401: return "Kullanıcı adı veya şifre hatalı.";
    case 403: return "Bu hesap şu anda pasif.";
    case 422: return "Kullanıcı adı ve şifre alanlarını kontrol edin.";
    case 503: return "Veritabanına şu anda ulaşılamıyor.";
    default: return "Giriş yapılamadı. Lütfen tekrar deneyin.";
  }
}

async function checkSession() {
  let alreadySignedIn = false;
  try {
    const response = await fetch("/api/me", {
      credentials: "same-origin",
      cache: "no-store"
    });
    if (response.ok) {
      alreadySignedIn = true;
      const info=await response.json();window.location.replace((info.kullanici||info).sifre_degistirmeli?"/hesabim.html":"/index.html");
      return;
    }
    if (response.status !== 401) {
      message.textContent = "Oturum kontrol edilemedi. Giriş yapmayı deneyin.";
    }
  } catch {
    message.textContent = "Sunucuya ulaşılamıyor. Java uygulamasının açık olduğunu kontrol edin.";
  } finally {
    if (!alreadySignedIn) {
      loading.hidden = true;
      form.hidden = false;
      usernameInput.focus();
    }
  }
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  message.textContent = "";
  const username = usernameInput.value.trim();
  const password = passwordInput.value;
  if (!username || !password) {
    message.textContent = "Kullanıcı adı ve şifre zorunludur.";
    return;
  }

  submitButton.disabled = true;
  submitButton.textContent = "Giriş yapılıyor…";
  try {
    const response = await fetch("/api/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      credentials: "same-origin",
      body: JSON.stringify({ kullanici_adi: username, sifre: password })
    });
    passwordInput.value = "";
    if (response.ok) {
      const info=await response.json();window.location.replace((info.kullanici||info).sifre_degistirmeli?"/hesabim.html":"/index.html");
      return;
    }
    message.textContent = loginError(response.status);
  } catch {
    passwordInput.value = "";
    message.textContent = "Sunucuya ulaşılamıyor. Java uygulamasının açık olduğunu kontrol edin.";
  } finally {
    submitButton.disabled = false;
    submitButton.textContent = "Giriş yap";
  }
});

if (new URLSearchParams(location.search).get("sifre") === "degisti") {
  message.textContent = "Şifreniz değişti. Yeni şifrenizle giriş yapabilirsiniz.";
}
checkSession();