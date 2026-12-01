package com.pickong.creator.domain.model;

import static com.pickong.creator.domain.CreatorDomainException.Reason.*;
import static com.pickong.creator.domain.vo.CreatorApplicationStatus.*;

import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 사용자별 신청 회차. 심사 후에도 신청자, 공개 식별자, 제출 내용은 유지됩니다. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class CreatorApplication {

    private static final int INTRO_MIN = 10;
    private static final int REJECTION_REASON_MAX = 200;

    private final Long id;
    private final UUID publicId;
    private final Long userId;
    private final CreatorApplicationCategory category;
    private final String intro;
    private final String plan;
    private final String channelUrl;
    private final CreatorApplicationStatus status;
    private final OffsetDateTime submittedAt;
    private final Long reviewerAdminId;
    private final OffsetDateTime reviewedAt;
    private final String rejectionReason;
    private final OffsetDateTime redactedAt;

    /**
     * 재신청도 새 회차로 생성합니다. 저장 시 이 객체에서 생성한 공개 UUID를 그대로 사용합니다.
     * 회원 상태와 다른 회차 및 현재 자격의 확인은 호출자가 담당합니다.
     */
    public static CreatorApplication submit(Long userId, String category, String intro, String plan,
            String channelUrl, OffsetDateTime submittedAt) {
        if (userId == null || userId <= 0 || submittedAt == null) {
            throw new CreatorDomainException(INVALID_INPUT, "신청 회원과 신청 시각이 필요합니다.");
        }
        var applicationCategory = CreatorApplicationCategory.parse(category);
        String normalizedIntro = trimToNull(intro);
        // 현재 회원 화면 및 Mock의 .length와 같은 UTF-16 길이를 사용합니다.
        if (normalizedIntro == null || normalizedIntro.length() < INTRO_MIN) {
            throw new CreatorDomainException(INVALID_INPUT, "소개를 10자 이상 써 주세요.");
        }
        String normalizedPlan = trimToNull(plan);
        if (normalizedPlan == null) {
            throw new CreatorDomainException(INVALID_INPUT, "만들고 싶은 컬렉션을 적어 주세요.");
        }
        return new CreatorApplication(null, UUID.randomUUID(), userId, applicationCategory, normalizedIntro,
                normalizedPlan, validateChannelUrl(channelUrl), PENDING, submittedAt, null, null, null, null);
    }

    /** 저장된 원문과 판정을 그대로 복원하고 V39의 행 불변식을 검사합니다. */
    public static CreatorApplication restore(Long id, UUID publicId, Long userId, CreatorApplicationCategory category,
            String intro, String plan, String channelUrl, CreatorApplicationStatus status, OffsetDateTime submittedAt,
            Long reviewerAdminId, OffsetDateTime reviewedAt, String rejectionReason, OffsetDateTime redactedAt) {
        if (id == null || id <= 0 || publicId == null || userId == null || userId <= 0
                || status == null || submittedAt == null) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 신청의 식별자, 상태 또는 신청 시각이 올바르지 않습니다.");
        }
        if (status == PENDING ? reviewerAdminId != null || reviewedAt != null
                : reviewerAdminId == null || reviewerAdminId <= 0 || reviewedAt == null
                        || reviewedAt.isBefore(submittedAt)) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 신청의 심사 정보가 올바르지 않습니다.");
        }
        if (redactedAt == null) {
            if (category == null || trimToNull(intro) == null || trimToNull(plan) == null) {
                throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 신청의 원문이 누락됐습니다.");
            }
        } else if (intro != null || plan != null || channelUrl != null || redactedAt.isBefore(submittedAt)
                || (reviewedAt != null && redactedAt.isBefore(reviewedAt))) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 신청의 비식별화 정보가 올바르지 않습니다.");
        }
        boolean requiresReason = status == REJECTED && redactedAt == null;
        if (requiresReason ? trimToNull(rejectionReason) == null
                || rejectionReason.codePointCount(0, rejectionReason.length()) > REJECTION_REASON_MAX
                : rejectionReason != null) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 신청의 반려 사유가 올바르지 않습니다.");
        }
        return new CreatorApplication(id, publicId, userId, category, intro, plan, channelUrl, status, submittedAt,
                reviewerAdminId, reviewedAt, rejectionReason, redactedAt);
    }

    public CreatorApplication approve(Long adminId, OffsetDateTime now) {
        validateReview(adminId, now);
        return reviewed(APPROVED, adminId, now, null);
    }

    public CreatorApplication reject(Long adminId, OffsetDateTime now, String reason) {
        validateReview(adminId, now);
        String normalized = trimToNull(reason);
        if (normalized == null) {
            throw new CreatorDomainException(INVALID_REJECTION_REASON, "반려 사유를 입력해 주세요.");
        }
        if (normalized.codePointCount(0, normalized.length()) > REJECTION_REASON_MAX) {
            throw new CreatorDomainException(REJECTION_REASON_TOO_LONG, "반려 사유는 200자까지 입력할 수 있어요.");
        }
        return reviewed(REJECTED, adminId, now, normalized);
    }

    public boolean isRedacted() {
        return redactedAt != null;
    }

    void requireApprovalSource() {
        if (id == null || status != APPROVED || isRedacted()) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "저장된 정상 승인 신청이 필요합니다.");
        }
    }

    private void validateReview(Long adminId, OffsetDateTime now) {
        if (isRedacted()) {
            throw new CreatorDomainException(REDACTED_APPLICATION, "비식별화된 신청은 심사할 수 없습니다.");
        }
        if (status != PENDING) {
            throw new CreatorDomainException(ALREADY_REVIEWED, "이미 심사한 신청이에요.");
        }
        if (adminId == null || adminId <= 0 || now == null || now.isBefore(submittedAt)) {
            throw new CreatorDomainException(INVALID_REVIEW, "심사 관리자와 신청 시각 이후의 심사 시각이 필요합니다.");
        }
    }

    private CreatorApplication reviewed(CreatorApplicationStatus decision, Long adminId, OffsetDateTime now,
            String reason) {
        return new CreatorApplication(id, publicId, userId, category, intro, plan, channelUrl, decision, submittedAt,
                adminId, now, reason, null);
    }

    private static String validateChannelUrl(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            URI uri = URI.create(value).parseServerAuthority();
            String scheme = uri.getScheme();
            int port = uri.getPort();
            if (("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && (port == -1 || (port >= 1 && port <= 65535))) {
                return value;
            }
        } catch (IllegalArgumentException | java.net.URISyntaxException ignored) {
            // URL 구문 오류도 같은 업무 오류로 처리합니다.
        }
        throw new CreatorDomainException(INVALID_CHANNEL_URL, "채널에 유효한 HTTP 또는 HTTPS 주소를 입력해 주세요.");
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.codePointAt(start))) {
            start += Character.charCount(value.codePointAt(start));
        }
        while (start < end && isSpace(value.codePointBefore(end))) {
            end -= Character.charCount(value.codePointBefore(end));
        }
        return start == end ? null : value.substring(start, end);
    }

    // 신고·제재 메모 및 V39과 같은 공백 집합입니다. NBSP와 NEL을 포함합니다.
    private static boolean isSpace(int point) {
        return Character.isWhitespace(point) || Character.isSpaceChar(point) || point == 0x85;
    }
}
