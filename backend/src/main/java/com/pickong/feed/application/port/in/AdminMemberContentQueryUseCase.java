package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.AdminMemberContent;

/** 관리자 회원 상세가 작성 글을 읽을 때 쓰는 조회. */
public interface AdminMemberContentQueryUseCase {

    /** 최신 20건. 댓글 수는 같은 조건의 전체 건수입니다. */
    AdminMemberContent recentByAuthor(long userId);
}
