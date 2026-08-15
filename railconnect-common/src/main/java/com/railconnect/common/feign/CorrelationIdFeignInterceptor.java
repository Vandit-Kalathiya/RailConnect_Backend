package com.railconnect.common.feign;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.CorrelationContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

public class CorrelationIdFeignInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        String correlationId = CorrelationContext.getCorrelationId();
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        template.header(SecurityConstants.CORRELATION_ID_HEADER, correlationId);

        // Propagate current user context headers if present in incoming servlet request
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            propagateHeader(request, template, SecurityConstants.USER_ID_HEADER);
            propagateHeader(request, template, SecurityConstants.USER_ROLES_HEADER);
            propagateHeader(request, template, SecurityConstants.USER_EMAIL_HEADER);
        }
    }

    private void propagateHeader(HttpServletRequest request, RequestTemplate template, String headerName) {
        String value = request.getHeader(headerName);
        if (value != null && !value.isBlank() && !template.headers().containsKey(headerName)) {
            template.header(headerName, value);
        }
    }
}
