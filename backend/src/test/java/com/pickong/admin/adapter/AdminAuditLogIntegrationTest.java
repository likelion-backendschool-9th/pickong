package com.pickong.admin.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.port.in.AdminAuditLogQueryUseCase;
import com.pickong.common.error.BusinessException;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminAuditLogIntegrationTest {

    @Autowired
    private AdminAuditLogQueryUseCase auditLogs;
    @Autowired
    private JdbcTemplate jdbc;

    private final String name = "audit-" + UUID.randomUUID().toString().substring(0, 8);
    private long superAdmin;
    private long operator;

    @BeforeEach
    void setUp() {
        superAdmin = admin(name, "SUPER_ADMIN");
        operator = admin(name + "-op", "OPERATOR");
        // 한국 시간으로 12월 1일 00:30과 11월 30일 23:30
        log("SANCTION_USER", "2026-11-30T15:30:00Z");
        log("HIDE_CONTENT", "2026-11-30T14:30:00Z");
    }

    @Test
    @DisplayName("최신순으로 보여 주고 작업, 관리자, 한국 날짜로 거른다")
    void filters() {
        assertThat(find(null, null, null)).extracting(AdminAuditLogPage.Item::actionType)
                .containsExactly("SANCTION_USER", "HIDE_CONTENT");
        assertThat(find("HIDE_CONTENT", null, null)).hasSize(1);
        assertThat(find(null, LocalDate.of(2026, 12, 1), null)).extracting(AdminAuditLogPage.Item::actionType)
                .containsExactly("SANCTION_USER");
        assertThat(find(null, null, LocalDate.of(2026, 11, 30))).extracting(AdminAuditLogPage.Item::actionType)
                .containsExactly("HIDE_CONTENT");
    }

    @Test
    @DisplayName("CSV 다운로드는 최고 관리자 한 건으로 남고, 목록 조회는 추가하지 않는다")
    void recordsCsvExportOnce() {
        int before = count();
        auditLogs.list(superAdmin, new AdminAuditLogFilter(null, null, null, null, 0));
        assertThat(count()).isEqualTo(before);

        auditLogs.recordCsvExport(superAdmin, new AdminAuditLogFilter("HIDE_CONTENT", name, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 5), 0), 2, false);

        assertThat(count()).isEqualTo(before + 1);
        assertThat(jdbc.queryForObject(
                "SELECT action_type FROM admin_action_logs WHERE admin_id = ? AND action_type = 'ADMIN_AUDIT_LOG_CSV_EXPORT'",
                String.class, superAdmin)).isEqualTo("ADMIN_AUDIT_LOG_CSV_EXPORT");
        assertThat(jdbc.queryForObject(
                "SELECT detail FROM admin_action_logs WHERE admin_id = ? AND action_type = 'ADMIN_AUDIT_LOG_CSV_EXPORT'",
                String.class, superAdmin)).contains("rows=2", "action=HIDE_CONTENT", "from=2026-12-01");
        assertThat(jdbc.queryForObject(
                "SELECT created_at FROM admin_action_logs WHERE admin_id = ? AND action_type = 'ADMIN_AUDIT_LOG_CSV_EXPORT'",
                java.time.OffsetDateTime.class, superAdmin)).isNotNull();
    }

    @Test
    @DisplayName("운영자의 다운로드 기록은 거절되고 행이 늘지 않는다")
    void operatorCannotExport() {
        int before = count();
        assertThatThrownBy(() -> auditLogs.recordCsvExport(operator, new AdminAuditLogFilter(null, null, null, null, 0), 1, false))
                .isInstanceOf(BusinessException.class);
        assertThat(count()).isEqualTo(before);
    }

    @Test
    @DisplayName("최고 관리자가 아니면 볼 수 없고, 잘못된 기간과 쪽 번호는 거절한다")
    void rejects() {
        assertThatThrownBy(() -> auditLogs.list(operator, new AdminAuditLogFilter(null, null, null, null, 0)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> auditLogs.list(superAdmin, new AdminAuditLogFilter(null, null, null, null, -1)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> auditLogs.list(superAdmin,
                new AdminAuditLogFilter(null, null, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1), 0)))
                .isInstanceOf(BusinessException.class);
    }

    private java.util.List<AdminAuditLogPage.Item> find(String action, LocalDate from, LocalDate to) {
        return auditLogs.list(superAdmin, new AdminAuditLogFilter(action, name, from, to, 0)).items();
    }

    private long admin(String username, String role) {
        return jdbc.queryForObject(
                "INSERT INTO admins (username, password_hash, role, status) VALUES (?, 'x', ?, 'ACTIVE') RETURNING id",
                Long.class, username, role);
    }

    private int count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM admin_action_logs", Integer.class);
    }

    private void log(String action, String createdAt) {
        jdbc.update("INSERT INTO admin_action_logs (admin_id, action_type, created_at) VALUES (?, ?, ?::timestamptz)",
                superAdmin, action, createdAt);
    }
}
