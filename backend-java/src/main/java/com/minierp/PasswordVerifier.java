package com.minierp;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.stereotype.Component;

@Component
public class PasswordVerifier {
    // Python'daki security.py ile ayni PBKDF2 bicimini dogrular.
    // Bu sinif veritabani okumaz/yazmaz; yalnizca true veya false dondurur.
    public boolean verify(String password, String storedHash) {
        if (password == null || storedHash == null) {
            return false;
        }
        String[] parts = storedHash.split("\\$", -1);
        if (parts.length != 4 || !parts[0].equals("pbkdf2_sha256")
                || !parts[1].equals("600000")
                || !parts[2].matches("[0-9a-f]{32}")
                || !parts[3].matches("[0-9a-f]{64}")) {
            return false;
        }
        byte[] salt = HexFormat.of().parseHex(parts[2]);
        byte[] expected = HexFormat.of().parseHex(parts[3]);
        char[] characters = password.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(characters, salt, 600000, 256);
        Arrays.fill(characters, '\0');
        byte[] actual = null;
        try {
            actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(actual, expected);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Sifre dogrulama algoritmasi kullanilamiyor.", exception);
        } finally {
            spec.clearPassword();
            if (actual != null) {
                Arrays.fill(actual, (byte) 0);
            }
        }
    }
}
