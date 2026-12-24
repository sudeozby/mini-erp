package com.minierp;

import java.time.Instant;
import java.util.Optional;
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
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@Transactional(readOnly = true)
@EnabledIfSystemProperty(named = "mini.erp.database.test", matches = "true")
class SessionReadTest {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        assertEquals("on", jdbc.queryForObject("SHOW transaction_read_only", String.class));
    }

    @Test
    void loginMeLogoutAndRejectAccessWithoutChangingAccounts() throws Exception {
        String snapshot = "SELECT id, kullanici_adi, rol, aktif_mi, sifre_hash, encode(convert_to(ad_soyad, current_setting('server_encoding')::name), 'hex') AS ad_bytes FROM kullanicilar ORDER BY id";
        var before = jdbc.queryForList(snapshot);
        assertEquals(401, mvc.perform(get("/api/me")).andReturn().getResponse().getStatus());
        var login = mvc.perform(post("/api/login").contentType("application/json")
            .content("{\"kullanici_adi\":\"admin\",\"sifre\":\"12345\"}")).andReturn();
        assertEquals(200, login.getResponse().getStatus());
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        var me = mvc.perform(get("/api/me").session(session))
            .andExpect(jsonPath("$.kullanici_adi").value("admin"))
            .andExpect(jsonPath("$.rol").value("ADMIN")).andReturn();
        assertEquals(200, me.getResponse().getStatus());
        assertEquals("no-store", me.getResponse().getHeader("Cache-Control"));
        assertFalse(me.getResponse().getContentAsString().contains("sifre"));
        var logout = mvc.perform(post("/api/logout").session(session)).andReturn();
        assertEquals(200, logout.getResponse().getStatus());
        assertTrue(session.isInvalid());
        assertTrue(logout.getResponse().getHeader("Set-Cookie").contains("Max-Age=0"));
        assertEquals(401, mvc.perform(get("/api/me")).andReturn().getResponse().getStatus());
        assertEquals(200, mvc.perform(post("/api/logout")).andReturn().getResponse().getStatus());
        assertTrue(before.equals(jdbc.queryForList(snapshot)), "Kayitlar degismemeli.");
    }

    @Test
    void expiredOrIncompleteSessionsAreRevoked() throws Exception {
        for (boolean expired : new boolean[]{true, false}) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("userId", users.findByUsername("admin").orElseThrow().id());
            if (expired) {
                session.setAttribute("expiresAt", Instant.now().minusSeconds(1).getEpochSecond());
            }
            var result = mvc.perform(get("/api/me").session(session)).andReturn();
            assertEquals(401, result.getResponse().getStatus());
            assertTrue(session.isInvalid());
            assertTrue(result.getResponse().getHeader("Set-Cookie").contains("Max-Age=0"));
        }
    }

    @Test
    void inactiveAndDeletedUsersRevokeSessionUsingOnlyMemoryExamples() throws Exception {
        DatabaseUser active = users.findByUsername("saha1").orElseThrow();
        UserRepository example = mock(UserRepository.class);
        MockMvc exampleMvc = MockMvcBuilders.standaloneSetup(new AuthController(example, new PasswordVerifier())).build();
        for (boolean inactive : new boolean[]{true, false}) {
            when(example.findById(active.id())).thenReturn(inactive
                ? Optional.of(new DatabaseUser(active.id(), active.kullaniciAdi(), active.adSoyad(), active.rol(), false, active.sifreHash()))
                : Optional.empty());
            MockHttpSession session = new MockHttpSession();
            session.setAttribute("userId", active.id());
            session.setAttribute("expiresAt", Instant.now().plusSeconds(3600).getEpochSecond());
            var result = exampleMvc.perform(get("/api/me").session(session)).andReturn();
            assertEquals(401, result.getResponse().getStatus());
            assertTrue(session.isInvalid());
        }
    }
}
