package com.minierp;
import java.util.*;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PasswordControllerTest {
 AuthController auth;UserRepository users;JdbcTemplate jdbc;PasswordHasher hasher;PasswordVerifier verifier;PasswordController controller;HttpServletRequest req;HttpServletResponse res;
 PasswordController.PasswordInput input=new PasswordController.PasswordInput("old","NewPassword12","NewPassword12");
 @BeforeEach void setup(){auth=mock(AuthController.class);users=mock(UserRepository.class);jdbc=mock(JdbcTemplate.class);hasher=mock(PasswordHasher.class);verifier=mock(PasswordVerifier.class);req=mock(HttpServletRequest.class);res=mock(HttpServletResponse.class);controller=new PasswordController(auth,users,jdbc,hasher,verifier);when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"admin","Admin","ADMIN"));when(jdbc.queryForList("SELECT sifre_hash FROM public.kullanicilar WHERE id=? FOR UPDATE",String.class,1)).thenReturn(List.of("HASH"));when(jdbc.queryForList("SELECT sifre_hash FROM public.kullanicilar WHERE id=? FOR UPDATE",String.class,2)).thenReturn(List.of("TARGET"));when(users.findById(1)).thenReturn(Optional.of(new DatabaseUser(1,"admin","Admin","ADMIN",true,"HASH")));when(verifier.verify("old","HASH")).thenReturn(true);when(hasher.hash("NewPassword12")).thenReturn("NEW_HASH");}
 int status(Runnable r){return assertThrows(ResponseStatusException.class,r::run).getStatusCode().value();}
 @Test void userChangesOwnPasswordAndLogsOut(){controller.change(input,req,res);verify(jdbc).update("UPDATE public.kullanicilar SET sifre_hash=? WHERE id=?","NEW_HASH",1);verify(auth).logout(req,res);}
 @Test void wrongCurrentPasswordWritesNothing(){when(verifier.verify("old","HASH")).thenReturn(false);assertEquals(403,status(()->controller.change(input,req,res)));verifyNoInteractions(hasher);}
 @Test void weakOrMismatchedPasswordWritesNothing(){assertEquals(422,status(()->controller.change(new PasswordController.PasswordInput("old","short","short"),req,res)));assertEquals(422,status(()->controller.change(new PasswordController.PasswordInput("old","NewPassword12","different"),req,res)));verifyNoInteractions(jdbc,hasher);}
 @Test void samePasswordRejected(){when(verifier.verify("NewPassword12","HASH")).thenReturn(true);assertEquals(422,status(()->controller.change(input,req,res)));verifyNoInteractions(hasher);}
 @Test void onlyAdminMayReset(){when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(2,"p","P","PROJE_UZMANI"));assertEquals(403,status(()->controller.reset(3,input,req,res)));verifyNoInteractions(jdbc,users,hasher);}
 @Test void adminMustAuthenticateAgain(){when(verifier.verify("old","HASH")).thenReturn(false);assertEquals(403,status(()->controller.reset(2,input,req,res)));verifyNoInteractions(hasher,jdbc);}
 @Test void adminSetsTemporaryPasswordWithAuditMarker(){controller.reset(2,input,req,res);verify(jdbc).update("UPDATE public.kullanicilar SET sifre_hash=? WHERE id=?","NEW_HASH",2);verify(jdbc).update("INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES ('kullanicilar',?,?)","SIFRE_SIFIRLAMA","[HESAP:2] Kullanıcı #1 tarafından şifre yenilendi.");}
 @Test void selfResetIsRejected(){assertEquals(422,status(()->controller.reset(1,input,req,res)));verifyNoInteractions(jdbc,hasher);}
 @Test void missingTargetRejected(){when(jdbc.queryForList("SELECT sifre_hash FROM public.kullanicilar WHERE id=? FOR UPDATE",String.class,2)).thenReturn(List.of());assertEquals(404,status(()->controller.reset(2,input,req,res)));verifyNoInteractions(hasher);}
 @Test void secretInputDoesNotPrintPasswords(){assertFalse(input.toString().contains("NewPassword12"));}
 @Test void databaseErrorDoesNotExposeInternalDetails() {
  var response=controller.databaseError(new org.springframework.dao.DataAccessResourceFailureException("INTERNAL_DATABASE_SECRET"));
  assertEquals(503,response.getStatusCode().value());
  assertEquals("no-store",response.getHeaders().getFirst("Cache-Control"));
  assertFalse(response.getBody().toString().contains("INTERNAL_DATABASE_SECRET"));
 }
 @Test void failedPasswordWriteDoesNotLogSuccessOrLogOut() {
  doThrow(new org.springframework.dao.DataAccessResourceFailureException("offline")).when(jdbc).update("UPDATE public.kullanicilar SET sifre_hash=? WHERE id=?","NEW_HASH",1);
  assertThrows(org.springframework.dao.DataAccessResourceFailureException.class,()->controller.change(input,req,res));
  verify(auth,never()).logout(req,res);
  verify(jdbc,never()).update(contains("INSERT INTO public.islem_loglari"),any(Object[].class));
 }
}
