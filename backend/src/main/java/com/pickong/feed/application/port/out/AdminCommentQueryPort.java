package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.AdminCommentPage;
import java.util.List;

public interface AdminCommentQueryPort {

    /** 최신순. search가 비면 전체 */
    List<AdminCommentPage.Item> find(String search, boolean reportedOnly, boolean hiddenOnly, int limit, long offset);
}
