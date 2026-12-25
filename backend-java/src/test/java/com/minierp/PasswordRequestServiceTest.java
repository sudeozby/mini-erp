package com.minierp;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
class PasswordRequestServiceTest {
 JdbcTemplate jdbc;UserRepository users;PasswordRequestService service;
 @BeforeEach void setup(){jdbc=mock(JdbcTemplate.class);users=mock(UserRepository.class);service=new PasswordRequestService(jdbc,users);when(users.findByUsername("proje1")).thenReturn(Optional.of(new DatabaseUser(2,"proje1","Proje","PROJE_UZMANI",true,"HASH")));when(jdbc.queryForList(anyString(),eq(Integer.class),eq(2))).thenReturn(List.of(2));when(jdbc.queryForList(anyString(),eq(String.class),eq("[HESAP:2] %"))).thenReturn(List.of());when(jdbc.queryForObject(anyString(),eq(Integer.class),eq("[HESAP:2] %"))).thenReturn(0);}
 @Test void requestCreatesOnlyAuditEvent(){service.request("proje1");verify(jdbc).update(contains("'SIFRE_TALEBI'"),eq("[HESAP:2] Şifre sıfırlama talebi alındı; yönetici kimliği ayrıca doğrulamalıdır."));verify(jdbc,never()).update(contains("UPDATE public.kullanicilar"),any(Object[].class));}
 @Test void unknownAccountDoesNotCreateEvent(){when(users.findByUsername("missing")).thenReturn(Optional.empty());service.request("missing");verifyNoInteractions(jdbc);}
 @Test void disabledAccountDoesNotCreateEvent(){when(users.findByUsername("proje1")).thenReturn(Optional.of(new DatabaseUser(2,"proje1","Proje","PROJE_UZMANI",false,"HASH")));service.request("proje1");verifyNoInteractions(jdbc);}
 @Test void pendingRequestIsNotDuplicated(){when(jdbc.queryForList(anyString(),eq(String.class),eq("[HESAP:2] %"))).thenReturn(List.of("SIFRE_TALEBI"));service.request("proje1");verify(jdbc,never()).update(anyString(),any(Object[].class));}
 @Test void recentClosedRequestIsRateLimited(){when(jdbc.queryForObject(anyString(),eq(Integer.class),eq("[HESAP:2] %"))).thenReturn(1);service.request("proje1");verify(jdbc,never()).update(anyString(),any(Object[].class));}
 @Test void closeDoesNotResetPassword(){when(jdbc.queryForList(anyString(),eq(String.class),eq("[HESAP:2] %"))).thenReturn(List.of("SIFRE_TALEBI"));service.close(2,1);verify(jdbc).update(contains("'TALEP_KAPATMA'"),eq("[HESAP:2] Şifre talebi yönetici #1 tarafından kapatıldı; şifre değiştirilmedi."));}
 @Test void absentRequestCannotBeClosed(){assertEquals(409,assertThrows(ResponseStatusException.class,()->service.close(2,1)).getStatusCode().value());verify(jdbc,never()).update(anyString(),any(Object[].class));}
}
