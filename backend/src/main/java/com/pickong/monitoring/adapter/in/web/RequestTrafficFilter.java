package com.pickong.monitoring.adapter.in.web;

import com.pickong.monitoring.application.port.in.TrafficRecordUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 요청이 끝난 뒤 상태 코드와 걸린 시간을 남김. 액추에이터 경로는 세지 않음 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestTrafficFilter extends OncePerRequestFilter {

    private final TrafficRecordUseCase traffic;
    private final Clock clock;

    public RequestTrafficFilter(TrafficRecordUseCase traffic, Clock clock) {
        this.traffic = traffic;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        boolean skip = uri != null && uri.contains("/actuator");
        long start = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (!skip) {
                long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                traffic.record(clock.instant(), response.getStatus(), duration);
            }
        }
    }
}
