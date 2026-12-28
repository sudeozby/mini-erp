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
public class CategoryController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;

    public CategoryController(AuthController auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    public record Category(int id, String kategori_adi) {}
    public record CategoryInput(String kategori_adi) {}

    @GetMapping("/api/kategoriler")
    public List<Category> list(HttpServletRequest request, HttpServletResponse response) {
        requireManager(request, response);
        requireUtf8();
        return jdbc.query("""
            SELECT id, kategori_adi FROM public.kategoriler ORDER BY kategori_adi, id
            """, CategoryController::mapCategory);
    }

    @PostMapping("/api/kategoriler")
    @Transactional
    public ResponseEntity<Category> create(@RequestBody CategoryInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        String name = validatedName(input);
        // RETURNING eklenen satırı döndürür; ikinci bir SELECT gerekmez.
        Category created = jdbc.queryForObject("""
            INSERT INTO public.kategoriler (kategori_adi)
            VALUES (?) RETURNING id, kategori_adi
            """, CategoryController::mapCategory, name);
        AuditLog.write(jdbc, actor, "kategoriler", "EKLEME", "Kategori #" + created.id() + " (" + created.kategori_adi() + ") oluşturuldu.");
        return ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store")
            .body(created);
    }

    @PutMapping("/api/kategoriler/{id}")
    @Transactional
    public Category update(@PathVariable int id, @RequestBody CategoryInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        String name = validatedName(input);
        List<Category> updated = jdbc.query("""
            UPDATE public.kategoriler SET kategori_adi = ?
            WHERE id = ? RETURNING id, kategori_adi
            """, CategoryController::mapCategory, name, id);
        if (updated.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Kategori bulunamadı.");
        }
        AuditLog.write(jdbc, actor, "kategoriler", "GUNCELLEME", "Kategori #" + id + " (" + updated.getFirst().kategori_adi() + ") güncellendi.");
        return updated.getFirst();
    }

    @DeleteMapping("/api/kategoriler/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        // Kilit, ilişki kontrolü ile silme arasına yeni bir ürün eklenmesini engeller.
        List<Integer> category = jdbc.query(
            "SELECT id FROM public.kategoriler WHERE id = ? FOR UPDATE",
            (row, index) -> row.getInt("id"), id);
        if (category.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Kategori bulunamadı.");
        }
        Integer linkedProducts = jdbc.queryForObject(
            "SELECT COUNT(*) FROM public.urunler WHERE kategori_id = ?", Integer.class, id);
        if (linkedProducts > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Bu kategori ürünlerde kullanılıyor; önce ürünlerin kategorisini değiştirin.");
        }
        // Şemada ON DELETE SET NULL var; ürün sınıflandırmasını sessizce kaldırmıyoruz.
        jdbc.update("DELETE FROM public.kategoriler WHERE id = ?", id);
        AuditLog.write(jdbc, actor, "kategoriler", "SILME", "Kategori #" + id + " silindi.");
        return ResponseEntity.noContent().build();
    }

    private AuthController.UserInfo requireManager(HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol()) && !"DEPO_SORUMLUSU".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Kategori yönetimi yetkiniz yok.");
        }
        return user;
    }

    private void requireUtf8() {
        String encoding = jdbc.queryForObject("SHOW server_encoding", String.class);
        if (!"UTF8".equals(encoding)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Kategori işlemleri için UTF8 veritabanı gerekiyor.");
        }
    }

    private String validatedName(CategoryInput input) {
        String name = input == null || input.kategori_adi() == null
            ? "" : input.kategori_adi().strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 100) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Kategori adı zorunludur ve en fazla 100 karakter olabilir.");
        }
        return name;
    }

    private static Category mapCategory(ResultSet row, int index) throws SQLException {
        return new Category(row.getInt("id"), row.getString("kategori_adi"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleConstraintError(DataIntegrityViolationException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Kategori adı zaten kullanılıyor veya kategoriye bağlı kayıt var."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanına şu anda ulaşılamıyor."));
    }
}
