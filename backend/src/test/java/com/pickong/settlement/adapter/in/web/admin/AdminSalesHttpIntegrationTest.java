package com.pickong.settlement.adapter.in.web.admin;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminSalesHttpIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void reportRequiresASuperAdmin() throws Exception {
        mvc.perform(report()).andExpect(status().isUnauthorized());
        long member = user();
        mvc.perform(report().with(authentication(new UsernamePasswordAuthenticationToken(new LoginUser(member), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")))))).andExpect(status().isForbidden());
        mvc.perform(as(admin("OPERATOR"), report())).andExpect(status().isForbidden());
        mvc.perform(as(admin("SUPER_ADMIN"), report())).andExpect(status().isOk());
    }

    @Test
    void ledgerRejectsAnUnknownTypeAndANegativePage() throws Exception {
        long superAdmin = admin("SUPER_ADMIN");
        mvc.perform(as(superAdmin, ledger().param("type", "ALL"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(as(superAdmin, ledger().param("page", "-1"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    void ledgerCsvSetsTheDownloadHeaders() throws Exception {
        mvc.perform(as(admin("SUPER_ADMIN"), get("/api/v1/admin/sales/ledger.csv").servletPath("/api/v1")
                        .param("from", "2026-12-01").param("to", "2026-12-03")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("text/csv")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.containsString("sales-ledger-2026-12-01_2026-12-03.csv")));
    }

    private static MockHttpServletRequestBuilder report() {
        return get("/api/v1/admin/sales/report").servletPath("/api/v1")
                .param("from", "2026-12-01").param("to", "2026-12-03");
    }

    private static MockHttpServletRequestBuilder ledger() {
        return get("/api/v1/admin/sales/ledger").servletPath("/api/v1")
                .param("from", "2026-12-01").param("to", "2026-12-03");
    }

    private static MockHttpServletRequestBuilder as(long adminId, MockHttpServletRequestBuilder request) {
        return request.with(authentication(new UsernamePasswordAuthenticationToken(new AdminPrincipal(adminId), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    private long user() {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class,
                "sale_" + UUID.randomUUID().toString().substring(0, 8));
    }

    private long admin(String role) {
        return jdbc.queryForObject(
                "INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'test-only', ?, 'ACTIVE') RETURNING id",
                Long.class, "sale-" + UUID.randomUUID().toString().substring(0, 8), role);
    }
}
