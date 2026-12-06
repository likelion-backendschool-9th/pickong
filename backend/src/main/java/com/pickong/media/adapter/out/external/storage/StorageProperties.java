package com.pickong.media.adapter.out.external.storage;

import com.pickong.media.domain.vo.MediaAccess;
import com.pickong.media.domain.vo.MediaPurpose;
import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml의 pickong.media.storage 설정 (값은 backend/.env 또는 환경변수)
 * S3 호환 저장소(지금 Supabase Storage, 나중에 AWS S3)의 주소 · 지역 · 키는 함께 쓰고, 버킷은 공개 · 게시물 · 채팅 세 개로 나눔
 * <pre>
 * public-images (공개)  관리자 장소 사진 admin-places/… · 프로필 사진 profiles/…   공개 주소를 DB에 저장
 * feed-images   (비공개) 게시물 사진 feeds/…              게시물 응답을 만들 때 1시간 서명 주소 (#231)
 *                       저장 장소 사진 saved-places/…     저장 장소 응답을 만들 때 같은 방식의 서명 주소 (#292)
 * dm-images     (비공개) 채팅 사진 messages/…, 그룹 채팅방 대표 사진 group-images/…   볼 때마다 몇 분짜리 서명 주소 (#230)
 * </pre>
 *
 * @param endpoint        S3 API 주소. Supabase는 https://프로젝트ID.storage.supabase.co/storage/v1/s3 (경로까지)
 * @param region          서명에 넣는 지역. Supabase는 프로젝트 지역(예: ap-northeast-2), R2는 auto
 * @param accessKeyId     S3 Access Key. 세 버킷 모두 읽기 · 쓰기 권한이 있어야 함
 * @param secretAccessKey S3 Secret Key. 백엔드에만 있고 브라우저로 내려가지 않음
 * @param uploadUrlTtl    업로드용 Presigned URL 유효 시간 (기본 5분)
 * @param publicImages    공개 사진 저장소 (관리자 장소 사진)
 * @param feedImages      게시물 · 저장 장소 사진 저장소 (비공개)
 * @param dmImages        채팅 사진 · 그룹 채팅방 대표 사진 저장소 (비공개)
 */
@ConfigurationProperties("pickong.media.storage")
public record StorageProperties(String endpoint, String region, String accessKeyId, String secretAccessKey,
        Duration uploadUrlTtl, Store publicImages, Store feedImages, Store dmImages) {

    /** 키가 없는 팀원도 앱을 띄울 수 있게, 빈 값은 not-configured로 바꿈 */
    static final String NOT_CONFIGURED = "not-configured";

    /** 주소가 없을 때 SDK 클라이언트를 만들기 위한 자리 표시 주소 (.invalid는 실제로 열리지 않는 도메인) */
    private static final URI UNCONFIGURED_ENDPOINT = URI.create("https://not-configured.invalid");

    /** 게시물 사진 서명 주소 기본 유효 시간 */
    static final Duration FEED_DOWNLOAD_TTL = Duration.ofHours(1);
    /** 채팅 사진 서명 주소 기본 유효 시간 */
    static final Duration DM_DOWNLOAD_TTL = Duration.ofMinutes(10);

    public StorageProperties {
        endpoint = orNotConfigured(endpoint);
        if (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }
        region = orNotConfigured(region);
        accessKeyId = orNotConfigured(accessKeyId);
        secretAccessKey = orNotConfigured(secretAccessKey);
        if (uploadUrlTtl == null) {
            uploadUrlTtl = Duration.ofMinutes(5);
        }
        publicImages = Store.orEmpty(publicImages);
        feedImages = Store.orEmpty(feedImages).withDefaultTtl(FEED_DOWNLOAD_TTL);
        dmImages = Store.orEmpty(dmImages).withDefaultTtl(DM_DOWNLOAD_TTL);
    }

    /** 그 용도의 저장소 설정 */
    public Store store(MediaPurpose purpose) {
        return switch (purpose) {
            case FEED, SAVED_PLACE -> feedImages;
            case MESSAGE, GROUP_IMAGE -> dmImages;
            case ADMIN_PLACE_IMAGE, PROFILE_IMAGE -> publicImages;
        };
    }

    /** 그 용도에 필요한 값이 모두 채워졌는지. 공개 사진은 공개 주소까지, 비공개 사진은 공개 주소가 필요 없음 */
    public boolean isConfigured(MediaPurpose purpose) {
        Store store = store(purpose);
        Stream<String> common = Stream.of(endpoint, region, accessKeyId, secretAccessKey, store.bucket());
        Stream<String> required = purpose.access() == MediaAccess.PUBLIC
                ? Stream.concat(common, Stream.of(store.publicBaseUrl()))
                : common;
        return required.noneMatch(NOT_CONFIGURED::equals);
    }

    private static String orNotConfigured(String value) {
        return value == null || value.isBlank() ? NOT_CONFIGURED : value.trim();
    }

    /** S3 API 주소. 설정이 없으면 열리지 않는 자리 표시 주소 (앱 시작만 되게 함) */
    public URI endpointUri() {
        return NOT_CONFIGURED.equals(endpoint) ? UNCONFIGURED_ENDPOINT : URI.create(endpoint);
    }

    /**
     * 사진 용도 하나의 저장소
     *
     * @param bucket         버킷 이름. 비공개 용도는 공개(Public) 설정을 끈 버킷이어야 함
     * @param publicBaseUrl  공개 용도의 사진을 보여 줄 공개 주소. 끝의 /는 떼고 저장함. 비공개 용도는 쓰지 않음
     *                       Supabase는 https://프로젝트ID.supabase.co/storage/v1/object/public/버킷이름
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
