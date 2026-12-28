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
public class ProjectWorkflowController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;
    public ProjectWorkflowController(AuthController auth, JdbcTemplate jdbc) { this.auth=auth; this.jdbc=jdbc; }
    private ResponseStatusException denied() { return new ResponseStatusException(HttpStatus.FORBIDDEN,"Bu işlem için yetkiniz yok."); }
    private ResponseStatusException conflict(String text) { return new ResponseStatusException(HttpStatus.CONFLICT,text); }
    private void positive(Integer value) { if(value==null || value<=0) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Pozitif bir sayı girin."); }
    private Map<String,Object> project(int id, AuthController.UserInfo user, boolean lock, boolean field) {
        positive(id);
        if(!Set.of("ADMIN","PROJE_UZMANI","SAHA_EKIBI").contains(user.rol())) throw denied();
        if("SAHA_EKIBI".equals(user.rol()) && !field) throw denied();
        var rows=jdbc.queryForList("SELECT id,referans_no,proje_adi,durum,olusturan_id FROM public.projeler WHERE id=?"+(lock?" FOR UPDATE":""),id);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Proje bulunamadı.");
        var p=rows.getFirst();
        if("PROJE_UZMANI".equals(user.rol()) && !Objects.equals(p.get("olusturan_id"),user.id())) throw denied();
        if("SAHA_EKIBI".equals(user.rol()) && !Set.of("ONAYLANDI","TAMAMLANDI").contains(String.valueOf(p.get("durum")))) throw denied();
        return p;
    }
    private void draft(Map<String,Object> p) { if(!"TASLAK".equals(p.get("durum"))) throw conflict("Yalnızca taslak proje değiştirilebilir."); }
    private void total(int id) { jdbc.update("UPDATE public.projeler SET toplam_tutar=(SELECT COALESCE(SUM(adet*anlik_birim_fiyat),0) FROM public.proje_kalemleri WHERE proje_id=?) WHERE id=?",id,id); }
    private void log(int id,String action) { jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('projeler',?,?)",action,"Proje #"+id+": "+action); }
    @GetMapping("/api/proje-katalog")
    public List<Map<String,Object>> catalog(HttpServletRequest req,HttpServletResponse res) {
        var u=auth.me(req,res); if(!Set.of("ADMIN","PROJE_UZMANI").contains(u.rol())) throw denied();
        return jdbc.queryForList("SELECT id,urun_kodu,urun_adi,birim_fiyat,mevcut_stok FROM public.urunler ORDER BY id");
    }
    @GetMapping("/api/saha/projeler")
    public List<Map<String,Object>> fieldProjects(HttpServletRequest req,HttpServletResponse res) {
        var u=auth.me(req,res); if(!Set.of("ADMIN","SAHA_EKIBI").contains(u.rol())) throw denied();
        return jdbc.queryForList("SELECT id,referans_no,proje_adi,durum FROM public.projeler WHERE durum IN ('ONAYLANDI','TAMAMLANDI') ORDER BY id DESC");
    }
    @GetMapping("/api/projeler/{id}/kalemler")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> items(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        project(id,auth.me(req,res),false,false);
        return jdbc.queryForList("SELECT pk.id,pk.urun_id,u.urun_kodu,u.urun_adi,pk.adet,pk.anlik_birim_fiyat,pk.adet*pk.anlik_birim_fiyat AS satir_toplami FROM public.proje_kalemleri pk JOIN public.urunler u ON u.id=pk.urun_id WHERE pk.proje_id=? ORDER BY pk.id",id);
    }
    public record ItemInput(Integer urun_id,Integer adet) {}
    public record Quantity(Integer adet) {}
    @PostMapping("/api/projeler/{id}/kalemler")
    @Transactional
    public ResponseEntity<Void> add(@PathVariable int id,@RequestBody ItemInput data,HttpServletRequest req,HttpServletResponse res) {
        var actor=auth.me(req,res); draft(project(id,actor,true,false)); positive(data.urun_id()); positive(data.adet());
        var stocks=jdbc.queryForList("SELECT mevcut_stok FROM public.urunler WHERE id=? FOR UPDATE",Integer.class,data.urun_id());
        if(stocks.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Ürün bulunamadı.");
        if(stocks.getFirst()==null || stocks.getFirst()<data.adet()) throw conflict("Yetersiz stok.");
        // Existing stored procedure creates the line, reserves stock and recalculates total.
        jdbc.update("CALL public.sp_projeye_urun_ekle(?,?,?)",id,data.urun_id(),data.adet());
        AuditLog.write(jdbc,actor,"proje_kalemleri","EKLEME","Proje #"+id+", ürün #"+data.urun_id()+": "+data.adet()+" adet eklendi; stok ayrıldı.");
        return ResponseEntity.status(201).build();
    }
    private Map<String,Object> item(int id,int item) {
        positive(item);
        var rows=jdbc.queryForList("SELECT urun_id,adet FROM public.proje_kalemleri WHERE proje_id=? AND id=? FOR UPDATE",id,item);
        if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Kalem bulunamadı.");
        return rows.getFirst();
    }
    @PutMapping("/api/projeler/{id}/kalemler/{itemId}")
    @Transactional
    public ResponseEntity<Void> quantity(@PathVariable int id,@PathVariable int itemId,@RequestBody Quantity data,HttpServletRequest req,HttpServletResponse res) {
        var actor=auth.me(req,res); draft(project(id,actor,true,false)); positive(data.adet()); var line=item(id,itemId);
        int difference=data.adet()-((Number)line.get("adet")).intValue();
        var stock=jdbc.queryForList("SELECT mevcut_stok FROM public.urunler WHERE id=? FOR UPDATE",Integer.class,line.get("urun_id"));
        if(stock.isEmpty() || stock.getFirst()==null || stock.getFirst()<difference) throw conflict("Yetersiz stok.");
        jdbc.update("UPDATE public.urunler SET mevcut_stok=mevcut_stok-? WHERE id=?",difference,line.get("urun_id"));
        jdbc.update("UPDATE public.proje_kalemleri SET adet=? WHERE proje_id=? AND id=?",data.adet(),id,itemId); total(id);
        AuditLog.write(jdbc,actor,"proje_kalemleri","GUNCELLEME","Proje #"+id+", kalem #"+itemId+": adet "+line.get("adet")+" -> "+data.adet()+"; stok farkı işlendi.");
        return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/api/projeler/{id}/kalemler/{itemId}")
    @Transactional
    public ResponseEntity<Void> remove(@PathVariable int id,@PathVariable int itemId,HttpServletRequest req,HttpServletResponse res) {
        var actor=auth.me(req,res); draft(project(id,actor,true,false)); var line=item(id,itemId);
        jdbc.queryForList("SELECT id FROM public.urunler WHERE id=? FOR UPDATE",Integer.class,line.get("urun_id"));
        jdbc.update("UPDATE public.urunler SET mevcut_stok=mevcut_stok+? WHERE id=?",line.get("adet"),line.get("urun_id"));
        jdbc.update("DELETE FROM public.proje_kalemleri WHERE proje_id=? AND id=?",id,itemId); total(id);
        AuditLog.write(jdbc,actor,"proje_kalemleri","SILME","Proje #"+id+", kalem #"+itemId+" çıkarıldı; "+line.get("adet")+" adet stok iade edildi.");
        return ResponseEntity.noContent().build();
    }
    public record StateInput(String durum) {}
    @PostMapping("/api/projeler/{id}/durum")
    @Transactional
    public ResponseEntity<Void> state(@PathVariable int id,@RequestBody StateInput data,HttpServletRequest req,HttpServletResponse res) {
        var user=auth.me(req,res); var p=project(id,user,true,true); String old=String.valueOf(p.get("durum")); String next=data.durum();
        if(next==null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Durum gereklidir.");
        boolean admin="ADMIN".equals(user.rol());
        if("ONAYLANDI".equals(next)) {
            if(!admin && !"PROJE_UZMANI".equals(user.rol())) throw denied(); draft(p);
            Integer count=jdbc.queryForObject("SELECT count(*) FROM public.proje_kalemleri WHERE proje_id=?",Integer.class,id);
            if(count==null || count==0) throw conflict("Boş proje onaylanamaz.");
        } else if("TAMAMLANDI".equals(next)) {
            if(!admin && !"SAHA_EKIBI".equals(user.rol())) throw denied();
            if(!"ONAYLANDI".equals(old)) throw conflict("Yalnızca onaylı proje tamamlanabilir.");
        } else if("IPTAL".equals(next)) {
            if(!admin && !"PROJE_UZMANI".equals(user.rol())) throw denied();
            if(!Set.of("TASLAK","ONAYLANDI").contains(old)) throw conflict("Bu proje iptal edilemez.");
            if("ONAYLANDI".equals(old) && !admin) throw denied();
            // Lock products in consistent order; aggregate repeated product lines for one refund.
            jdbc.queryForList("SELECT id FROM public.urunler WHERE id IN (SELECT urun_id FROM public.proje_kalemleri WHERE proje_id=?) ORDER BY id FOR UPDATE",Integer.class,id);
            jdbc.update("UPDATE public.urunler u SET mevcut_stok=u.mevcut_stok+x.adet FROM (SELECT urun_id,SUM(adet)::int adet FROM public.proje_kalemleri WHERE proje_id=? GROUP BY urun_id) x WHERE u.id=x.urun_id",id);
        } else throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Geçersiz durum.");
        jdbc.update("UPDATE public.projeler SET durum=? WHERE id=?",next,id); log(id,next);
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/api/projeler/{id}/teklif")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> quote(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        project(id,auth.me(req,res),false,false);
        return jdbc.queryForList("SELECT * FROM public.vw_proje_teklif_ozeti WHERE proje_id=?",id);
    }
    @GetMapping("/api/projeler/{id}/malzemeler")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> materials(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        var u=auth.me(req,res); var p=project(id,u,false,true);
        if(!Set.of("ONAYLANDI","TAMAMLANDI").contains(String.valueOf(p.get("durum")))) throw conflict("Malzeme listesi yalnızca onaylı projede açılır.");
        return jdbc.queryForList("SELECT proje_id,referans_no,proje_adi,durum,musteri_firma,sehir,yetkili_kisi,telefon,urun_kodu,urun_adi,kategori_adi,adet FROM public.vw_saha_malzeme_listesi WHERE proje_id=?",id);
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> error(ResponseStatusException e) {return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store").body(Map.of("detail",Objects.toString(e.getReason(),"İşlem reddedildi.")));}
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String,String>> databaseError(DataAccessException e) {return ResponseEntity.status(409).body(Map.of("detail","İşlem tamamlanamadı. Listeyi yenileyip tekrar deneyin."));}
}
