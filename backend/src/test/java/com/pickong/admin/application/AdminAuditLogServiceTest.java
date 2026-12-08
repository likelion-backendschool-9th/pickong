package com.pickong.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminAuditLogQueryPort;
import com.pickong.admin.application.service.AdminAuditLogService;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminAuditLogServiceTest {

    @Mock
    private AdminAccountPort accounts;
    @Mock
    private AdminAuditLogQueryPort query;
    @Mock
    private AdminActionLogUseCase actions;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T02:00:00Z"), ZoneOffset.UTC);
    private AdminAuditLogService service;

    @BeforeEach
    void setUp() {
        service = new AdminAuditLogService(accounts, query, actions, clock);
    }

    @Test
    @DisplayName("최고 관리자의 다운로드는 인증된 관리자와 조회 조건만 남긴다")
    void recordsExport() {
        when(accounts.findActiveAccount(7L)).thenReturn(Optional.of(new AdminAccount(7, "admin7", AdminRole.SUPER_ADMIN)));
        var filter = new AdminAuditLogFilter("SANCTION_USER", "ops", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5), 0);

        service.recordCsvExport(7, filter, 3, false);

        ArgumentCaptor<AdminActionLogEntry> saved = ArgumentCaptor.forClass(AdminActionLogEntry.class);
        verify(actions).record(saved.capture());
        AdminActionLogEntry entry = saved.getValue();
        assertThat(entry.adminId()).isEqualTo(7);
        assertThat(entry.actionType()).isEqualTo("ADMIN_AUDIT_LOG_CSV_EXPORT");
        assertThat(entry.createdAt()).isEqualTo(OffsetDateTime.now(clock));
        assertThat(entry.targetType()).isNull();
        assertThat(entry.targetId()).isNull();
        assertThat(entry.detail()).isEqualTo("rows=3;truncated=false;action=SANCTION_USER;adminFilterUnmatched=true;from=2026-12-01;to=2026-12-05");
    }

    @Test
    @DisplayName("최고 관리자가 아니면 저장하지 않는다")
    void rejectsOtherRoles() {
        when(accounts.findActiveAccount(8L)).thenReturn(Optional.of(new AdminAccount(8, "admin8", AdminRole.OPERATOR)));

        assertThatThrownBy(() -> service.recordCsvExport(8, filter(), 1, false))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(CommonErrorCode.FORBIDDEN);
        verify(actions, never()).record(any());
    }

    @Test
    @DisplayName("저장이 실패하면 예외를 그대로 올린다")
    void saveFailurePropagates() {
        when(accounts.findActiveAccount(7L)).thenReturn(Optional.of(new AdminAccount(7, "admin7", AdminRole.SUPER_ADMIN)));
        when(actions.record(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.recordCsvExport(7, filter(), 1, false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("목록 조회는 다운로드 기록을 만들지 않는다")
    void listDoesNotRecord() {
        when(accounts.findActiveAccount(7L)).thenReturn(Optional.of(new AdminAccount(7, "admin7", AdminRole.SUPER_ADMIN)));
        when(query.find(any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyLong())).thenReturn(List.of());

        service.list(7, filter());

        verify(actions, never()).record(any());
    }

    private static AdminAuditLogFilter filter() {
        return new AdminAuditLogFilter(null, null, null, null, 0);
    }
}
