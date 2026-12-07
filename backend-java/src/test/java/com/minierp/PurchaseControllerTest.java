package com.minierp;
import java.util.*;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PurchaseControllerTest {
 static class FakeJdbc extends JdbcTemplate {
  String state="BEKLIYOR"; boolean found=true; int reads=0; List<String> writes=new ArrayList<>();
  @Override public List<Map<String,Object>> queryForList(String sql){reads++;return List.of();}
  @Override public List<Map<String,Object>> queryForList(String sql,Object...args){reads++;return List.of();}
  @Override public <T> List<T> queryForList(String sql,Class<T> type,Object...args){reads++;assertTrue(sql.contains("FOR UPDATE"));return found?List.of(type.cast(state)):List.of();}
  @Override public int update(String sql,Object...args){writes.add(sql);if(sql.startsWith("CALL"))state="ONAYLANDI";if(sql.startsWith("UPDATE"))state="IPTAL";return 1;}
 }
 FakeJdbc jdbc;AuthController auth;PurchaseController controller;HttpServletRequest req;HttpServletResponse res;
 @BeforeEach void setup(){jdbc=new FakeJdbc();auth=mock(AuthController.class);req=mock(HttpServletRequest.class);res=mock(HttpServletResponse.class);controller=new PurchaseController(auth,jdbc);role("ADMIN");}
 void role(String role){when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"test","Test",role));}
 @Test void managersListAndApproveThroughProcedure(){for(String r:List.of("ADMIN","DEPO_SORUMLUSU")){role(r);jdbc.state="BEKLIYOR";controller.list(req,res);assertEquals(204,controller.approve(1,req,res).getStatusCode().value());assertTrue(jdbc.writes.getLast().contains("sp_satin_alma_onayla"));}}
 @Test void secondApprovalCannotWrite(){controller.approve(1,req,res);int count=jdbc.writes.size();var error=assertThrows(ResponseStatusException.class,()->controller.approve(1,req,res));assertEquals(409,error.getStatusCode().value());assertEquals(count,jdbc.writes.size());}
 @Test void cancellationWritesStatusAndLogButNeverStock(){controller.cancel(1,req,res);assertEquals(2,jdbc.writes.size());assertFalse(jdbc.writes.stream().anyMatch(s->s.contains("UPDATE public.urunler")));assertThrows(ResponseStatusException.class,()->controller.approve(1,req,res));}
 @Test void nonManagersRejectedBeforeQueries(){for(String r:List.of("PROJE_UZMANI","SAHA_EKIBI")){role(r);assertThrows(ResponseStatusException.class,()->controller.list(req,res));assertThrows(ResponseStatusException.class,()->controller.approve(1,req,res));assertThrows(ResponseStatusException.class,()->controller.cancel(1,req,res));}assertEquals(0,jdbc.reads);assertTrue(jdbc.writes.isEmpty());}
 @Test void logsAreAdminOnly(){controller.logs(req,res);for(String r:List.of("DEPO_SORUMLUSU","PROJE_UZMANI","SAHA_EKIBI")){role(r);assertThrows(ResponseStatusException.class,()->controller.logs(req,res));}assertEquals(1,jdbc.reads);}
 @Test void invalidAndMissingIdsNeverWrite(){assertEquals(422,assertThrows(ResponseStatusException.class,()->controller.approve(0,req,res)).getStatusCode().value());jdbc.found=false;assertEquals(404,assertThrows(ResponseStatusException.class,()->controller.cancel(99,req,res)).getStatusCode().value());assertTrue(jdbc.writes.isEmpty());}
 @Test void noSessionStopsAllAccess(){when(auth.me(req,res)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED,"Giriş gerekli"));assertThrows(ResponseStatusException.class,()->controller.list(req,res));assertThrows(ResponseStatusException.class,()->controller.logs(req,res));assertThrows(ResponseStatusException.class,()->controller.approve(1,req,res));assertEquals(0,jdbc.reads);}
 @Test void writesHaveTransactionBoundaries() throws Exception {for(String name:List.of("approve","cancel"))assertNotNull(PurchaseController.class.getMethod(name,int.class,HttpServletRequest.class,HttpServletResponse.class).getAnnotation(org.springframework.transaction.annotation.Transactional.class));}
}
