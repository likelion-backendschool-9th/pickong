package com.pickong.media.application.port.out;

import com.pickong.media.domain.vo.MediaPurpose;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * 오브젝트 스토리지(S3 호환: Supabase Storage) out-port
 * 서비스는 이 인터페이스만 알고, 실제 저장소 호출은 S3StorageAdapter가 함
 * 버킷 · 공개 주소 · 서명 시간은 사진 용도(게시물 · 장소 · 채팅)마다 따로 있어서, 모든 메서드가 용도를 받음
 * 공개 · 비공개 여부는 용도가 정함 (MediaPurpose.access)
 */
public interface ObjectStoragePort {

    /**
     * 그 용도의 저장소를 쓰는 데 필요한 설정값(계정 ID, 키, 버킷, 공개 용도는 공개 URL까지)이 모두 있는지
     * 없어도 앱은 시작하지만, 이때 Presigned URL을 발급하면 실제로는 쓸 수 없는 URL이 나가므로 발급 전에 확인함
     */
    boolean isConfigured(MediaPurpose purpose);

    /**
     * 업로드용 Presigned PUT URL을 만들어 돌려줌
     * 이 URL로는 지정한 key에, 유효 시간 동안, 서명된 Content-Type과 Content-Length의 파일만,
     * key에 객체가 아직 없을 때 한 번만 올릴 수 있음
     */
    UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength);

    /** 저장소에 key 파일이 있으면 크기와 종류를 돌려줌, 없으면 빈 값 */
    Optional<StoredObject> findObject(MediaPurpose purpose, String key);

    /** 한 번에 읽을 수 있는 최대 바이트 수 (JPEG 앞부분에서 가로, 세로를 찾을 때 64KB까지, #182) */
    int MAX_RANGE_BYTES = 64 * 1024;

    /**
     * Reads a bounded byte range of the object version identified by its HEAD ETag.
     * length는 1 이상 {@link #MAX_RANGE_BYTES} 이하. 파일이 없으면 빈 값, HEAD 뒤에 바뀌었으면(ETag 불일치) 저장소 오류(런타임 예외)입니다.
     */
    Optional<byte[]> readRange(MediaPurpose purpose, String key, String etag, long offset, int length);

    /** 저장소에서 key 파일을 지움, 이미 없어도 오류를 내지 않음. 네트워크나 권한 오류면 런타임 예외를 냄 */
    void deleteObject(MediaPurpose purpose, String key);

    /** 공개 용도의 key 파일을 브라우저에서 볼 수 있는 공개 URL (서명 없이 열림) */
    String publicUrl(MediaPurpose purpose, String key);

    /**
     * 비공개 용도의 key 파일을 잠깐 볼 수 있는 Presigned GET URL. 저장소를 부르지 않고 서명만 계산함
     * 유효 시간은 용도마다 다름 (채팅 10분, 게시물 1시간). 볼 권한은 부르는 쪽이 먼저 확인해야 됨
     */
    DownloadUrl createDownloadUrl(MediaPurpose purpose, String key);

    /**
     * signedAt 시각에 서명한 Presigned GET URL. key · signedAt이 같으면 언제 불러도 같은 주소 (브라우저 캐시용, #231)
     * signedAt부터 그 용도의 유효 시간 동안 열림 (그래서 지난 시각으로 서명하면 남은 시간이 그만큼 짧음)
     * 볼 권한은 부르는 쪽이 먼저 확인해야 됨
     */
    DownloadUrl createDownloadUrl(MediaPurpose purpose, String key, Instant signedAt);

    /**
     * Presigned PUT URL과, PUT 요청에 그대로 넣어야 하는 헤더
     *
     * @param headers 서명에 들어간 헤더라서 값이 다르거나 빠지면 저장소가 403으로 거부함
     */
    record UploadUrl(String url, Map<String, String> headers) {
    }

    /** 저장소에 실제로 저장된 파일 정보 (HEAD 응답) */
    record StoredObject(long contentLength, String contentType, String etag) {
        public StoredObject(long contentLength, String contentType) {
            this(contentLength, contentType, null);
        }
    }

    /**
     * 비공개 사진을 볼 수 있는 서명된 주소
     *
     * @param validFor 서명이 유효한 시간 (캐시 시간을 정할 때 씀)
     */
    record DownloadUrl(String url, Duration validFor) {
    }
}
