package com.pickong.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

public class AdminSessionAuthenticationFilter extends OncePerRequestFilter {
    public static final String ADMIN_SESSION = AdminPrincipal.class.getName();

    private final PathPatternRequestMatcher adminPaths;

    public AdminSessionAuthenticationFilter(PathPatternRequestMatcher adminPaths) {
        this.adminPaths = adminPaths;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !adminPaths.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (principal(request.getSession(false)) instanceof AdminPrincipal admin) {
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    admin, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }

    private static Object principal(HttpSession session) {
        try {
            return session == null ? null : session.getAttribute(ADMIN_SESSION);
        } catch (IllegalStateException ignored) {
            return null;
        }
    }
}
