package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ProjectController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;

    public ProjectController(AuthController auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    public record ProjectSummary(int id, String referans_no, String proje_adi,
        Integer musteri_id, Integer olusturan_id, String durum,
        BigDecimal toplam_tutar, LocalDateTime olusturma_tarihi) {}

    @GetMapping("/api/projeler")
    public List<ProjectSummary> list(HttpServletRequest request, HttpServletResponse response) {
        // Mevcut oturum kontrolunu aynen kullanir; HTTP istegi yapmaz.
        AuthController.UserInfo user = auth.me(request, response);
        String sql = """
            SELECT id, referans_no, musteri_id, olusturan_id, durum,
                   toplam_tutar, olusturma_tarihi,
                   current_setting('server_encoding') AS server_encoding,
                   convert_to(proje_adi, current_setting('server_encoding')::name) AS name_bytes
            FROM public.projeler
            """;
        Object[] parameters;
        if ("ADMIN".equals(user.rol())) {
            parameters = new Object[0];
        } else if ("PROJE_UZMANI".equals(user.rol())) {
            sql += " WHERE olusturan_id = ?";
            // Kimlik tarayicidan degil, dogrulanmis oturumdan alinir.
            parameters = new Object[]{user.id()};
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proje listeleme yetkiniz yok.");
        }
        sql += " ORDER BY id DESC";
        return jdbc.query(sql, (row, index) -> mapProject(row), parameters);
    }

    public record CreateProjectRequest(String proje_adi, Integer musteri_id) {}

    @PostMapping("/api/projeler")
    @Transactional
    public ResponseEntity<ProjectSummary> create(@RequestBody CreateProjectRequest data,
            HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        if (!"ADMIN".equals(user.rol()) && !"PROJE_UZMANI".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proje ekleme yetkiniz yok.");
        }
        EncodedName name = validateAndEncode(data);

        // Tek INSERT: musteri yoksa hicbir satir eklenmez.
        // Durum/toplam/tarih DEFAULT ile, referans_no BEFORE INSERT trigger ile olusur.
        // Referans trigger MAX+1 kullandığı için paralel API eklemelerini sıralar.
        jdbc.execute("SELECT pg_advisory_xact_lock(743001)");
        var inserted = jdbc.query("""
            INSERT INTO public.projeler (proje_adi, musteri_id, olusturan_id)
            SELECT convert_from(?, ?::name), id, ?
            FROM public.musteriler WHERE id = ?
            RETURNING id, referans_no, musteri_id, olusturan_id, durum,
                      toplam_tutar, olusturma_tarihi,
                      current_setting('server_encoding') AS server_encoding,
                      convert_to(proje_adi, current_setting('server_encoding')::name) AS name_bytes
            """, (row, index) -> mapProject(row), name.bytes(), name.encoding(), user.id(), data.musteri_id());
        if (inserted.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Musteri bulunamadi.");
        }
        AuditLog.write(jdbc, user, "projeler", "EKLEME", "Proje #" + inserted.getFirst().id() + " (" + inserted.getFirst().referans_no() + ") oluşturuldu.");
        return ResponseEntity.status(HttpStatus.CREATED).header("Cache-Control", "no-store")
            .body(inserted.getFirst());
    }

    @PutMapping("/api/projeler/{id}")
    @Transactional
    public ResponseEntity<ProjectSummary> update(@PathVariable int id,
            @RequestBody CreateProjectRequest data,
            HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        boolean admin = "ADMIN".equals(user.rol());
        if (!admin && !"PROJE_UZMANI".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proje duzenleme yetkiniz yok.");
        }
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Gecerli proje numarasi gereklidir.");
        }
        EncodedName name = validateAndEncode(data);
        // Durum ve sahiplik UPDATE icinde kontrol edilir; arada degisen proje duzenlenmez.
        // Yalnizca ad ve musteri degisir; stok, kalemler, toplam ve referans korunur.
        var updated = jdbc.query("""
            UPDATE public.projeler
            SET proje_adi = convert_from(?, ?::name), musteri_id = ?
            WHERE id = ? AND durum = 'TASLAK'
              AND (? OR olusturan_id = ?)
              AND EXISTS (SELECT 1 FROM public.musteriler WHERE id = ?)
            RETURNING id, referans_no, musteri_id, olusturan_id, durum,
                      toplam_tutar, olusturma_tarihi,
                      current_setting('server_encoding') AS server_encoding,
                      convert_to(proje_adi, current_setting('server_encoding')::name) AS name_bytes
            """, (row, index) -> mapProject(row), name.bytes(), name.encoding(),
            data.musteri_id(), id, admin, user.id(), data.musteri_id());
        if (updated.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Proje guncellenemedi. Size acik bir taslak ve mevcut bir musteri secin; listeyi yenileyin.");
        }
        AuditLog.write(jdbc, user, "projeler", "GUNCELLEME", "Taslak proje #" + id + " başlığı ve müşteri bilgisi güncellendi.");
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(updated.getFirst());
    }

    @DeleteMapping("/api/projeler/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,
            HttpServletRequest request, HttpServletResponse response) {
        AuthController.UserInfo user = auth.me(request, response);
        boolean admin = "ADMIN".equals(user.rol());
        if (!admin && !"PROJE_UZMANI".equals(user.rol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proje silme yetkiniz yok.");
        }
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Gecerli proje numarasi gereklidir.");
        }
        // Ayni transaction icinde kilit: yeni kalemin FK kontrolu silme bitene kadar bekler.
        var eligible = jdbc.queryForList("""
            SELECT id FROM public.projeler
            WHERE id = ? AND durum = 'TASLAK' AND (? OR olusturan_id = ?)
            FOR UPDATE
            """, Integer.class, id, admin, user.id());
        if (eligible.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Proje silinemedi. Yalnizca yetkili oldugunuz taslaklar silinebilir.");
        }
        int deleted = jdbc.update("""
            DELETE FROM public.projeler
            WHERE id = ? AND durum = 'TASLAK'
              AND NOT EXISTS (SELECT 1 FROM public.proje_kalemleri WHERE proje_id = ?)
            """, id, id);
        if (deleted != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Urun iceren proje silinemez. Projeyi iptal etme islemini kullanin.");
        }
        AuditLog.write(jdbc, user, "projeler", "SILME", "Boş taslak proje #" + id + " silindi.");
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    private record EncodedName(byte[] bytes, String encoding) {}

    private EncodedName validateAndEncode(CreateProjectRequest data) {
        if (data.proje_adi() == null || data.proje_adi().isBlank()
                || data.proje_adi().codePointCount(0, data.proje_adi().length()) > 200
                || data.musteri_id() == null || data.musteri_id() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Proje adi (en fazla 200 karakter) ve gecerli musteri numarasi gereklidir.");
        }
        String encoding = jdbc.queryForObject("SHOW server_encoding", String.class);
        byte[] nameBytes;
        String sourceEncoding;
        try {
            Charset charset = charsetFor(encoding);
            var encoded = charset.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .encode(CharBuffer.wrap(data.proje_adi().strip()));
            nameBytes = new byte[encoded.remaining()];
            encoded.get(nameBytes);
            sourceEncoding = "SQL_ASCII".equals(encoding) ? "WIN1254" : "UTF8";
        } catch (CharacterCodingException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Proje adinda mevcut veritabani kodlamasinin desteklemedigi karakter var.");
        } catch (SQLException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Veritabani kodlamasi desteklenmiyor.");
        }

        return new EncodedName(nameBytes, sourceEncoding);
    }

    private static Charset charsetFor(String encoding) throws SQLException {
        return switch (encoding) {
            case "SQL_ASCII" -> Charset.forName("windows-1254");
            case "UTF8" -> StandardCharsets.UTF_8;
            default -> throw new SQLException("Desteklenmeyen veritabani kodlamasi.");
        };
    }

    private static ProjectSummary mapProject(ResultSet row) throws SQLException {
        return new ProjectSummary(row.getInt("id"), row.getString("referans_no"),
            new String(row.getBytes("name_bytes"), charsetFor(row.getString("server_encoding"))),
            row.getObject("musteri_id", Integer.class), row.getObject("olusturan_id", Integer.class),
            row.getString("durum"), row.getBigDecimal("toplam_tutar"),
            row.getObject("olusturma_tarihi", LocalDateTime.class));
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleAccessError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).header("Cache-Control", "no-store")
            .body(Map.of("detail", error.getReason()));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseError(DataAccessException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("Cache-Control", "no-store")
            .body(Map.of("detail", "Veritabanina su anda ulasilamiyor."));
    }
}
