package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.AdminCommentPage;

public interface AdminCommentQueryUseCase {

    /** filter는 ALL, REPORTED, HIDDEN. 삭제한 댓글과 삭제한 게시물의 댓글은 제외 */
    AdminCommentPage list(String query, String filter, int page);
}
