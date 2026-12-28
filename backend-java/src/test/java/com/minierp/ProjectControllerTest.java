package com.minierp;

import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.nio.charset.Charset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

class ProjectControllerTest {
    private AuthController auth;
    private RecordingJdbc jdbc;
    private MockMvc mvc;

    // Veritabanina baglanmaz; sorguyu ve parametreyi kaydeder.
    static class RecordingJdbc extends JdbcTemplate {
        String lastSql;
        Object[] lastArgs;
        boolean returnInserted;
        boolean returnUpdated;
        boolean eligibleDelete;
        int deleteCount;
        String lockSql;
        Object[] lockArgs;
        @Override
        public void execute(String sql) { assertEquals("SELECT pg_advisory_xact_lock(743001)", sql); }
        @Override
        public <T> List<T> queryForList(String sql, Class<T> type, Object... args) {
            lockSql = sql; lockArgs = args;
            return eligibleDelete ? List.of(type.cast(15)) : List.of();
        }
        @Override
        public int update(String sql, Object... args) {
            if (sql.startsWith("INSERT INTO public.islem_loglari")) return 1;
            lastSql = sql; lastArgs = args;
            return deleteCount;
        }
        @Override
        public <T> T queryForObject(String sql, Class<T> type) { return type.cast("SQL_ASCII"); }
        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            lastSql = sql;
            lastArgs = args;
            if ((returnInserted && sql.contains("INSERT INTO")) || (returnUpdated && sql.contains("UPDATE public.projeler"))) {
                try {
                    var row = mock(java.sql.ResultSet.class);
                    when(row.getInt("id")).thenReturn(15);
                    when(row.getString("referans_no")).thenReturn("PRJ-TEST-01");
                    when(row.getString("server_encoding")).thenReturn("SQL_ASCII");
                    when(row.getBytes("name_bytes")).thenReturn((byte[]) args[0]);
                    when(row.getObject("musteri_id", Integer.class)).thenReturn((Integer) args[sql.contains("UPDATE public.projeler") ? 2 : 3]);
                    when(row.getObject("olusturan_id", Integer.class)).thenReturn((Integer) args[sql.contains("UPDATE public.projeler") ? 5 : 2]);
                    when(row.getString("durum")).thenReturn("TASLAK");
                    when(row.getBigDecimal("toplam_tutar")).thenReturn(BigDecimal.ZERO);
                    when(row.getObject("olusturma_tarihi", LocalDateTime.class)).thenReturn(LocalDateTime.of(2026,12,3,12,0));
                    return List.of(mapper.mapRow(row,0));
                } catch (java.sql.SQLException exception) { throw new RuntimeException(exception); }
            }
            return List.of();
        }
    }

    @BeforeEach
    void setup() {
        auth = mock(AuthController.class);
        jdbc = new RecordingJdbc();
        mvc = MockMvcBuilders.standaloneSetup(new ProjectController(auth, jdbc)).build();
    }

    private void user(String role) {
        when(auth.me(any(), any())).thenReturn(new AuthController.UserInfo(42, "test", "Test", role));
    }

    @Test
    void adminQueriesAllProjects() throws Exception {
        user("ADMIN");
        var result = mvc.perform(get("/api/projeler")).andReturn();
        assertEquals(200, result.getResponse().getStatus());
        assertEquals("[]", result.getResponse().getContentAsString());
        assertFalse(jdbc.lastSql.contains("WHERE"));
        assertEquals(0, jdbc.lastArgs.length);
    }

    @Test
    void specialistUsesSessionIdInsteadOfClientParameter() throws Exception {
        user("PROJE_UZMANI");
        assertEquals(200, mvc.perform(get("/api/projeler").param("olusturan_id", "999"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.lastSql.contains("WHERE olusturan_id = ?"));
        assertArrayEquals(new Object[]{42}, jdbc.lastArgs);
    }

    @Test
    void otherRolesAreRejectedBeforeProjectQuery() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI", "BILINMEYEN"}) {
            user(role);
            assertEquals(403, mvc.perform(get("/api/projeler")).andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.lastSql);
    }

    @Test
    void noSessionMeansNoProjectQuery() throws Exception {
        when(auth.me(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lutfen giris yapin."));
        assertEquals(401, mvc.perform(get("/api/projeler")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }

    @Test
    void allowedRolesCreateUsingSessionOwnerAndTurkishBytes() throws Exception {
        for (String role : new String[]{"ADMIN", "PROJE_UZMANI"}) {
            user(role);
            jdbc.returnInserted = true;
            var result = mvc.perform(post("/api/projeler").contentType("application/json")
                .content("{\"proje_adi\":\"Ofis Kamera Kurulumu - \\u0130stanbul\",\"musteri_id\":1,\"olusturan_id\":999,\"referans_no\":\"SAHTE\"}"))
                .andReturn();
            assertEquals(201, result.getResponse().getStatus());
            assertEquals("WIN1254", jdbc.lastArgs[1]);
            assertEquals(42, jdbc.lastArgs[2]);
            assertEquals(1, jdbc.lastArgs[3]);
            assertTrue(jdbc.lastSql.contains("INSERT INTO public.projeler (proje_adi, musteri_id, olusturan_id)"));
            assertEquals("Ofis Kamera Kurulumu - \u0130stanbul", new String((byte[]) jdbc.lastArgs[0], Charset.forName("windows-1254")));
            String response = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(response.contains("TASLAK"));
            assertFalse(response.contains("SAHTE"));
        }
    }

    @Test
    void creationRejectsOtherRolesAndNoSession() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(post("/api/projeler").contentType("application/json")
                .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.lastSql);
        when(auth.me(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lutfen giris yapin."));
        assertEquals(401, mvc.perform(post("/api/projeler").contentType("application/json")
            .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }

    @Test
    void creationRejectsInvalidFieldsBeforeInsert() throws Exception {
        user("ADMIN");
        for (String body : new String[]{"{}", "{\"proje_adi\":\"   \",\"musteri_id\":1}",
                "{\"proje_adi\":\"Test\",\"musteri_id\":0}",
                "{\"proje_adi\":\"" + "A".repeat(201) + "\",\"musteri_id\":1}",
                "{\"proje_adi\":\"\\uD83D\\uDE00\",\"musteri_id\":1}"}) {
            assertEquals(422, mvc.perform(post("/api/projeler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
            assertNull(jdbc.lastSql);
        }
    }

    @Test
    void creationWithMissingCustomerReturns404() throws Exception {
        user("ADMIN");
        var result = mvc.perform(post("/api/projeler").contentType("application/json")
            .content("{\"proje_adi\":\"Test\",\"musteri_id\":999}")).andReturn();
        assertEquals(404, result.getResponse().getStatus());
        assertTrue(jdbc.lastSql.contains("FROM public.musteriler WHERE id = ?"));
    }

    @Test
    void updateUsesAtomicDraftAndOwnershipConditionsAndOnlyEditableFields() throws Exception {
        for (String role : new String[]{"ADMIN", "PROJE_UZMANI"}) {
            user(role);
            jdbc.returnUpdated = true;
            var result = mvc.perform(put("/api/projeler/15").contentType("application/json")
                .content("{\"proje_adi\":\"Yeni ad\",\"musteri_id\":2,\"durum\":\"ONAYLANDI\",\"olusturan_id\":999,\"toplam_tutar\":999}"))
                .andReturn();
            assertEquals(200, result.getResponse().getStatus());
            assertTrue(jdbc.lastSql.contains("durum = 'TASLAK'"));
            assertTrue(jdbc.lastSql.contains("AND (? OR olusturan_id = ?)"));
            assertTrue(jdbc.lastSql.contains("EXISTS (SELECT 1 FROM public.musteriler WHERE id = ?)"));
            String setClause = jdbc.lastSql.substring(jdbc.lastSql.indexOf("SET "), jdbc.lastSql.indexOf("WHERE id"));
            assertFalse(setClause.contains("durum"));
            assertFalse(setClause.contains("toplam_tutar"));
            assertFalse(setClause.contains("olusturan_id"));
            assertFalse(setClause.contains("referans_no"));
            assertEquals(15, jdbc.lastArgs[3]);
            assertEquals("ADMIN".equals(role), jdbc.lastArgs[4]);
            assertEquals(42, jdbc.lastArgs[5]);
            assertEquals(2, jdbc.lastArgs[6]);
        }
    }

    @Test
    void updateRejectsUnauthorizedRolesAndMissingSessionWithoutQuery() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI", "UNKNOWN"}) {
            user(role);
            assertEquals(403, mvc.perform(put("/api/projeler/15").contentType("application/json")
                .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
        }
        when(auth.me(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Giris gerekli"));
        assertEquals(401, mvc.perform(put("/api/projeler/15").contentType("application/json")
            .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }

    @Test
    void updateRejectsInvalidInputWithoutUpdate() throws Exception {
        user("PROJE_UZMANI");
        for (String body : new String[]{"{}", "{\"proje_adi\":\" \",\"musteri_id\":1}",
            "{\"proje_adi\":\"Test\",\"musteri_id\":0}",
            "{\"proje_adi\":\"" + "A".repeat(201) + "\",\"musteri_id\":1}",
            "{\"proje_adi\":\"\\uD83D\\uDE00\",\"musteri_id\":1}"}) {
            assertEquals(422, mvc.perform(put("/api/projeler/15").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
            assertNull(jdbc.lastSql);
        }
        assertEquals(422, mvc.perform(put("/api/projeler/0").contentType("application/json")
            .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
    }

    @Test
    void updateWithNoEligibleDraftReturnsConflict() throws Exception {
        user("PROJE_UZMANI");
        assertEquals(409, mvc.perform(put("/api/projeler/15").contentType("application/json")
            .content("{\"proje_adi\":\"Test\",\"musteri_id\":1}")).andReturn().getResponse().getStatus());
    }

    @Test
    void deleteRequiresRoleAndSessionBeforeLocking() throws Exception {
        for (String role : new String[]{"DEPO_SORUMLUSU", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(delete("/api/projeler/15")).andReturn().getResponse().getStatus());
        }
        when(auth.me(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Giris gerekli"));
        assertEquals(401, mvc.perform(delete("/api/projeler/15")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lockSql);
        assertNull(jdbc.lastSql);
    }

    @Test
    void deleteRejectsInvalidOrIneligibleDraftWithoutDelete() throws Exception {
        user("PROJE_UZMANI");
        assertEquals(422, mvc.perform(delete("/api/projeler/0")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lockSql);
        assertEquals(409, mvc.perform(delete("/api/projeler/15")).andReturn().getResponse().getStatus());
        assertNull(jdbc.lastSql);
    }

    @Test
    void deleteLocksOwnedDraftAndRejectsNonemptyProject() throws Exception {
        user("PROJE_UZMANI");
        jdbc.eligibleDelete = true;
        assertEquals(409, mvc.perform(delete("/api/projeler/15")).andReturn().getResponse().getStatus());
        assertTrue(jdbc.lockSql.contains("FOR UPDATE"));
        assertTrue(jdbc.lockSql.contains("durum = 'TASLAK'"));
        assertArrayEquals(new Object[]{15, false, 42}, jdbc.lockArgs);
        assertTrue(jdbc.lastSql.contains("NOT EXISTS"));
        assertTrue(jdbc.lastSql.contains("public.proje_kalemleri"));
        assertArrayEquals(new Object[]{15, 15}, jdbc.lastArgs);
    }

    @Test
    void adminAndOwnerCanDeleteEligibleEmptyDraft() throws Exception {
        for (String role : new String[]{"ADMIN", "PROJE_UZMANI"}) {
            user(role);
            jdbc.eligibleDelete = true;
            jdbc.deleteCount = 1;
            assertEquals(204, mvc.perform(delete("/api/projeler/15")).andReturn().getResponse().getStatus());
            assertEquals("ADMIN".equals(role), jdbc.lockArgs[1]);
        }
        assertNotNull(ProjectController.class.getMethod("delete", int.class,
            jakarta.servlet.http.HttpServletRequest.class, jakarta.servlet.http.HttpServletResponse.class)
            .getAnnotation(org.springframework.transaction.annotation.Transactional.class));
    }
}
