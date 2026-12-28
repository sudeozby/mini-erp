package com.minierp;

import jakarta.servlet.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class UserAuditTest {
    static final String LOG_SQL="INSERT INTO public.islem_loglari(tablo_adi,islem_turu,aciklama) VALUES (?,?,?)";
    AuthController auth;
    JdbcTemplate jdbc;
    PasswordHasher hasher;
    UserController controller;
    HttpServletRequest request;
    HttpServletResponse response;
    Map<String,Object> target;

    @BeforeEach void setup() {
        auth=mock(AuthController.class);jdbc=mock(JdbcTemplate.class);hasher=mock(PasswordHasher.class);
        request=mock(HttpServletRequest.class);response=mock(HttpServletResponse.class);
        when(auth.me(request,response)).thenReturn(new AuthController.UserInfo(1,"admin","Yönetici","ADMIN"));
        when(jdbc.queryForObject("SHOW server_encoding",String.class)).thenReturn("UTF8");
        target=Map.of("id",2,"kullanici_adi","yeni","ad_soyad","Yeni","rol","DEPO_SORUMLUSU","aktif_mi",true);
        when(jdbc.queryForList("SELECT id,kullanici_adi,ad_soyad,rol,aktif_mi FROM public.kullanicilar WHERE id=? FOR UPDATE",2)).thenReturn(List.of(target));
        when(jdbc.queryForObject("SELECT COUNT(*) FROM public.projeler WHERE olusturan_id=?",Integer.class,2)).thenReturn(0);
        when(jdbc.queryForList(startsWith("INSERT INTO public.kullanicilar"),any(Object[].class))).thenReturn(List.of(target));
        when(jdbc.queryForList(startsWith("UPDATE public.kullanicilar"),any(Object[].class))).thenReturn(List.of(target));
        when(hasher.hash("ExamplePassword99")).thenReturn("HASH_NOT_FOR_LOGS");
        controller=new UserController(auth,jdbc,hasher);
    }

    String description(String event) {
        var description=ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(eq(LOG_SQL),eq("kullanicilar"),eq(event),description.capture());
        assertTrue(description.getValue().contains("admin (#1)"));
        assertFalse(description.getValue().contains("ExamplePassword99"));
        assertFalse(description.getValue().contains("HASH_NOT_FOR_LOGS"));
        return description.getValue();
    }

    @Test void createRecordsActorAndAccountWithoutPassword() {
        controller.create(new UserController.CreateUser("yeni","Yeni","DEPO_SORUMLUSU","ExamplePassword99"),request,response);
        assertTrue(description("EKLEME").contains("Kullanıcı #2 (yeni)"));
    }
    @Test void updateRecordsRoleAndActivationChanges() {
        controller.update(2,new UserController.UserInput("yeni","Yeni","SAHA_EKIBI",false),request,response);
        String text=description("GUNCELLEME");
        assertTrue(text.contains("DEPO_SORUMLUSU -> SAHA_EKIBI"));
        assertTrue(text.contains("true -> false"));
    }
    @Test void deletionKeepsAnIndependentAuditRecord() {
        controller.delete(2,request,response);
        assertTrue(description("SILME").contains("Kullanıcı #2 (yeni)"));
    }
    @Test void invalidRequestProducesNoSuccessAudit() {
        assertThrows(Exception.class,()->controller.create(new UserController.CreateUser("yeni","Yeni","DEPO_SORUMLUSU","        "),request,response));
        verify(jdbc,never()).update(eq(LOG_SQL),any(Object[].class));
        verifyNoInteractions(hasher);
    }
    @Test void failedInsertDoesNotCreateAudit() {
        when(jdbc.queryForList(startsWith("INSERT INTO public.kullanicilar"),any(Object[].class))).thenThrow(new DataIntegrityViolationException("duplicate"));
        assertThrows(DataIntegrityViolationException.class,()->controller.create(new UserController.CreateUser("yeni","Yeni","DEPO_SORUMLUSU","ExamplePassword99"),request,response));
        verify(jdbc,never()).update(eq(LOG_SQL),any(Object[].class));
    }
    @Test void auditFailureIsPropagatedSoTransactionCanRollBack() {
        doThrow(new DataAccessResourceFailureException("offline")).when(jdbc).update(eq(LOG_SQL),any(Object[].class));
        assertThrows(DataAccessResourceFailureException.class,()->controller.create(new UserController.CreateUser("yeni","Yeni","DEPO_SORUMLUSU","ExamplePassword99"),request,response));
    }
    @Test void everyAuditedMutationHasTransactionBoundary() {
        var names=Set.of("create","update","delete","add","quantity","remove");
        for(var type:List.of(UserController.class,CustomerController.class,ProductController.class,CategoryController.class,SupplierController.class,ProjectController.class,ProjectWorkflowController.class)) {
            for(var method:type.getDeclaredMethods()) {
                if(java.lang.reflect.Modifier.isPublic(method.getModifiers())&&names.contains(method.getName()))
                    assertNotNull(method.getAnnotation(Transactional.class),type.getSimpleName()+"."+method.getName());
            }
        }
    }
}
