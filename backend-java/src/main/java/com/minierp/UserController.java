package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class UserController {
    private final AuthController auth;
    private final JdbcTemplate jdbc;
    private final PasswordHasher passwords;
    private static final Set<String> ROLES = Set.of("ADMIN", "PROJE_UZMANI", "DEPO_SORUMLUSU", "SAHA_EKIBI");
    private static final String FIELDS = "id,kullanici_adi,ad_soyad,rol,aktif_mi";
    public UserController(AuthController auth, JdbcTemplate jdbc, PasswordHasher passwords) {
        this.auth=auth; this.jdbc=jdbc; this.passwords=passwords;
    }
    public record UserInput(String kullanici_adi, String ad_soyad, String rol, Boolean aktif_mi) {}
    public record CreateUser(String kullanici_adi, String ad_soyad, String rol, String sifre) {
        @Override public String toString() { return "CreateUser[sifre=GIZLI]"; }
    }
    private ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status,message); }
    private AuthController.UserInfo admin(HttpServletRequest req, HttpServletResponse res) {
        var user=auth.me(req,res);
        if (!"ADMIN".equals(user.rol())) throw error(HttpStatus.FORBIDDEN,"Kullanıcı yönetimi yalnızca admin içindir.");
        if (!"UTF8".equals(jdbc.queryForObject("SHOW server_encoding",String.class)))
            throw error(HttpStatus.SERVICE_UNAVAILABLE,"Kullanıcı yönetimi UTF8 veritabanı gerektirir.");
        return user;
    }
    private void validate(String username, String name, String role) {
        if (username==null || !username.strip().matches("[A-Za-z0-9_.-]{1,50}") || name==null || name.isBlank()
                || name.strip().codePointCount(0,name.strip().length())>100 || role==null || !ROLES.contains(role))
            throw error(HttpStatus.UNPROCESSABLE_ENTITY,"Kullanıcı adı 1–50 harf/rakam veya _ . - içermeli; ad soyad ve geçerli rol gereklidir.");
    }
    @GetMapping("/api/kullanicilar")
    public List<Map<String,Object>> list(HttpServletRequest req,HttpServletResponse res) {
        admin(req,res);
        return jdbc.queryForList("SELECT "+FIELDS+" FROM public.kullanicilar ORDER BY id");
    }
    @PostMapping("/api/kullanicilar")
    @Transactional
    public ResponseEntity<Map<String,Object>> create(@RequestBody CreateUser data,HttpServletRequest req,HttpServletResponse res) {
        var actor=admin(req,res); validate(data.kullanici_adi(),data.ad_soyad(),data.rol());
        if(data.sifre()==null || data.sifre().isBlank() || data.sifre().length()<8 || data.sifre().length()>256)
            throw error(HttpStatus.UNPROCESSABLE_ENTITY,"Yeni kullanıcı şifresi 8–256 karakter olmalıdır.");
        var row=jdbc.queryForList("INSERT INTO public.kullanicilar(kullanici_adi,ad_soyad,rol,sifre_hash,aktif_mi) VALUES (?,?,?,?,TRUE) RETURNING "+FIELDS,
            data.kullanici_adi().strip(),data.ad_soyad().strip(),data.rol(),passwords.hash(data.sifre())).getFirst();
        AuditLog.write(jdbc,actor,"kullanicilar","EKLEME","Kullanıcı #"+row.get("id")+" ("+row.get("kullanici_adi")+") oluşturuldu. Rol: "+row.get("rol")+".");
        return ResponseEntity.status(201).body(row);
    }
    // Aynı anda iki admin kapatıldığında da en az bir aktif admin kalır.
    private Map<String,Object> locked(int id) {
        if(id<=0) throw error(HttpStatus.UNPROCESSABLE_ENTITY,"Geçerli kullanıcı numarası gereklidir.");
        jdbc.queryForList("SELECT id FROM public.kullanicilar WHERE rol='ADMIN' AND aktif_mi=TRUE ORDER BY id FOR UPDATE");
        var rows=jdbc.queryForList("SELECT "+FIELDS+" FROM public.kullanicilar WHERE id=? FOR UPDATE",id);
        if(rows.isEmpty()) throw error(HttpStatus.NOT_FOUND,"Kullanıcı bulunamadı.");
        return rows.getFirst();
    }
    private void protectLastAdmin(Map<String,Object> old, boolean remainsAdmin) {
        if ("ADMIN".equals(old.get("rol")) && Boolean.TRUE.equals(old.get("aktif_mi")) && !remainsAdmin) {
            Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM public.kullanicilar WHERE rol='ADMIN' AND aktif_mi=TRUE",Integer.class);
            if(count==null || count<=1) throw error(HttpStatus.CONFLICT,"Son aktif admin kapatılamaz veya silinemez.");
        }
    }
    @PutMapping("/api/kullanicilar/{id}")
    @Transactional
    public Map<String,Object> update(@PathVariable int id,@RequestBody UserInput data,HttpServletRequest req,HttpServletResponse res) {
        var actor=admin(req,res); validate(data.kullanici_adi(),data.ad_soyad(),data.rol());
        if(data.aktif_mi()==null) throw error(HttpStatus.UNPROCESSABLE_ENTITY,"Aktiflik bilgisi gereklidir.");
        var old=locked(id);
        if(actor.id()==id && (!data.aktif_mi() || !"ADMIN".equals(data.rol())))
            throw error(HttpStatus.CONFLICT,"Kendi admin yetkinizi kaldıramaz veya hesabınızı kapatamazsınız.");
        protectLastAdmin(old,data.aktif_mi() && "ADMIN".equals(data.rol()));
        var updated=jdbc.queryForList("UPDATE public.kullanicilar SET kullanici_adi=?,ad_soyad=?,rol=?,aktif_mi=? WHERE id=? RETURNING "+FIELDS,
            data.kullanici_adi().strip(),data.ad_soyad().strip(),data.rol(),data.aktif_mi(),id).getFirst();
        AuditLog.write(jdbc,actor,"kullanicilar","GUNCELLEME","Kullanıcı #"+id+" ("+data.kullanici_adi().strip()+") güncellendi. Rol: "+old.get("rol")+" -> "+data.rol()+". Aktif: "+old.get("aktif_mi")+" -> "+data.aktif_mi()+".");
        return updated;
    }
    @DeleteMapping("/api/kullanicilar/{id}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        var actor=admin(req,res); var old=locked(id);
        if(actor.id()==id) throw error(HttpStatus.CONFLICT,"Kendi hesabınızı silemezsiniz.");
        protectLastAdmin(old,false);
        // ON DELETE SET NULL yerine proje geçmişindeki kullanıcı bağlantısını koruruz.
        if(jdbc.queryForObject("SELECT COUNT(*) FROM public.projeler WHERE olusturan_id=?",Integer.class,id)>0)
            throw error(HttpStatus.CONFLICT,"Projesi bulunan kullanıcı silinemez; hesabı pasife alabilirsiniz.");
        jdbc.update("DELETE FROM public.kullanicilar WHERE id=?",id);
        AuditLog.write(jdbc,actor,"kullanicilar","SILME","Kullanıcı #"+id+" ("+Objects.toString(old.get("kullanici_adi"),"")+"), rol: "+old.get("rol")+" silindi.");
        return ResponseEntity.noContent().build();
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> requestError(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store").body(Map.of("detail",Objects.toString(e.getReason(),"İşlem reddedildi.")));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String,String>> constraint(DataIntegrityViolationException e) {
        return ResponseEntity.status(409).body(Map.of("detail","Kullanıcı adı kullanımda veya kullanıcıya bağlı kayıt var."));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String,String>> database(DataAccessException e) {
        return ResponseEntity.status(503).body(Map.of("detail","Kullanıcı işlemi tamamlanamadı."));
    }
}
