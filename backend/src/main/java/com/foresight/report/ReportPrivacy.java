package com.foresight.report;

import java.util.regex.Pattern;

/** 报告中的隐私处理：清除手机号，规整用户填写的文字。 */
public final class ReportPrivacy {
    private ReportPrivacy() {}

    public static final String MASK = "（号码已隐藏）";

    /** 中国大陆 11 位手机号，允许 +86 前缀、全角数字以及数字间的空格、横线、点。 */
    private static final String D = "[0-9０-９]";
    private static final String SEP = "[\\s\\-_.·－　]?";
    private static final Pattern PHONE = Pattern.compile(
            "(?<!" + D + ")(?:[+＋]?(?:00)?[8８][6６]" + SEP + ")?[1１]" + SEP + "[3-9３-９](?:" + SEP + D + "){9}(?!" + D + ")");

    public static String scrub(String s) {
        return s == null ? null : PHONE.matcher(s).replaceAll(MASK);
    }

    /** 去掉控制字符与不可见格式字符，合并空白；结果为空时返回 null。 */
    public static String userText(String s) {
        if (s == null) return null;
        String t = s.replaceAll("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Co}\\p{Cn}]", " ").replaceAll("[\\s\\u3000]+", " ").trim();
        t = scrub(t);
        return t.isEmpty() ? null : t;
    }
}
