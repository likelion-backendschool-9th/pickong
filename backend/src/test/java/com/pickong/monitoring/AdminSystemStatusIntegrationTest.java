package com.pickong.monitoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import com.pickong.payment.adapter.out.external.pg.TossKeyPolicy;
import com.pickong.payment.adapter.out.external.pg.TossPaymentProperties;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminSystemStatusIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private Environment environment;
    @Autowired
    private TossPaymentProperties toss;

    @Test
    @DisplayName("환경, 결제 모드, 최근 요청, 정기 작업을 담고 시크릿은 넣지 않는다")
    void reportsAppTrafficAndJobs() throws Exception {
        long admin = admin();
        String first = body(admin);
        String second = body(admin);

        assertThat((String) JsonPath.read(second, "$.checkedAt")).isNotBlank();
        assertThat((String) JsonPath.read(second, "$.app.environment")).isEqualTo(expectedEnvironment());
        assertThat((String) JsonPath.read(second, "$.app.paymentMode")).isEqualTo(TossKeyPolicy.mode(toss.secretKey()).name());
        assertThat((String) JsonPath.read(second, "$.app.version")).isNotBlank();
        assertThat((String) JsonPath.read(second, "$.app.commit")).isNotBlank();
        assertThat((String) JsonPath.read(second, "$.app.builtAt")).isNotBlank();
        if (!toss.secretKey().isBlank()) {
            assertThat(second).doesNotContain(toss.secretKey());
        }

        long before = ((Number) JsonPath.read(first, "$.traffic.requests24h")).longValue();
        long after = ((Number) JsonPath.read(second, "$.traffic.requests24h")).longValue();
        assertThat(after).isGreaterThan(before);
        assertThat(((Number) JsonPath.read(second, "$.traffic.serverErrors24h")).longValue()).isNotNegative();
        assertThat(((Number) JsonPath.read(second, "$.traffic.p95Ms")).longValue()).isNotNegative();

        List<String> names = JsonPath.read(second, "$.jobs[*].name");
        assertThat(names).contains("결제 승인 복구", "방문 기록 정리", "만료된 채팅 연결 정리", "일정 알림");
        List<String> next = JsonPath.read(second, "$.jobs[?(@.name=='방문 기록 정리')].nextRunAt");
        assertThat(next).singleElement().isNotNull();
        List<Object> last = JsonPath.read(second, "$.jobs[?(@.name=='방문 기록 정리')].lastRunAt");
        assertThat(last).containsExactly((Object) null);
    }

    @Test
    @DisplayName("일반 회원은 403")
    void userIsForbidden() throws Exception {
        long member = jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class,
                "status_" + UUID.randomUUID().toString().substring(0, 8));
        mvc.perform(get("/api/v1/admin/system-status").servletPath("/api/v1")
                        .with(authentication(new UsernamePasswordAuthenticationToken(new LoginUser(member), null,
                                List.of(new SimpleGrantedAuthority("ROLE_USER"))))))
                .andExpect(status().isForbidden());
    }

    private String body(long adminId) throws Exception {
        return mvc.perform(get("/api/v1/admin/system-status").servletPath("/api/v1")
                        .with(authentication(new UsernamePasswordAuthenticationToken(new AdminPrincipal(adminId), null,
                                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String expectedEnvironment() {
        for (String profile : environment.getActiveProfiles()) {
            if ("prod".equals(profile)) {
                return "PROD";
            }
        }
        for (String profile : environment.getActiveProfiles()) {
            if ("dev".equals(profile)) {
                return "DEV";
            }
        }
        return "LOCAL";
    }

    private long admin() {
        return jdbc.queryForObject(
                "INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'test-only', 'OPERATOR', 'ACTIVE') RETURNING id",
                Long.class, "status-" + UUID.randomUUID().toString().substring(0, 8));
    }
}
