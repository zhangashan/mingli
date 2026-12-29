package com.foresight.output;

import com.foresight.controller.*;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 在 HTTP 输出边界统一匿名化，历史记录与分享页同样生效。 */
@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes = {ReadingController.class, HepanController.class, MetaController.class, ChartController.class,
        MeihuaController.class, XiaoLiuRenController.class, DeepReportController.class})
public class OutputAnonymizeAdvice implements ResponseBodyAdvice<Object> {
    private final OutputRewriter rewriter = OutputRewriter.INSTANCE;

    @Override
    public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) { return true; }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter type, MediaType media,
                                  Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest req, ServerHttpResponse res) {
        return rewriter.rewrite(body);
    }
}
