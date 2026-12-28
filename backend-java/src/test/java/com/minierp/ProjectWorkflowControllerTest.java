package com.minierp;
import java.util.*;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ProjectWorkflowControllerTest {
    static class FakeJdbc extends JdbcTemplate {
        String state="TASLAK"; int stock=12; int owner=2; List<String> writes=new ArrayList<>();
        @Override public List<Map<String,Object>> queryForList(String sql,Object...args) {
            if(sql.contains("FROM public.projeler WHERE id")) return List.of(Map.of("id",1,"durum",state,"olusturan_id",owner));
            if(sql.contains("SELECT urun_id,adet")) return List.of(Map.of("urun_id",1,"adet",3));
            return List.of();
        }
        @Override public <T> List<T> queryForList(String sql,Class<T> type,Object...args) {return List.of(type.cast(stock));}
        @Override public <T> T queryForObject(String sql,Class<T> type,Object...args) {return type.cast(1);}
        @Override public int update(String sql,Object...args) {writes.add(sql+Arrays.toString(args));if(sql.startsWith("UPDATE public.projeler SET durum"))state=(String)args[0];return 1;}
    }
    FakeJdbc jdbc; AuthController auth; ProjectWorkflowController controller; HttpServletRequest req; HttpServletResponse res;
    @BeforeEach void setup(){jdbc=new FakeJdbc();auth=mock(AuthController.class);controller=new ProjectWorkflowController(auth,jdbc);req=mock(HttpServletRequest.class);res=mock(HttpServletResponse.class);role("PROJE_UZMANI");}
    void role(String role){when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(2,"test","Test",role));}
    @Test void stockShortageAndInvalidQuantityNeverWrite(){jdbc.stock=1;assertThrows(ResponseStatusException.class,()->controller.add(1,new ProjectWorkflowController.ItemInput(1,2),req,res));assertThrows(ResponseStatusException.class,()->controller.add(1,new ProjectWorkflowController.ItemInput(1,0),req,res));assertTrue(jdbc.writes.isEmpty());}
    @Test void addUsesExistingProcedureOnlyAfterChecks(){controller.add(1,new ProjectWorkflowController.ItemInput(1,2),req,res);assertTrue(jdbc.writes.getFirst().startsWith("CALL public.sp_projeye_urun_ekle"));}
    @Test void quantityReservesOnlyDifference(){controller.quantity(1,1,new ProjectWorkflowController.Quantity(5),req,res);assertTrue(jdbc.writes.getFirst().contains("[2, 1]"));assertTrue(jdbc.writes.stream().anyMatch(sql -> sql.startsWith("UPDATE public.projeler SET toplam_tutar=") && sql.contains("SUM")));assertTrue(jdbc.writes.getLast().contains("GUNCELLEME"));}
    @Test void removingItemRefundsItsQuantity(){controller.remove(1,1,req,res);assertTrue(jdbc.writes.getFirst().contains("[3, 1]"));assertTrue(jdbc.writes.get(1).startsWith("DELETE FROM public.proje_kalemleri"));}
    @Test void cancellationRefundIsNotRepeated(){controller.state(1,new ProjectWorkflowController.StateInput("IPTAL"),req,res);int count=jdbc.writes.size();assertThrows(ResponseStatusException.class,()->controller.state(1,new ProjectWorkflowController.StateInput("IPTAL"),req,res));assertEquals(count,jdbc.writes.size());}
    @Test void specialistCannotCancelApprovedOrComplete(){jdbc.state="ONAYLANDI";assertThrows(ResponseStatusException.class,()->controller.state(1,new ProjectWorkflowController.StateInput("IPTAL"),req,res));assertThrows(ResponseStatusException.class,()->controller.state(1,new ProjectWorkflowController.StateInput("TAMAMLANDI"),req,res));assertTrue(jdbc.writes.isEmpty());}
    @Test void completedProjectCannotChange(){jdbc.state="TAMAMLANDI";role("ADMIN");assertThrows(ResponseStatusException.class,()->controller.add(1,new ProjectWorkflowController.ItemInput(1,1),req,res));assertThrows(ResponseStatusException.class,()->controller.state(1,new ProjectWorkflowController.StateInput("IPTAL"),req,res));assertTrue(jdbc.writes.isEmpty());}
    @Test void ownershipAndFieldPriceAccessAreEnforced(){jdbc.owner=9;assertThrows(ResponseStatusException.class,()->controller.items(1,req,res));role("SAHA_EKIBI");jdbc.state="ONAYLANDI";assertThrows(ResponseStatusException.class,()->controller.quote(1,req,res));assertThrows(ResponseStatusException.class,()->controller.items(1,req,res));assertDoesNotThrow(()->controller.materials(1,req,res));assertTrue(jdbc.writes.isEmpty());}
    @Test void fieldCanCompleteApprovedOnly(){role("SAHA_EKIBI");jdbc.state="ONAYLANDI";controller.state(1,new ProjectWorkflowController.StateInput("TAMAMLANDI"),req,res);assertEquals("TAMAMLANDI",jdbc.state);assertThrows(ResponseStatusException.class,()->controller.state(1,new ProjectWorkflowController.StateInput("TAMAMLANDI"),req,res));}
}
