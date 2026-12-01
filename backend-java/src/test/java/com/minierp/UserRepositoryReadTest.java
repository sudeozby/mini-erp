package com.minierp;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

// Yalnizca acikca istendiginde gercek veritabaninda SELECT calistirir.
@SpringBootTest
@Transactional(readOnly = true)
@EnabledIfSystemProperty(named = "mini.erp.database.test", matches = "true")
class UserRepositoryReadTest {
    @Autowired UserRepository repository;
    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void readsExistingAccountsWithoutChangingData() throws Exception {
        assertEquals("on", jdbcTemplate.queryForObject("SHOW transaction_read_only", String.class));
        assertEquals("proje_erd", jdbcTemplate.queryForObject("SELECT current_database()", String.class));
        Integer before = jdbcTemplate.queryForObject("SELECT count(*) FROM kullanicilar", Integer.class);
        String seed = Files.readString(Path.of("../db/seed.sql"));
        Map<String, String> expectedRoles = Map.of(
            "admin", "ADMIN", "proje1", "PROJE_UZMANI",
            "depo1", "DEPO_SORUMLUSU", "saha1", "SAHA_EKIBI"
        );
        for (var entry : expectedRoles.entrySet()) {
            DatabaseUser user = repository.findByUsername(entry.getKey()).orElseThrow();
            assertEquals(entry.getKey(), user.kullaniciAdi());
            assertEquals(entry.getValue(), user.rol());
            assertTrue(user.aktifMi());
            var matcher = Pattern.compile("\\('" + Pattern.quote(entry.getKey()) + "', '([^']+)'").matcher(seed);
            assertTrue(matcher.find());
            // assertTrue kullanarak basarisiz testte bile hash'in yazdirilmasini onler.
            assertTrue(matcher.group(1).equals(user.sifreHash()), "Sifre ozeti dosya ile ayni olmali.");
            assertFalse(user.toString().contains(user.sifreHash()));
        }
        assertEquals("Sistem Y\u00f6neticisi", repository.findByUsername("admin").orElseThrow().adSoyad());
        // Veritabaninda harf yerine saklanan kod metnini oldugu gibi okur.
        assertEquals("Ahmet Y\\u0131lmaz", repository.findByUsername("proje1").orElseThrow().adSoyad());
        assertTrue(repository.findByUsername("olmayan_kullanici").isEmpty());
        assertTrue(repository.findByUsername("' OR 1=1 --").isEmpty());
        assertEquals(before, jdbcTemplate.queryForObject("SELECT count(*) FROM kullanicilar", Integer.class));
    }

    @Autowired PasswordVerifier passwordVerifier;

    @Test
    void verifiesPasswordsWithoutChangingAccounts() {
        assertEquals("on", jdbcTemplate.queryForObject("SHOW transaction_read_only", String.class));
        var before = jdbcTemplate.queryForList("SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash, encode(convert_to(ad_soyad, current_setting('server_encoding')::name), 'hex') AS ad_soyad_bytes FROM public.kullanicilar ORDER BY id");
        for (String username : new String[]{"admin", "proje1", "depo1", "saha1"}) {
            DatabaseUser user = repository.findByUsername(username).orElseThrow();
            assertTrue(passwordVerifier.verify("12345", user.sifreHash()), "Dogru test sifresi eslesmeli.");
            assertFalse(passwordVerifier.verify("yanlis123", user.sifreHash()), "Yanlis sifre reddedilmeli.");
        }
        var after = jdbcTemplate.queryForList("SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash, encode(convert_to(ad_soyad, current_setting('server_encoding')::name), 'hex') AS ad_soyad_bytes FROM public.kullanicilar ORDER BY id");
        assertTrue(before.equals(after), "Kullanici kayitlari degismemeli.");
    }
}
