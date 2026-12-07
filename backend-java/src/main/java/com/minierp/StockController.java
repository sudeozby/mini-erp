package com.minierp;

import jakarta.servlet.http.*;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class StockController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;
    public StockController(AuthController auth,JdbcTemplate jdbc) { this.auth=auth;this.jdbc=jdbc; }
    public record StockInput(Integer adet,String aciklama) {}
    private AuthController.UserInfo manager(HttpServletRequest req,HttpServletResponse res) {
        var user=auth.me(req,res);
        if(!Set.of("ADMIN","DEPO_SORUMLUSU").contains(user.rol()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Stok yönetimi yetkiniz yok.");
        if(!"UTF8".equals(jdbc.queryForObject("SHOW server_encoding",String.class)))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Stok işlemleri UTF8 veritabanı gerektirir.");
        return user;
    }
    @GetMapping("/api/kritik-stok")
    public List<Map<String,Object>> critical(HttpServletRequest req,HttpServletResponse res) {
        manager(req,res);
        return jdbc.queryForList("SELECT id,urun_kodu,urun_adi,mevcut_stok,kritik_esik FROM public.urunler WHERE mevcut_stok<kritik_esik ORDER BY mevcut_stok,id");
    }
    @PostMapping("/api/urunler/{id}/stok-girisi")
    @Transactional
    public Map<String,Object> receive(@PathVariable int id,@RequestBody StockInput input,HttpServletRequest req,HttpServletResponse res) {
        var actor=manager(req,res);
        if(id<=0 || input.adet()==null || input.adet()<=0 || input.aciklama()==null || input.aciklama().isBlank() || input.aciklama().strip().length()>250)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Pozitif adet ve en fazla 250 karakterlik açıklama gereklidir.");
        var rows=jdbc.queryForList("SELECT mevcut_stok FROM public.urunler WHERE id=? FOR UPDATE",Integer.class,id);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Ürün bulunamadı.");
        if(rows.getFirst()==null || (long)rows.getFirst()+input.adet()>Integer.MAX_VALUE)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Stok miktarı izin verilen sınırı aşıyor.");
        var updated=jdbc.queryForList("UPDATE public.urunler SET mevcut_stok=mevcut_stok+? WHERE id=? RETURNING id,urun_kodu,urun_adi,mevcut_stok,kritik_esik",input.adet(),id).getFirst();
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('urunler','STOK_GIRISI',?)",
            "Ürün #"+id+": "+input.adet()+" adet eklendi. Kullanıcı #"+actor.id()+". "+input.aciklama().strip());
        return updated;
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> requestError(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store").body(Map.of("detail",Objects.toString(e.getReason(),"İşlem reddedildi.")));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String,String>> database(DataAccessException e) {
        return ResponseEntity.status(503).body(Map.of("detail","Stok işlemi tamamlanamadı."));
    }
}
