package com.foresight.config;

import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/** 异常栈脱敏：对 %maskEx 输出的完整栈信息做手机号、token、Authorization 头和密码脱敏。 */
public class PhoneMaskingThrowableConverter extends ThrowableProxyConverter {
    @Override
    public String convert(ILoggingEvent event) {
        return PhoneMaskingConverter.mask(super.convert(event));
    }
}
