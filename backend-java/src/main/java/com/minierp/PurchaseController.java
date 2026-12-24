package com.minierp;
import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataAccessException;
@RestController
public class PurchaseController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;
    public PurchaseController(AuthController auth, JdbcTemplate jdbc) {this.auth=auth;this.jdbc=jdbc;}
    private void manager(HttpServletRequest req,HttpServletResponse res) {
        var user=auth.me(req,res);
        if(!Set.of("ADMIN","DEPO_SORUMLUSU").contains(user.rol()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Satın alma yetkiniz yok.");
    }
    @GetMapping("/api/satin-alma-talepleri")
    public List<Map<String,Object>> list(HttpServletRequest req,HttpServletResponse res) {
        manager(req,res);
        return jdbc.queryForList("""
            SELECT t.id,t.urun_id,u.urun_kodu,u.urun_adi,t.talep_edilen_adet,t.durum,
                   t.talep_tarihi,u.mevcut_stok,u.kritik_esik
            FROM public.satin_alma_talepleri t JOIN public.urunler u ON u.id=t.urun_id
            ORDER BY t.id DESC
            """);
    }
    private void waiting(int id) {
        if(id<=0) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Geçerli talep numarası girin.");
        var rows=jdbc.queryForList("SELECT durum FROM public.satin_alma_talepleri WHERE id=? FOR UPDATE",String.class,id);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Talep bulunamadı.");
        if(!"BEKLIYOR".equals(rows.getFirst())) throw new ResponseStatusException(HttpStatus.CONFLICT,"Talep daha önce işleme alınmış.");
    }
    @PostMapping("/api/satin-alma-talepleri/{id}/onay")
    @Transactional
    public ResponseEntity<Void> approve(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        manager(req,res);waiting(id);
        // Procedure sets ONAYLANDI, increments stock and writes its existing audit log.
        jdbc.update("CALL public.sp_satin_alma_onayla(?)",id);
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/api/satin-alma-talepleri/{id}/iptal")
    @Transactional
    public ResponseEntity<Void> cancel(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        manager(req,res);waiting(id);
        jdbc.update("UPDATE public.satin_alma_talepleri SET durum='IPTAL' WHERE id=?",id);
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('satin_alma_talepleri','IPTAL',?)","Talep #"+id+" iptal edildi; stok değiştirilmedi.");
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/api/islem-loglari")
    public List<Map<String,Object>> logs(HttpServletRequest req,HttpServletResponse res) {
        if(!"ADMIN".equals(auth.me(req,res).rol())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Kayıtları yalnızca yönetici görebilir.");
        return jdbc.queryForList("SELECT id,tablo_adi,islem_turu,aciklama,tarih FROM public.islem_loglari ORDER BY id DESC LIMIT 500");
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> error(ResponseStatusException e) {return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store").body(Map.of("detail",Objects.toString(e.getReason(),"İşlem reddedildi.")));}
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String,String>> databaseError(DataAccessException e) {return ResponseEntity.status(503).header("Cache-Control","no-store").body(Map.of("detail","Veritabanı işlemi tamamlanamadı; listeyi yenileyin."));}
}
