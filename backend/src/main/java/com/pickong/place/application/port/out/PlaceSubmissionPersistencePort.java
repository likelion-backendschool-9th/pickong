package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.PlaceSubmission;
import com.pickong.place.domain.vo.PlaceSubmissionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 장소 제보 저장소. 구현은 place 모듈 어댑터만 가집니다.
 * 승인 · 반려로 바뀐 값은 {@link #updateIfPending}으로만 반영합니다.
 */
public interface PlaceSubmissionPersistencePort {

    /** 심사 대기 제보를 새로 저장하고, DB가 부여한 id가 채워진 값을 돌려줍니다. */
    Optional<PlaceSubmission> save(PlaceSubmission submission);

    Set<UUID> findEligibleSourceIds(long ownerId, Collection<UUID> publicIds);

    /** 본인 원본 장소별 가장 최근 제보의 상태와 반려 사유. 제보한 적이 없는 장소는 결과에 없습니다 (#519). */
    Map<UUID, LatestSubmission> findLatestSubmissions(long ownerId, Collection<UUID> publicIds);

    /** @param rejectReason 반려가 아니면 null */
    record LatestSubmission(PlaceSubmissionStatus status, String rejectReason) {
    }

    Optional<PlaceSubmission> findById(long id);

    /** 관리자 목록. 최신 접수 순입니다. */
    List<PlaceSubmission> findAll();

    /**
     * 지금 대기인 행만 승인 · 반려 결과로 바꿉니다.
     *
     * @return 한 행이 바뀌었으면 true. 없거나 이미 처리됐으면 false
     */
    boolean updateIfPending(PlaceSubmission submission);
}
