package com.minierp;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class CategoryControllerTest {
    private AuthController auth;
    private RecordingJdbc jdbc;
    private MockMvc mvc;

    // Sahte JDBC gerçek veritabanına yazmaz; controller'ın gönderdiği SQL'i kaydeder.
    static class RecordingJdbc extends JdbcTemplate {
        final List<String> sqlCalls = new ArrayList<>();
        String encoding = "UTF8";
        Object[] insertArgs;
        Object[] updateArgs;
        int linkedProducts;
        boolean categoryExists = true;
        boolean duplicateName;

        @Override
        public <T> T queryForObject(String sql, Class<T> type) {
            sqlCalls.add(sql);
            if (sql.equals("SHOW server_encoding")) return type.cast(encoding);
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> type, Object... args) {
            sqlCalls.add(sql);
            if (sql.contains("COUNT(*) FROM public.urunler")) {
                return type.cast(linkedProducts);
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> T queryForObject(String sql, RowMapper<T> mapper, Object... args) {
            sqlCalls.add(sql);
            if (sql.contains("INSERT INTO public.kategoriler")) {
                insertArgs = args;
                if (duplicateName) throw new DataIntegrityViolationException("unique constraint");
                return mapped(mapper, categoryRow((String) args[0]));
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper) {
            return query(sql, mapper, new Object[0]);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            sqlCalls.add(sql);
            if (sql.contains("UPDATE public.kategoriler")) {
                updateArgs = args;
                return categoryExists ? List.of(mapped(mapper, categoryRow((String) args[0]))) : List.of();
            }
            if (sql.contains("FOR UPDATE")) {
                return categoryExists ? List.of(mapped(mapper, categoryRow("Donanım"))) : List.of();
            }
            if (sql.contains("FROM public.kategoriler")) {
                return List.of(mapped(mapper, categoryRow("Donanım")));
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public int update(String sql, Object... args) {
            sqlCalls.add(sql);
            return 1;
        }

        private static <T> T mapped(RowMapper<T> mapper, ResultSet row) {
            try {
                return mapper.mapRow(row, 0);
            } catch (SQLException error) {
                throw new AssertionError(error);
            }
        }

        private static ResultSet categoryRow(String name) {
            try {
                ResultSet row = mock(ResultSet.class);
                when(row.getInt("id")).thenReturn(7);
                when(row.getString("kategori_adi")).thenReturn(name);
                return row;
            } catch (SQLException error) {
                throw new AssertionError(error);
            }
        }
    }

    @BeforeEach
    void setup() {
        auth = mock(AuthController.class);
        jdbc = new RecordingJdbc();
        mvc = MockMvcBuilders.standaloneSetup(new CategoryController(auth, jdbc)).build();
    }

    private void user(String role) {
        when(auth.me(any(), any())).thenReturn(
            new AuthController.UserInfo(42, "test", "Test Kullanıcı", role));
    }

    @Test
    void adminAndWarehouseCanReadCategories() throws Exception {
        for (String role : new String[]{"ADMIN", "DEPO_SORUMLUSU"}) {
            user(role);
            var result = mvc.perform(get("/api/kategoriler")).andReturn().getResponse();
            assertEquals(200, result.getStatus());
            assertTrue(result.getContentAsString(StandardCharsets.UTF_8)
                .contains("\"kategori_adi\":\"Donanım\""));
        }
    }

    @Test
    void otherRolesAndMissingSessionCannotReachCategorySql() throws Exception {
        for (String role : new String[]{"PROJE_UZMANI", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(get("/api/kategoriler"))
                .andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(post("/api/kategoriler").contentType("application/json")
                .content("{\"kategori_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(put("/api/kategoriler/7").contentType("application/json")
                .content("{\"kategori_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(delete("/api/kategoriler/7"))
                .andReturn().getResponse().getStatus());
        }
        when(auth.me(any(), any())).thenThrow(
            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lütfen giriş yapın."));
        assertEquals(401, mvc.perform(get("/api/kategoriler"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.isEmpty());
    }

    @Test
    void createTrimsTurkishNameAndReturnsDatabaseId() throws Exception {
        user("DEPO_SORUMLUSU");
        var result = mvc.perform(post("/api/kategoriler").contentType("application/json")
            .content("{\"kategori_adi\":\"  Güç Kaynağı  \"}".getBytes(StandardCharsets.UTF_8)))
            .andReturn().getResponse();
        assertEquals(201, result.getStatus());
        assertTrue(result.getContentAsString(StandardCharsets.UTF_8)
            .contains("\"id\":7,\"kategori_adi\":\"Güç Kaynağı\""));
        assertArrayEquals(new Object[]{"Güç Kaynağı"}, jdbc.insertArgs);
        assertTrue(jdbc.sqlCalls.stream().anyMatch(sql -> sql.contains("VALUES (?) RETURNING id")));
    }

    @Test
    void invalidNameNonUtf8AndDuplicateNameCannotCreateCategory() throws Exception {
        user("ADMIN");
        for (String body : new String[]{"{}", "{\"kategori_adi\":\"   \"}",
                "{\"kategori_adi\":\"" + "A".repeat(101) + "\"}"}) {
            assertEquals(422, mvc.perform(post("/api/kategoriler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.insertArgs);
        jdbc.encoding = "SQL_ASCII";
        assertEquals(503, mvc.perform(post("/api/kategoriler").contentType("application/json")
            .content("{\"kategori_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
        assertNull(jdbc.insertArgs);
        jdbc.encoding = "UTF8";
        jdbc.duplicateName = true;
        assertEquals(409, mvc.perform(post("/api/kategoriler").contentType("application/json")
            .content("{\"kategori_adi\":\"Donanım\"}".getBytes(StandardCharsets.UTF_8)))
            .andReturn().getResponse().getStatus());
    }

    @Test
    void updateChangesNameAndMissingCategoryReturns404() throws Exception {
        user("ADMIN");
        var result = mvc.perform(put("/api/kategoriler/7").contentType("application/json")
            .content("{\"kategori_adi\":\"Yeni Donanım\"}".getBytes(StandardCharsets.UTF_8)))
            .andReturn().getResponse();
        assertEquals(200, result.getStatus());
        assertArrayEquals(new Object[]{"Yeni Donanım", 7}, jdbc.updateArgs);
        jdbc.categoryExists = false;
        assertEquals(404, mvc.perform(put("/api/kategoriler/999").contentType("application/json")
            .content("{\"kategori_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
    }

    @Test
    void linkedCategoryIsProtectedAndEmptyCategoryCanBeDeleted() throws Exception {
        user("ADMIN");
        jdbc.linkedProducts = 2;
        assertEquals(409, mvc.perform(delete("/api/kategoriler/7"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.stream().noneMatch(sql -> sql.startsWith("DELETE FROM")));
        jdbc.linkedProducts = 0;
        assertEquals(204, mvc.perform(delete("/api/kategoriler/7"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.contains("DELETE FROM public.kategoriler WHERE id = ?"));
        jdbc.categoryExists = false;
        assertEquals(404, mvc.perform(delete("/api/kategoriler/999"))
            .andReturn().getResponse().getStatus());
    }
}
