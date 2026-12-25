package com.minierp;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {
    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<DatabaseUser> findByUsername(String username) {
        // ? kullanici adini SQL koduna eklemek yerine ayri parametre olarak yollar.
        var users = jdbcTemplate.query("""
            SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash,
                   current_setting('server_encoding') AS server_encoding,
                   convert_to(ad_soyad, current_setting('server_encoding')::name)
                       AS ad_soyad_bytes
            FROM public.kullanicilar
            WHERE kullanici_adi = ?
            """, (result, rowNumber) -> mapUser(result), username);
        return users.stream().findFirst();
    }

    public Optional<DatabaseUser> findById(int id) {
        var users = jdbcTemplate.query("""
            SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash,
                   current_setting('server_encoding') AS server_encoding,
                   convert_to(ad_soyad, current_setting('server_encoding')::name)
                       AS ad_soyad_bytes
            FROM public.kullanicilar
            WHERE id = ?
            """, (result, rowNumber) -> mapUser(result), id);
        return users.stream().findFirst();
    }
    // Password lifecycle is recorded in the existing audit log; no schema migration.
    public boolean requiresPasswordChange(int id) {
        var events = jdbcTemplate.queryForList("SELECT islem_turu FROM public.islem_loglari WHERE tablo_adi='kullanicilar' AND islem_turu IN ('SIFRE_SIFIRLAMA','SIFRE_DEGISTIRME') AND aciklama LIKE ? ORDER BY id DESC LIMIT 1", String.class, "[HESAP:" + id + "] %");
        return !events.isEmpty() && "SIFRE_SIFIRLAMA".equals(events.getFirst());
    }
    private DatabaseUser mapUser(ResultSet result) throws SQLException {
        String encoding = result.getString("server_encoding");
        Charset charset = switch (encoding) {
            // Yalnizca mevcut proje_erd icin dogrulanmis eski metin kodlamasi.
            case "SQL_ASCII" -> Charset.forName("windows-1254");
            case "UTF8" -> StandardCharsets.UTF_8;
            default -> throw new SQLException("Desteklenmeyen veritabani kodlamasi.");
        };
        String name = new String(result.getBytes("ad_soyad_bytes"), charset);
        // Harf yerine saklanmis backslash-u metinleri burada degistirilmez.
        return new DatabaseUser(
            result.getInt("id"), result.getString("kullanici_adi"), name,
            result.getString("rol"), result.getBoolean("aktif_mi"),
            result.getString("sifre_hash")
        );
    }
}
