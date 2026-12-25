package com.minierp;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AuthController {
    private final UserRepository users;
    private final PasswordVerifier passwords;
    private static final String DUMMY_HASH = "pbkdf2_sha256$600000$" + "0".repeat(32) + "$" + "0".repeat(64);

    public AuthController(UserRepository users, PasswordVerifier passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    public record LoginRequest(@JsonProperty("kullanici_adi") String username, String sifre) {
        @Override
        public String toString() { return "LoginRequest[sifre=GIZLI]"; }
    }

    // Yanit icin ayri sinif: sifre veya sifre ozeti icermez.
    public record UserInfo(int id, @JsonProperty("kullanici_adi") String username,
                           @JsonProperty("ad_soyad") String name, String rol, boolean sifre_degistirmeli) {
        public UserInfo(int id, String username, String name, String rol) { this(id, username, name, rol, false); }
    }
    public record LoginResponse(String mesaj, UserInfo kullanici) {}

    @PostMapping("/api/login")
    public LoginResponse login(@RequestBody LoginRequest data,
                               HttpServletRequest request, HttpServletResponse response) {
        if (data.username() == null || data.username().isEmpty() || data.username().length() > 50
                || data.sifre() == null || data.sifre().isEmpty() || data.sifre().length() > 256) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Kullanici adi ve sifre zorunludur; alan uzunluklarini kontrol edin.");
        }
        DatabaseUser user = users.findByUsername(data.username()).orElse(null);
        boolean valid = passwords.verify(data.sifre(), user == null ? DUMMY_HASH : user.sifreHash());
        if (user == null || !valid) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Kullanici adi veya sifre hatali.");
        }
        if (!user.aktifMi()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Hesabiniz pasife alinmis.");
        }

        // Basarili giriste eski oturum gecersiz kilinir, yeni oturum olusturulur.
        HttpSession previous = request.getSession(false);
        if (previous != null) {
            previous.invalidate();
        }
        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval(8 * 60 * 60);
        session.setAttribute("userId", user.id());
        session.setAttribute("credentialVersion", user.sifreHash());
        session.setAttribute("expiresAt", Instant.now().plusSeconds(8 * 60 * 60).getEpochSecond());
        response.setHeader("Cache-Control", "no-store");
        return new LoginResponse("Giris basarili.",
            new UserInfo(user.id(), user.kullaniciAdi(), user.adSoyad(), user.rol(), users.requiresPasswordChange(user.id())));
    }

    @GetMapping("/api/me")
    public UserInfo me(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lutfen giris yapin.");
        }
        Object id = session.getAttribute("userId");
        Object expiry = session.getAttribute("expiresAt");
        if (!(id instanceof Integer userId) || !(expiry instanceof Long expiresAt)
                || Instant.now().getEpochSecond() >= expiresAt) {
            closeSession(request, response);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Oturum gecersiz. Tekrar giris yapin.");
        }
        // Rol ve aktiflik her istekte veritabanindan okunur; cereze guvenilmez.
        DatabaseUser user = users.findById(userId).orElse(null);
        if (user == null || !user.aktifMi()) {
            closeSession(request, response);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Oturum gecersiz. Tekrar giris yapin.");
        }
        if (!java.util.Objects.equals(session.getAttribute("credentialVersion"), user.sifreHash())) {
            closeSession(request, response);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Şifreniz yenilendi. Tekrar giriş yapın.");
        }
        boolean change = users.requiresPasswordChange(user.id());
        if (change && !java.util.Set.of("/api/me", "/api/hesap/sifre").contains(request.getRequestURI())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Önce geçici şifrenizi değiştirin.");
        }
        return new UserInfo(user.id(), user.kullaniciAdi(), user.adSoyad(), user.rol(), change);
    }

    @PostMapping("/api/logout")
    public Map<String, String> logout(HttpServletRequest request, HttpServletResponse response) {
        closeSession(request, response);
        response.setHeader("Cache-Control", "no-store");
        return Map.of("mesaj", "Cikis yapildi.");
    }

    private void closeSession(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        // Max-Age=0 ayni isim ve yoldaki tarayici cerezini siler.
        response.addHeader(HttpHeaders.SET_COOKIE,
            ResponseCookie.from("MINI_ERP_SESSION", "").path("/")
                .httpOnly(true).sameSite("Strict").maxAge(Duration.ZERO).build().toString());
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleLoginError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanina su anda ulasilamiyor."));
    }
}
