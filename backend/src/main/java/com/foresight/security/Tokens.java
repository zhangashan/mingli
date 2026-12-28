package com.foresight.security;

import java.security.SecureRandom;
import java.util.HexFormat;

public final class Tokens {
    private static final SecureRandom RND = new SecureRandom();
    private Tokens() {}
    public static String next(String prefix) {
        byte[] b = new byte[24];
        RND.nextBytes(b);
        return prefix + HexFormat.of().formatHex(b);
    }
}
