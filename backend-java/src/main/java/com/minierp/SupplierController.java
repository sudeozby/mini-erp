package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SupplierController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;

    public SupplierController(AuthController auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    public record Supplier(int id, String tedarikci_adi, String iletisim) {}
    public record SupplierInput(String tedarikci_adi, String iletisim) {}

    @GetMapping("/api/tedarikciler")
    public List<Supplier> list(HttpServletRequest request, HttpServletResponse response) {
        requireManager(request, response);
        requireUtf8();
        return jdbc.query("""
            SELECT id, tedarikci_adi, iletisim
            FROM public.tedarikciler ORDER BY tedarikci_adi, id
            """, SupplierController::mapSupplier);
    }

    @PostMapping("/api/tedarikciler")
    @Transactional
    public ResponseEntity<Supplier> create(@RequestBody SupplierInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        SupplierInput data = validatedInput(input);
        Supplier created = jdbc.queryForObject("""
            INSERT INTO public.tedarikciler (tedarikci_adi, iletisim)
            VALUES (?, ?) RETURNING id, tedarikci_adi, iletisim
            """, SupplierController::mapSupplier, data.tedarikci_adi(), data.iletisim());
        AuditLog.write(jdbc, actor, "tedarikciler", "EKLEME", "Tedarikçi #" + created.id() + " (" + created.tedarikci_adi() + ") oluşturuldu.");
        return ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store")
            .body(created);
    }

    @PutMapping("/api/tedarikciler/{id}")
    @Transactional
    public Supplier update(@PathVariable int id, @RequestBody SupplierInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        SupplierInput data = validatedInput(input);
        List<Supplier> updated = jdbc.query("""
            UPDATE public.tedarikciler
            SET tedarikci_adi = ?, iletisim = ?
            WHERE id = ? RETURNING id, tedarikci_adi, iletisim
            """, SupplierController::mapSupplier,
            data.tedarikci_adi(), data.iletisim(), id);
        if (updated.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tedarikçi bulunamadı.");
        }
        AuditLog.write(jdbc, actor, "tedarikciler", "GUNCELLEME", "Tedarikçi #" + id + " (" + updated.getFirst().tedarikci_adi() + ") güncellendi.");
        return updated.getFirst();
    }

    @DeleteMapping("/api/tedarikciler/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        // Kontrol ve silme aynı işlemde yapılır; yeni ürün bağlantısı araya giremez.
        List<Integer> supplier = jdbc.query(
            "SELECT id FROM public.tedarikciler WHERE id = ? FOR UPDATE",
            (row, index) -> row.getInt("id"), id);
        if (supplier.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tedarikçi bulunamadı.");
        }
        Integer linkedProducts = jdbc.queryForObject(
            "SELECT COUNT(*) FROM public.urunler WHERE tedarikci_id = ?", Integer.class, id);
        if (linkedProducts > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Bu tedarikçi ürünlerde kullanılıyor; önce ürünlerin tedarikçisini değiştirin.");
        }
        // Şema ON DELETE SET NULL dese de ürünün tedarikçi bilgisini sessizce silmeyiz.
        jdbc.update("DELETE FROM public.tedarikciler WHERE id = ?", id);
        AuditLog.write(jdbc, actor, "tedarikciler", "SILME", "Tedarikçi #" + id + " silindi.");
        return ResponseEntity.noContent().build();
    }

    private AuthController.UserInfo requireManager(HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol()) && !"DEPO_SORUMLUSU".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Tedarikçi yönetimi yetkiniz yok.");
        }
        return user;
    }

    private void requireUtf8() {
        String encoding = jdbc.queryForObject("SHOW server_encoding", String.class);
        if (!"UTF8".equals(encoding)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Tedarikçi işlemleri için UTF8 veritabanı gerekiyor.");
        }
    }

    private SupplierInput validatedInput(SupplierInput input) {
        String name = input == null || input.tedarikci_adi() == null
            ? "" : input.tedarikci_adi().strip();
        String contact = input == null || input.iletisim() == null
            ? null : input.iletisim().strip();
        if (contact != null && contact.isEmpty()) contact = null;
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 150
                || contact != null && contact.codePointCount(0, contact.length()) > 30) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Tedarikçi adı zorunludur ve en fazla 150, telefon en fazla 30 karakter olabilir.");
        }
        if (contact != null && (!contact.matches("[+0-9() .-]+") || !contact.matches(".*[0-9].*"))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Telefon alanına yalnızca numara ve telefon biçimlendirme işaretleri girilebilir.");
        }
        return new SupplierInput(name, contact);
    }

    private static Supplier mapSupplier(ResultSet row, int index) throws SQLException {
        return new Supplier(row.getInt("id"), row.getString("tedarikci_adi"),
            row.getString("iletisim"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleConstraintError(DataIntegrityViolationException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Tedarikçi adı zaten kullanılıyor veya bağlı kayıt var."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanına şu anda ulaşılamıyor."));
    }
}
