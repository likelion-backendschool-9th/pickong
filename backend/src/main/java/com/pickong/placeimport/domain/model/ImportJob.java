package com.pickong.placeimport.domain.model;

import com.pickong.placeimport.domain.vo.ImportFailure;
import com.pickong.placeimport.domain.vo.ImportJobStatus;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.ImportStep;
import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * 링크 가져오기 작업. RUNNING에서 단계를 앞으로만 옮기고, DONE · FAILED · CANCELED 중 하나로 끝납니다. 끝난 작업은 바뀌지 않습니다.
 * <p>실행과 취소가 동시에 일어날 수 있어서, 저장은 DB에서도 "아직 RUNNING일 때만" 바꿉니다
 * (ImportJobPersistencePort.updateIfRunning). 그래서 취소된 작업에 실행 결과가 덮어써지지 않습니다.
 */
public class ImportJob {

    private final Long id;
    private final long userId;
    private final ImportSource source;
    private final boolean cacheHit;
    private final OffsetDateTime createdAt;
    private ImportJobStatus status;
    private int step;
    private ImportFailure failure;
    private OffsetDateTime finishedAt;

    private ImportJob(Long id, long userId, ImportSource source, boolean cacheHit, OffsetDateTime createdAt,
                      ImportJobStatus status, int step, ImportFailure failure, OffsetDateTime finishedAt) {
        this.id = id;
        this.userId = userId;
        this.source = Objects.requireNonNull(source);
        this.cacheHit = cacheHit;
        this.createdAt = createdAt;
        this.status = Objects.requireNonNull(status);
        this.step = step;
        this.failure = failure;
        this.finishedAt = finishedAt;
    }

    /** 새 작업. 단계 0(시작 전)의 RUNNING입니다. */
    public static ImportJob start(long userId, ImportSource source, OffsetDateTime now) {
        return new ImportJob(null, userId, source, false, now, ImportJobStatus.RUNNING, 0, null, null);
    }

    /** 같은 링크의 최근 결과를 재사용한 작업. 처음부터 끝난(DONE) 상태입니다. */
    public static ImportJob fromCache(long userId, ImportSource source, OffsetDateTime now) {
        if (!source.isUrl()) {
            throw new IllegalArgumentException("결과 재사용은 링크만 합니다.");
        }
        return new ImportJob(null, userId, source, true, now, ImportJobStatus.DONE, ImportStep.TOTAL, null, now);
    }

    /** DB에서 읽은 작업. */
    public static ImportJob restore(long id, long userId, ImportSource source, boolean cacheHit, OffsetDateTime createdAt,
                                    ImportJobStatus status, int step, ImportFailure failure, OffsetDateTime finishedAt) {
        return new ImportJob(id, userId, source, cacheHit, createdAt, status, step, failure, finishedAt);
    }

    /** 다음 단계로. 진행 중이 아니거나 단계를 되돌리면 IllegalStateException */
    public void advanceTo(ImportStep next) {
        requireRunning();
        if (next.number() <= step) {
            throw new IllegalStateException("단계는 앞으로만 옮깁니다: " + step + " → " + next.number());
        }
        step = next.number();
    }

    /** 후보 목록을 다 만든 뒤 끝냄. 마지막 단계로 옮깁니다. */
    public void succeed(OffsetDateTime now) {
        requireRunning();
        status = ImportJobStatus.DONE;
        step = ImportStep.TOTAL;
        finishedAt = now;
    }

    public void fail(ImportFailure reason, OffsetDateTime now) {
        requireRunning();
        status = ImportJobStatus.FAILED;
        failure = Objects.requireNonNull(reason);
        finishedAt = now;
    }

    /**
     * 사용자가 그만둠. 이미 끝난 작업은 그대로 두고 false를 돌려줍니다(그만두기를 여러 번 눌러도 됨).
     * 실행 중인 단계는 다음 단계로 넘어가기 전에 멈춥니다.
     */
    public boolean cancel(OffsetDateTime now) {
        if (status.isFinished()) {
            return false;
        }
        status = ImportJobStatus.CANCELED;
        finishedAt = now;
        return true;
    }

    public boolean isOwnedBy(long memberId) {
        return userId == memberId;
    }

    private void requireRunning() {
        if (status != ImportJobStatus.RUNNING) {
            throw new IllegalStateException("진행 중인 작업이 아닙니다: " + status);
        }
    }

    public Long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public ImportSource getSource() {
        return source;
    }

    public boolean isCacheHit() {
        return cacheHit;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public ImportJobStatus getStatus() {
        return status;
    }

    public int getStep() {
        return step;
    }

    /** FAILED일 때만 있습니다. */
    public ImportFailure getFailure() {
        return failure;
    }

    public OffsetDateTime getFinishedAt() {
        return finishedAt;
    }
}
