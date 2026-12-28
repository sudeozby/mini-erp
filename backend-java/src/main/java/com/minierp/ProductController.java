package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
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
public class ProductController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;

    public ProductController(AuthController auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    public record Product(int id, String urun_kodu, String urun_adi,
        Integer kategori_id, String kategori_adi, Integer tedarikci_id, String tedarikci_adi,
        BigDecimal birim_fiyat, int mevcut_stok, int kritik_esik) {}

    // Stok bu istekte yer almaz: stok hareketi ayri bir is akisi olmalidir.
    public record ProductInput(String urun_kodu, String urun_adi,
        Integer kategori_id, Integer tedarikci_id, BigDecimal birim_fiyat,
        Integer kritik_esik) {}

    public record Option(int id, String ad) {}
    public record Options(List<Option> kategoriler, List<Option> tedarikciler) {}

    private static final String PRODUCT_SELECT = """
        SELECT u.id, u.urun_kodu, u.urun_adi, u.kategori_id, k.kategori_adi,
               u.tedarikci_id, t.tedarikci_adi, u.birim_fiyat,
               u.mevcut_stok, u.kritik_esik
        FROM public.urunler u
        LEFT JOIN public.kategoriler k ON k.id = u.kategori_id
        LEFT JOIN public.tedarikciler t ON t.id = u.tedarikci_id
        """;

    @GetMapping("/api/urunler")
    public List<Product> list(HttpServletRequest request, HttpServletResponse response) {
        requireManager(request, response);
        requireUtf8();
        return jdbc.query(PRODUCT_SELECT + " ORDER BY u.id DESC", ProductController::mapProduct);
    }

    @GetMapping("/api/urunler/secenekler")
    public Options options(HttpServletRequest request, HttpServletResponse response) {
        requireManager(request, response);
        requireUtf8();
        // Formdaki secim kutulari yabanci anahtarlarin gercek id'lerini kullanir.
        List<Option> categories = jdbc.query("""
            SELECT id, kategori_adi AS ad FROM public.kategoriler ORDER BY kategori_adi
            """, (row, index) -> new Option(row.getInt("id"), row.getString("ad")));
        List<Option> suppliers = jdbc.query("""
            SELECT id, tedarikci_adi AS ad FROM public.tedarikciler ORDER BY tedarikci_adi
            """, (row, index) -> new Option(row.getInt("id"), row.getString("ad")));
        return new Options(categories, suppliers);
    }

    @PostMapping("/api/urunler")
    @Transactional
    public ResponseEntity<Product> create(@RequestBody ProductInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        validate(input);
        validateReferences(input);
        int threshold = input.kritik_esik() == null ? 10 : input.kritik_esik();
        // Yeni urunun acilis stoku sifirdir; stok girisi sonraki is akisi ile yapilir.
        Integer id = jdbc.queryForObject("""
            INSERT INTO public.urunler
                (urun_kodu, urun_adi, kategori_id, tedarikci_id,
                 birim_fiyat, mevcut_stok, kritik_esik)
            VALUES (?, ?, ?, ?, ?, 0, ?)
            RETURNING id
            """, Integer.class, input.urun_kodu().strip(), input.urun_adi().strip(),
            input.kategori_id(), input.tedarikci_id(), input.birim_fiyat(), threshold);
        AuditLog.write(jdbc, actor, "urunler", "EKLEME", "Ürün #" + id + " (" + input.urun_kodu().strip() + ") oluşturuldu.");
        return ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store")
            .body(findById(id));
    }

    @PutMapping("/api/urunler/{id}")
    @Transactional
    public Product update(@PathVariable int id, @RequestBody ProductInput input,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        validate(input);
        validateReferences(input);
        int threshold = input.kritik_esik() == null ? 10 : input.kritik_esik();
        // Fiyat degisirse veritabanindaki fiyat logu trigger'i otomatik calisir.
        List<Integer> updated = jdbc.query("""
            UPDATE public.urunler
            SET urun_kodu = ?, urun_adi = ?, kategori_id = ?, tedarikci_id = ?,
                birim_fiyat = ?, kritik_esik = ?
            WHERE id = ?
            RETURNING id
            """, (row, index) -> row.getInt("id"),
            input.urun_kodu().strip(), input.urun_adi().strip(), input.kategori_id(),
            input.tedarikci_id(), input.birim_fiyat(), threshold, id);
        if (updated.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Urun bulunamadi.");
        }
        AuditLog.write(jdbc, actor, "urunler", "GUNCELLEME", "Ürün #" + id + " (" + input.urun_kodu().strip() + ") güncellendi.");
        return findById(id);
    }

    @DeleteMapping("/api/urunler/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,
            HttpServletRequest request, HttpServletResponse response) {
        var actor = requireManager(request, response);
        requireUtf8();
        // Kilit, kontrol ile silme arasina yeni iliskili kayit girmesini engeller.
        List<Integer> product = jdbc.query(
            "SELECT id FROM public.urunler WHERE id = ? FOR UPDATE",
            (row, index) -> row.getInt("id"), id);
        if (product.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Urun bulunamadi.");
        }
        Integer projectItems = jdbc.queryForObject(
            "SELECT COUNT(*) FROM public.proje_kalemleri WHERE urun_id = ?", Integer.class, id);
        Integer purchaseRequests = jdbc.queryForObject(
            "SELECT COUNT(*) FROM public.satin_alma_talepleri WHERE urun_id = ?", Integer.class, id);
        if (projectItems > 0 || purchaseRequests > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Proje kalemi veya satin alma talebi bulunan urun silinemez.");
        }
        // satin_alma_talepleri tablosundaki ON DELETE CASCADE gecmisi silebilir;
        // yukaridaki kontrol bu nedenle hem bekleyen hem tamamlanan talepleri kapsar.
        jdbc.update("DELETE FROM public.urunler WHERE id = ?", id);
        AuditLog.write(jdbc, actor, "urunler", "SILME", "Ürün #" + id + " silindi.");
        return ResponseEntity.noContent().build();
    }

    private AuthController.UserInfo requireManager(HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol()) && !"DEPO_SORUMLUSU".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Urun yonetimi yetkiniz yok.");
        }
        return user;
    }

    private void requireUtf8() {
        String encoding = jdbc.queryForObject("SHOW server_encoding", String.class);
        if (!"UTF8".equals(encoding)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Urun islemleri icin UTF8 veritabanina gecilmesi gerekiyor.");
        }
    }

    private void validate(ProductInput input) {
        if (input == null || input.urun_kodu() == null || input.urun_kodu().isBlank()
                || input.urun_kodu().strip().length() > 50
                || input.urun_adi() == null || input.urun_adi().isBlank()
                || input.urun_adi().strip().length() > 150
                || input.birim_fiyat() == null || input.birim_fiyat().signum() < 0
                || input.birim_fiyat().scale() > 2
                || input.birim_fiyat().precision() - input.birim_fiyat().scale() > 10
                || input.kritik_esik() != null && input.kritik_esik() < 0
                || input.kategori_id() != null && input.kategori_id() <= 0
                || input.tedarikci_id() != null && input.tedarikci_id() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Urun kodu, adi, gecerli fiyat ve kritik esik degerlerini kontrol edin.");
        }
    }

    private void validateReferences(ProductInput input) {
        if (input.kategori_id() != null && jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.kategoriler WHERE id = ?",
                Integer.class, input.kategori_id()) == 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Secilen kategori bulunamadi.");
        }
        if (input.tedarikci_id() != null && jdbc.queryForObject(
                "SELECT COUNT(*) FROM public.tedarikciler WHERE id = ?",
                Integer.class, input.tedarikci_id()) == 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Secilen tedarikci bulunamadi.");
        }
    }

    private Product findById(int id) {
        return jdbc.queryForObject(PRODUCT_SELECT + " WHERE u.id = ?",
            ProductController::mapProduct, id);
    }

    private static Product mapProduct(ResultSet row, int index) throws SQLException {
        return new Product(row.getInt("id"), row.getString("urun_kodu"),
            row.getString("urun_adi"), row.getObject("kategori_id", Integer.class),
            row.getString("kategori_adi"), row.getObject("tedarikci_id", Integer.class),
            row.getString("tedarikci_adi"), row.getBigDecimal("birim_fiyat"),
            row.getInt("mevcut_stok"), row.getInt("kritik_esik"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleRequestError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleConstraintError(DataIntegrityViolationException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Urun kodu zaten kullanimda veya iliskili kayit var."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanina su anda ulasilamiyor."));
    }
}
