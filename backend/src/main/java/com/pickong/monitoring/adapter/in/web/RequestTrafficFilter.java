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
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청이 끝난 뒤 상태 코드와 걸린 시간을 남김. 액추에이터 경로는 세지 않음.
 * 처리되지 않은 예외로 끝나면 응답 상태가 아직 200일 수 있어 서버 오류(500)로 셈.
 * 서블릿 비동기 응답(DeferredResult, SseEmitter 등)은 쓰지 않는 것을 전제로 함. 쓰게 되면 응답 완료 시점에 남기도록 바꿔야 함
 */
public class RequestTrafficFilter extends OncePerRequestFilter implements Ordered {

    private final TrafficRecordUseCase traffic;
    private final Clock clock;

    public RequestTrafficFilter(TrafficRecordUseCase traffic, Clock clock) {
        this.traffic = traffic;
        this.clock = clock;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        boolean skip = uri != null && uri.contains("/actuator");
        long start = System.nanoTime();
        boolean failed = false;
        try {
            filterChain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException | Error e) {
            failed = true;
            throw e;
        } finally {
            if (!skip) {
                long duration = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                traffic.record(clock.instant(), failed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus(), duration);
            }
        }
    }
}
