package com.pickong.moderation.application.port.out;

import com.pickong.moderation.application.dto.ReportEvidenceKey;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 신고 증거 사진(report_media)의 저장소 파일 이름 (#362). 관리자 신고 조회가 서명 주소를 만들 때 씁니다.
 * media 모듈의 저장소와 엔티티는 주입하지 않고 media_files의 storage_key만 읽습니다 (blueprint 6.1 조회 예외).
 */
public interface ReportEvidenceMediaPort {

    /**
     * 신고 id → 증거 사진 storage key와 [사진 n] 번호 목록 (번호 순).
     * 업로드 확인이 끝난 사진(UPLOADED, PROCESSED)만 담고, 정리돼 사라진 사진은 빠집니다. 사진이 없는 신고는 맵에 없습니다.
     * 빈 목록은 조회하지 않고 빈 맵을 돌려줍니다.
     */
    Map<Long, List<ReportEvidenceKey>> findStorageKeys(Collection<Long> reportIds);
}
