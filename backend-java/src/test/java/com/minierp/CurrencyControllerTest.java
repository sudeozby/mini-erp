package com.minierp;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class CurrencyControllerTest {
 @Test void fieldAndWarehouseCannotReadFinancialRates(){for(String role:new String[]{"SAHA_EKIBI","DEPO_SORUMLUSU"}){var auth=mock(AuthController.class);var rates=mock(CurrencyService.class);var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"u","U",role));assertEquals(403,assertThrows(ResponseStatusException.class,()->new CurrencyController(auth,rates).latest(req,res)).getStatusCode().value());verifyNoInteractions(rates);}}
 @Test void adminAndProjectExpertMayRead(){for(String role:new String[]{"ADMIN","PROJE_UZMANI"}){var auth=mock(AuthController.class);var rates=mock(CurrencyService.class);var req=new MockHttpServletRequest();var res=new MockHttpServletResponse();when(auth.me(req,res)).thenReturn(new AuthController.UserInfo(1,"u","U",role));new CurrencyController(auth,rates).latest(req,res);verify(rates).latest();}}
}
