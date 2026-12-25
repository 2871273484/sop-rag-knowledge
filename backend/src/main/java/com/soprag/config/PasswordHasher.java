package com.soprag.config;

import org.apache.commons.lang3.StringUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

@Component
public class PasswordHasher {

    public static final int COST = 12;
    private static final String LEGACY_SALT = "xr";
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(COST);

    public String encode(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    public boolean matches(String rawPassword, String stored) {
        if (StringUtils.isAnyBlank(rawPassword, stored)) {
            return false;
        }
        if (isBcrypt(stored)) {
            return encoder.matches(rawPassword, stored);
        }
        return legacyMd5(rawPassword).equals(stored);
    }

    public boolean needsUpgrade(String stored) {
        return StringUtils.isNotBlank(stored) && (!isBcrypt(stored) || encoder.upgradeEncoding(stored));
    }

    public boolean isBcrypt(String stored) {
        return stored != null && stored.startsWith("$2");
    }

    private String legacyMd5(String rawPassword) {
        return DigestUtils.md5DigestAsHex((LEGACY_SALT + rawPassword).getBytes(StandardCharsets.UTF_8));
    }
}
