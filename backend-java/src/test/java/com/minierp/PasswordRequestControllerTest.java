package com.minierp;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class PasswordRequestControllerTest {
 @Test void publicRequestResponseDoesNotDiscloseAccountExistence(){var service=mock(PasswordRequestService.class);var controller=new PasswordRequestController(mock(AuthController.class),service);var response=controller.request(new PasswordRequestController.RequestInput("  unknown  "));assertEquals(202,response.getStatusCode().value());verify(service).request("unknown");assertFalse(response.getBody().toString().contains("unknown"));}
 @Test void blankUsernameIsRejected(){var service=mock(PasswordRequestService.class);var controller=new PasswordRequestController(mock(AuthController.class),service);assertEquals(422,assertThrows(ResponseStatusException.class,()->controller.request(new PasswordRequestController.RequestInput(" "))).getStatusCode().value());verifyNoInteractions(service);}
 @Test void nonAdminCannotListOrCloseRequests(){for(String role:new String[]{"PROJE_UZMANI","DEPO_SORUMLUSU","SAHA_EKIBI"}){var auth=mock(AuthController.class);var service=mock(PasswordRequestService.class);var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(2,"u","U",role));var controller=new PasswordRequestController(auth,service);assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.pending(req,res)).getStatusCode().value());assertEquals(403,assertThrows(ResponseStatusException.class,()->controller.close(3,req,res)).getStatusCode().value());verifyNoInteractions(service);}}
 @Test void adminCanReadAndCloseWithoutResetting(){var auth=mock(AuthController.class);var service=mock(PasswordRequestService.class);var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"admin","Yönetici","ADMIN"));when(service.pending()).thenReturn(List.of());var controller=new PasswordRequestController(auth,service);assertTrue(controller.pending(req,res).isEmpty());controller.close(2,req,res);verify(service).close(2,1);}
 @Test void signedInUserCanOnlyRequestTheirOwnAccount(){var auth=mock(AuthController.class);var service=mock(PasswordRequestService.class);var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(2,"proje1","Proje","PROJE_UZMANI"));new PasswordRequestController(auth,service).own(req,res);verify(service).request("proje1");}
}
