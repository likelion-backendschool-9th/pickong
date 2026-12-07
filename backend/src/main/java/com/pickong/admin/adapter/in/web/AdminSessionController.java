package com.pickong.admin.adapter.in.web;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.port.in.AdminSessionUseCase;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.AdminSessionAuthenticationFilter;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.common.web.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/auth")
public class AdminSessionController {
    private static final String CACHE_KEY = AdminSessionController.class.getName() + ".cacheKey";
    private final AdminSessionUseCase admins;
    private final boolean secureCookies;

    public AdminSessionController(AdminSessionUseCase admins, @Value("${server.servlet.session.cookie.secure:true}") boolean secureCookies) {
        this.admins = admins;
        this.secureCookies = secureCookies;
    }

    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void csrf(CsrfToken token) {
        token.getToken();
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SessionView login(@RequestBody LoginRequest credentials, HttpServletRequest request) {
        var login = admins.authenticate(credentials.username(), credentials.password(), ClientIp.of(request),
                request.getHeader(HttpHeaders.USER_AGENT));
        var account = login.account();
        invalidate(request.getSession(false));
        HttpSession session = request.getSession(true);
        String cacheKey = UUID.randomUUID().toString();
        session.setAttribute(AdminSessionAuthenticationFilter.ADMIN_SESSION, new AdminPrincipal(account.id(), login.sessionVersion()));
        session.setAttribute(CACHE_KEY, cacheKey);
        return SessionView.of(account, cacheKey);
    }

    @GetMapping("/me")
    public SessionView me(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(CACHE_KEY) instanceof String cacheKey)) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return SessionView.of(admins.activeAccount(admin.adminId()), cacheKey);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        admins.recordLogout(sessionAdminId(request.getSession(false)), ClientIp.of(request), request.getHeader(HttpHeaders.USER_AGENT));
        invalidate(request.getSession(false));
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("pickong_admin_sid", "")
                .path("/api/v1/admin").maxAge(0).httpOnly(true).secure(secureCookies).sameSite("Lax").build().toString());
    }

    /** 로그아웃 기록용. 세션이 없거나 이미 끝났으면 null */
    private static Long sessionAdminId(HttpSession session) {
        try {
            return session != null && session.getAttribute(AdminSessionAuthenticationFilter.ADMIN_SESSION) instanceof AdminPrincipal admin
                    ? admin.adminId() : null;
        } catch (IllegalStateException ignored) {
            return null;
        }
    }

    private static void invalidate(HttpSession session) {
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // A concurrent logout already invalidated the session.
            }
        }
    }

    public record LoginRequest(String username, String password) {
        @Override
        public String toString() {
            return "Admin login request";
        }
    }

    /** id · username은 관리자 계정 화면에서 본인 행을 구분하는 데 씁니다 (#502) */
    public record SessionView(String id, String username, AdminRole role, String sessionKey) {
        static SessionView of(AdminAccount account, String sessionKey) {
            return new SessionView(String.valueOf(account.id()), account.username(), account.role(), sessionKey);
        }
    }
}
