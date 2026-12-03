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
import com.pickong.media.domain.vo.MediaAccess;
import com.pickong.media.domain.vo.MediaPurpose;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaUploadService implements MediaUploadUseCase {

    private static final Logger log = LoggerFactory.getLogger(MediaUploadService.class);

    private final MediaPersistencePort mediaPersistencePort;
    private final ObjectStoragePort objectStoragePort;

    public MediaUploadService(MediaPersistencePort mediaPersistencePort, ObjectStoragePort objectStoragePort) {
        this.mediaPersistencePort = mediaPersistencePort;
        this.objectStoragePort = objectStoragePort;
    }

    /**
     * 1. 그 용도의 저장소 설정이 없으면 503 (쓸 수 없는 URL과 PENDING 기록을 만들지 않음)
     * → 2. 종류와 크기 검사 후 PENDING 기록 저장 → 3. 그 용도의 버킷 · key로 Presigned URL 서명
     */
    @Override
    @Transactional
    public UploadTicket issueUploadUrl(Long userId, String contentType, long sizeBytes, MediaPurpose purpose) {
        if (!objectStoragePort.isConfigured(purpose)) {
            throw new BusinessException(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        }
        MediaFile media = mediaPersistencePort.save(MediaFile.issue(userId, contentType, sizeBytes, purpose));
        UploadUrl upload = objectStoragePort.createUploadUrl(media.getPurpose(), media.getStorageKey(), media.getMimeType(),
                sizeBytes);
        return new UploadTicket(media.getId(), upload.url(), upload.headers());
    }

    /**
     * 1. 사진 기록 잠그고 읽기 → 2. 본인 사진인지 → 3. 이미 확인됐으면 그대로, 이미 실패했으면 409
     * → 4. 저장소에 HEAD로 물어봄 → 5. 없으면 400 (PENDING 유지) → 6. 종류나 크기가 다르면 FAILED + 저장소 파일 삭제
     * → 6-1. 게시물 사진은 파일 앞뒤를 읽어 형식과 가로, 세로를 확인 (#182, inspectFeedImage). 틀리면 FAILED + 저장소 파일 삭제
     * → 7. 같으면 UPLOADED + 공개 URL 저장 (비공개 사진은 공개 URL 없이)
     * 6번, 6-1번은 FAILED 저장을 남긴 채 오류를 돌려줘야 해서 BusinessException이 나도 롤백하지 않음
     * (이 메서드에서 저장하고 예외를 던지는 곳은 fail()뿐이라 다른 예외는 롤백할 변경이 없음)
     * 3번에서 다시 저장소를 확인하지 않아도 되는 이유: Presigned URL에 If-None-Match: * 조건이 서명돼 있어 확인 뒤에 덮어쓸 수 없음
     * (AWS S3 · R2 기준. Supabase Storage는 이 조건을 무시해서 업로드 주소 유효 시간 안에는 같은 크기 · 종류로 덮어쓸 수 있음)
     */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public UploadedMedia confirmUpload(Long userId, Long mediaId) {
        MediaFile media = mediaPersistencePort.findByIdForUpdate(mediaId)
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND));
        media.ensureOwnedBy(userId);

        if (media.isConfirmed()) {
            return UploadedMedia.from(media);
        }
        if (media.isFailed()) {
            throw new BusinessException(MediaErrorCode.MEDIA_UPLOAD_FAILED);
        }

        Optional<StoredObject> stored = objectStoragePort.findObject(media.getPurpose(), media.getStorageKey());
        if (stored.isEmpty()) {
            throw new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED);
        }
        if (!media.matches(stored.get().contentLength(), stored.get().contentType())) {
            fail(media, MediaErrorCode.MEDIA_FILE_MISMATCH);
        }
        // 게시물 사진만 파일 내용까지 확인 (#182). 채팅 · 저장 장소 사진은 지금처럼 종류와 크기만 봄
        if (media.getPurpose() == MediaPurpose.FEED) {
            inspectFeedImage(media, stored.get()).ifPresent(error -> fail(media, error));
        }

        media.markUploaded(media.access() == MediaAccess.PUBLIC
                ? objectStoragePort.publicUrl(media.getPurpose(), media.getStorageKey())
                : null);
        return UploadedMedia.from(mediaPersistencePort.save(media));
    }

    /**
     * 게시물 사진의 파일 내용 확인 (#182). 사진 전체를 내려받거나 디코딩하지 않고, 앞뒤 일부만 읽습니다.
     * 1. 저장소가 준 ETag가 없으면 503 (읽는 사이 파일이 바뀌지 않았다고 보장할 수 없음, PENDING 유지)
     * → 2. 앞부분 읽기 (JPEG는 가로, 세로를 찾으려고 64KB까지, 나머지는 32바이트) → 3. 형식의 머리가 맞는지
     * → 4. JPEG, PNG는 꼬리(끝 표시)도 맞는지 → 5. 가로, 세로를 읽을 수 있고 긴 변이 4096px 이하인지
     * <p>
     * 파일이 그 사이 사라졌으면 400 MEDIA_NOT_UPLOADED(PENDING 유지), 저장소 오류는 런타임 예외로 롤백(PENDING 유지)합니다.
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
        return objectStoragePort.readRange(media.getPurpose(), media.getStorageKey(), etag, offset, length)
                .orElseThrow(() -> new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED));
    }

    /** FAILED로 저장하고 저장소 파일을 지운 뒤 오류를 돌려줌 (noRollbackFor라 FAILED는 커밋됨) */
    private void fail(MediaFile media, MediaErrorCode error) {
        media.markFailed();
        mediaPersistencePort.save(media);
        deleteQuietly(media);
        throw new BusinessException(error);
    }

    /**
     * 잘못 올라온 파일을 지움. 저장소 오류(네트워크, 권한)가 나도 예외를 밖으로 내지 않음
     * 런타임 예외가 나가면 FAILED 저장까지 롤백되기 때문. 남은 파일은 FAILED 상태로 남아 정리 스케줄러(#171)가 지움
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
