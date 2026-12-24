package com.minierp;

import com.fasterxml.jackson.annotation.JsonIgnore;

// Bu kayit sunucu icindir; sifre ozeti JSON'a ve toString'e dahil edilmez.
public record DatabaseUser(
    int id,
    String kullaniciAdi,
    String adSoyad,
    String rol,
    boolean aktifMi,
    @JsonIgnore String sifreHash
) {
    @Override
    public String toString() {
        return "DatabaseUser[id=" + id + ", kullaniciAdi=" + kullaniciAdi
            + ", rol=" + rol + ", sifreHash=GIZLI]";
    }
}
