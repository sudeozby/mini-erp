package com.minierp;
import jakarta.servlet.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ManagementControllerTest {
 AuthController auth;JdbcTemplate jdbc;PasswordHasher hasher;UserController users;StockController stock;HttpServletRequest req;HttpServletResponse res;
 @BeforeEach void setup(){auth=mock(AuthController.class);jdbc=mock(JdbcTemplate.class);hasher=mock(PasswordHasher.class);req=mock(HttpServletRequest.class);res=mock(HttpServletResponse.class);users=new UserController(auth,jdbc,hasher);stock=new StockController(auth,jdbc);role("ADMIN");when(jdbc.queryForObject("SHOW server_encoding",String.class)).thenReturn("UTF8");}
 void role(String r){when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"admin","Admin",r));}
 int status(Runnable task){return assertThrows(ResponseStatusException.class,task::run).getStatusCode().value();}
 void target(String role){when(jdbc.queryForList("SELECT id,kullanici_adi,ad_soyad,rol,aktif_mi FROM public.kullanicilar WHERE id=? FOR UPDATE",2)).thenReturn(List.of(Map.of("id",2,"rol",role,"aktif_mi",true)));}
 @Test void userManagementIsAdminOnly(){for(String r:List.of("PROJE_UZMANI","DEPO_SORUMLUSU","SAHA_EKIBI")){role(r);assertEquals(403,status(()->users.list(req,res)));assertEquals(403,status(()->users.create(new UserController.CreateUser("test","Test","SAHA_EKIBI","Test12345"),req,res)));assertEquals(403,status(()->users.update(2,new UserController.UserInput("test","Test","SAHA_EKIBI",false),req,res)));assertEquals(403,status(()->users.delete(2,req,res)));}verifyNoInteractions(jdbc,hasher);}
 @Test void invalidUserAndPasswordNeverHash(){assertEquals(422,status(()->users.create(new UserController.CreateUser("test","Test","OTHER","Test12345"),req,res)));assertEquals(422,status(()->users.create(new UserController.CreateUser("test","Test","SAHA_EKIBI","123"),req,res)));verifyNoInteractions(hasher);}
 @Test void lastAdminProtected(){target("ADMIN");when(jdbc.queryForObject("SELECT COUNT(*) FROM public.kullanicilar WHERE rol='ADMIN' AND aktif_mi=TRUE",Integer.class)).thenReturn(1);assertEquals(409,status(()->users.update(2,new UserController.UserInput("test","Test","SAHA_EKIBI",false),req,res)));}
 @Test void projectOwnerCannotBeDeleted(){target("PROJE_UZMANI");when(jdbc.queryForObject("SELECT COUNT(*) FROM public.projeler WHERE olusturan_id=?",Integer.class,2)).thenReturn(1);assertEquals(409,status(()->users.delete(2,req,res)));verify(jdbc,never()).update("DELETE FROM public.kullanicilar WHERE id=?",2);}
 @Test void listNeverSelectsPassword(){users.list(req,res);verify(jdbc).queryForList("SELECT id,kullanici_adi,ad_soyad,rol,aktif_mi FROM public.kullanicilar ORDER BY id");}
 @Test void stockAccessRestricted(){for(String r:List.of("PROJE_UZMANI","SAHA_EKIBI")){role(r);assertEquals(403,status(()->stock.critical(req,res)));assertEquals(403,status(()->stock.receive(1,new StockController.StockInput(1,"Açılış"),req,res)));}verifyNoInteractions(jdbc);}
 @Test void badStockInputRejected(){assertEquals(422,status(()->stock.receive(1,new StockController.StockInput(-1,"Açılış"),req,res)));assertEquals(422,status(()->stock.receive(1,new StockController.StockInput(1," "),req,res)));}
 @Test void stockOverflowAndMissingProductRejected(){when(jdbc.queryForList("SELECT mevcut_stok FROM public.urunler WHERE id=? FOR UPDATE",Integer.class,1)).thenReturn(List.of(Integer.MAX_VALUE));assertEquals(409,status(()->stock.receive(1,new StockController.StockInput(1,"Açılış"),req,res)));assertEquals(404,status(()->stock.receive(2,new StockController.StockInput(1,"Açılış"),req,res)));}
 @Test void absentSessionRejectedBeforeSql(){when(auth.me(req,res)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED));assertEquals(401,status(()->users.list(req,res)));assertEquals(401,status(()->stock.critical(req,res)));verifyNoInteractions(jdbc);}
}
