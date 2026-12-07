package com.pickong.moderation.application.dto;

import com.pickong.feed.application.dto.AdminMemberContent;
import com.pickong.moderation.domain.model.Sanction;
import java.time.OffsetDateTime;
import java.util.List;

/** 관리자 회원 상세. user의 제재는 지금 유효한 것만이고, sanctionHistory는 끝난 이력까지입니다. */
public record MemberOverview(
        AdminUserView user,
        OffsetDateTime joinedAt,
        long followerCount,
        long followingCount,
        long commentCount,
        List<AdminMemberContent.Post> posts,
        List<AdminMemberContent.Comment> comments,
        List<ReceivedReport> reports,
        List<Sanction> sanctionHistory) {

    public MemberOverview {
        posts = List.copyOf(posts);
        comments = List.copyOf(comments);
        reports = List.copyOf(reports);
        sanctionHistory = List.copyOf(sanctionHistory);
    }
}
