package com.pickong.media.adapter.out.external.r2;

import com.pickong.media.domain.vo.MediaAccess;
import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * application.yml의 pickong.media.r2 설정 (값은 backend/.env 또는 환경변수)
 *
 * @param accountId       Cloudflare 계정 ID (32자). 업로드 주소 https://계정ID.r2.cloudflarestorage.com을 만들 때 씀
 * @param accessKeyId     R2 API 토큰의 Access Key. 두 버킷 모두 읽기 · 쓰기 권한이 있어야 함
 * @param secretAccessKey R2 API 토큰의 Secret Key. 백엔드에만 있고 브라우저로 내려가지 않음
 * @param bucket          공개 버킷 이름 (게시물 사진)
 * @param publicBaseUrl   공개 버킷의 사진을 보여 줄 공개 주소. 끝의 /는 떼고 저장함
 * @param uploadUrlTtl    업로드용 Presigned URL 유효 시간 (기본 5분)
 * @param privateBucket   비공개 버킷 이름 (채팅 사진). 공개 주소(r2.dev · 도메인)를 켜지 않은 버킷이어야 함
 * @param downloadUrlTtl  비공개 사진을 보는 Presigned GET URL 유효 시간 (기본 10분)
 */
@ConfigurationProperties("pickong.media.r2")
public record R2Properties(String accountId, String accessKeyId, String secretAccessKey, String bucket,
        String publicBaseUrl, Duration uploadUrlTtl, String privateBucket, Duration downloadUrlTtl) {

    /** 키가 없는 팀원도 앱을 띄울 수 있게, 빈 값은 not-configured로 바꿈 (빈 계정 ID면 주소를 못 만들어 시작이 실패함) */
    static final String NOT_CONFIGURED = "not-configured";

    public R2Properties {
        accountId = orNotConfigured(accountId);
        accessKeyId = orNotConfigured(accessKeyId);
        secretAccessKey = orNotConfigured(secretAccessKey);
        bucket = orNotConfigured(bucket);
        publicBaseUrl = orNotConfigured(publicBaseUrl);
        privateBucket = orNotConfigured(privateBucket);
        if (uploadUrlTtl == null) {
            uploadUrlTtl = Duration.ofMinutes(5);
        }
        if (downloadUrlTtl == null) {
            downloadUrlTtl = Duration.ofMinutes(10);
        }
        if (publicBaseUrl.endsWith("/")) {
            publicBaseUrl = publicBaseUrl.substring(0, publicBaseUrl.length() - 1);
        }
    }

    /** 공개 버킷의 다섯 값이 모두 채워졌는지. 하나라도 비면 게시물 사진 발급을 막음 */
    public boolean isConfigured() {
        return isConfigured(MediaAccess.PUBLIC);
    }

    /** 그 저장소에 필요한 값이 모두 채워졌는지. 비공개는 공개 주소가 필요 없음 */
    public boolean isConfigured(MediaAccess access) {
        Stream<String> required = access == MediaAccess.PUBLIC
                ? Stream.of(accountId, accessKeyId, secretAccessKey, bucket, publicBaseUrl)
                : Stream.of(accountId, accessKeyId, secretAccessKey, privateBucket);
        return required.noneMatch(NOT_CONFIGURED::equals);
    }

    /** 그 저장소의 버킷 이름 */
    public String bucketFor(MediaAccess access) {
        return access == MediaAccess.PUBLIC ? bucket : privateBucket;
    }

    private static String orNotConfigured(String value) {
        return value == null || value.isBlank() ? NOT_CONFIGURED : value.trim();
    }

    /** R2의 S3 호환 API 주소 */
    public URI endpoint() {
        return URI.create("https://" + accountId + ".r2.cloudflarestorage.com");
    }
}
