package com.pickong.admin.application.port.out;

import com.pickong.admin.domain.model.AdminIpBlock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface AdminIpBlockPort {

    boolean isBlocked(String ip, OffsetDateTime now);

    /** 그 IP의 풀리지 않은 차단(기간이 지났을 수도 있음)을 쓰기 잠금. 호출자 트랜잭션 안에서만 */
    Optional<AdminIpBlock> findOpenByIpForUpdate(String ip);

    Optional<AdminIpBlock> findByIdForUpdate(long id);

    /** 같은 IP에 풀리지 않은 차단이 이미 있으면 ADMIN_IP_ALREADY_BLOCKED */
    AdminIpBlock save(AdminIpBlock block);

    /**
     * @param active true면 지금 차단 중, false면 풀렸거나 기간이 지난 것. 최신순
     */
    List<Row> find(boolean active, OffsetDateTime now, int limit, long offset);

    /** 한 건을 목록과 같은 모양으로 */
    Optional<Row> findRow(long id);

    /** 목록 한 줄: 차단과 차단 · 해제한 관리자 아이디 */
    record Row(AdminIpBlock block, String blockedByUsername, String releasedByUsername) {
    }
}
