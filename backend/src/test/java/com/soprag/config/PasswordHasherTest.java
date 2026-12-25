package com.soprag.config;

import org.junit.jupiter.api.Test;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void bcryptHashMatchesAndDiffersEachTime() {
        String first = hasher.encode("12345678");
        String second = hasher.encode("12345678");
        assertTrue(first.startsWith("$2a$12$") || first.startsWith("$2b$12$"));
        assertTrue(hasher.matches("12345678", first));
        assertFalse(hasher.matches("wrong-password", first));
        assertFalse(first.equals(second));
        assertFalse(hasher.needsUpgrade(first));
    }

    @Test
    void legacyMd5StillMatchesUntilUpgrade() {
        String legacy = DigestUtils.md5DigestAsHex(("xr12345678").getBytes(StandardCharsets.UTF_8));
        assertTrue(hasher.matches("12345678", legacy));
        assertFalse(hasher.matches("87654321", legacy));
        assertTrue(hasher.needsUpgrade(legacy));
    }
}
