package com.pickong.admin.application.port.out;

import com.pickong.admin.application.dto.AdminAccessLogEntry;
import com.pickong.admin.application.dto.AdminAccessLogFilter;
import com.pickong.admin.application.dto.AdminAccessLogPage;
import java.time.OffsetDateTime;
import java.util.List;

public interface AdminAccessLogPort {

    /**
     * 기록을 남깁니다. 로그인 서비스는 트랜잭션 밖에서 부르므로 바로 커밋되고, 뒤이어 실패 예외가 나도 기록은 남습니다.
     * (로그인을 트랜잭션 안으로 옮기면 실패 기록이 함께 롤백되니 주의)
     */
    void append(AdminAccessLogEntry entry);

    /**
     * 최신순으로 limit개까지.
     *
     * @param operatorViewerId 관리자(OPERATOR)가 볼 때 그 id. 본인 · 스태프 · 없는 아이디 기록만. 최고 관리자면 null
     */
    List<AdminAccessLogPage.Item> find(AdminAccessLogFilter filter, Long operatorViewerId, OffsetDateTime now, int limit, long offset);
}
