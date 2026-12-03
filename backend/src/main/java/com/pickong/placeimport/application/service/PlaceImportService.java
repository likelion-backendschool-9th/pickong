package com.pickong.placeimport.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.dto.ImportCandidateResult;
import com.pickong.placeimport.application.dto.ImportJobResult;
import com.pickong.placeimport.application.dto.ImportPlace;
import com.pickong.placeimport.application.dto.RequestImportCommand;
import com.pickong.placeimport.application.port.in.PlaceImportUseCase;
import com.pickong.placeimport.application.port.out.ImportJobPersistencePort;
import com.pickong.placeimport.application.port.out.SavedPlaceLookupPort;
import com.pickong.placeimport.domain.PlaceImportErrorCode;
import com.pickong.placeimport.domain.event.ImportJobRequestedEvent;
import com.pickong.placeimport.domain.model.ImportJob;
import com.pickong.placeimport.domain.policy.UrlNormalizer;
import com.pickong.placeimport.domain.vo.ImportJobStatus;
import com.pickong.placeimport.domain.vo.ImportSource;
import com.pickong.placeimport.domain.vo.ImportStep;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 링크 가져오기 요청 · 조회 · 그만두기. 실제 분석은 커밋 뒤 {@link ImportJobExecutionService}가 비동기로 합니다.
 */
@Service
@EnableConfigurationProperties(PlaceImportProperties.class)
public class PlaceImportService implements PlaceImportUseCase {

    /** 하루 요청 수는 한국 시간 0시에 다시 셉니다. */
    private static final ZoneId DAY_ZONE = ZoneId.of("Asia/Seoul");

    private final ImportJobPersistencePort jobs;
    private final SavedPlaceLookupPort savedPlaces;
    private final ApplicationEventPublisher events;
    private final PlaceImportProperties properties;
    private final Clock clock;

    public PlaceImportService(ImportJobPersistencePort jobs, SavedPlaceLookupPort savedPlaces,
                              ApplicationEventPublisher events, PlaceImportProperties properties, Clock clock) {
        this.jobs = jobs;
        this.savedPlaces = savedPlaces;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 1. 입력 확인 → 2. 회원별 잠금(같은 회원의 동시 요청이 한도를 넘지 않게) →
     * 3. 내가 같은 링크로 최근에 끝낸 작업이 있으면 그 작업을 그대로 돌려줌(새 행을 만들지 않음) →
     * 4. 다른 회원의 같은 링크 결과가 있으면 끝난 작업으로 저장하고 바로 돌려줌 →
     * 5. 동시 · 하루 제한 확인 → 6. 진행 중 작업 저장 + 커밋 뒤 실행 이벤트
     */
    @Override
    @Transactional
    public ImportJobResult request(RequestImportCommand command) {
        ImportSource source = toSource(command);
        OffsetDateTime now = OffsetDateTime.now(clock);
        jobs.lockRequestsOf(command.userId());

        if (source.isUrl()) {
            OffsetDateTime cacheSince = now.minus(properties.cacheTtl());
            Optional<Long> mine = jobs.findRecentDoneOf(command.userId(), source.normalizedUrl(), cacheSince);
            if (mine.isPresent()) {
                return get(command.userId(), mine.get());
            }
            Optional<List<ImportCandidate>> cached =
                    jobs.findRecentCandidates(source.normalizedUrl(), cacheSince);
            if (cached.isPresent()) {
                ImportJob job = ImportJob.fromCache(command.userId(), source, now);
                long id = jobs.insert(job, cached.get());
                return toResult(id, job, withSaved(command.userId(), cached.get()));
            }
        }

        if (jobs.countRunning(command.userId()) >= properties.maxRunningPerUser()) {
            throw new BusinessException(PlaceImportErrorCode.IMPORT_ALREADY_RUNNING);
        }
        OffsetDateTime startOfDay = LocalDate.now(clock.withZone(DAY_ZONE)).atStartOfDay(DAY_ZONE).toOffsetDateTime();
        if (jobs.countRequestedSince(command.userId(), startOfDay) >= properties.dailyLimitPerUser()) {
            throw new BusinessException(PlaceImportErrorCode.IMPORT_DAILY_LIMIT);
        }

        ImportJob job = ImportJob.start(command.userId(), source, now);
        long id = jobs.insert(job, null);
        events.publishEvent(new ImportJobRequestedEvent(id));
        return toResult(id, job, List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public ImportJobResult get(long userId, long jobId) {
        ImportJob job = findMine(userId, jobId);
        List<ImportCandidateResult> candidates = job.getStatus() == ImportJobStatus.DONE
                ? withSaved(userId, jobs.findCandidates(jobId))
                : List.of();
        return toResult(jobId, job, candidates);
    }

    @Override
    @Transactional
    public void cancel(long userId, long jobId) {
        ImportJob job = findMine(userId, jobId);
        if (job.cancel(OffsetDateTime.now(clock))) {
            jobs.updateIfRunning(job);
        }
    }

    private ImportSource toSource(RequestImportCommand command) {
        boolean hasUrl = command.url() != null && !command.url().isBlank();
        boolean hasText = command.text() != null && !command.text().isBlank();
        if (hasUrl && hasText) {
            throw new BusinessException(PlaceImportErrorCode.IMPORT_SOURCE_CONFLICT);
        }
        if (hasUrl) {
            String url = command.url().strip();
            return UrlNormalizer.normalize(url)
                    .map(normalized -> ImportSource.url(url, normalized))
                    .orElseThrow(() -> new BusinessException(PlaceImportErrorCode.INVALID_IMPORT_URL));
        }
        if (hasText) {
            String text = command.text().strip();
            if (text.length() > properties.maxTextLength()) {
                throw new BusinessException(PlaceImportErrorCode.IMPORT_TEXT_TOO_LONG);
            }
            return ImportSource.text(text);
        }
        throw new BusinessException(PlaceImportErrorCode.IMPORT_SOURCE_REQUIRED);
    }

    private ImportJob findMine(long userId, long jobId) {
        return jobs.findById(jobId)
                .filter(job -> job.isOwnedBy(userId))
                .orElseThrow(() -> new BusinessException(PlaceImportErrorCode.IMPORT_JOB_NOT_FOUND));
    }

    /** 지금 상태를 반영: 지워졌거나 공개가 끝난 장소를 빼고(확인된 장소가 빠지면 확인 필요로), 이미 저장했는지 붙임 */
    private List<ImportCandidateResult> withSaved(long userId, List<ImportCandidate> stored) {
        List<String> placeIds = stored.stream()
                .flatMap(c -> Stream.concat(
                        Stream.ofNullable(c.matchedPlace()), c.alternatives().stream()))
                .map(ImportPlace::id)
                .distinct()
                .toList();
        Set<String> available = placeIds.isEmpty() ? Set.of() : savedPlaces.availableAmong(placeIds);
        List<ImportCandidate> candidates = stored.stream().map(c -> onlyAvailable(c, available)).toList();
        List<String> matchedIds = candidates.stream()
                .filter(c -> c.matchedPlace() != null)
                .map(c -> c.matchedPlace().id())
                .distinct()
                .toList();
        Set<String> saved = matchedIds.isEmpty() ? Set.of() : savedPlaces.savedAmong(userId, matchedIds);
        return candidates.stream()
                .map(c -> new ImportCandidateResult(c, c.matchedPlace() != null && saved.contains(c.matchedPlace().id())))
                .toList();
    }

    static ImportCandidate onlyAvailable(ImportCandidate c, Set<String> available) {
        boolean matchedGone = c.matchedPlace() != null && !available.contains(c.matchedPlace().id());
        List<ImportPlace> alternatives = c.alternatives().stream().filter(p -> available.contains(p.id())).toList();
        if (!matchedGone && alternatives.size() == c.alternatives().size()) {
            return c;
        }
        return new ImportCandidate(c.tempId(), c.extractedName(), c.extractedAddress(), c.evidence(),
                matchedGone ? null : c.matchedPlace(), alternatives, c.confidence(),
                c.needsReview() || matchedGone, c.duplicateOf(), c.geocodedLocation());
    }

    private static ImportJobResult toResult(long id, ImportJob job, List<ImportCandidateResult> candidates) {
        ImportSource source = job.getSource();
        return new ImportJobResult(
                id,
                source.type().name(),
                source.value(),
                job.getStatus().name(),
                job.getStep(),
                ImportStep.TOTAL,
                job.getFailure() == null ? null : job.getFailure().name(),
                job.getFailure() == null ? null : job.getFailure().message(),
                candidates);
    }
}
