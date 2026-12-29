package com.foresight.quota;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/** 邀请码：10 位随机字符（31 个去易混淆字符，约 2^49 种），不可按序推测。 */
public final class InviteCodes {
    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int LENGTH = 10;
    private static final Pattern FORMAT = Pattern.compile("^[" + ALPHABET + "]{" + LENGTH + "}$");
    private static final Pattern DEVICE = Pattern.compile("^[\\x21-\\x7E]{16,128}$");
    private static final SecureRandom RND = new SecureRandom();

    private InviteCodes() {}

    public static String generate() {
        StringBuilder sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) sb.append(ALPHABET.charAt(RND.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    /** 规范化并校验格式；不合法返回 null。 */
    public static String normalize(String raw) {
        if (raw == null || raw.length() > 64) return null;
        String c = raw.trim().toUpperCase(Locale.ROOT);
        return FORMAT.matcher(c).matches() ? c : null;
    }

    /** 请求头里的设备标识；缺失或不合法视为未提供。 */
    public static String device(String raw) {
        if (raw == null) return null;
        String d = raw.trim();
        return DEVICE.matcher(d).matches() ? d : null;
    }

    public static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
