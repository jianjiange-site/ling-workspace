package com.dating.mobilegateway.filter;

import com.dating.mobilegateway.context.RequestContext;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.UUID;

/**
 * 链路追踪入口 Filter（design §5.7）：最先执行。
 * 生成 / 透传 traceparent，注入 RequestContext + SLF4J MDC，下游经 gRPC Metadata 续传。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter implements Filter {

    private static final String HEADER_TRACE = "x-trace-id";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest req = (HttpServletRequest) request;
        String traceId = req.getHeader(HEADER_TRACE);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        RequestContext.setTrace(traceId);
        MDC.put("traceId", traceId);
        ((HttpServletResponse) response).setHeader(HEADER_TRACE, traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.clear();
            RequestContext.clear();
        }
    }
}
