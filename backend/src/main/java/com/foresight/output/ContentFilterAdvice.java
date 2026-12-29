package com.foresight.output;

import com.foresight.admin.ContentSwitchService;
import com.foresight.controller.MetaController;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** 元数据接口在匿名化之后按当前开关过滤。测算结果在各自生成处过滤。 */
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {MetaController.class})
public class ContentFilterAdvice implements ResponseBodyAdvice<Object> {
    private final ContentSwitchService content;

    public ContentFilterAdvice(ContentSwitchService content) { this.content = content; }

    @Override
    public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) { return true; }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter type, MediaType media,
                                  Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest req, ServerHttpResponse res) {
        if (!(body instanceof com.foresight.dto.ApiResponse<?> r) || r.data() == null) return body;
        return content.apply(body);
    }
}
