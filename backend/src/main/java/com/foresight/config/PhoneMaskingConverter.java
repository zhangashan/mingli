package com.foresight.config;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏：把日志消息和异常栈中的中国大陆手机号（11 位，1[3-9] 开头）替换为前 3 位 + **** + 后 4 位，
 * 并将 token、Authorization 头和密码字段替换为 ****。
 * 在 logback-spring.xml 中注册为 %maskPhone，作用于所有 logger 的输出。
 */
public class PhoneMaskingConverter extends ClassicConverter {
    static final Pattern PHONE = Pattern.compile("(?<![0-9])(1[3-9][0-9])[0-9]{4}([0-9]{4})(?![0-9])");
    private static final Pattern AUTHORIZATION = Pattern.compile("(?i)(authorization(?:\\\\*[\"'])?[ \\t]*[:=：＝][ \\t]*)((?i:Digest)[ \\t]+[^\\r\\n\\]]+|\\\\+\"(?:(?!\\\\+\").)*?\\\\+\"|\"(?:\\\\.|[^\"\\\\\\r\\n])*(?:\"|(?=\\r|\\n|$))|'(?:\\\\.|[^'\\\\\\r\\n])*(?:'|(?=\\r|\\n|$))|\\[[^\\]\\r\\n]*\\]|(?:Bearer|Basic)[ \\t]+[^\\s,;&}\\]\"'，；。]+|[^\\s,;&}\\]\"'，；。]+)");
    private static final Pattern SENSITIVE_FIELD = Pattern.compile("(?i)((?:password(?:[_-]?hash)?|passwd|pwd|token|密码|口令|令牌)(?:\\\\*[\"'])?[ \\t]*[:=：＝][ \\t]*)(\\\\+\"(?:(?!\\\\+\").)*?\\\\+\"|\"(?:\\\\.|[^\"\\\\\\r\\n])*(?:\"|(?=\\r|\\n|$))|'(?:\\\\.|[^'\\\\\\r\\n])*(?:'|(?=\\r|\\n|$))|\\[[^\\]\\r\\n]*\\]|(?:Bearer|Basic)[ \\t]+[^\\s,;&}\\]\"'，；。]+|[^\\s,;&}\\]\"'，；。]+)");
    private static final Pattern BEARER = Pattern.compile("(?i)(\\bBearer[ \\t]+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern JWT = Pattern.compile("(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");

    public static String mask(String s) {
        if (s == null || s.isEmpty()) return s;
        String out = redact(s, AUTHORIZATION);
        out = redact(out, SENSITIVE_FIELD);
        out = replace(out, BEARER, "$1****");
        out = replace(out, JWT, "****");
        return replace(out, PHONE, "$1****$2");
    }

    private static String replace(String s, Pattern pattern, String replacement) {
        Matcher m = pattern.matcher(s);
        return m.find() ? m.replaceAll(replacement) : s;
    }

    private static String redact(String s, Pattern pattern) {
        Matcher m = pattern.matcher(s);
        if (!m.find()) return s;
        StringBuilder out = new StringBuilder(s.length());
        do {
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + redactValue(m.group(2))));
        } while (m.find());
        m.appendTail(out);
        return out.toString();
    }

    private static String redactValue(String v) {
        int i = 0;
        while (i < v.length() && v.charAt(i) == '\\') i++;
        if (i < v.length() && (v.charAt(i) == '"' || v.charAt(i) == '\'')) {
            String quote = v.substring(0, i + 1);
            if (v.length() >= 2 * quote.length() && v.endsWith(quote)) return quote + "****" + quote;
            return quote + "****";
        }
        if (v.startsWith("[") && v.endsWith("]")) return "[****]";
        return "****";
    }

    @Override
    public String convert(ILoggingEvent event) {
        return mask(event.getFormattedMessage());
    }
}
