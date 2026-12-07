package com.pickong.auth.adapter.in.security;

import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminIpBlockVerifier;
import com.pickong.common.web.ClientIp;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 차단된 IP의 관리자 API 요청을 403 {@code ADMIN_IP_BLOCKED}로 막습니다 (#502). 관리자 보안 체인에만 겁니다.
 * <p>로그인 요청은 여기서 막지 않고 로그인 서비스가 확인합니다. 차단된 IP의 로그인 시도도 접속 기록에 남기기 위해서입니다.
 */
class AdminIpBlockFilter extends OncePerRequestFilter {
    private final AdminIpBlockVerifier blocks;
    private final ErrorResponseWriter errors;

    AdminIpBlockFilter(AdminIpBlockVerifier blocks, ErrorResponseWriter errors) {
        this.blocks = blocks;
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean login = "POST".equals(request.getMethod()) && request.getRequestURI().endsWith("/admin/auth/login");
        if (!login && blocks.isBlocked(ClientIp.of(request))) {
            errors.write(response, CommonErrorCode.ADMIN_IP_BLOCKED);
            return;
        }
        chain.doFilter(request, response);
    }
}
