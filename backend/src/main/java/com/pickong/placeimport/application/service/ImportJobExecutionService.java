package com.pickong.placeimport.application.service;

import com.pickong.place.application.port.in.PlaceSearchUseCase;
import com.pickong.placeimport.application.dto.ExtractionOutcome;
import com.pickong.placeimport.application.dto.ExtractionRun;
import com.pickong.placeimport.application.dto.FetchedContent;
import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.port.in.ImportJobExecutionUseCase;
import com.pickong.placeimport.application.port.out.AddressGeocodePort;
import com.pickong.placeimport.application.port.out.ExtractionRunPort;
import com.pickong.placeimport.application.port.out.ImportJobPersistencePort;
import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.application.port.out.PlaceCandidateExtractorPort;
import com.pickong.placeimport.application.port.out.WebContentFetchPort;
import com.pickong.placeimport.domain.model.ImportJob;
import com.pickong.placeimport.domain.policy.ContentNormalizer;
import com.pickong.placeimport.domain.policy.ImportRetryPolicy;
import com.pickong.placeimport.domain.vo.ImportFailure;
import com.pickong.placeimport.domain.vo.ImportJobStatus;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.ImportStep;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 작업 실행 파이프라인 (blueprint 5.3.3). 외부 호출(수집 · LLM)이 오래 걸리므로 전체를 하나의 트랜잭션으로 묶지 않고,
 * 단계를 기록할 때만 짧게 저장합니다. 저장은 "아직 RUNNING일 때만" 바꾸므로, 그사이 사용자가 그만두면 다음 단계로 넘어가지 않고
 * 진행 중이던 외부 호출의 결과는 버려집니다.
 */
@Service
public class ImportJobExecutionService implements ImportJobExecutionUseCase {

    private static final Logger log = LoggerFactory.getLogger(ImportJobExecutionService.class);

    /** LLM이 너무 많이 뽑아도 매칭(장소 검색)은 이만큼만 합니다. */
    static final int MAX_CANDIDATES = 30;

    private final ImportJobPersistencePort jobs;
    private final ExtractionRunPort runs;
    private final WebContentFetchPort fetcher;
    private final PlaceCandidateExtractorPort extractor;
    private final ImportCandidateMatcher matcher;
    private final PlaceImportProperties properties;
    private final Clock clock;

    public ImportJobExecutionService(ImportJobPersistencePort jobs, ExtractionRunPort runs, WebContentFetchPort fetcher,
                                     PlaceCandidateExtractorPort extractor, PlaceSearchUseCase places,
                                     AddressGeocodePort geocoder,
                                     PlaceImportProperties properties, Clock clock) {
        this.jobs = jobs;
        this.runs = runs;
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.matcher = new ImportCandidateMatcher(places, geocoder);
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(long jobId) {
        ImportJob job = jobs.findById(jobId).orElse(null);
        if (job == null || job.getStatus() != ImportJobStatus.RUNNING) {
            return;
        }
        try {
            if (!advance(job, ImportStep.FETCH)) {
                return;
            }
            String content = content(job.getSource());

            if (!advance(job, ImportStep.EXTRACT)) {
                return;
            }
            ExtractionOutcome outcome = extract(jobId, content);

            if (!advance(job, ImportStep.MATCH)) {
                return;
            }
            List<ImportCandidate> candidates = matcher.match(
                    outcome.candidates().subList(0, Math.min(outcome.candidates().size(), MAX_CANDIDATES)));

            job.succeed(OffsetDateTime.now(clock));
            if (!jobs.completeIfRunning(job, candidates)) {
                log.info("가져오기 {}: 끝나기 전에 그만두었거나 정리되어 결과를 버림", jobId);
            }
        } catch (ImportStepException e) {
            log.info("가져오기 {} 실패: {}", jobId, e.getMessage());
            failIfRunning(job, e.failure());
        } catch (RuntimeException e) {
            log.error("가져오기 {} 중 예상하지 못한 오류", jobId, e);
            failIfRunning(job, ImportFailure.UNKNOWN);
        }
    }

    @Override
    public int failStaleJobs() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        return jobs.failStaleRunning(now.minus(properties.staleAfter()), ImportFailure.TIMEOUT, now);
    }

    @Override
    public int deleteExpiredJobs() {
        return jobs.deleteFinishedCreatedBefore(OffsetDateTime.now(clock).minus(properties.retention()));
    }

    /** 다음 단계로 옮겨 저장. 그사이 그만두었으면 false (멈춤) */
    private boolean advance(ImportJob job, ImportStep step) {
        job.advanceTo(step);
        if (jobs.updateIfRunning(job)) {
            return true;
        }
        log.info("가져오기 {}: {} 단계 전에 그만두어 멈춤", job.getId(), step);
        return false;
    }

    private String content(ImportSource source) {
        FetchedContent fetched = source.isUrl()
                ? withRetry(() -> fetcher.fetch(source))
                : new FetchedContent(null, source.value(), null);
        String content = ContentNormalizer.normalize(fetched.title(), fetched.text(), properties.maxContentLength());
        if (!ContentNormalizer.isMeaningful(content)) {
            throw new ImportStepException(ImportFailure.CONTENT_EMPTY);
        }
        return content;
    }

    /** LLM 호출. 시도마다(실패 포함) 실행 기록을 남깁니다. */
    private ExtractionOutcome extract(long jobId, String content) {
        return withRetry(() -> {
            long started = System.nanoTime();
            try {
                ExtractionOutcome outcome = extractor.extract(content);
                record(new ExtractionRun(jobId, extractor.info(), true, null, outcome, elapsedMs(started)));
                return outcome;
            } catch (ImportStepException e) {
                record(new ExtractionRun(jobId, extractor.info(), false, e.failure().name(), null, elapsedMs(started)));
                throw e;
            }
        });
    }

    private void record(ExtractionRun run) {
        try {
            runs.record(run);
        } catch (RuntimeException e) {
            // 기록은 비용 분석용이라 실패해도 작업은 계속합니다.
            log.warn("가져오기 {}: 실행 기록 저장 실패", run.jobId(), e);
        }
    }

    private <T> T withRetry(Supplier<T> step) {
        for (int attempt = 1; ; attempt++) {
            try {
                return step.get();
            } catch (ImportStepException e) {
                Duration delay = ImportRetryPolicy.retryDelay(e.failure(), attempt, properties.retryBackoff())
                        .orElseThrow(() -> e);
                log.info("가져오기 단계 재시도 ({}번째 실패: {}, {}ms 뒤)", attempt, e.getMessage(), delay.toMillis());
                sleep(delay);
            }
        }
    }

    private void sleep(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ImportStepException(ImportFailure.UNKNOWN, "재시도 대기 중 중단됨", e);
        }
    }

    private void failIfRunning(ImportJob job, ImportFailure failure) {
        if (job.getStatus() != ImportJobStatus.RUNNING) {
            return;
        }
        job.fail(failure, OffsetDateTime.now(clock));
        jobs.updateIfRunning(job);
    }

    private static long elapsedMs(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }
}
