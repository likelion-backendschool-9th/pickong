package com.pickong.terms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import com.pickong.terms.application.dto.TermsOverview;
import com.pickong.terms.application.port.in.AdminTermsQueryUseCase;
import com.pickong.terms.domain.vo.TermsType;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 약관 현황 (#472). 시계는 2026-12-07 12:00 한국 시간 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AdminTermsIntegrationTest.FixedClock.class})
@Transactional
class AdminTermsIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock termsClock() {
            return Clock.fixed(Instant.parse("2026-12-07T03:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private AdminTermsQueryUseCase terms;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private long adminId;

    @BeforeEach
    void setUp() {
        adminId = jdbc.queryForObject(
                "INSERT INTO admins(username,password_hash,role,status) VALUES (?,'test-only','OPERATOR','ACTIVE') RETURNING id",
                Long.class, "tm-" + UUID.randomUUID().toString().substring(0, 8));
    }

    @Test
    @DisplayName("재동의 필요 버전 이전 동의는 유효 수에 넣지 않고, 철회와 탈퇴도 뺀다")
    void validAgreedFollowsReconsentBaseline() throws Exception {
        TermsOverview before = terms.overview();
        long reconsent = insertTerms("9.0", "2026-12-01T00:00:00+09:00", true);
        long upcoming = insertTerms("9.1", "2027-01-05T00:00:00+09:00", false);
        long oldOnly = user("ACTIVE");
        long previous = user("ACTIVE");
        long current = user("ACTIVE");
        long upcomingUser = user("ACTIVE");
        long both = user("ACTIVE");
        long revoked = user("ACTIVE");
        long withdrawn = user("WITHDRAWN");
        agree(oldOnly, "1.0", false);
        agree(previous, "1.1", false);
        agree(current, "9.0", false);
        agree(upcomingUser, "9.1", false);
        agree(both, "1.0", false);
        agree(both, "9.0", false);
        agree(revoked, "9.0", true);
        agree(withdrawn, "9.0", false);

        TermsOverview after = terms.overview();
        TermsOverview.Type service = type(after, TermsType.SERVICE);

        assertThat(after.generatedAt()).isEqualTo(OffsetDateTime.parse("2026-12-07T03:00:00Z"));
        assertThat(after.members() - before.members()).isEqualTo(6);
        assertThat(service.versions()).extracting(TermsOverview.Version::version).containsSubsequence("1.0", "1.1", "9.0", "9.1");
        assertThat(agreed(service, "1.0") - agreed(type(before, TermsType.SERVICE), "1.0")).isEqualTo(2);
        assertThat(agreed(service, "1.1") - agreed(type(before, TermsType.SERVICE), "1.1")).isEqualTo(1);
        assertThat(agreed(service, "9.0")).isEqualTo(2);
        assertThat(agreed(service, "9.1")).isEqualTo(1);
        assertThat(service.validAgreed()).isEqualTo(3 + carriedServiceAgreements(oldOnly, previous, current, upcomingUser, both, revoked, withdrawn));
        assertThat(service.validAgreed()).isGreaterThanOrEqualTo(agreed(service, "9.0"));
        assertThat(type(after, TermsType.PRIVACY).validAgreed()).isEqualTo(type(before, TermsType.PRIVACY).validAgreed());
        assertThat(reconsent).isPositive();
        assertThat(upcoming).isPositive();

        mvc.perform(get("/api/v1/admin/terms").servletPath("/api/v1").with(authentication(admin())))
                .andExpect(status().isOk());
        mvc.perform(asUser(oldOnly, get("/api/v1/admin/terms").servletPath("/api/v1"))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("재동의 필요 버전이 없으면 철회와 탈퇴만 빼고 모두 유효하다")
    void validAgreedWithoutReconsentCountsEveryAgreement() {
        long before = type(terms.overview(), TermsType.MARKETING).validAgreed();
        long member = user("ACTIVE");
        long revoked = user("ACTIVE");
        long withdrawn = user("WITHDRAWN");
        agree(member, "MARKETING", "1.0", false);
        agree(revoked, "MARKETING", "1.0", true);
        agree(withdrawn, "MARKETING", "1.0", false);

        assertThat(type(terms.overview(), TermsType.MARKETING).validAgreed()).isEqualTo(before + 1);
    }

    private long insertTerms(String version, String effectiveAt, boolean reconsent) {
        return jdbc.queryForObject("""
                INSERT INTO terms (type, version, title, content_url, is_required, effective_at, requires_reconsent)
                VALUES ('SERVICE', ?, '서비스 이용약관', '/terms/service', TRUE, ?::timestamptz, ?)
                RETURNING id
                """, Long.class, version, effectiveAt, reconsent);
    }

    private void agree(long userId, String version, boolean revoked) {
        agree(userId, "SERVICE", version, revoked);
    }

    private void agree(long userId, String type, String version, boolean revoked) {
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at, revoked_at)
                SELECT ?, id, TIMESTAMPTZ '2026-12-02 00:00:00+09', CASE WHEN ? THEN TIMESTAMPTZ '2026-12-03 00:00:00+09' END
                  FROM terms WHERE type = ? AND version = ?
                """, userId, revoked, type, version);
    }

    /** 이 테스트가 만든 회원을 빼고, 새 기준(2026-12-01) 이후 버전에 남은 동의 */
    private long carriedServiceAgreements(long... excluded) {
        StringBuilder holders = new StringBuilder();
        Object[] args = new Object[excluded.length];
        for (int i = 0; i < excluded.length; i++) {
            if (i > 0) {
                holders.append(',');
            }
            holders.append('?');
            args[i] = excluded[i];
        }
        Long count = jdbc.queryForObject("""
                SELECT count(DISTINCT a.user_id)
                  FROM user_terms_agreements a
                  JOIN terms t ON t.id = a.terms_id AND t.type = 'SERVICE'
                  JOIN users u ON u.id = a.user_id AND u.status <> 'WITHDRAWN'
                 WHERE a.revoked_at IS NULL
                   AND t.effective_at >= TIMESTAMPTZ '2026-12-01 00:00:00+09'
                   AND a.user_id NOT IN (%s)
                """.formatted(holders), Long.class, args);
        return count == null ? 0 : count;
    }

    private static TermsOverview.Type type(TermsOverview overview, TermsType type) {
        return overview.types().stream().filter(row -> row.type() == type).findFirst().orElseThrow();
    }

    private static long agreed(TermsOverview.Type type, String version) {
        return type.versions().stream().filter(row -> row.version().equals(version)).findFirst().orElseThrow().agreed();
    }

    private long user(String status) {
        String name = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users(username, status) VALUES (?, ?) RETURNING id", Long.class, name, status);
    }

    private UsernamePasswordAuthenticationToken admin() {
        return new UsernamePasswordAuthenticationToken(new AdminPrincipal(adminId), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private MockHttpServletRequestBuilder asUser(long userId, MockHttpServletRequestBuilder request) {
        return request.with(authentication(new UsernamePasswordAuthenticationToken(new LoginUser(userId), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
