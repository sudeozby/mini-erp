package com.minierp;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AuthControllerTest {
 UserRepository users;PasswordVerifier verifier;AuthController auth;MockHttpServletRequest req;MockHttpServletResponse res;
 @BeforeEach void setup(){users=mock(UserRepository.class);verifier=mock(PasswordVerifier.class);auth=new AuthController(users,verifier);req=new MockHttpServletRequest();res=new MockHttpServletResponse();var user=new DatabaseUser(2,"proje1","Proje","PROJE_UZMANI",true,"HASH");when(users.findByUsername("proje1")).thenReturn(Optional.of(user));when(users.findById(2)).thenReturn(Optional.of(user));when(verifier.verify("correct","HASH")).thenReturn(true);}
 void login(){auth.login(new AuthController.LoginRequest("proje1","correct"),req,res);}
 @Test void loginAndCurrentSessionWork(){login();req.setRequestURI("/api/me");assertEquals(2,auth.me(req,res).id());}
 @Test void resetInvalidatesExistingSession(){login();when(users.findById(2)).thenReturn(Optional.of(new DatabaseUser(2,"proje1","Proje","PROJE_UZMANI",true,"CHANGED")));assertEquals(401,assertThrows(ResponseStatusException.class,()->auth.me(req,res)).getStatusCode().value());}
 @Test void temporaryCredentialCannotAccessBusinessApis(){when(users.requiresPasswordChange(2)).thenReturn(true);login();req.setRequestURI("/api/projeler");assertEquals(403,assertThrows(ResponseStatusException.class,()->auth.me(req,res)).getStatusCode().value());}
 @Test void temporaryCredentialMayChangePassword(){when(users.requiresPasswordChange(2)).thenReturn(true);login();req.setRequestURI("/api/hesap/sifre");assertTrue(auth.me(req,res).sifre_degistirmeli());}
 @Test void temporaryCredentialMayReadItsOwnStatus(){when(users.requiresPasswordChange(2)).thenReturn(true);login();req.setRequestURI("/api/me");assertTrue(auth.me(req,res).sifre_degistirmeli());}
}
