package com.foresight.config;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏：把日志消息和异常栈中的中国大陆手机号（11 位，1[3-9] 开头）替换为前 3 位 + **** + 后 4 位。
 * 在 logback-spring.xml 中注册为 %maskPhone，作用于所有 logger 的输出。
 */
public class PhoneMaskingConverter extends ClassicConverter {
    static final Pattern PHONE = Pattern.compile("(?<![0-9])(1[3-9][0-9])[0-9]{4}([0-9]{4})(?![0-9])");

    public static String mask(String s) {
        if (s == null || s.isEmpty()) return s;
        Matcher m = PHONE.matcher(s);
        return m.find() ? m.replaceAll("$1****$2") : s;
    }

    @Override
    public String convert(ILoggingEvent event) {
        return mask(event.getFormattedMessage());
    }
}
