package com.minierp;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordRequestService {
    static final String EVENTS="'SIFRE_TALEBI','TALEP_KAPATMA','SIFRE_SIFIRLAMA','SIFRE_DEGISTIRME'";
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    public PasswordRequestService(JdbcTemplate jdbc,UserRepository users) {this.jdbc=jdbc;this.users=users;}
    private String marker(int id) {return "[HESAP:"+id+"] %";}
    private boolean lock(int id) {
        return !jdbc.queryForList("SELECT id FROM public.kullanicilar WHERE id=? AND aktif_mi=TRUE FOR UPDATE",Integer.class,id).isEmpty();
    }
    private boolean waiting(int id) {
        var events=jdbc.queryForList("SELECT islem_turu FROM public.islem_loglari WHERE tablo_adi='kullanicilar' AND islem_turu IN ("+EVENTS+") AND aciklama LIKE ? ORDER BY id DESC LIMIT 1",String.class,marker(id));
        return !events.isEmpty() && "SIFRE_TALEBI".equals(events.getFirst());
    }
    // Lifecycle events remain in the audit log, including requests that were closed.
    @Transactional
    public void request(String username) {
        var account=users.findByUsername(username).orElse(null);
        if(account==null || !account.aktifMi() || !lock(account.id()) || waiting(account.id())) return;
        Integer recent=jdbc.queryForObject("SELECT COUNT(*) FROM public.islem_loglari WHERE tablo_adi='kullanicilar' AND islem_turu='SIFRE_TALEBI' AND aciklama LIKE ? AND tarih>CURRENT_TIMESTAMP-INTERVAL '15 minutes'",Integer.class,marker(account.id()));
        if(recent!=null && recent>0) return;
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('kullanicilar','SIFRE_TALEBI',?)",
            "[HESAP:"+account.id()+"] Şifre sıfırlama talebi alındı; yönetici kimliği ayrıca doğrulamalıdır.");
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> pending() {
        return jdbc.queryForList("""
            SELECT k.id AS kullanici_id,k.kullanici_adi,k.ad_soyad,t.id AS talep_id,t.tarih AS talep_tarihi
            FROM public.kullanicilar k
            JOIN LATERAL (
                SELECT id,islem_turu,tarih FROM public.islem_loglari
                WHERE tablo_adi='kullanicilar' AND aciklama LIKE '[HESAP:'||k.id||'] %'
                AND islem_turu IN ('SIFRE_TALEBI','TALEP_KAPATMA','SIFRE_SIFIRLAMA','SIFRE_DEGISTIRME')
                ORDER BY id DESC LIMIT 1
            ) t ON t.islem_turu='SIFRE_TALEBI'
            WHERE k.aktif_mi=TRUE ORDER BY t.id
            """);
    }
    @Transactional
    public void close(int id,int actor) {
        if(!lock(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Aktif kullanıcı bulunamadı.");
        if(!waiting(id)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Bekleyen şifre talebi bulunmuyor.");
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('kullanicilar','TALEP_KAPATMA',?)",
            "[HESAP:"+id+"] Şifre talebi yönetici #"+actor+" tarafından kapatıldı; şifre değiştirilmedi.");
    }
}
