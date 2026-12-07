package com.pickong.moderation.application.port.out;

import com.pickong.moderation.application.dto.ReceivedReports;

/** 회원에게 들어온 신고. 작성자는 콘텐츠가 있으면 그 작성자, 없으면 스냅샷입니다. */
public interface MemberReportQueryPort {
    ReceivedReports findAgainstUser(long userId, int limit);
}
