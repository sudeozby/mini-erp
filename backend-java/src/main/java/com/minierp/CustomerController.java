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
public class CustomerController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;

    public CustomerController(AuthController auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    // JSON alan adları veritabanı sütunlarıyla aynıdır; proje formu id ve firma_adi kullanır.
    public record Customer(int id, String firma_adi, String yetkili_kisi,
                           String telefon, String eposta, String sehir) {}

    public record CustomerInput(String firma_adi, String yetkili_kisi,
                                String telefon, String eposta, String sehir) {}

    @GetMapping("/api/musteriler")
    public List<Customer> list(HttpServletRequest request, HttpServletResponse response) {
        requireEditor(request, response);
        requireUtf8();
        return jdbc.query("""
            SELECT id, firma_adi, yetkili_kisi, telefon, eposta, sehir
            FROM public.musteriler ORDER BY id DESC
            """, (row, number) -> mapCustomer(row));
    }

    @PostMapping("/api/musteriler")
    @Transactional
    public ResponseEntity<Customer> create(@RequestBody CustomerInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireEditor(request, response);
        CustomerInput data = validated(input);
        requireUtf8();
        List<Customer> inserted = jdbc.query("""
            INSERT INTO public.musteriler (firma_adi, yetkili_kisi, telefon, eposta, sehir)
            VALUES (?, ?, ?, ?, ?)
            RETURNING id, firma_adi, yetkili_kisi, telefon, eposta, sehir
            """, (row, number) -> mapCustomer(row),
            data.firma_adi(), data.yetkili_kisi(), data.telefon(), data.eposta(), data.sehir());
        AuditLog.write(jdbc, actor, "musteriler", "EKLEME", "Müşteri #" + inserted.getFirst().id() + " (" + data.firma_adi() + ") oluşturuldu.");
        return ResponseEntity.status(HttpStatus.CREATED).body(inserted.getFirst());
    }

    @PutMapping("/api/musteriler/{id}")
    @Transactional
    public Customer update(@PathVariable int id, @RequestBody CustomerInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireEditor(request, response);
        requireId(id);
        CustomerInput data = validated(input);
        requireUtf8();
        List<Customer> updated = jdbc.query("""
            UPDATE public.musteriler
            SET firma_adi = ?, yetkili_kisi = ?, telefon = ?, eposta = ?, sehir = ?
            WHERE id = ?
            RETURNING id, firma_adi, yetkili_kisi, telefon, eposta, sehir
            """, (row, number) -> mapCustomer(row),
            data.firma_adi(), data.yetkili_kisi(), data.telefon(), data.eposta(), data.sehir(), id);
        if (updated.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Musteri bulunamadi.");
        }
        AuditLog.write(jdbc, actor, "musteriler", "GUNCELLEME", "Müşteri #" + id + " (" + data.firma_adi() + ") güncellendi.");
        return updated.getFirst();
    }

    @DeleteMapping("/api/musteriler/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,
            HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Musteri silme yetkiniz yok.");
        }
        requireId(id);
        requireUtf8();
        try {
            List<Integer> deleted = jdbc.query(
                "DELETE FROM public.musteriler WHERE id = ? RETURNING id",
                (row, number) -> row.getInt("id"), id);
            if (deleted.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Musteri bulunamadi.");
            }
        } catch (DataIntegrityViolationException exception) {
            // projeler.musteri_id yabancı anahtarı, kullanılan müşterinin silinmesini engeller.
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Bu musteri bir projede kullanildigi icin silinemez.");
        }
        AuditLog.write(jdbc, user, "musteriler", "SILME", "Müşteri #" + id + " silindi.");
        return ResponseEntity.noContent().build();
    }

    private AuthController.UserInfo requireEditor(
            HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol()) && !"PROJE_UZMANI".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Musteri islemi yetkiniz yok.");
        }
        return user;
    }

    // Sude'nin eski SQL_ASCII veritabanına yeni müşteri metni yazılmasını önler.
    private void requireUtf8() {
        String encoding = jdbc.queryForObject("SHOW server_encoding", String.class);
        if (!"UTF8".equals(encoding)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Musteri islemleri icin UTF8 veritabani gereklidir.");
        }
    }

    private static void requireId(int id) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Gecerli bir musteri numarasi gereklidir.");
        }
    }

    // Alan uzunlukları db/schema.sql içindeki musteriler tablosuyla uyumludur.
    private static CustomerInput validated(CustomerInput input) {
        if (input == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Musteri bilgileri gereklidir.");
        }
        String name = input.firma_adi() == null ? null : input.firma_adi().strip();
        if (name == null || name.isEmpty() || name.codePointCount(0, name.length()) > 150) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Firma adi zorunludur ve en fazla 150 karakter olabilir.");
        }
        String phone = optional(input.telefon(), 20, "Telefon");
        if (phone != null && (!phone.matches("[+0-9() .-]+") || !phone.matches(".*[0-9].*"))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Telefon alanına yalnızca numara ve telefon biçimlendirme işaretleri girilebilir.");
        }
        return new CustomerInput(name, optional(input.yetkili_kisi(), 100, "Yetkili kisi"),
            phone,
            optional(input.eposta(), 100, "E-posta"),
            optional(input.sehir(), 50, "Sehir"));
    }

    private static String optional(String value, int limit, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.strip();
        if (normalized.codePointCount(0, normalized.length()) > limit) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                label + " alani en fazla " + limit + " karakter olabilir.");
        }
        return normalized;
    }

    private static Customer mapCustomer(ResultSet row) throws SQLException {
        return new Customer(row.getInt("id"), row.getString("firma_adi"),
            row.getString("yetkili_kisi"), row.getString("telefon"),
            row.getString("eposta"), row.getString("sehir"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleAccessError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanina su anda ulasilamiyor."));
    }
}
