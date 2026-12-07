package com.pickong.collection.adapter.in.web.admin;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminCollectionIntegrationTest {
    private static final String BASE = "/api/v1";
    private static final String PATH = BASE + "/admin/collections";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private long owner;
    private long staff;
    private UUID paid;

    @BeforeEach
    void setUp() {
        owner = jdbc.queryForObject("INSERT INTO users (username, status) VALUES (?, 'ACTIVE') RETURNING id",
                Long.class, username());
        staff = admin("STAFF");
        paid = fixture("홍길동 컬렉션", 500, true);
    }

    @Test
    void listsFiltersAndLoadsDetailsWithAnalyticsSeparatedByRole() throws Exception {
        fixture("홍길동 무료 컬렉션", null, false);
        mvc.perform(get(PATH).servletPath(BASE).param("filter", "PAID").param("q", "홍길동").with(authentication(asAdmin(staff))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(paid.toString()))
                .andExpect(jsonPath("$.items[0].purchaseCount").value(0));
        mvc.perform(get(PATH + "/{id}", paid).servletPath(BASE).with(authentication(asAdmin(staff))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.netSales").isEmpty())
                .andExpect(jsonPath("$.places").isEmpty()).andExpect(jsonPath("$.reports").isEmpty());
        mvc.perform(get(PATH + "/{id}", paid).servletPath(BASE).with(authentication(asAdmin(admin("SUPER_ADMIN")))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.netSales").value(0));
        var member = new UsernamePasswordAuthenticationToken(new LoginUser(owner), null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        mvc.perform(get(PATH).servletPath(BASE).with(authentication(member))).andExpect(status().isForbidden());
    }

    private long admin(String role) {
        return jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'test-only', ?, 'ACTIVE') RETURNING id
                """, Long.class, username(), role);
    }

    private UUID fixture(String title, Integer price, boolean saleEnabled) {
        return jdbc.queryForObject("""
                INSERT INTO collections(owner_id, title, visibility, price, sale_enabled)
                VALUES (?, ?, 'PUBLIC', ?, ?) RETURNING public_id
                """, UUID.class, owner, title, price, saleEnabled);
    }

    private static UsernamePasswordAuthenticationToken asAdmin(long id) {
        return new UsernamePasswordAuthenticationToken(new AdminPrincipal(id), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private static String username() {
        return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
