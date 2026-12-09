package com.pickong.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.application.port.in.AdminInquiryUseCase;
import com.pickong.inquiry.application.port.in.InquiryUseCase;
import com.pickong.inquiry.application.port.in.InquiryWithdrawalUseCase;
import com.pickong.inquiry.domain.InquiryErrorCode;
import com.pickong.inquiry.domain.policy.InquiryContentPolicy;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class InquiryIntegrationTest {

    @Autowired InquiryUseCase inquiries;
    @Autowired AdminInquiryUseCase adminInquiries;
    @Autowired InquiryWithdrawalUseCase withdrawal;
    @Autowired JdbcTemplate jdbc;

    @Test
    void classifiesInquiryWithoutChangingResolutionState() {
        long member = user();
        long admin = admin();
        InquiryView inquiry = inquiries.create(member, InquiryType.PAYMENT, "결제 화면을 찾기 어려워요");

        adminInquiries.classify(admin, inquiry.id(), InquiryIssueKind.USABILITY, InquiryRootCause.INFORMATION);
        var classified = adminInquiries.list(null).stream().filter(item -> item.id().equals(inquiry.id()))
                .findFirst().orElseThrow();
        assertThat(classified.status()).isEqualTo(InquiryStatus.PENDING);
        assertThat(classified.issueKind()).isEqualTo(InquiryIssueKind.USABILITY);
        assertThat(classified.rootCause()).isEqualTo(InquiryRootCause.INFORMATION);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE admin_id = ? AND action_type = 'CLASSIFY_INQUIRY'",
                Long.class, admin)).isEqualTo(1L);

        adminInquiries.resolve(admin, inquiry.id());
        adminInquiries.classify(admin, inquiry.id(), InquiryIssueKind.BUG, InquiryRootCause.PRODUCT);
        var changed = adminInquiries.list(InquiryStatus.RESOLVED).stream()
                .filter(item -> item.id().equals(inquiry.id())).findFirst().orElseThrow();
        assertThat(changed.issueKind()).isEqualTo(InquiryIssueKind.BUG);
        assertThat(changed.rootCause()).isEqualTo(InquiryRootCause.PRODUCT);
        assertThat(changed.status()).isEqualTo(InquiryStatus.RESOLVED);
    }

    @Test
    void classifiesCancelledInquiryWithoutChangingItsStatus() {
        long member = user();
        long admin = admin();
        InquiryView inquiry = inquiries.create(member, InquiryType.OTHER, "취소한 문의");
        inquiries.cancel(member, inquiry.id());

        adminInquiries.classify(admin, inquiry.id(), InquiryIssueKind.POLICY, InquiryRootCause.POLICY);

        // 취소 상태는 그대로 두고 분류만 남아야됨
        var classified = adminInquiries.list(InquiryStatus.CANCELLED).stream()
                .filter(item -> item.id().equals(inquiry.id())).findFirst().orElseThrow();
        assertThat(classified.status()).isEqualTo(InquiryStatus.CANCELLED);
        assertThat(classified.issueKind()).isEqualTo(InquiryIssueKind.POLICY);
        assertThat(classified.rootCause()).isEqualTo(InquiryRootCause.POLICY);
    }

    @Test
    void classifyRejectsUnknownInquiryAndMissingValuesWithoutSavingAnything() {
        long admin = admin();
        InquiryView inquiry = inquiries.create(user(), InquiryType.OTHER, "분류 전 문의");

        // 없는 문의 id면 404 코드, 분류 값이 빠지면 400 코드
        assertCode(() -> adminInquiries.classify(admin, UUID.randomUUID(), InquiryIssueKind.BUG, InquiryRootCause.PRODUCT),
                InquiryErrorCode.INQUIRY_NOT_FOUND);
        assertThatThrownBy(() -> adminInquiries.classify(admin, inquiry.id(), null, InquiryRootCause.PRODUCT))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        assertThatThrownBy(() -> adminInquiries.classify(admin, inquiry.id(), InquiryIssueKind.BUG, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));

        // 실패한 요청은 분류 값과 관리자 작업 기록을 남기지 않아야 됨
        var untouched = adminInquiries.list(null).stream().filter(item -> item.id().equals(inquiry.id()))
                .findFirst().orElseThrow();
        assertThat(untouched.issueKind()).isNull();
        assertThat(untouched.rootCause()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE admin_id = ? AND action_type = 'CLASSIFY_INQUIRY'",
                Long.class, admin)).isZero();
    }

    @Test
    void memberInquiryResponseDoesNotExposeClassification() {
        // 회원 응답 DTO에는 관리자 분류 필드가 없어야 됨
        assertThat(java.util.Arrays.stream(InquiryView.class.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName))
                .doesNotContain("issueKind", "rootCause", "classifiedBy", "classifiedAt");
    }

    @Test
    void createsOwnInquiryAndAdminResolvesItWithAuditRecord() {
        long member = user();
        long other = user();
        long admin = admin();
        InquiryView inquiry = inquiries.create(member, InquiryType.OTHER, "  도움이 필요해요  ");

        assertThat(inquiry.content()).isEqualTo("도움이 필요해요");
        assertThat(inquiry.status()).isEqualTo(InquiryStatus.PENDING);
        assertThat(inquiries.list(member, 0).items()).hasSize(1);
        assertThat(inquiries.list(other, 0).items()).isEmpty();
        assertThat(adminInquiries.list(InquiryStatus.PENDING)).extracting(row -> row.id()).contains(inquiry.id());

        adminInquiries.resolve(admin, inquiry.id());

        InquiryView resolved = inquiries.list(member, 0).items().getFirst();
        assertThat(resolved.status()).isEqualTo(InquiryStatus.RESOLVED);
        assertThat(resolved.processedAt()).isNotNull();
        assertThat(adminInquiries.list(InquiryStatus.PENDING)).noneMatch(row -> row.id().equals(inquiry.id()));
        // 처리한 관리자와 시각이 기록되고 작업 기록도 남음
        assertThat(jdbc.queryForObject("SELECT processed_by FROM user_inquiries WHERE public_id = ?", Long.class,
                inquiry.id())).isEqualTo(admin);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM admin_action_logs
                 WHERE admin_id = ? AND action_type = 'RESOLVE_INQUIRY' AND target_type = 'INQUIRY'
                """, Long.class, admin)).isEqualTo(1L);
    }

    @Test
    void adminListFiltersByStatusAndShowsUsername() {
        long member = user();
        long admin = admin();
        InquiryView pending = inquiries.create(member, InquiryType.PAYMENT, "결제가 안 돼요");
        InquiryView done = inquiries.create(member, InquiryType.PLACE, "장소가 없어요");
        adminInquiries.resolve(admin, done.id());

        assertThat(adminInquiries.list(null)).extracting(row -> row.id()).contains(pending.id(), done.id());
        assertThat(adminInquiries.list(InquiryStatus.RESOLVED)).extracting(row -> row.id())
                .contains(done.id()).doesNotContain(pending.id());
        assertThat(adminInquiries.list(InquiryStatus.PENDING).stream()
                .filter(row -> row.id().equals(pending.id())).findFirst().orElseThrow().username()).isNotBlank();
    }

    @Test
    void resolvingTwiceOrResolvingCancelledOrUnknownFailsWithConflict() {
        long member = user();
        long admin = admin();
        InquiryView resolved = inquiries.create(member, InquiryType.OTHER, "하나");
        adminInquiries.resolve(admin, resolved.id());
        InquiryView cancelled = inquiries.create(member, InquiryType.OTHER, "둘");
        inquiries.cancel(member, cancelled.id());

        assertCode(() -> adminInquiries.resolve(admin, resolved.id()), InquiryErrorCode.INQUIRY_NOT_RESOLVABLE);
        assertCode(() -> adminInquiries.resolve(admin, cancelled.id()), InquiryErrorCode.INQUIRY_NOT_RESOLVABLE);
        assertCode(() -> adminInquiries.resolve(admin, UUID.randomUUID()), InquiryErrorCode.INQUIRY_NOT_RESOLVABLE);
        // 실패한 처리는 작업 기록을 남기지 않음
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE admin_id = ?", Long.class, admin))
                .isEqualTo(1L);
    }

    @Test
    void rejectsInvalidInput() {
        long member = user();
        assertThatThrownBy(() -> inquiries.create(member, null, "내용")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inquiries.create(member, InquiryType.OTHER, "   ")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inquiries.create(member, InquiryType.OTHER, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inquiries.create(member, InquiryType.OTHER, "가".repeat(2001)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inquiries.list(member, -1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> inquiries.list(member, 10_001)).isInstanceOf(BusinessException.class);
    }

    @Test
    void pagesTwentyAtATimeAndOnlyOwnerCanCancelPendingInquiry() {
        long member = user();
        long other = user();
        for (int index = 0; index < 21; index++) {
            inquiries.create(member, InquiryType.OTHER, "문의 " + index);
        }

        var first = inquiries.list(member, 0);
        assertThat(first.items()).hasSize(20);
        assertThat(first.hasNext()).isTrue();
        assertThat(inquiries.list(member, 1).items()).hasSize(1);
        assertThat(inquiries.list(member, 1).hasNext()).isFalse();

        UUID id = first.items().getFirst().id();
        assertCode(() -> inquiries.cancel(other, id), InquiryErrorCode.INQUIRY_NOT_FOUND);
        assertCode(() -> inquiries.detail(other, id), InquiryErrorCode.INQUIRY_NOT_FOUND);
        inquiries.cancel(member, id);
        assertThat(inquiries.detail(member, id).status()).isEqualTo(InquiryStatus.CANCELLED);
        assertCode(() -> inquiries.cancel(member, id), InquiryErrorCode.INQUIRY_NOT_CANCELLABLE);
    }

    @Test
    void withdrawalErasesContentButKeepsTypeStatusAndTimes() {
        long member = user();
        long other = user();
        long admin = admin();
        InquiryView mine = inquiries.create(member, InquiryType.ACCOUNT, "내 이메일은 a@b.c 예요");
        InquiryView resolved = inquiries.create(member, InquiryType.PAYMENT, "카드 번호 문의");
        adminInquiries.resolve(admin, resolved.id());
        InquiryView others = inquiries.create(other, InquiryType.OTHER, "다른 회원 문의");

        withdrawal.eraseContentOf(member);
        // 여러 번 불려도 결과가 같음
        withdrawal.eraseContentOf(member);

        assertThat(inquiries.detail(member, mine.id()).content()).isEqualTo(InquiryContentPolicy.ERASED_CONTENT);
        InquiryView erasedResolved = inquiries.detail(member, resolved.id());
        assertThat(erasedResolved.content()).isEqualTo(InquiryContentPolicy.ERASED_CONTENT);
        assertThat(erasedResolved.type()).isEqualTo(InquiryType.PAYMENT);
        assertThat(erasedResolved.status()).isEqualTo(InquiryStatus.RESOLVED);
        assertThat(erasedResolved.processedAt()).isNotNull();
        assertThat(inquiries.detail(other, others.id()).content()).isEqualTo("다른 회원 문의");
    }

    private static void assertCode(Runnable action, InquiryErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class)
                .satisfies(error -> assertThat(((BusinessException) error).getErrorCode()).isEqualTo(code));
    }

    private long user() {
        String name = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users(username, status) VALUES (?, 'ACTIVE') RETURNING id", Long.class, name);
    }

    private long admin() {
        String name = "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("""
                INSERT INTO admins(username, password_hash, role, status)
                VALUES (?, 'test-only', 'STAFF', 'ACTIVE') RETURNING id
                """, Long.class, name);
    }
}
