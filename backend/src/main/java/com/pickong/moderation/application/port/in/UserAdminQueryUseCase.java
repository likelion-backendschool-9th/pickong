package com.pickong.moderation.application.port.in;

import com.pickong.moderation.application.dto.AdminUserView;
import java.util.List;

import com.pickong.moderation.application.dto.MemberOverview;

/** 관리자 사용자 목록과 회원 상세. 페이지네이션은 목록에 없습니다. */
public interface UserAdminQueryUseCase {
    long countSanctionedUsers();

    List<AdminUserView> list(String query, String filter);

    /** 없는 회원은 404. 게시물·댓글·받은 신고는 최신 20건이고, 제재 이력은 종료된 것까지 최신순입니다. */
    MemberOverview overview(long userId);
}
