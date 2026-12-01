package com.minierp;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DatabaseStatusController {
    private final JdbcTemplate jdbcTemplate;

    public DatabaseStatusController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/api/database-status")
    @Transactional(readOnly = true)
    public Map<String, Object> status() {
        try {
            return jdbcTemplate.queryForMap(
                "SELECT current_database() AS veritabani, current_user AS kullanici, "
                + "current_setting('server_encoding') AS kodlama"
            );
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Veritabani baglantisi kurulamadi."
            );
        }
    }
}
