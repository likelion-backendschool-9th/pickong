package com.pickong.moderation.adapter.in.web;

import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.moderation.adapter.in.web.request.CreateReportRequest;
import com.pickong.moderation.adapter.in.web.response.CreateReportResponse;
import com.pickong.moderation.application.dto.ReportCommand;
import com.pickong.moderation.application.port.in.ReportUseCase;
import com.pickong.moderation.domain.ModerationErrorCode;
import com.pickong.moderation.domain.vo.ReportTargetType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 신고 접수. 경로는 {@code /reports}이고, 서블릿 경로 {@code /api/v1}과 겹치지 않습니다.
 * 신고자 id는 로그인 회원에서만 읽습니다. POST의 CSRF 검사는 기존 보안 설정을 그대로 탑니다.
 */
@RestController
@RequestMapping("/reports")
public class ReportController {

    private final ReportUseCase reports;
    // 게시물 공개 id → 내부 id (moderation → feed, blueprint 6.2, #200)
    private final FeedAccessQueryUseCase feedAccess;

    public ReportController(ReportUseCase reports, FeedAccessQueryUseCase feedAccess) {
        this.reports = reports;
        this.feedAccess = feedAccess;
    }

    @PostMapping
    public ResponseEntity<CreateReportResponse> report(@CurrentUser LoginUser user,
            @RequestBody(required = false) CreateReportRequest request) {
        if (user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        if (request == null || request.targetId() == null || request.targetId().isBlank()) {
            throw new BusinessException(ModerationErrorCode.INVALID_REPORT_TARGET);
        }
        ReportTargetType type = targetType(request.targetType());
        String rawTargetId = request.targetId().strip();
        long targetId = targetId(type, rawTargetId);
        var saved = reports.report(new ReportCommand(user.userId(), type, targetId, request.reason(), request.detail()));
        // 응답에는 요청에 보낸 id를 그대로 돌려줌 (게시물 내부 id를 내보내지 않음, 공개 id는 표준 모양으로)
        String responseTargetId = type == ReportTargetType.FEED ? java.util.UUID.fromString(rawTargetId).toString() : String.valueOf(targetId);
        return ResponseEntity.status(HttpStatus.CREATED).body(CreateReportResponse.from(saved, responseTargetId));
    }

    /**
     * 요청의 대상 id → 내부 id
     * 게시물: 공개 id(UUID) → 내부 id. 형식이 틀리거나 없는 게시물이면 볼 수 없는 게시물과 같은 404 REPORT_TARGET_NOT_FOUND (#200)
     * 댓글: 지금처럼 숫자 id. 숫자가 아니거나 0 이하면 400 INVALID_REPORT_TARGET
     */
    private long targetId(ReportTargetType type, String raw) {
        if (type == ReportTargetType.FEED) {
            // 없는 게시물만 빈 값이라 그 밖의 오류는 REPORT_TARGET_NOT_FOUND로 가려지지 않음 (#302 리뷰)
            return feedAccess.findIdOf(raw)
                    .orElseThrow(() -> new BusinessException(ModerationErrorCode.REPORT_TARGET_NOT_FOUND));
        }
        try {
            long id = Long.parseLong(raw);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 INVALID_REPORT_TARGET
        }
        throw new BusinessException(ModerationErrorCode.INVALID_REPORT_TARGET);
    }

    /** 화면의 POST와 저장 값 FEED를 같은 게시물로 받습니다. 회원 · 컬렉션은 거절합니다. */
    private static ReportTargetType targetType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ModerationErrorCode.INVALID_REPORT_TARGET);
        }
        return switch (raw.strip()) {
            case "POST", "FEED" -> ReportTargetType.FEED;
            case "COMMENT" -> ReportTargetType.COMMENT;
            default -> throw new BusinessException(ModerationErrorCode.INVALID_REPORT_TARGET);
        };
    }
}
