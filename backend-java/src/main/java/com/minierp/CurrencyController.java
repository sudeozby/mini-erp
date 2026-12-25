package com.minierp;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CurrencyController {
    private final AuthController auth;
    private final CurrencyService rates;
    public CurrencyController(AuthController auth,CurrencyService rates) {this.auth=auth;this.rates=rates;}
    @GetMapping("/api/kurlar")
    public CurrencyService.Rates latest(HttpServletRequest request,HttpServletResponse response) {
        if(!Set.of("ADMIN","PROJE_UZMANI").contains(auth.me(request,response).rol()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Kur görüntüleme yetkiniz yok.");
        response.setHeader("Cache-Control","no-store");
        return rates.latest();
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> error(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).header("Cache-Control","no-store")
            .body(Map.of("detail",e.getReason()));
    }
}
