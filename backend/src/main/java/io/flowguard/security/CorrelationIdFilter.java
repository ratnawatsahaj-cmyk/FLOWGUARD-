package io.flowguard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String corrId = request.getHeader(HEADER_NAME);
        if (corrId == null || corrId.isBlank()) {
            corrId = "fg-" + UUID.randomUUID().toString().substring(0, 12);
        } else {
            corrId = corrId.replaceAll("[^a-zA-Z0-9_-]", "");
            if (corrId.length() > 64) {
                corrId = corrId.substring(0, 64);
            }
        }
        MDC.put(MDC_KEY, corrId);
        response.setHeader(HEADER_NAME, corrId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }
}
