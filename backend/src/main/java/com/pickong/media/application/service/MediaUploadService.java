package com.pickong.media.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.dto.UploadTicket;
import com.pickong.media.application.dto.UploadedMedia;
import com.pickong.media.application.port.in.MediaUploadUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.application.port.out.ObjectStoragePort.StoredObject;
import com.pickong.media.application.port.out.ObjectStoragePort.UploadUrl;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.ImageDimensions;
import com.pickong.media.domain.model.ImageFileSignature;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.model.UploadLimit;
import com.pickong.media.domain.vo.MediaAccess;
import com.pickong.media.domain.vo.MediaPurpose;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MediaUploadService implements MediaUploadUseCase {

    private static final Logger log = LoggerFactory.getLogger(MediaUploadService.class);

    private final MediaPersistencePort mediaPersistencePort;
    private final ObjectStoragePort objectStoragePort;
    /** 확인(confirm)의 상태 전환만 짧은 트랜잭션으로 묶음 (#363) */
    private final TransactionTemplate transactions;

    public MediaUploadService(MediaPersistencePort mediaPersistencePort, ObjectStoragePort objectStoragePort,
            PlatformTransactionManager transactionManager) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.objectStoragePort = objectStoragePort;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * 1. 그 용도의 저장소 설정이 없으면 503 (쓸 수 없는 URL과 PENDING 기록을 만들지 않음)
     * → 2. 종류와 크기 검사 → 3. 이 회원의 발급을 잠그고 횟수 확인, 넘으면 429 (#354)
     * → 4. 발급 이력과 PENDING 기록 저장 → 5. 그 용도의 버킷, key로 Presigned URL 서명
     */
    @Override
    @Transactional
    public UploadTicket issueUploadUrl(Long userId, String contentType, long sizeBytes, MediaPurpose purpose) {
        if (!objectStoragePort.isConfigured(purpose)) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
        MediaFile issued = MediaFile.issue(userId, contentType, sizeBytes, purpose);
        recordWithinUploadLimit(userId);
        MediaFile media = mediaPersistencePort.save(issued);
        UploadUrl upload = objectStoragePort.createUploadUrl(media.getPurpose(), media.getStorageKey(), media.getMimeType(),
                sizeBytes);
        return new UploadTicket(media.getId(), upload.url(), upload.headers());
    }

    // 1. 회원별 잠금 → 2. 가장 긴 기간보다 오래된 이력 지우기 → 3. 기간마다 횟수 확인 → 4. 이번 발급 남기기
    private void recordWithinUploadLimit(Long userId) {
        mediaPersistencePort.lockUploadsOf(userId);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        mediaPersistencePort.forgetIssuesBefore(userId, now.minus(UploadLimit.DAILY.window()));
        for (UploadLimit limit : UploadLimit.values()) {
            limit.ensureAllows(mediaPersistencePort.countIssuedSince(userId, now.minus(limit.window())));
        }
        mediaPersistencePort.recordIssue(userId, now);
    }

    /**
     * 저장소 요청(HEAD, Range GET)이 끝날 때까지 DB 행을 잠그지 않고, 상태 전환만 짧은 트랜잭션으로 처리합니다 (#363)
     * 1. 잠그지 않고 읽기 → 2. 본인 사진인지 → 3. 이미 확인됐으면 그대로, 이미 실패했으면 409
     * → 4. 저장소 확인 (verifyStoredObject). 파일이 없으면 400, 저장소 오류이거나 저장소를 믿을 수 없으면 503 (둘 다 PENDING 유지)
     * → 5. 짧은 트랜잭션: 행 잠금 → 그 사이 다른 요청이 UPLOADED나 FAILED로 바꿨으면 그 결과를 유지
     *    → 아직 PENDING이면 통과는 UPLOADED + 공개 URL (비공개 사진은 공개 URL 없이), 실패는 FAILED
     * → 6. 트랜잭션 밖: UPLOADED면 돌려줌, 이번 확인이 실패였으면 저장소 파일 삭제 후 실패 이유,
     *    통과였는데 다른 요청이 먼저 FAILED로 바꿨으면 409
     * 4번이 끝난 뒤 5번에서 다시 상태를 보는 이유: 같은 사진의 확인 요청이 동시에 오면 먼저 끝난 쪽 결과를 덮어쓰지 않기 위해서
     * FAILED는 5번에서 커밋한 뒤 파일을 지우므로 "기록은 PENDING인데 파일만 없는" 상태가 생기지 않음
     * 3번에서 다시 저장소를 확인하지 않아도 되는 이유: Presigned URL에 If-None-Match: * 조건이 서명돼 있어 확인 뒤에 덮어쓸 수 없음
     * (AWS S3, R2 기준. Supabase Storage는 이 조건을 무시해서 업로드 주소 유효 시간 안에는 같은 크기, 종류로 덮어쓸 수 있음)
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public UploadedMedia confirmUpload(Long userId, Long mediaId) {
        MediaFile media = mediaPersistencePort.findById(mediaId)
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        media.ensureOwnedBy(userId);

        if (media.isConfirmed()) {
            return UploadedMedia.from(media);
        }
        if (media.isFailed()) {
            throw new BusinessException(MediaErrorCode.MEDIA_UPLOAD_FAILED);
        }

        Optional<MediaErrorCode> error = verifyStoredObject(media);
        String publicUrl = error.isEmpty() && media.access() == MediaAccess.PUBLIC
                ? storageCall(() -> objectStoragePort.publicUrl(media.getPurpose(), media.getStorageKey()))
                : null;

        MediaFile finished = transactions.execute(status -> {
            MediaFile current = mediaPersistencePort.findByIdForUpdate(mediaId)
                    .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
            if (current.isConfirmed() || current.isFailed()) {
                return current;
            }
            if (error.isPresent()) {
                current.markFailed();
            } else {
                current.markUploaded(publicUrl);
            }
            return mediaPersistencePort.save(current);
        });

        if (finished.isConfirmed()) {
            return UploadedMedia.from(finished);
        }
        if (error.isPresent()) {
            deleteQuietly(finished);
            throw new BusinessException(error.get());
        }
        throw new BusinessException(MediaErrorCode.MEDIA_UPLOAD_FAILED);
    }

    /**
     * 저장소에 올라온 파일이 발급한 사진과 맞는지 확인합니다. DB에는 아무것도 저장하지 않습니다
     * 1. HEAD로 물어봄 (없으면 400 MEDIA_NOT_UPLOADED) → 2. 종류나 크기가 다르면 MEDIA_FILE_MISMATCH
     * → 3. 게시물 · 프로필 사진은 파일 앞뒤를 읽어 형식과 가로, 세로를 확인 (#182 · #459, inspectFeedImage)
     * 채팅, 저장 장소 사진은 지금처럼 종류와 크기만 봄
     *
     * @return 실패로 처리할 이유. 통과하면 빈 값
     */
    private Optional<MediaErrorCode> verifyStoredObject(MediaFile media) {
        StoredObject stored = storageCall(() -> objectStoragePort.findObject(media.getPurpose(), media.getStorageKey()))
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED));
        if (!media.matches(stored.contentLength(), stored.contentType())) {
            return Optional.of(MediaErrorCode.MEDIA_FILE_MISMATCH);
        }
        // 프로필 사진(#459)도 공개 주소로 바로 열리므로 게시물 사진과 같이 파일 내용을 봄
        if (media.getPurpose() == MediaPurpose.FEED || media.getPurpose() == MediaPurpose.PROFILE_IMAGE) {
            return inspectFeedImage(media, stored);
        }
        return Optional.empty();
    }

    /**
     * 게시물 사진의 파일 내용 확인 (#182). 사진 전체를 내려받거나 디코딩하지 않고, 앞뒤 일부만 읽습니다.
     * 1. 저장소가 준 ETag가 없으면 503 (읽는 사이 파일이 바뀌지 않았다고 보장할 수 없음, PENDING 유지)
     * → 2. 앞부분 읽기 (JPEG는 가로, 세로를 찾으려고 64KB까지, 나머지는 32바이트) → 3. 형식의 머리가 맞는지
     * → 4. JPEG, PNG는 꼬리(끝 표시)도 맞는지 → 5. 가로, 세로를 읽을 수 있고 긴 변이 4096px 이하인지
     * <p>
     * 파일이 그 사이 사라졌으면 400 MEDIA_NOT_UPLOADED, 저장소 오류(ETag가 달라진 412 등)는 503입니다. 둘 다 PENDING 유지.
     *
     * @return 실패로 처리할 이유. 통과하면 빈 값
     */
    private Optional<MediaErrorCode> inspectFeedImage(MediaFile media, StoredObject stored) {
        String etag = stored.etag();
        if (etag == null || etag.isBlank() || etag.startsWith("W/")) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
        String mime = media.getMimeType();
        long size = stored.contentLength();
        int headSize = (int) Math.min(size,
                "image/jpeg".equals(mime) ? ImageDimensions.JPEG_HEAD_BYTES : ImageFileSignature.HEADER_BYTES);
        byte[] head = readRange(media, etag, 0, headSize);
        if (!ImageFileSignature.hasExpectedHeader(mime, head, size)) {
            return Optional.of(MediaErrorCode.MEDIA_FILE_MISMATCH);
        }
        if (!"image/webp".equals(mime)) {
            int tailSize = (int) Math.min(size, ImageFileSignature.TRAILER_BYTES);
            if (!ImageFileSignature.hasExpectedTrailer(mime, readRange(media, etag, size - tailSize, tailSize))) {
                return Optional.of(MediaErrorCode.MEDIA_FILE_MISMATCH);
            }
        }
        Optional<ImageDimensions> dimensions = ImageDimensions.read(mime, head);
        if (dimensions.isEmpty()) {
            return Optional.of(MediaErrorCode.MEDIA_FILE_MISMATCH);
        }
        return dimensions.get().exceeds(ImageDimensions.MAX_EDGE)
                ? Optional.of(MediaErrorCode.MEDIA_IMAGE_TOO_LARGE)
                : Optional.empty();
    }

    private byte[] readRange(MediaFile media, String etag, long offset, int length) {
        return storageCall(() -> objectStoragePort.readRange(media.getPurpose(), media.getStorageKey(), etag, offset, length))
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED));
    }

    /**
     * 확인 중 저장소 요청을 감쌈 (#363). 저장소 오류(네트워크, 권한, HEAD와 Range GET 사이에 파일이 바뀐 412)는
     * 503 MEDIA_STORAGE_UNAVAILABLE로 바꿈. 사진 기록은 PENDING 그대로라 잠시 뒤 다시 확인할 수 있음
     * 저장소 SDK 오류에는 요청 정보가 담길 수 있어 응답에는 내보내지 않고 로그에만 남김 (관리자 확인의 storageCall과 같은 기준)
     */
    private static <T> T storageCall(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("사진 업로드 확인 중 저장소 요청 실패, 503으로 돌려줌", e);
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
    }

    /**
     * 잘못 올라온 파일을 지움. FAILED를 커밋한 뒤에 부름
     * 저장소 오류(네트워크, 권한)가 나도 원래 실패 이유를 돌려주도록 예외를 밖으로 내지 않음. 남은 파일은 정리 스케줄러(#171)가 지움
     */
    private void deleteQuietly(MediaFile media) {
        try {
            objectStoragePort.deleteObject(media.getPurpose(), media.getStorageKey());
        } catch (RuntimeException e) {
            log.warn("FAILED 사진의 저장소 파일 삭제 실패, 정리 스케줄러 대상으로 남김 mediaId={} key={}",
                    media.getId(), media.getStorageKey(), e);
        }
    }
}
