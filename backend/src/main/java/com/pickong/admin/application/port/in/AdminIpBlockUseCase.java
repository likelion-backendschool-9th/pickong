package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminIpBlockView;
import java.util.List;

/**
 * 관리자 화면 IP 차단 (#502). 최고 관리자 · 관리자만 쓰고, 모든 변경은 작업 기록(target_type=IP_BLOCK)에 남깁니다.
 */
public interface AdminIpBlockUseCase {

    /** active=true면 지금 차단 중, false면 끝난 차단. 최신순 50건씩 */
    List<AdminIpBlockView> list(long actorId, boolean active, int page);

    /**
     * @param actorIp  요청한 관리자의 지금 IP. 같은 IP는 막을 수 없습니다(CANNOT_BLOCK_OWN_IP)
     * @param duration 1H · 1D · 7D · 30D · PERMANENT
     */
    AdminIpBlockView block(long actorId, String actorIp, String ip, String duration, String reason);

    /** 최고 관리자는 모두, 관리자는 관리자가 막은 것만. 사유는 선택 */
    AdminIpBlockView release(long actorId, long blockId, String reason);
}
