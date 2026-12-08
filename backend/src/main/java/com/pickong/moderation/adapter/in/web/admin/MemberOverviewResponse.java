package com.pickong.moderation.adapter.in.web.admin;

import com.pickong.feed.application.dto.AdminMemberContent;
import com.pickong.moderation.application.dto.MemberOverview;
import com.pickong.moderation.application.dto.ReceivedReport;
import com.pickong.moderation.domain.model.Sanction;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.OffsetDateTime;
import java.util.List;

/** 회원 상세. 신고자·연락처는 없고, 게시물 대상은 화면 값 POST입니다. */
public record MemberOverviewResponse(
        AdminUserResponse user,
        OffsetDateTime joinedAt,
        long followerCount,
        long followingCount,
        long commentCount,
        List<PostResponse> posts,
        List<CommentResponse> comments,
        List<ReportResponse> reports,
        List<SanctionHistoryResponse> sanctionHistory) {

    public static MemberOverviewResponse from(MemberOverview overview) {
        return new MemberOverviewResponse(AdminUserResponse.from(overview.user()), overview.joinedAt(),
                overview.followerCount(), overview.followingCount(), overview.commentCount(),
                overview.posts().stream().map(PostResponse::from).toList(),
                overview.comments().stream().map(CommentResponse::from).toList(),
                overview.reports().stream().map(ReportResponse::from).toList(),
                overview.sanctionHistory().stream().map(SanctionHistoryResponse::from).toList());
    }

    public record PostResponse(String id, String title, String imageUrl, OffsetDateTime createdAt, boolean hidden, long reportCount) {
        private static PostResponse from(AdminMemberContent.Post post) {
            return new PostResponse(post.id().toString(), post.title(), post.imageUrl(), post.createdAt(), post.hidden(), post.reportCount());
        }
    }

    public record CommentResponse(String id, String postId, String content, OffsetDateTime createdAt, boolean hidden) {
        private static CommentResponse from(AdminMemberContent.Comment comment) {
            return new CommentResponse(Long.toString(comment.id()), comment.postId().toString(), comment.content(),
                    comment.createdAt(), comment.hidden());
        }
    }

    public record ReportResponse(String id, String targetType, String reason, String detail, String status, OffsetDateTime createdAt) {
        private static ReportResponse from(ReceivedReport report) {
            String targetType = report.targetType() == ReportTargetType.FEED ? "POST" : report.targetType().name();
            return new ReportResponse(Long.toString(report.id()), targetType, report.reason(), report.detail(),
                    report.status(), report.createdAt());
        }
    }

    public record SanctionHistoryResponse(String id, String type, String reason, OffsetDateTime startedAt,
            OffsetDateTime until, OffsetDateTime endedAt) {
        private static SanctionHistoryResponse from(Sanction sanction) {
            var response = AdminUserResponse.SanctionResponse.from(sanction);
            return new SanctionHistoryResponse(response.id(), response.type(), response.reason(),
                    response.startedAt(), response.until(), sanction.getEndedAt());
        }
    }
}
