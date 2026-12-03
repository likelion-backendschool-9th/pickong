package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.domain.model.ImportJob;
import com.pickong.placeimport.domain.vo.ImportFailure;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/** import_jobs 저장 · 조회. */
public interface ImportJobPersistencePort {

    /**
     * 새 작업 저장. 결과를 재사용한 작업(DONE)이면 candidates를 함께 저장합니다.
     *
     * @param candidates 끝난 작업의 후보 목록. 진행 중인 새 작업이면 null
     * @return 작업 id
     */
    long insert(ImportJob job, List<ImportCandidate> candidates);

    Optional<ImportJob> findById(long jobId);

    /** 끝난(DONE) 작업의 후보 목록. 없으면 빈 목록 */
    List<ImportCandidate> findCandidates(long jobId);

    /**
     * 상태 · 단계 · 실패 사유 · 끝난 시각을 저장하되, DB의 작업이 아직 RUNNING일 때만 바꿉니다.
     *
     * @return 바꿨으면 true. 그사이 그만두었거나 정리되었으면 false
     */
    boolean updateIfRunning(ImportJob job);

    /** DONE으로 끝내고 후보 목록을 저장하되, DB의 작업이 아직 RUNNING일 때만. 바꿨으면 true */
    boolean completeIfRunning(ImportJob job, List<ImportCandidate> candidates);

    /** 회원의 진행 중 작업 수 */
    int countRunning(long userId);

    /** since 이후 회원이 요청한 작업 수. 결과를 재사용한 작업은 세지 않습니다 */
    int countRequestedSince(long userId, OffsetDateTime since);

    /**
     * 같은 회원의 요청 확인(동시 · 하루 제한)을 차례로 하도록, 트랜잭션이 끝날 때까지 회원별 잠금을 겁니다.
     * 같은 회원의 요청이 동시에 와도 한도를 넘겨 저장되지 않습니다.
     */
    void lockRequestsOf(long userId);

    /** 이 회원이 같은 대표 주소로 since 이후 끝낸(DONE) 가장 최근 작업 id. 재사용 작업도 포함 */
    Optional<Long> findRecentDoneOf(long userId, String normalizedUrl, OffsetDateTime since);

    /** 같은 대표 주소로 since 이후 끝난(DONE) 가장 최근 작업의 후보 목록 */
    Optional<List<ImportCandidate>> findRecentCandidates(String normalizedUrl, OffsetDateTime since);

    /** updatedBefore 전부터 바뀌지 않은 RUNNING 작업을 실패로. 바꾼 개수 */
    int failStaleRunning(OffsetDateTime updatedBefore, ImportFailure failure, OffsetDateTime now);

    /** createdBefore 전에 만든, 끝난 작업을 지움. 지운 개수 */
    int deleteFinishedCreatedBefore(OffsetDateTime createdBefore);
}
