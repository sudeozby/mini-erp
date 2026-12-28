package com.minierp;

import org.springframework.jdbc.core.JdbcTemplate;

// Called inside the business operation's transaction; a failed operation leaves no success log.
final class AuditLog {
    private AuditLog() {}

    static void write(JdbcTemplate jdbc, AuthController.UserInfo actor,
                      String table, String event, String detail) {
        String description = "İşlemi yapan: " + actor.username() + " (#" + actor.id() + "). "
            + detail.replaceAll("[\\p{Cntrl}]", " ");
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES (?,?,?)",
            table, event, description);
    }
}
