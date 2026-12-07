package com.pickong.admin.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.IpBlockDuration;
import com.pickong.common.error.BusinessException;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminIpBlockTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-07T03:00:00Z");

    @Test
    @DisplayName("기간을 고르면 그 뒤로 저절로 풀리고, 무기한은 풀 때까지 계속된다")
    void expires() {
        AdminIpBlock day = AdminIpBlock.create("203.0.113.7", " 무차별 대입 ", IpBlockDuration.ONE_DAY, 1, AdminRole.OPERATOR, NOW);
        assertThat(day.getReason()).isEqualTo("무차별 대입");
        assertThat(day.isActiveAt(NOW.plusHours(23))).isTrue();
        assertThat(day.isActiveAt(NOW.plusDays(1))).isFalse();
        AdminIpBlock forever = AdminIpBlock.create("203.0.113.7", "사유", IpBlockDuration.PERMANENT, 1, AdminRole.SUPER_ADMIN, NOW);
        assertThat(forever.getExpiresAt()).isNull();
        assertThat(forever.isActiveAt(NOW.plusYears(5))).isTrue();
    }

    @Test
    @DisplayName("최고 관리자는 모두 풀고, 관리자는 관리자가 막은 것만 푼다")
    void releaseRule() {
        AdminIpBlock bySuper = AdminIpBlock.create("203.0.113.7", "사유", IpBlockDuration.PERMANENT, 1, AdminRole.SUPER_ADMIN, NOW);
        AdminIpBlock byOperator = AdminIpBlock.create("203.0.113.8", "사유", IpBlockDuration.PERMANENT, 2, AdminRole.OPERATOR, NOW);
        assertThat(bySuper.releasableBy(AdminRole.SUPER_ADMIN)).isTrue();
        assertThat(bySuper.releasableBy(AdminRole.OPERATOR)).isFalse();
        assertThat(byOperator.releasableBy(AdminRole.OPERATOR)).isTrue();
        assertThat(byOperator.releasableBy(AdminRole.STAFF)).isFalse();
    }

    @Test
    @DisplayName("이미 풀렸거나 기간이 지난 차단은 다시 풀 수 없고, 기간이 지난 차단은 만료 시각으로 닫는다")
    void releaseOnlyActive() {
        AdminIpBlock hour = AdminIpBlock.create("203.0.113.7", "사유", IpBlockDuration.ONE_HOUR, 1, AdminRole.SUPER_ADMIN, NOW);
        AdminIpBlock released = hour.release(1, " ", NOW.plusMinutes(5));
        assertThat(released.getReleasedAt()).isEqualTo(NOW.plusMinutes(5));
        assertThat(released.getReleaseReason()).isNull();
        assertThatThrownBy(() -> released.release(1, null, NOW.plusMinutes(6)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(AdminErrorCode.ADMIN_IP_BLOCK_ENDED));
        assertThatThrownBy(() -> hour.release(1, null, NOW.plusHours(2)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(AdminErrorCode.ADMIN_IP_BLOCK_ENDED));
        assertThat(hour.closeExpired(NOW.plusHours(2)).getReleasedAt()).isEqualTo(NOW.plusHours(1));
        assertThat(hour.closeExpired(NOW)).isSameAs(hour);
    }
}
