package com.foresight.security;

import java.lang.annotation.*;

/** 标注后，登录态失效、账号禁用或注销的请求不由拦截器拒绝，由控制器按匿名访问者处理。 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OptionalLogin {
}
