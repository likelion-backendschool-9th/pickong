package com.pickong.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 인증된 관리자 주체의 계정 상태와 권한을 매 요청 다시 확인합니다.
 * <p>활성이면 DB의 지금 역할로 {@code ADMIN_ROLE_<역할>} 권한을 붙입니다(#502). 그래서 역할 변경 · 정지가 다음 요청부터 바로 적용됩니다.
 */
public class AdminAccountStatusFilter extends OncePerRequestFilter {
    private final AdminAccessVerifier admins;
    public AdminAccountStatusFilter(AdminAccessVerifier admins) { this.admins = admins; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            boolean role = authentication.getAuthorities().stream().anyMatch(value -> value.getAuthority().equals(AdminAuthorities.ADMIN));
            if (authentication.getPrincipal() instanceof AdminPrincipal admin) {
                Optional<String> adminRole = !authentication.isAuthenticated() || !role || admin.adminId() == null
                        ? Optional.empty() : admins.activeRole(admin.adminId());
                // 역할을 알려 주지 않는 검증기(테스트 목)는 활성 여부만 봅니다. 이때는 역할 제한 경로를 통과하지 못합니다.
                boolean active = adminRole.isPresent() || (authentication.isAuthenticated() && role
                        && admin.adminId() != null && admins.isActive(admin.adminId()));
                if (!active) {
                    SecurityContextHolder.clearContext();
                    var session = request.getSession(false);
                    if (session != null) {
                        try {
                            if (admin.equals(session.getAttribute(AdminSessionAuthenticationFilter.ADMIN_SESSION))) {
                                session.invalidate();
                            }
                        } catch (IllegalStateException ignored) {
                            // A concurrent logout already invalidated the session.
                        }
                    }
                } else if (adminRole.isPresent()) {
                    List<GrantedAuthority> authorities = new ArrayList<>();
                    authorities.add(new SimpleGrantedAuthority(AdminAuthorities.ADMIN));
                    authorities.add(new SimpleGrantedAuthority(AdminAuthorities.ofRole(adminRole.get())));
                    var context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(admin, null, authorities));
                    SecurityContextHolder.setContext(context);
                }
            } else if (role) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
