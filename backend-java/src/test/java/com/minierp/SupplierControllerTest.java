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

class SupplierControllerTest {
    private AuthController auth;
    private RecordingJdbc jdbc;
    private MockMvc mvc;

    // SQL'i kaydeder; testler gerçek tedarikçi veya ürün kayıtlarını değiştirmez.
    static class RecordingJdbc extends JdbcTemplate {
        final List<String> sqlCalls = new ArrayList<>();
        String encoding = "UTF8";
        Object[] insertArgs;
        Object[] updateArgs;
        int linkedProducts;
        boolean supplierExists = true;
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
            if (sql.contains("INSERT INTO public.tedarikciler")) {
                insertArgs = args;
                if (duplicateName) throw new DataIntegrityViolationException("unique constraint");
                return mapped(mapper, supplierRow((String) args[0], (String) args[1]));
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
            if (sql.contains("UPDATE public.tedarikciler")) {
                updateArgs = args;
                return supplierExists
                    ? List.of(mapped(mapper, supplierRow((String) args[0], (String) args[1])))
                    : List.of();
            }
            if (sql.contains("FOR UPDATE")) {
                return supplierExists
                    ? List.of(mapped(mapper, supplierRow("Anadolu Teknoloji A.Ş.", null)))
                    : List.of();
            }
            if (sql.contains("FROM public.tedarikciler")) {
                return List.of(mapped(mapper,
                    supplierRow("Anadolu Teknoloji A.Ş.", "info@anadolutek.com")));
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

        private static ResultSet supplierRow(String name, String contact) {
            try {
                ResultSet row = mock(ResultSet.class);
                when(row.getInt("id")).thenReturn(8);
                when(row.getString("tedarikci_adi")).thenReturn(name);
                when(row.getString("iletisim")).thenReturn(contact);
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
        mvc = MockMvcBuilders.standaloneSetup(new SupplierController(auth, jdbc)).build();
    }

    private void user(String role) {
        when(auth.me(any(), any())).thenReturn(
            new AuthController.UserInfo(42, "test", "Test Kullanıcı", role));
    }

    @Test
    void adminAndWarehouseCanListSuppliers() throws Exception {
        for (String role : new String[]{"ADMIN", "DEPO_SORUMLUSU"}) {
            user(role);
            var result = mvc.perform(get("/api/tedarikciler")).andReturn().getResponse();
            assertEquals(200, result.getStatus());
            assertTrue(result.getContentAsString(StandardCharsets.UTF_8)
                .contains("\"tedarikci_adi\":\"Anadolu Teknoloji A.Ş.\""));
        }
    }

    @Test
    void otherRolesAndMissingSessionCannotRunSupplierSql() throws Exception {
        for (String role : new String[]{"PROJE_UZMANI", "SAHA_EKIBI"}) {
            user(role);
            assertEquals(403, mvc.perform(get("/api/tedarikciler"))
                .andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(post("/api/tedarikciler").contentType("application/json")
                .content("{\"tedarikci_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(put("/api/tedarikciler/8").contentType("application/json")
                .content("{\"tedarikci_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
            assertEquals(403, mvc.perform(delete("/api/tedarikciler/8"))
                .andReturn().getResponse().getStatus());
        }
        when(auth.me(any(), any())).thenThrow(
            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Lütfen giriş yapın."));
        assertEquals(401, mvc.perform(get("/api/tedarikciler"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.isEmpty());
    }

    @Test
    void createTrimsTurkishNameAndContact() throws Exception {
        user("DEPO_SORUMLUSU");
        var result = mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"  Örnek Tedarikçi  \",\"iletisim\":\"  0312 100 00 00  \"}"
                .getBytes(StandardCharsets.UTF_8))).andReturn().getResponse();
        assertEquals(201, result.getStatus());
        assertTrue(result.getContentAsString(StandardCharsets.UTF_8)
            .contains("\"tedarikci_adi\":\"Örnek Tedarikçi\""));
        assertArrayEquals(new Object[]{"Örnek Tedarikçi", "0312 100 00 00"}, jdbc.insertArgs);
    }

    @Test
    void emptyContactBecomesNullAndInvalidInputIsRejected() throws Exception {
        user("ADMIN");
        assertEquals(201, mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Yeni\",\"iletisim\":\"   \"}"))
            .andReturn().getResponse().getStatus());
        assertArrayEquals(new Object[]{"Yeni", null}, jdbc.insertArgs);
        jdbc.insertArgs = null;
        for (String body : new String[]{"{}", "{\"tedarikci_adi\":\"   \"}",
                "{\"tedarikci_adi\":\"" + "A".repeat(151) + "\"}",
                "{\"tedarikci_adi\":\"Yeni\",\"iletisim\":\"" + "B".repeat(151) + "\"}"}) {
            assertEquals(422, mvc.perform(post("/api/tedarikciler").contentType("application/json")
                .content(body)).andReturn().getResponse().getStatus());
        }
        assertNull(jdbc.insertArgs);
    }

    @Test
    void nonUtf8AndDuplicateNameAreRejected() throws Exception {
        user("ADMIN");
        jdbc.encoding = "SQL_ASCII";
        assertEquals(503, mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
        assertNull(jdbc.insertArgs);
        jdbc.encoding = "UTF8";
        jdbc.duplicateName = true;
        assertEquals(409, mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Anadolu Teknoloji A.Ş.\"}"
                .getBytes(StandardCharsets.UTF_8))).andReturn().getResponse().getStatus());
    }

    @Test
    void updateUsesIdAndMissingSupplierReturns404() throws Exception {
        user("ADMIN");
        var result = mvc.perform(put("/api/tedarikciler/8").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Yeni Firma\",\"iletisim\":\"0312 100 00 00\"}"))
            .andReturn().getResponse();
        assertEquals(200, result.getStatus());
        assertArrayEquals(new Object[]{"Yeni Firma", "0312 100 00 00", 8}, jdbc.updateArgs);
        jdbc.supplierExists = false;
        assertEquals(404, mvc.perform(put("/api/tedarikciler/999").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Yeni\"}")).andReturn().getResponse().getStatus());
    }

    @Test
    void linkedSupplierCannotBeDeletedAndUnlinkedSupplierCan() throws Exception {
        user("ADMIN");
        jdbc.linkedProducts = 2;
        assertEquals(409, mvc.perform(delete("/api/tedarikciler/8"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.stream().noneMatch(sql -> sql.startsWith("DELETE FROM")));
        jdbc.linkedProducts = 0;
        assertEquals(204, mvc.perform(delete("/api/tedarikciler/8"))
            .andReturn().getResponse().getStatus());
        assertTrue(jdbc.sqlCalls.contains("DELETE FROM public.tedarikciler WHERE id = ?"));
        jdbc.supplierExists = false;
        assertEquals(404, mvc.perform(delete("/api/tedarikciler/999"))
            .andReturn().getResponse().getStatus());
    }

    @Test
    void supplierContactAcceptsPhoneAndRejectsEmail() throws Exception {
        user("ADMIN");
        assertEquals(201,mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Firma\",\"iletisim\":\"0312 111 22 33\"}"))
            .andReturn().getResponse().getStatus());
        assertArrayEquals(new Object[]{"Firma","0312 111 22 33"},jdbc.insertArgs);
        jdbc.insertArgs=null;
        assertEquals(422,mvc.perform(post("/api/tedarikciler").contentType("application/json")
            .content("{\"tedarikci_adi\":\"Firma\",\"iletisim\":\"mail@firma.com\"}"))
            .andReturn().getResponse().getStatus());
        assertNull(jdbc.insertArgs);
    }
}
