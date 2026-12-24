package com.greenviya.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** One line per request with an id that is also returned to the caller. Query strings and bodies are not logged. */
@Component
public class RequestLog extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger("request");
    private final LongAdder requests = new LongAdder(), errors = new LongAdder(), millis = new LongAdder();

    public long requests() { return requests.sum(); }
    public long serverErrors() { return errors.sum(); }
    public long averageMillis() { return requests.sum() == 0 ? 0 : millis.sum() / requests.sum(); }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = UUID.randomUUID().toString().substring(0, 8);
        long start = System.nanoTime();
        MDC.put("requestId", id);
        response.setHeader("X-Request-Id", id);
        try {
            chain.doFilter(request, response);
        } finally {
            long ms = (System.nanoTime() - start) / 1_000_000;
            requests.increment();
            millis.add(ms);
            if (response.getStatus() >= 500) errors.increment();
            log.info("{} {} {} {} {}ms", id, request.getMethod(), request.getRequestURI(), response.getStatus(), ms);
            MDC.remove("requestId");
        }
    }
}
