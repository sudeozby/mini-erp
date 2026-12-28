package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PasswordController {
    private final AuthController auth;
    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final PasswordHasher hasher;
    private final PasswordVerifier verifier;
    public PasswordController(AuthController auth, UserRepository users, JdbcTemplate jdbc, PasswordHasher hasher, PasswordVerifier verifier) {
        this.auth=auth;this.users=users;this.jdbc=jdbc;this.hasher=hasher;this.verifier=verifier;
    }
    public record PasswordInput(String mevcut_sifre, String yeni_sifre, String tekrar) {
        @Override public String toString(){return "PasswordInput[GIZLI]";}
    }
    private void validate(PasswordInput input) {
        if(input.mevcut_sifre()==null || input.mevcut_sifre().isEmpty() || input.mevcut_sifre().length()>256 || input.yeni_sifre()==null || input.yeni_sifre().isBlank() || input.yeni_sifre().length()<8 || input.yeni_sifre().length()>256 || !Objects.equals(input.yeni_sifre(),input.tekrar()))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Yeni şifre 8–256 karakter olmalı ve tekrarıyla eşleşmelidir.");
    }
    private void current(PasswordInput input,String hash) {
        if(!verifier.verify(input.mevcut_sifre(),hash))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Mevcut şifre hatalı.");
    }
    private void update(int id,String password,String action,int actor) {
        jdbc.update("UPDATE public.kullanicilar SET sifre_hash=? WHERE id=?",hasher.hash(password),id);
        jdbc.update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('kullanicilar',?,?)",action,"[HESAP:"+id+"] Kullanıcı #"+actor+" tarafından şifre yenilendi.");
    }
    @PostMapping("/api/hesap/sifre")
    @Transactional
    public Map<String,String> change(@RequestBody PasswordInput input,HttpServletRequest req,HttpServletResponse res) {
        var actor=auth.me(req,res);validate(input);
        var rows=jdbc.queryForList("SELECT sifre_hash FROM public.kullanicilar WHERE id=? FOR UPDATE",String.class,actor.id());
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Kullanıcı bulunamadı.");
        current(input,rows.getFirst());
        if(verifier.verify(input.yeni_sifre(),rows.getFirst()))throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Yeni şifre eskisinden farklı olmalı.");
        update(actor.id(),input.yeni_sifre(),"SIFRE_DEGISTIRME",actor.id());
        auth.logout(req,res);
        return Map.of("mesaj","Şifreniz değişti. Yeni şifrenizle giriş yapın.");
    }
    @PostMapping("/api/kullanicilar/{id}/sifre-sifirla")
    @Transactional
    public Map<String,String> reset(@PathVariable int id,@RequestBody PasswordInput input,HttpServletRequest req,HttpServletResponse res) {
        var actor=auth.me(req,res);
        if(!"ADMIN".equals(actor.rol()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Yalnızca yönetici şifre sıfırlayabilir.");
        if(id<=0 || id==actor.id())throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Kendi şifrenizi Hesabım ekranından değiştirin.");
        validate(input);
        var admin=users.findById(actor.id()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        current(input,admin.sifreHash());
        var rows=jdbc.queryForList("SELECT sifre_hash FROM public.kullanicilar WHERE id=? FOR UPDATE",String.class,id);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Kullanıcı bulunamadı.");
        if(verifier.verify(input.yeni_sifre(),rows.getFirst()))throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Öncekinden farklı bir geçici şifre belirleyin.");
        update(id,input.yeni_sifre(),"SIFRE_SIFIRLAMA",actor.id());
        return Map.of("mesaj","Geçici şifre atandı. Kullanıcı bir sonraki girişte değiştirmelidir.");
    }
    @ExceptionHandler(DataAccessException.class)
    public org.springframework.http.ResponseEntity<Map<String,String>> databaseError(DataAccessException e) {
        return org.springframework.http.ResponseEntity.status(503).header("Cache-Control","no-store")
            .body(Map.of("detail","Şifre işlemi şu anda tamamlanamıyor. Daha sonra tekrar deneyin."));
    }
    @ExceptionHandler(ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<Map<String,String>> error(ResponseStatusException e){return org.springframework.http.ResponseEntity.status(e.getStatusCode()).body(Map.of("detail",Objects.toString(e.getReason(),"İşlem reddedildi.")));}
}
