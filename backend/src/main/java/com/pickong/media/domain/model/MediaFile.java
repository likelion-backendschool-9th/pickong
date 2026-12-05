package com.pickong.media.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.vo.MediaAccess;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 사진 한 장의 기록
 * 흐름: issue(PENDING) → 저장소에 직접 업로드 → confirm 결과에 따라 markUploaded(UPLOADED) 또는 markFailed(FAILED)
 * 용도(purpose)가 저장소(공개 · 비공개)와 파일 이름 앞부분을 정함. 비공개 사진은 공개 주소(url)가 없음
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class MediaFile {

    /** 게시물 사진 한 장의 최대 크기 (10MB) */
    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    /** 허용하는 파일 종류와 저장할 때 붙일 확장자 */
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private Long id;
    private Long userId;
    private Long adminId;
    private MediaStatus status;
    @Builder.Default
    private MediaPurpose purpose = MediaPurpose.FEED;
    private String storageKey;
    private String url;
    private String mimeType;
    private Long sizeBytes;
    private Integer width;
    private Integer height;
    private int retryCount;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    /** 작성자가 지운 시각. 신고 증거라 기록을 남긴 사진에만 있음 (#362) */
    private OffsetDateTime ownerDeletedAt;

    /** 게시물 사진(FEED)으로 새 기록을 만듦 */
    public static MediaFile issue(Long userId, String contentType, long sizeBytes) {
        return issue(userId, contentType, sizeBytes, MediaPurpose.FEED);
    }

    /**
     * Presigned URL을 발급하기 전에 새 기록을 만듦
     * 1. 종류 검사 → 2. 크기 검사 → 3. 추측할 수 없는 파일 이름(용도 앞부분/랜덤UUID.확장자, 예: feeds/…, messages/…) 생성
     * 회원 id를 이름에 넣지 않아 주소만 보고 누구 사진인지 알 수 없음
     */
    public static MediaFile issue(Long userId, String contentType, long sizeBytes, MediaPurpose purpose) {
        return newUpload(purpose, contentType, sizeBytes).userId(userId).build();
    }

    public static MediaFile issueAdminPlaceImage(long adminId, String contentType, long sizeBytes) {
        return newUpload(MediaPurpose.ADMIN_PLACE_IMAGE, contentType, sizeBytes).adminId(adminId).build();
    }

    private static MediaFileBuilder newUpload(MediaPurpose purpose, String contentType, long sizeBytes) {
        String mimeType = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        String extension = EXTENSIONS.get(mimeType);
        if (extension == null) {
            throw new BusinessException(MediaErrorCode.MEDIA_TYPE_NOT_ALLOWED);
        }
        if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
            throw new BusinessException(MediaErrorCode.MEDIA_TOO_LARGE);
        }
        return MediaFile.builder()
                .status(MediaStatus.PENDING)
                .purpose(purpose)
                .storageKey(purpose.keyPrefix() + UUID.randomUUID() + "." + extension)
                .mimeType(mimeType)
                .sizeBytes(sizeBytes);
    }

    /** 남의 사진과 작성자가 지운 사진은 있다는 사실을 숨기려고 없는 사진과 같은 404를 냄 */
    public void ensureOwnedBy(Long viewerId) {
        if (userId == null || !userId.equals(viewerId) || ownerDeletedAt != null) {
            throw new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND);
        }
    }

    public void ensureAdminPlaceImageOwnedBy(long viewerId) {
        if (userId != null || !Objects.equals(adminId, viewerId) || purpose != MediaPurpose.ADMIN_PLACE_IMAGE) {
            throw new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND);
        }
    }

    /** 작성자가 지웠지만 기록은 보존함. 이후 작성자의 삭제 · 연결 요청은 없는 사진으로 처리됨 (#362) */
    public void markOwnerDeleted(OffsetDateTime deletedAt) {
        this.ownerDeletedAt = deletedAt;
    }

    /** 확인을 이미 통과한 사진인지 (같은 확인 요청이 다시 와도 그대로 돌려주려고 씀) */
    public boolean isConfirmed() {
        return status == MediaStatus.UPLOADED || status == MediaStatus.PROCESSED;
    }

    public boolean isFailed() {
        return status == MediaStatus.FAILED;
    }

    /** 저장소에 실제로 올라간 파일이 발급할 때 말한 종류와 크기와 같은지 */
    public boolean matches(long actualSizeBytes, String actualContentType) {
        return sizeBytes != null && sizeBytes == actualSizeBytes
                && actualContentType != null && mimeType != null && mimeType.equalsIgnoreCase(actualContentType.trim());
    }

    /** 이 사진이 들어 있는 저장소 (용도로 정해짐) */
    public MediaAccess access() {
        return purpose.access();
    }

    /**
     * 이 용도에 연결할 수 있는 사진인지
     *
     * @throws BusinessException 400 MEDIA_PURPOSE_MISMATCH — 다른 용도로 올린 사진
     */
    public void ensurePurpose(MediaPurpose expected) {
        if (purpose != expected) {
            throw new BusinessException(MediaErrorCode.MEDIA_PURPOSE_MISMATCH);
        }
    }

    /**
     * 확인 통과: UPLOADED로 바꿈
     *
     * @param publicUrl 공개 사진은 보는 주소, 비공개 사진은 null (볼 때마다 서명된 주소를 만듦)
     */
    public void markUploaded(String publicUrl) {
        this.status = MediaStatus.UPLOADED;
        this.url = publicUrl;
    }

    /** 확인 실패: 게시물에 연결할 수 없게 FAILED로 바꿈 */
    public void markFailed() {
        this.status = MediaStatus.FAILED;
    }
}
