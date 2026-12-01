package com.pickong.media.adapter.out.external.r2;

import com.pickong.media.domain.vo.MediaAccess;
import com.pickong.media.domain.vo.MediaPurpose;
import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml의 pickong.media.r2 설정 (값은 backend/.env 또는 환경변수)
 * 계정 · 키는 함께 쓰고, 버킷 · 공개 주소 · 서명 시간은 사진 용도(게시물 · 채팅)마다 따로 둠.
 * 그래서 게시물 사진을 비공개로 바꿔도 채팅 버킷에 섞이지 않고, 용도마다 서명 시간을 다르게 줄 수 있음
 *
 * @param accountId       Cloudflare 계정 ID (32자). 업로드 주소 https://계정ID.r2.cloudflarestorage.com을 만들 때 씀
 * @param accessKeyId     R2 API 토큰의 Access Key. 모든 용도의 버킷에 읽기 · 쓰기 권한이 있어야 함
 * @param secretAccessKey R2 API 토큰의 Secret Key. 백엔드에만 있고 브라우저로 내려가지 않음
 * @param uploadUrlTtl    업로드용 Presigned URL 유효 시간 (기본 5분)
 * @param feed            게시물 · 관리자 장소 사진 저장소
 * @param message         채팅 사진 · 그룹 채팅방 대표 사진 저장소
 */
@ConfigurationProperties("pickong.media.r2")
public record R2Properties(String accountId, String accessKeyId, String secretAccessKey, Duration uploadUrlTtl,
        Store feed, Store message) {

    /** 키가 없는 팀원도 앱을 띄울 수 있게, 빈 값은 not-configured로 바꿈 (빈 계정 ID면 주소를 못 만들어 시작이 실패함) */
    static final String NOT_CONFIGURED = "not-configured";

    /** 게시물 사진 서명 주소 기본 유효 시간 (게시물을 비공개 사진으로 바꿀 때 씀) */
    static final Duration FEED_DOWNLOAD_TTL = Duration.ofHours(1);
    /** 채팅 사진 서명 주소 기본 유효 시간 */
    static final Duration MESSAGE_DOWNLOAD_TTL = Duration.ofMinutes(10);

    public R2Properties {
        accountId = orNotConfigured(accountId);
        accessKeyId = orNotConfigured(accessKeyId);
        secretAccessKey = orNotConfigured(secretAccessKey);
        if (uploadUrlTtl == null) {
            uploadUrlTtl = Duration.ofMinutes(5);
        }
        feed = Store.orEmpty(feed).withDefaultTtl(FEED_DOWNLOAD_TTL);
        message = Store.orEmpty(message).withDefaultTtl(MESSAGE_DOWNLOAD_TTL);
    }

    /** 그 용도의 저장소 설정 */
    public Store store(MediaPurpose purpose) {
        return switch (purpose) {
            case FEED, ADMIN_PLACE_IMAGE -> feed;
            case MESSAGE, GROUP_IMAGE -> message;
        };
    }

    /** 그 용도에 필요한 값이 모두 채워졌는지. 공개 사진은 공개 주소까지, 비공개 사진은 공개 주소가 필요 없음 */
    public boolean isConfigured(MediaPurpose purpose) {
        Store store = store(purpose);
        Stream<String> required = purpose.access() == MediaAccess.PUBLIC
                ? Stream.of(accountId, accessKeyId, secretAccessKey, store.bucket(), store.publicBaseUrl())
                : Stream.of(accountId, accessKeyId, secretAccessKey, store.bucket());
        return required.noneMatch(NOT_CONFIGURED::equals);
    }

    private static String orNotConfigured(String value) {
        return value == null || value.isBlank() ? NOT_CONFIGURED : value.trim();
    }

    /** R2의 S3 호환 API 주소 */
    public URI endpoint() {
        return URI.create("https://" + accountId + ".r2.cloudflarestorage.com");
    }

    /**
     * 사진 용도 하나의 저장소
     *
     * @param bucket         버킷 이름. 비공개 용도는 공개 주소(r2.dev · 도메인)를 켜지 않은 버킷이어야 함
     * @param publicBaseUrl  공개 용도의 사진을 보여 줄 공개 주소. 끝의 /는 떼고 저장함. 비공개 용도는 쓰지 않음
     * @param downloadUrlTtl 비공개 용도의 사진을 보는 Presigned GET URL 유효 시간. 이미 받은 주소는 이 시간 안에 만료됨
     */
    public record Store(String bucket, String publicBaseUrl, Duration downloadUrlTtl) {

        public Store {
            bucket = orNotConfigured(bucket);
            publicBaseUrl = orNotConfigured(publicBaseUrl);
            if (publicBaseUrl.endsWith("/")) {
                publicBaseUrl = publicBaseUrl.substring(0, publicBaseUrl.length() - 1);
            }
        }

        private static Store orEmpty(Store store) {
            return store == null ? new Store(null, null, null) : store;
        }

        private Store withDefaultTtl(Duration ttl) {
            return downloadUrlTtl == null ? new Store(bucket, publicBaseUrl, ttl) : this;
        }
    }
}
