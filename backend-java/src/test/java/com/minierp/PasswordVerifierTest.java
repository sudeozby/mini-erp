package com.minierp;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordVerifierTest {
    private final PasswordVerifier verifier = new PasswordVerifier();
    // seed.sql'deki yalnizca gelistirme amacli admin test hesabi.
    private static final String HASH = "pbkdf2_sha256$600000$422722b0b96111ad5d4839034b0e8a75$14a2eb2b75731d6838ef4ee713417c4293a9e4f72908cade1025fd604d5ed1cd";

    @Test
    void acceptsCorrectPassword() {
        assertTrue(verifier.verify("12345", HASH));
    }

    @Test
    void rejectsWrongAndEmptyPasswords() {
        assertFalse(verifier.verify("yanlis123", HASH));
        assertFalse(verifier.verify("", HASH));
        assertFalse(verifier.verify(null, HASH));
    }

    @Test
    void rejectsMalformedOrUnsupportedHashes() {
        assertFalse(verifier.verify("12345", null));
        assertFalse(verifier.verify("12345", "12345"));
        assertFalse(verifier.verify("12345", HASH.replace("600000", "999999999")));
        assertFalse(verifier.verify("12345", HASH.replace("pbkdf2_sha256", "baska")));
        assertFalse(verifier.verify("12345", HASH.substring(0, HASH.length() - 1)));
        assertFalse(verifier.verify("12345", HASH + "$fazla"));
    }
}
