package com.pickong.auth.adapter.in.security;

import com.pickong.auth.adapter.out.external.jwt.JwtProperties;
import com.pickong.common.security.AccessTokenVerifier;
import com.pickong.common.security.AdminAccessVerifier;
import com.pickong.common.security.AdminAccountStatusFilter;
import com.pickong.common.security.AdminAuthorities;
import com.pickong.common.security.AdminIpBlockVerifier;
import com.pickong.common.security.AdminSessionAuthenticationFilter;
import com.pickong.user.application.port.in.UserAccountUseCase;
import com.pickong.terms.application.port.in.TermsUseCase;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * 회원 API 보안 설정.
 * <ul>
 *   <li>세션을 쓰지 않습니다(STATELESS). 인증은 매 요청 쿠키의 Access Token으로 합니다.</li>
 *   <li>기본은 로그인 필요. 공개 경로만 아래에 명시합니다(새 API가 실수로 공개되지 않도록).</li>
 *   <li>CSRF: 쿠키는 SameSite=Lax로 내려주고, 상태를 바꾸는 요청(POST · PUT · PATCH · DELETE)은
 *       XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더로 보내야 합니다(Spring의 SPA용 설정).</li>
 *   <li>401 · 403은 공통 오류 형식(JSON)으로 응답합니다.</li>
 * </ul>
 * <b>경로는 /api/v1을 빼고 적습니다.</b> DispatcherServlet이 /api/v1에 매핑되어 있으면 Spring Boot가
 * 보안 경로 패턴의 기준 경로(basePath)를 /api/v1로 자동 설정하기 때문입니다.
 * (ServletWebSecurityAutoConfiguration: "/auth/**"는 실제로 "/api/v1/auth/**"에 걸림)
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, FrontendProperties.class})
public class SecurityConfig {

    /**
     * 로그인 없이 열어 두는 경로. /api/v1을 빼고 적습니다(Spring Boot가 basePath로 붙임).
     * 여기에 없는 경로는 모두 로그인이 필요합니다.
     */
    private static final String[] PUBLIC_PATHS = {
            "/auth/**",                              // 로그인 · 가입 · 재발급 · 로그아웃 (각자 쿠키로 따로 검증, logout-all만 인가 규칙에서 먼저 로그인 필요로 막음)
            "/actuator/health", "/actuator/health/**",
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
            "/payments/toss/webhook",
    };

    /**
     * 모든 API 요청이 통과하는 보안 필터 체인을 만듭니다. 위에서부터 순서대로 읽으면 됩니다.
     * <ol>
     *   <li>CSRF: 상태를 바꾸는 요청에 XSRF 토큰 헤더가 있는지 확인</li>
     *   <li>세션 · 로그인 페이지 같은 기본 기능 끄기 (API 서버라 필요 없음)</li>
     *   <li>쿠키 토큰 검증 필터 끼워 넣기 (로그인 회원 채우기)</li>
     *   <li>401 · 403이 나면 공통 오류 JSON으로 응답</li>
     *   <li>경로별로 로그인이 필요한지 결정</li>
     * </ol>
     * 파라미터는 Spring이 빈으로 넣어 줍니다. (verifier = JwtTokenAdapter)
     */
    /**
     * 소셜 로그인 시작 주소의 앞부분: /api/v1/auth/oauth2/authorization/{kakao|google}
     * <p>
     * <b>OAuth2 경로 두 개(시작 · 콜백)는 /api/v1을 포함한 전체 경로로 적습니다.</b> 아래 PUBLIC_PATHS 같은 인가 규칙과 달리,
     * OAuth2 로그인 필터의 matcher에는 Spring Boot의 basePath(/api/v1)가 붙지 않기 때문입니다.
     * (실제 서버 TRACE 로그에서 확인: 콜백 matcher가 "PathPattern [/auth/oauth2/callback/*]"로 만들어져 매칭 실패)
     */
    static final String OAUTH2_AUTHORIZATION_BASE_URI = "/api/v1/auth/oauth2/authorization";

    /**
     * 소셜 로그인 콜백 주소: /api/v1/auth/oauth2/callback/{kakao|google} (위와 같은 이유로 전체 경로)
     * 카카오 · Google에 등록하는 Redirect URI는 application.yml에서 FRONTEND_BASE_URL로 만듭니다.
     */
    static final String OAUTH2_CALLBACK_URI = "/api/v1/auth/oauth2/callback/*";

    /** 최고 관리자만 여는 관리자 경로: 감사 기록 전체, 매출 */
    private static final String[] SUPER_ADMIN_PATHS = {"/admin/audit-logs/**", "/admin/sales/**"};

    /** 관리자 이상(스태프 제외)이 여는 경로: 분석 · 운영 상태 · 유료 API 사용량 · 약관, 크리에이터 · 환불 · 정산, 관리자 계정 · 접속 기록 · IP 차단, 장소 사진 업로드 */
    private static final String[] OPERATOR_PATHS = {"/admin/stats/**", "/admin/system-status/**", "/admin/api-usage/**", "/admin/terms/**",
            "/admin/creators/**", "/admin/creator-grades/**", "/admin/refunds/**", "/admin/settlements/**",
            "/admin/accounts/**", "/admin/access-logs/**", "/admin/ip-blocks/**", "/admin/media/**"};

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurityFilterChain(HttpSecurity http, AccessTokenVerifier verifier, UserAccountUseCase accounts,
            AdminAccessVerifier admins, RestAuthenticationEntryPoint authenticationEntryPoint, RestAccessDeniedHandler accessDeniedHandler,
            PathPatternRequestMatcher.Builder matchers, AdminIpBlockVerifier ipBlocks, ErrorResponseWriter errorWriter) {
        var adminPaths = matchers.matcher("/admin/**");
        return http.securityMatcher(adminPaths)
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository()))
                // The login controller alone owns the servlet session and rotates its ID on sign-in.
                .sessionManagement(AbstractHttpConfigurer::disable)
                .securityContext(context -> context.securityContextRepository(new RequestAttributeSecurityContextRepository()))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .addFilterBefore(new JwtCookieAuthenticationFilter(verifier, accounts), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new AdminAccountStatusFilter(admins), AuthorizationFilter.class)
                .addFilterBefore(new AdminSessionAuthenticationFilter(adminPaths), AdminAccountStatusFilter.class)
                // 차단된 IP는 CSRF · 세션보다 먼저 403 ADMIN_IP_BLOCKED (#502). 로그인은 서비스가 확인하고 접속 기록에 남깁니다.
                .addFilterBefore(new AdminIpBlockFilter(ipBlocks, errorWriter), CsrfFilter.class)
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/admin/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/admin/auth/login").permitAll()
                        // 역할별 메뉴 (#502). 역할 권한은 AdminAccountStatusFilter가 매 요청 DB 역할로 붙입니다.
                        // 기능 단위의 세부 권한(영구 정지 · 정산 마감 · 등급 정의 등)은 각 서비스가 다시 확인합니다.
                        .requestMatchers(SUPER_ADMIN_PATHS).hasAuthority(AdminAuthorities.SUPER_ADMIN)
                        .requestMatchers(OPERATOR_PATHS).hasAnyAuthority(AdminAuthorities.SUPER_ADMIN, AdminAuthorities.OPERATOR)
                        // 나머지(회원 · 콘텐츠 · 신고 · 장소 제보 · 지도 조회)는 스태프를 포함한 모든 활성 관리자
                        .anyRequest().hasRole("ADMIN"))
                .build();
    }

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, AccessTokenVerifier verifier,
            RestAuthenticationEntryPoint authenticationEntryPoint, RestAccessDeniedHandler accessDeniedHandler,
            SignedCookieAuthorizationRequestRepository authorizationRequestRepository,
            LinkAwareAuthorizationRequestResolver authorizationRequestResolver,
            OAuth2LoginSuccessHandler oauth2SuccessHandler, OAuth2LoginFailureHandler oauth2FailureHandler,
            TermsUseCase termsUseCase, ErrorResponseWriter errorWriter, PathPatternRequestMatcher.Builder matchers,
            UserAccountUseCase accounts, AdminAccessVerifier admins) {
        http
                // ① CSRF: SPA용 설정(spa) + SameSite=Lax 쿠키 저장소. POST · PUT · PATCH · DELETE에 X-XSRF-TOKEN 헤더가 필요해집니다.
                // 토스 웹훅은 브라우저 쿠키가 없으므로 서명 검증으로만 받고 CSRF는 적용하지 않습니다.
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository())
                        .ignoringRequestMatchers(matchers.matcher(HttpMethod.POST, "/payments/toss/webhook")))
                // ② 세션을 만들지 않습니다. 로그인 여부는 매 요청 쿠키의 Access Token으로 다시 확인합니다.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 폼 로그인 · Basic 인증 · 기본 로그아웃 페이지는 쓰지 않습니다. (로그인은 소셜 로그인, 로그아웃은 /auth/logout API)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // 인증 실패 후 원래 요청을 세션에 저장하는 기능. 세션을 쓰지 않으므로 끕니다.
                .requestCache(AbstractHttpConfigurer::disable)
                // ③ 쿠키 토큰 검증 필터. '비로그인 사용자' 표시를 붙이는 필터(Anonymous)보다 먼저 실행되어야 합니다.
                .addFilterBefore(new JwtCookieAuthenticationFilter(verifier, accounts), AnonymousAuthenticationFilter.class)
                .addFilterBefore(new AdminAccountStatusFilter(admins), AuthorizationFilter.class)
                // ③-2 카카오 · Google 소셜 로그인 (OAuth2). 시작 → 제공자 동의 화면 → 콜백 → 성공 · 실패 처리
                .oauth2Login(oauth2 -> oauth2
                        // 시작 주소 + 중간 상태(state)를 세션 대신 서명된 쿠키에 보관 (로그인 CSRF 방어)
                        // resolver: ?link=가 있으면 계정 연결로 시작 (연결 토큰 · 로그인 쿠키 확인)
                        .authorizationEndpoint(authorization -> authorization
                                .baseUri(OAUTH2_AUTHORIZATION_BASE_URI)
                                .authorizationRequestResolver(authorizationRequestResolver)
                                .authorizationRequestRepository(authorizationRequestRepository))
                        // 시작 단계 실패(연결 거절 등)도 화면으로 돌려보냅니다. 설정하지 않으면 Spring 기본값인 500 응답이 나갑니다.
                        .withObjectPostProcessor(new ObjectPostProcessor<OAuth2AuthorizationRequestRedirectFilter>() {
                            @Override
                            public <O extends OAuth2AuthorizationRequestRedirectFilter> O postProcess(O filter) {
                                filter.setAuthenticationFailureHandler(oauth2FailureHandler);
                                return filter;
                            }
                        })
                        .redirectionEndpoint(redirection -> redirection.baseUri(OAUTH2_CALLBACK_URI))
                        // 제공자가 준 Access Token은 쓰지 않으므로 저장하지 않습니다.
                        .authorizedClientRepository(new NoOpAuthorizedClientRepository())
                        .successHandler(oauth2SuccessHandler)
                        .failureHandler(oauth2FailureHandler))
                // ④ 로그인 필요(401) · 권한 없음 · CSRF 오류(403)를 JSON으로 응답합니다. (기본값은 로그인 페이지 리다이렉트)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                // ⑤ 경로별 접근 규칙. 위에서부터 처음 맞는 규칙이 적용됩니다.
                .authorizeHttpRequests(authorize -> authorize
                        // 오류 응답을 만드는 내부 포워드(/error)는 막지 않아야 원래 오류(404 · 500 등)가 그대로 보입니다.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // 모든 기기에서 로그아웃: 로그인한 회원을 알아야 해서 바로 아래 /auth/** 허용보다 먼저 막습니다.
                        .requestMatchers(HttpMethod.POST, "/auth/logout-all").authenticated()
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        // 약관 전문: 가입 화면의 '보기'에서 로그인 전에 엽니다. 조회(GET)만 엽니다.
                        .requestMatchers(HttpMethod.GET, "/terms/**").permitAll()
                        // 관심사 목록은 가입 화면이 로그인 전에 부름 (#595)
                        .requestMatchers(HttpMethod.GET, "/interests").permitAll()
                        // 피드 지도는 피드 목록과 같게 로그인 필수 (앱 흐름: 시작하기 → 로그인 → 피드)
                        // 바로 아래 /feeds/* 허용 규칙이 /feeds/places까지 열기 때문에 그보다 먼저 막아야 됨 (위에서부터 처음 맞는 규칙 적용)
                        .requestMatchers(HttpMethod.GET, "/feeds/places").authenticated()
                        // 피드 단건 조회(공유 링크 미리보기) — 비로그인도 볼 수 있음
                        // 피드 목록·댓글·대댓글 조회·좋아요·북마크·댓글 작성·수정·삭제는 로그인 필요 (anyRequest 규칙 적용)
                        .requestMatchers(HttpMethod.GET, "/feeds/*").permitAll()
                        // 게시물 대표 사진(302): 상세 조회와 같은 공개 범위 검사라 같이 열어 둠 (비로그인은 전체 공개 게시물만)
                        .requestMatchers(HttpMethod.GET, "/feeds/*/cover").permitAll()
                        // 프로필 피드 목록: 비로그인 시 PUBLIC만 반환하므로 열어 둠
                        .requestMatchers(HttpMethod.GET, "/users/*/feeds").permitAll()
                        // 컬렉션 상세(공유 링크) · 탐색(/collections/discover, 예정) — 비로그인도 볼 수 있음 (비로그인은 PUBLIC만, #286)
                        // '*'는 한 단계만이라 내 목록(GET /collections)과 /collections/{id}/items · /versions는 열리지 않고,
                        // PUT · DELETE는 GET만 여는 이 규칙에 걸리지 않아 anyRequest(로그인 필요)가 적용됨.
                        // /collections/xxx 모양의 로그인 필요 GET을 새로 만들면 이 줄보다 위에 authenticated()로 먼저 막아야 됨 (/feeds/places와 같음)
                        .requestMatchers(HttpMethod.GET, "/collections/*").permitAll()
                        // 방문 기록 (#428): 비로그인 방문도 남겨야 해서 POST만 엶. CSRF 검사는 그대로 적용됨
                        .requestMatchers(HttpMethod.POST, "/visits").permitAll()
                        // 관리자 API. 회원(ROLE_USER)은 403, 비로그인은 401. 공개로 열지 않습니다.
                        // POST의 CSRF 검사는 이 규칙보다 먼저라, 토큰이 없으면 403 INVALID_CSRF_TOKEN입니다.
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        // 나머지는 전부 로그인 필요. 새 API를 만들면 기본으로 보호됩니다.
                        .anyRequest().authenticated())
                // ⑥ 재동의가 필요한 필수 약관에 동의하지 않은 회원은 동의 · 로그아웃 · 탈퇴 외의 요청을 403 TERMS_RECONSENT_REQUIRED로 막습니다.
                //    인가(⑤) 뒤라 비로그인 요청은 원래대로 처리됩니다.
                .addFilterAfter(new TermsConsentFilter(termsUseCase, reconsentAllowedRequests(matchers), errorWriter),
                        AuthorizationFilter.class);
        return http.build();
    }

    /**
     * 동의 받을 필수 약관이 남아 있어도 열어 둘 요청. 동의하러 가는 데 필요한 것만 둡니다.
     * <ul>
     *   <li>약관 전문 · 내 동의 상태 · 동의할 약관 · 동의 (/terms/**, /me/agreements/**)</li>
     *   <li>내 정보 GET /me (프론트가 로그인 상태를 확인), 탈퇴 신청 POST /me/withdrawal (동의 대신 탈퇴를 고를 수 있게)</li>
     *   <li>로그아웃 · 재발급 (/auth/**)</li>
     * </ul>
     * matcher builder는 Spring Boot가 servlet path(/api/v1)를 붙여 만든 빈이라, 위 인가 규칙과 같은 경로 기준입니다.
     */
    private static List<RequestMatcher> reconsentAllowedRequests(PathPatternRequestMatcher.Builder matchers) {
        return List.of(
                matchers.matcher("/terms/**"),
                matchers.matcher("/me/agreements"),
                matchers.matcher("/me/agreements/**"),
                matchers.matcher(HttpMethod.GET, "/me"),
                matchers.matcher(HttpMethod.POST, "/me/withdrawal"),
                matchers.matcher("/auth/**"));
    }

    /**
     * CSRF 토큰을 쿠키(XSRF-TOKEN)로 내려주는 저장소를 만듭니다.
     * <p>
     * 흐름: 서버가 응답에 XSRF-TOKEN 쿠키를 담아 줌 → 프론트 JS가 그 값을 읽어 X-XSRF-TOKEN 헤더로 보냄 → 서버가 둘을 비교.
     * 다른 사이트는 우리 쿠키를 읽을 수 없어서 헤더를 만들 수 없으므로 CSRF가 막힙니다.
     * <ul>
     *   <li>HttpOnly가 아님: 프론트 JS가 값을 읽어야 하기 때문 (Access Token 쿠키는 HttpOnly)</li>
     *   <li>SameSite=Lax: 인증 쿠키와 같은 정책. 다른 사이트의 POST에는 쿠키가 실리지 않음</li>
     *   <li>Secure: HTTPS 요청이면 자동으로 붙음</li>
     * </ul>
     */
    private static CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
        return repository;
    }
}
