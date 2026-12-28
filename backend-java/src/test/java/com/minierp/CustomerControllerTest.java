package com.minierp;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class CustomerControllerTest {
    private AuthController auth;
    private RecordingJdbc jdbc;
    private MockMvc mvc;

    // Gerçek veritabanına yazmadan SQL'i ve parametreleri yakalar.
    static class RecordingJdbc extends JdbcTemplate {
        String encoding = "UTF8";
        String lastSql;
        Object[] lastArgs;
        boolean emptyResult;
        boolean linkedToProject;

        final java.util.List<Object[]> auditEvents = new java.util.ArrayList<>();

        @Override
        public int update(String sql, Object... args) {
            assertTrue(sql.startsWith("INSERT INTO public.islem_loglari"));
            auditEvents.add(args);
            return 1;
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> type) {
            return type.cast(encoding);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper) {
            return query(sql, mapper, new Object[0]);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            lastSql = sql;
            lastArgs = args;
            if (linkedToProject && sql.startsWith("DELETE")) {
                throw new DataIntegrityViolationException("foreign key");
            }
            if (emptyResult) return List.of();
            try {
                ResultSet row = mock(ResultSet.class);
                when(row.getInt("id")).thenReturn(7);
                when(row.getString("firma_adi")).thenReturn("Çağrı Teknoloji");
                when(row.getString("yetkili_kisi")).thenReturn("Şule Yılmaz");
                when(row.getString("telefon")).thenReturn("0532 111 22 33");
                when(row.getString("eposta")).thenReturn("sule@example.com");
                when(row.getString("sehir")).thenReturn("İzmir");
                return List.of(mapper.mapRow(row, 0));
            } catch (SQLException exception) {
                throw new RuntimeException(exception);
            }
        }
    }

    @BeforeEach
    void setup() {
        auth = mock(AuthController.class);
        jdbc = new RecordingJdbc();
        mvc = MockMvcBuilders.standaloneSetup(new CustomerController(auth, jdbc)).build();
    }

    private void user(String role) {
        when(auth.me(any(), any()))
            .thenReturn(new AuthController.UserInfo(42, "test", "Test", role));
    }

    @Test
    void adminAndSpecialistCanListCustomersForProjectSelection() throws Exception {
        for (String role : new String[]{"ADMIN", "PROJE_UZMANI"}) {
            user(role);
            var result = mvc.perform(get("/api/musteriler")).andReturn().getResponse();
            assertEquals(200, result.getStatus());
            assertTrue(result.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)
                .contains("Çağrı Teknoloji"));
            assertTrue(result.getContentAsString().contains("\"id\":7"));
            assertTrue(jdbc.lastSql.contains("FROM public.musteriler"));
        }
    }

    @Test
    void otherRolesAndMissingSessionCannotReadCustomers() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(get("/api/musteriler"))
                .andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.lastSql);
        when(auth.me(any(), any()))
            .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lutfen giris yapin."));
        assertEquals(401, mvc.perform(get("/api/musteriler"))
            .andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }

    @Test
    void createUsesParametersAndReturnsNewCustomer() throws Exception {
        user("PROJE_UZMANI");
        var result = mvc.perform(post("/api/musteriler").contentType("application/json")
            .content("{\"firma_adi\":\"  Çağrı Teknoloji  \",\"yetkili_kisi\":\"Şule Yılmaz\","
                + "\"telefon\":\"0532 111 22 33\",\"eposta\":\"sule@example.com\",\"sehir\":\"İzmir\"}"))
            .andReturn().getResponse();
        assertEquals(201, result.getStatus());
        assertTrue(jdbc.lastSql.contains("INSERT INTO public.musteriler"));
        assertEquals("Çağrı Teknoloji", jdbc.lastArgs[0]);
        assertEquals("İzmir", jdbc.lastArgs[4]);
        assertTrue(result.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)
            .contains("Çağrı Teknoloji"));
    }

    @Test
    void invalidCustomerDoesNotReachInsert() throws Exception {
        user("ADMIN");
        for (String body : new String[]{"{}", "{\"firma_adi\":\"   \"}",
                "{\"firma_adi\":\"" + "A".repeat(151) + "\"}",
                "{\"firma_adi\":\"Firma\",\"telefon\":\"" + "1".repeat(21) + "\"}"}) {
            assertEquals(422, mvc.perform(post("/api/musteriler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
            assertNull(jdbc.lastSql);
        }
    }

    @Test
    void phoneRejectsEmailAndOtherTextBeforeCreateOrUpdate() throws Exception {
        user("ADMIN");
        for (String phone : new String[]{"mail@example.com", "0532 info@x.com", "0532ABC", "---", "+"}) {
            String body = "{\"firma_adi\":\"Firma\",\"telefon\":\"" + phone + "\"}";
            assertEquals(422, mvc.perform(post("/api/musteriler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
            assertEquals(422, mvc.perform(put("/api/musteriler/7").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
            assertNull(jdbc.lastSql);
        }
    }

    @Test
    void formattedPhoneIsAcceptedAndTrimmed() throws Exception {
        user("ADMIN");
        String body = "{\"firma_adi\":\"Firma\",\"telefon\":\"  +90 (532) 111 22 33  \",\"eposta\":\"info@example.com\"}";
        assertEquals(201, mvc.perform(post("/api/musteriler").contentType("application/json")
            .content(body)).andReturn().getResponse().getStatus());
        assertEquals("+90 (532) 111 22 33", jdbc.lastArgs[2]);
        assertEquals("info@example.com", jdbc.lastArgs[3]);
        assertEquals(200, mvc.perform(put("/api/musteriler/7").contentType("application/json")
            .content(body)).andReturn().getResponse().getStatus());
        assertEquals("+90 (532) 111 22 33", jdbc.lastArgs[2]);
    }

    @Test
    void optionalPhoneMayBeEmpty() throws Exception {
        user("ADMIN");
        assertEquals(201, mvc.perform(post("/api/musteriler").contentType("application/json")
            .content("{\"firma_adi\":\"Firma\",\"telefon\":\"   \"}"))
            .andReturn().getResponse().getStatus());
        assertNull(jdbc.lastArgs[2]);
    }

    @Test
    void otherRolesCannotCreateOrUpdate() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(post("/api/musteriler")
                .contentType("application/json").content("{\"firma_adi\":\"Test\"}"))
                .andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(put("/api/musteriler/7")
                .contentType("application/json").content("{\"firma_adi\":\"Test\"}"))
                .andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.lastSql);
    }
    @Test
    void updateUsesIdAndReturns404WhenMissing() throws Exception {
        user("PROJE_UZMANI");
        var request = put("/api/musteriler/7").contentType("application/json")
            .content("{\"firma_adi\":\"Yeni Firma\"}");
        assertEquals(200, mvc.perform(request).andReturn().getResponse().getStatus());
        assertTrue(jdbc.lastSql.contains("WHERE id = ?"));
        assertEquals(7, jdbc.lastArgs[5]);
        jdbc.emptyResult = true;
        assertEquals(404, mvc.perform(put("/api/musteriler/7")
            .contentType("application/json").content("{\"firma_adi\":\"Yeni Firma\"}"))
            .andReturn().getResponse().getStatus());
    }

    @Test
    void onlyAdminCanDeleteAndLinkedCustomerReturnsConflict() throws Exception {
        user("PROJE_UZMANI");
        assertEquals(403, mvc.perform(delete("/api/musteriler/7"))
            .andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
        user("ADMIN");
        jdbc.linkedToProject = true;
        assertEquals(409, mvc.perform(delete("/api/musteriler/7"))
            .andReturn().getResponse().getStatus());
        jdbc.linkedToProject = false;
        assertEquals(204, mvc.perform(delete("/api/musteriler/7"))
            .andReturn().getResponse().getStatus());
        assertEquals(7, jdbc.lastArgs[0]);
    }

    @Test
    // UTF8 geçişi bitmeden eski veritabanına yeni Türkçe müşteri yazılmamalı.
    void sqlAsciiDatabaseDoesNotAcceptCustomerWrites() throws Exception {
        user("ADMIN");
        jdbc.encoding = "SQL_ASCII";
        assertEquals(503, mvc.perform(post("/api/musteriler").contentType("application/json")
            .content("{\"firma_adi\":\"Çağrı\"}"))
            .andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }
    @Test
    void customerMutationsAreAuditedButReadAndRejectedInputAreNot() throws Exception {
        user("ADMIN");
        mvc.perform(get("/api/musteriler"));
        assertTrue(jdbc.auditEvents.isEmpty());
        String body = "{\"firma_adi\":\"Firma\"}";
        assertEquals(201,mvc.perform(post("/api/musteriler").contentType("application/json").content(body)).andReturn().getResponse().getStatus());
        assertEquals(200,mvc.perform(put("/api/musteriler/7").contentType("application/json").content(body)).andReturn().getResponse().getStatus());
        assertEquals(204,mvc.perform(delete("/api/musteriler/7")).andReturn().getResponse().getStatus());
        assertEquals(3,jdbc.auditEvents.size());
        assertEquals("EKLEME",jdbc.auditEvents.get(0)[1]);
        assertEquals("GUNCELLEME",jdbc.auditEvents.get(1)[1]);
        assertEquals("SILME",jdbc.auditEvents.get(2)[1]);
        assertEquals("musteriler",jdbc.auditEvents.get(2)[0]);
        assertTrue(jdbc.auditEvents.get(0)[2].toString().contains("test (#42)"));
    }
}
