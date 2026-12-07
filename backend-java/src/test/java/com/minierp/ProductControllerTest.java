package com.minierp;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

class ProductControllerTest {
    private AuthController auth;
    private RecordingJdbc jdbc;
    private MockMvc mvc;

    // Gercek veritabanina yazmadan SQL'i ve parametreleri gozlemlememizi saglar.
    static class RecordingJdbc extends JdbcTemplate {
        final List<String> sqlCalls = new ArrayList<>();
        String encoding = "UTF8";
        int projectItems;
        int purchaseRequests;
        Object[] insertArgs;
        Object[] updateArgs;

        @Override
        public <T> T queryForObject(String sql, Class<T> type) {
            sqlCalls.add(sql);
            if (sql.equals("SHOW server_encoding")) {
                return type.cast(encoding);
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> type, Object... args) {
            sqlCalls.add(sql);
            if (sql.contains("INSERT INTO public.urunler")) {
                insertArgs = args;
                return type.cast(23);
            }
            if (sql.contains("public.proje_kalemleri")) {
                return type.cast(projectItems);
            }
            if (sql.contains("public.satin_alma_talepleri")) {
                return type.cast(purchaseRequests);
            }
            if (sql.contains("public.kategoriler") || sql.contains("public.tedarikciler")) {
                return type.cast(1);
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> T queryForObject(String sql, RowMapper<T> mapper, Object... args) {
            sqlCalls.add(sql);
            return mapped(mapper, productRow());
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
            sqlCalls.add(sql);
            if (sql.contains("UPDATE public.urunler")) {
                updateArgs = args;
                return List.of(mapped(mapper, idRow()));
            }
            if (sql.contains("FOR UPDATE")) {
                return List.of(mapped(mapper, idRow()));
            }
            if (sql.contains("FROM public.kategoriler")) {
                return List.of(mapped(mapper, optionRow(7, "Elektrik")));
            }
            if (sql.contains("FROM public.tedarikciler")) {
                return List.of(mapped(mapper, optionRow(8, "Ornek Tedarikci")));
            }
            if (sql.contains("FROM public.urunler")) {
                return List.of(mapped(mapper, productRow()));
            }
            throw new AssertionError("Beklenmeyen sorgu: " + sql);
        }

        @Override
        public <T> List<T> query(String sql, RowMapper<T> mapper) {
            return query(sql, mapper, new Object[0]);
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

        private static ResultSet idRow() {
            try {
                ResultSet row = mock(ResultSet.class);
                when(row.getInt("id")).thenReturn(23);
                return row;
            } catch (SQLException error) {
                throw new AssertionError(error);
            }
        }

        private static ResultSet optionRow(int id, String name) {
            try {
                ResultSet row = mock(ResultSet.class);
                when(row.getInt("id")).thenReturn(id);
                when(row.getString("ad")).thenReturn(name);
                return row;
            } catch (SQLException error) {
                throw new AssertionError(error);
            }
        }

        private static ResultSet productRow() {
            try {
                ResultSet row = idRow();
                when(row.getString("urun_kodu")).thenReturn("UR-23");
                when(row.getString("urun_adi")).thenReturn("Test Urunu");
                when(row.getObject("kategori_id", Integer.class)).thenReturn(7);
                when(row.getString("kategori_adi")).thenReturn("Elektrik");
                when(row.getObject("tedarikci_id", Integer.class)).thenReturn(8);
                when(row.getString("tedarikci_adi")).thenReturn("Ornek Tedarikci");
                when(row.getBigDecimal("birim_fiyat")).thenReturn(new BigDecimal("125.50"));
                when(row.getInt("mevcut_stok")).thenReturn(0);
                when(row.getInt("kritik_esik")).thenReturn(10);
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
        mvc = MockMvcBuilders.standaloneSetup(new ProductController(auth, jdbc)).build();
    }

    private void user(String role) {
        when(auth.me(any(), any())).thenReturn(
            new AuthController.UserInfo(42, "test", "Test Kullanici", role));
    }

    private static String validProduct() {
        return """
            {"urun_kodu":"UR-23","urun_adi":"Test Urunu","kategori_id":7,
             "tedarikci_id":8,"birim_fiyat":125.50,"kritik_esik":10,
             "mevcut_stok":999}
            """;
    }

    @Test
    void adminAndWarehouseCanListProductsAndForeignKeyOptions() throws Exception {
        for (String role : new String[]{"ADMIN", "DEPO_SORUMLUSU"}) {
            user(role);
            String products = mvc.perform(get("/api/urunler")).andReturn()
                .getResponse().getContentAsString();
            assertTrue(products.contains("\"kategori_adi\":\"Elektrik\""));
            assertTrue(products.contains("\"tedarikci_id\":8"));
            assertTrue(products.contains("\"mevcut_stok\":0"));
            String options = mvc.perform(get("/api/urunler/secenekler")).andReturn()
                .getResponse().getContentAsString();
            assertTrue(options.contains("\"kategoriler\":[{\"id\":7,\"ad\":\"Elektrik\"}]"));
            assertTrue(options.contains("\"tedarikciler\":[{\"id\":8"));
        }
    }

    @Test
    void unauthorizedRolesAndMissingSessionNeverReachDatabase() throws Exception {
        for (String role : new String[]{"PROJE_UZMANI", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(get("/api/urunler")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(get("/api/urunler/secenekler")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(post("/api/urunler").contentType("application/json")
                .content(validProduct())).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(put("/api/urunler/23").contentType("application/json")
                .content(validProduct())).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(delete("/api/urunler/23")).andReturn().getResponse().getStatus());
        }
        when(auth.me(any(), any())).thenThrow(
            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lutfen giris yapin."));
        assertEquals(401, mvc.perform(get("/api/urunler")).andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.isEmpty());
    }

    @Test
    void createStartsAtZeroStockEvenIfClientSendsStock() throws Exception {
        user("DEPO_SORUMLUSU");
        var response = mvc.perform(post("/api/urunler").contentType("application/json")
            .content(validProduct())).andReturn().getResponse();
        assertEquals(201, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"mevcut_stok\":0"));
        String insert = jdbc.sqlCalls.stream().filter(sql -> sql.contains("INSERT INTO public.urunler"))
            .findFirst().orElseThrow();
        assertTrue(insert.contains("VALUES (?, ?, ?, ?, ?, 0, ?)"));
        assertArrayEquals(new Object[]{"UR-23", "Test Urunu", 7, 8,
            new BigDecimal("125.50"), 10}, jdbc.insertArgs);
    }

    @Test
    void updateChangesPriceButDoesNotAssignStock() throws Exception {
        user("ADMIN");
        assertEquals(200, mvc.perform(put("/api/urunler/23").contentType("application/json")
            .content(validProduct())).andReturn().getResponse().getStatus());
        String update = jdbc.sqlCalls.stream().filter(sql -> sql.contains("UPDATE public.urunler"))
            .findFirst().orElseThrow();
        assertTrue(update.contains("birim_fiyat = ?"));
        assertFalse(update.contains("mevcut_stok ="));
        assertArrayEquals(new Object[]{"UR-23", "Test Urunu", 7, 8,
            new BigDecimal("125.50"), 10, 23}, jdbc.updateArgs);
    }

    @Test
    void linkedProductsCannotBeDeletedButUnlinkedProductCan() throws Exception {
        user("ADMIN");
        jdbc.projectItems = 1;
        assertEquals(409, mvc.perform(delete("/api/urunler/23"))
            .andReturn().getResponse().getStatus());
        jdbc.projectItems = 0;
        jdbc.purchaseRequests = 1;
        assertEquals(409, mvc.perform(delete("/api/urunler/23"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.stream().noneMatch(sql -> sql.startsWith("DELETE FROM")));
        jdbc.purchaseRequests = 0;
        assertEquals(204, mvc.perform(delete("/api/urunler/23"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.contains("DELETE FROM public.urunler WHERE id = ?"));
    }

    @Test
    void invalidInputAndNonUtf8DatabaseDoNotInsertProducts() throws Exception {
        user("ADMIN");
        for (String body : new String[]{"{}", "{\"urun_kodu\":\"X\",\"urun_adi\":\"Y\",\"birim_fiyat\":-1}",
                "{\"urun_kodu\":\"X\",\"urun_adi\":\"Y\",\"birim_fiyat\":1.234}"}) {
            assertEquals(422, mvc.perform(post("/api/urunler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
        }
        jdbc.encoding = "SQL_ASCII";
        assertEquals(503, mvc.perform(post("/api/urunler").contentType("application/json")
            .content(validProduct())).andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.stream().noneMatch(sql -> sql.contains("INSERT INTO public.urunler")));
    }
}
