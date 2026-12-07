package com.minierp;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Component;

@Component
public class PasswordHasher {
    private final SecureRandom random = new SecureRandom();
    public String hash(String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        char[] chars = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(chars, salt, 600000, 256);
        Arrays.fill(chars, '\0');
        byte[] derived = null;
        try {
            derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return "pbkdf2_sha256$600000$" + HexFormat.of().formatHex(salt) + "$" + HexFormat.of().formatHex(derived);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Şifre özeti oluşturulamadı.", error);
        } finally {
            spec.clearPassword();
            if (derived != null) Arrays.fill(derived, (byte) 0);
        }
    }
}
