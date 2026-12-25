package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PasswordRequestController {
    private final AuthController auth;
    private final PasswordRequestService requests;
    public PasswordRequestController(AuthController auth,PasswordRequestService requests) {this.auth=auth;this.requests=requests;}
    public record RequestInput(String kullanici_adi) {}
    @PostMapping("/api/sifre-talepleri")
    public ResponseEntity<Map<String,String>> request(@RequestBody RequestInput input) {
        String username=input.kullanici_adi()==null?"":input.kullanici_adi().strip();
        if(username.isEmpty() || username.length()>50) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"Kullanıcı adınızı girin.");
        requests.request(username);
        // Same response for unknown/inactive accounts; requesting does not reset a password.
        return accepted();
    }
    @PostMapping("/api/hesap/sifre-talebi")
    public ResponseEntity<Map<String,String>> own(HttpServletRequest req,HttpServletResponse res) {
        var user=auth.me(req,res);
        requests.request(user.username());
        return accepted();
    }
    @GetMapping("/api/sifre-talepleri")
    public List<Map<String,Object>> pending(HttpServletRequest req,HttpServletResponse res) {
        manager(req,res);return requests.pending();
    }
    @PostMapping("/api/sifre-talepleri/{id}/kapat")
    public Map<String,String> close(@PathVariable int id,HttpServletRequest req,HttpServletResponse res) {
        var admin=manager(req,res);requests.close(id,admin.id());return Map.of("mesaj","Talep kapatıldı; şifre değiştirilmedi.");
    }
    private AuthController.UserInfo manager(HttpServletRequest req,HttpServletResponse res) {
        var user=auth.me(req,res);
        if(!"ADMIN".equals(user.rol())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bu liste yalnızca yönetici içindir.");
        res.setHeader("Cache-Control","no-store");return user;
    }
    private ResponseEntity<Map<String,String>> accepted() {
        return ResponseEntity.accepted().header("Cache-Control","no-store").body(Map.of("mesaj","Hesabınız aktifse talebiniz yöneticiye iletildi. Mevcut şifreniz değiştirilmedi."));
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> error(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store").body(Map.of("detail",e.getReason()));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String,String>> databaseError(DataAccessException e) {
        return ResponseEntity.status(503).body(Map.of("detail","Talep işlemi şu anda tamamlanamıyor. Daha sonra tekrar deneyin."));
    }
}
