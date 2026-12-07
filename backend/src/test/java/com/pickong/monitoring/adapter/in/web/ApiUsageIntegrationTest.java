package com.pickong.monitoring.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.monitoring.application.port.in.ApiUsageUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "pickong.monitoring.api-usage-alert-delay-ms=3600000")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ApiUsageIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApiUsageUseCase usage;
    @Autowired PlatformTransactionManager transactions;

    private final List<Long> admins = new ArrayList<>();

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM api_usage_alerts");
        jdbc.update("DELETE FROM api_usage_days");
        jdbc.update("DELETE FROM api_usage_months");
        jdbc.update("UPDATE api_usage_policies SET monthly_limit = NULL, block_on_limit = FALSE");
        for (long id : admins) {
            jdbc.update("DELETE FROM admin_action_logs WHERE admin_id = ?", id);
            jdbc.update("DELETE FROM admins WHERE id = ?", id);
        }
    }

    @Test
    void requiresAnActiveAdminAndListsBothApisWithNoDefaultBlock() throws Exception {
        long cs = admin("CS");
        mvc.perform(get("/api/v1/admin/api-usage").servletPath("/api/v1")).andExpect(status().isUnauthorized());
        mvc.perform(as(cs, get("/api/v1/admin/api-usage"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.alertConfigured").value(false))
                .andExpect(jsonPath("$.apis.length()").value(2))
                .andExpect(jsonPath("$.apis[0].id").value("gemini"))
                .andExpect(jsonPath("$.apis[0].month").value(0))
                .andExpect(jsonPath("$.apis[0].monthlyLimit").doesNotExist())
                .andExpect(jsonPath("$.apis[0].blockOnLimit").value(false))
                .andExpect(jsonPath("$.apis[0].daily.length()").value(7))
                .andExpect(jsonPath("$.apis[1].id").value("kakao-walk"));
        jdbc.update("UPDATE admins SET status = 'DISABLED' WHERE id = ?", cs);
        mvc.perform(as(cs, get("/api/v1/admin/api-usage"))).andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesSuperAdminCsrfAndLimitValidation() throws Exception {
        long superAdmin = admin("SUPER_ADMIN");
        String body = "{\"monthlyLimit\":2,\"blockOnLimit\":true}";
        mvc.perform(as(admin("OPERATOR"), change("gemini", body)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(as(admin("CS"), change("gemini", body)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(as(superAdmin, change("gemini", body))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        mvc.perform(as(superAdmin, change("missing", body)).with(csrf())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("API_USAGE_NOT_FOUND"));
        for (String invalid : List.of(
                "{\"monthlyLimit\":null,\"blockOnLimit\":true}",
                "{\"monthlyLimit\":0,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":10000001,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":18446744073709551617,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":1.5,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":2,\"blockOnLimit\":\"false\"}")) {
            mvc.perform(as(superAdmin, change("gemini", invalid)).with(csrf())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mvc.perform(as(superAdmin, change("gemini", body)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("gemini"))
                .andExpect(jsonPath("$.monthlyLimit").value(2))
                .andExpect(jsonPath("$.blockOnLimit").value(true));
        assertThat(jdbc.queryForObject("""
                SELECT detail FROM admin_action_logs WHERE admin_id = ? AND action_type = 'ADMIN_API_USAGE_LIMIT_CHANGE'
                """, String.class, superAdmin)).contains("api=gemini", "monthlyLimit=null->2", "blockOnLimit=false->true");
    }

    @Test
    void rolledBackLimitChangeLeavesPolicyAndAuditUnchanged() {
        long admin = admin("SUPER_ADMIN");
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            usage.updateLimit(admin, "gemini", 5, true);
            status.setRollbackOnly();
        });
        assertThat(usage.list(admin).apis().getFirst().monthlyLimit()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE admin_id = ?", Long.class, admin)).isZero();
    }

    private MockHttpServletRequestBuilder change(String apiId, String body) {
        return put("/api/v1/admin/api-usage/" + apiId + "/limit").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder as(long id, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new AdminPrincipal(id), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    private long admin(String role) {
        long id = jdbc.queryForObject("""
                INSERT INTO admins (username,password_hash,role,status) VALUES (?,'fixture',?,'ACTIVE') RETURNING id
                """, Long.class, "usage-" + UUID.randomUUID(), role);
        admins.add(id);
        return id;
    }
}
