package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.PlaceSubmissionView;
import com.pickong.place.application.dto.SubmitPlaceCommand;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 장소 제보 접수와 관리자 심사. 관리자 id는 호출하는 쪽이 인증된 주체에서 꺼냅니다. */
public interface PlaceSubmissionUseCase {

    /** 대기 제보만 만듭니다. 공개 장소는 만들지 않습니다. */
    PlaceSubmissionView submit(SubmitPlaceCommand command);

    /** 회원이 제보할 수 있는 원본 장소의 공개 ID를 일괄 조회합니다. */
    Set<UUID> findEligibleSourceIds(long ownerId, Collection<UUID> publicIds);

    /**
     * 회원 원본 장소별 가장 최근 제보의 상태 이름(PENDING · APPROVED · REJECTED)을 일괄 조회합니다 (#519).
     * 제보한 적이 없는 장소는 결과에 없습니다. 다른 모듈이 place 도메인 타입을 쓰지 않도록 문자열로 돌려줍니다.
     */
    Map<UUID, String> findLatestSubmissionStatuses(long ownerId, Collection<UUID> publicIds);

    /** 필터 없이 전체. 페이지 객체(page, size, totalCount)는 쓰지 않습니다. */
    List<PlaceSubmissionView> list();

    PlaceSubmissionView get(long submissionId);

    PlaceSubmissionView approve(long submissionId, long reviewerAdminId);

    PlaceSubmissionView reject(long submissionId, long reviewerAdminId, String reason);
}
