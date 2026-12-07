package com.minierp;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PasswordHasherTest {
 @Test void hashMatchesVerifierWithRandomSalts(){var h=new PasswordHasher();var v=new PasswordVerifier();String a=h.hash("Çalışma123!"),b=h.hash("Çalışma123!");assertNotEquals(a,b);assertTrue(v.verify("Çalışma123!",a));assertFalse(v.verify("Yanlış123!",a));assertTrue(a.matches("pbkdf2_sha256[$]600000[$][0-9a-f]{32}[$][0-9a-f]{64}"));}
}
