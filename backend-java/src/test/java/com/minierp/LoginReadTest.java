package com.minierp;

import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.mockito.Mockito.*;

@SpringBootTest
@Transactional(readOnly = true)
@EnabledIfSystemProperty(named = "mini.erp.database.test", matches = "true")
class LoginReadTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        // Otomatik istek/yanit yazdirma yok; sifrelerin rapora girmesini onler.
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        assertEquals("on", jdbc.queryForObject("SHOW transaction_read_only", String.class));
    }

    @Test
    void fourRolesLoginWithoutChangingAccounts() throws Exception {
        String snapshot = "SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash, encode(convert_to(ad_soyad, current_setting('server_encoding')::name), 'hex') AS ad_bytes FROM kullanicilar ORDER BY id";
        var before = jdbc.queryForList(snapshot);
        for (var entry : Map.of("admin", "ADMIN", "proje1", "PROJE_UZMANI", "depo1", "DEPO_SORUMLUSU", "saha1", "SAHA_EKIBI").entrySet()) {
            var result = mvc.perform(post("/api/login").contentType("application/json")
                .content("{\"kullanici_adi\":\"" + entry.getKey() + "\",\"sifre\":\"12345\"}"))
                .andExpect(jsonPath("$.kullanici.rol").value(entry.getValue()))
                .andReturn();
            assertEquals(200, result.getResponse().getStatus());
            assertEquals("no-store", result.getResponse().getHeader("Cache-Control"));
            String body = result.getResponse().getContentAsString();
            assertFalse(body.contains("pbkdf2_sha256"));
            assertFalse(body.contains("sifre"));
            HttpSession session = result.getRequest().getSession(false);
            assertNotNull(session);
            assertEquals(users.findByUsername(entry.getKey()).orElseThrow().id(), session.getAttribute("userId"));
            assertEquals(28800, session.getMaxInactiveInterval());
            assertInstanceOf(Long.class, session.getAttribute("expiresAt"));
            session.invalidate();
        }
        assertTrue(before.equals(jdbc.queryForList(snapshot)), "Kullanici kayitlari degismemeli.");
    }

    @Test
    void rejectsInvalidCredentialsWithoutCreatingSession() throws Exception {
        for (String body : new String[]{
            "{\"kullanici_adi\":\"admin\",\"sifre\":\"yanlis123\"}",
            "{\"kullanici_adi\":\"olmayan_kullanici\",\"sifre\":\"12345\"}"
        }) {
            var result = mvc.perform(post("/api/login").contentType("application/json").content(body)).andReturn();
            assertEquals(401, result.getResponse().getStatus());
            assertNull(result.getRequest().getSession(false));
        }
        for (String body : new String[]{"{}", "{\"kullanici_adi\":\"admin\",\"sifre\":\"\"}"}) {
            var result = mvc.perform(post("/api/login").contentType("application/json").content(body)).andReturn();
            assertEquals(422, result.getResponse().getStatus());
            assertNull(result.getRequest().getSession(false));
        }
    }

    @Test
    void replacesPreviousSessionOnSuccessfulLogin() throws Exception {
        MockHttpSession previous = new MockHttpSession();
        previous.setAttribute("oldAttribute", "old");
        var result = mvc.perform(post("/api/login").session(previous).contentType("application/json")
            .content("{\"kullanici_adi\":\"admin\",\"sifre\":\"12345\"}")).andReturn();
        assertEquals(200, result.getResponse().getStatus());
        assertTrue(previous.isInvalid());
        HttpSession current = result.getRequest().getSession(false);
        assertNotEquals(previous.getId(), current.getId());
        assertNull(current.getAttribute("oldAttribute"));
        current.invalidate();
    }

    @Test
    void inactiveAccountUsesOnlyAnInMemoryExample() throws Exception {
        // Gercek hesabi pasife almadan, bellekteki ornek ile ayni kontrol denenir.
        DatabaseUser active = users.findByUsername("saha1").orElseThrow();
        UserRepository exampleRepository = mock(UserRepository.class);
        when(exampleRepository.findByUsername("saha1")).thenReturn(java.util.Optional.of(
            new DatabaseUser(active.id(), active.kullaniciAdi(), active.adSoyad(), active.rol(), false, active.sifreHash())));
        MockMvc localMvc = MockMvcBuilders.standaloneSetup(
            new AuthController(exampleRepository, new PasswordVerifier())).build();
        var result = localMvc.perform(post("/api/login").contentType("application/json")
            .content("{\"kullanici_adi\":\"saha1\",\"sifre\":\"12345\"}")).andReturn();
        assertEquals(403, result.getResponse().getStatus());
        assertNull(result.getRequest().getSession(false));
    }
}
