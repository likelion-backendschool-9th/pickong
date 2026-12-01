package com.pickong.media.adapter.out.external.r2;

import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.adapter.out.external.r2.R2Properties.Store;
import com.pickong.media.domain.vo.MediaPurpose;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.http.SdkHttpMethod;
import software.amazon.awssdk.http.SdkHttpRequest;
import software.amazon.awssdk.http.auth.aws.signer.AwsV4FamilyHttpSigner.AuthLocation;
import software.amazon.awssdk.http.auth.aws.signer.AwsV4HttpSigner;
import software.amazon.awssdk.http.auth.spi.signer.HttpSigner;
import software.amazon.awssdk.identity.spi.AwsCredentialsIdentity;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.utils.http.SdkHttpUtils;

/** ObjectStoragePort를 Cloudflare R2로 구현함 */
@Component
public class R2StorageAdapter implements ObjectStoragePort {

    // 객체가 하나도 없을 때만 PUT을 허용하는 조건 값
    private static final String IF_NONE_MATCH_ANY = "*";

    private final S3Client client;
    private final S3Presigner presigner;
    private final R2Properties properties;

    public R2StorageAdapter(S3Client client, S3Presigner presigner, R2Properties properties) {
        this.client = client;
        this.presigner = presigner;
        this.properties = properties;
    }

    @Override
    public boolean isConfigured(MediaPurpose purpose) {
        return properties.isConfigured(purpose);
    }

    /**
     * Presigned PUT URL을 만듦. R2를 부르지 않고 비밀키로 서명만 계산함
     * 파일 이름, Content-Type, Content-Length, If-None-Match가 서명에 들어감
     * If-None-Match: * 는 key에 객체가 없을 때만 저장하라는 조건이라, 유효 시간 안에 같은 URL로 다시 PUT해도 412로 거부됨
     * (Presigned URL은 일회용이 아니어서 이 조건이 없으면 업로드 확인이 끝난 사진을 덮어쓸 수 있음)
     */
    @Override
    public UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength) {
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(properties.store(purpose).bucket())
                .key(key)
                .contentType(contentType)
                .contentLength(contentLength)
                .ifNoneMatch(IF_NONE_MATCH_ANY)
                .build();
        String url = presigner.presignPutObject(request -> request
                        .signatureDuration(properties.uploadUrlTtl())
                        .putObjectRequest(put))
                .url()
                .toString();
        // 서명된 헤더 중 브라우저가 직접 넣어야 하는 것만 돌려줌 (Host, Content-Length는 브라우저가 자동으로 넣음)
        return new UploadUrl(url, Map.of("Content-Type", contentType, "If-None-Match", IF_NONE_MATCH_ANY));
    }

    /** HEAD 요청으로 파일 내용은 빼고 크기와 종류만 받아 옴. 없으면 빈 값 */
    @Override
    public Optional<StoredObject> findObject(MediaPurpose purpose, String key) {
        try {
            HeadObjectResponse head = client.headObject(request -> request.bucket(properties.store(purpose).bucket()).key(key));
            return Optional.of(new StoredObject(head.contentLength(), head.contentType(), head.eTag()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            // HEAD 응답에는 본문이 없어서 파일이 없을 때 NoSuchKey 대신 그냥 404로 오는 경우가 있음
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public Optional<byte[]> readRange(MediaPurpose purpose, String key, String etag, long offset, int length) {
        if (offset < 0 || length < 1 || length > 64 || etag == null || etag.isBlank()) {
            throw new IllegalArgumentException("Invalid image verification range");
        }
        long end = offset + length - 1;
        String range = offset + "-" + end;
        try (var response = client.getObject(request -> request.bucket(properties.store(purpose).bucket()).key(key)
                .range("bytes=" + range).ifMatch(etag))) {
            var metadata = response.response();
            if (metadata.contentRange() == null || !metadata.contentRange().startsWith("bytes " + range + "/")
                    || metadata.contentLength() == null || metadata.contentLength() != length
                    || !etag.equals(metadata.eTag())) {
                response.abort();
                throw new IllegalStateException("Unexpected response to bounded image read");
            }
            try {
                byte[] bytes = response.readNBytes(length);
                if (bytes.length != length) {
                    throw new IOException("Incomplete image range");
                }
                return Optional.of(bytes);
            } catch (IOException exception) {
                response.abort();
                throw exception;
            }
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return Optional.empty();
            }
            throw exception;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** S3 삭제는 파일이 없어도 성공으로 응답해서 따로 확인하지 않음 */
    @Override
    public void deleteObject(MediaPurpose purpose, String key) {
        client.deleteObject(request -> request.bucket(properties.store(purpose).bucket()).key(key));
    }

    @Override
    public String publicUrl(MediaPurpose purpose, String key) {
        return properties.store(purpose).publicBaseUrl() + "/" + key;
    }

    /**
     * 그 용도 버킷의 Presigned GET URL. R2를 부르지 않고 서명만 계산함 (유효 시간도 용도의 설정)
     * 브라우저가 img 태그로 여는 주소라 서명에 넣는 헤더가 없음 (Host만)
     */
    @Override
    public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key) {
        Store store = properties.store(purpose);
        GetObjectRequest get = GetObjectRequest.builder()
                .bucket(store.bucket())
                .key(key)
                .build();
        String url = presigner.presignGetObject(request -> request
                        .signatureDuration(store.downloadUrlTtl())
                        .getObjectRequest(get))
                .url()
                .toString();
        return new DownloadUrl(url, store.downloadUrlTtl());
    }

    // R2는 S3 서명 규칙(SigV4)을 쓰고 지역이 없어서 auto
    private static final AwsV4HttpSigner SIGNER = AwsV4HttpSigner.create();

    /**
     * 서명 시각을 직접 정한 Presigned GET URL (#231)
     * S3Presigner는 항상 지금 시각으로 서명해서, 같은 사진도 부를 때마다 주소가 달라져 브라우저 캐시를 못 씀
     * 그래서 SDK 서명기(AwsV4HttpSigner)에 서명 시각(SIGNING_CLOCK)을 넘겨 같은 시각이면 같은 주소가 나오게 함
     * 주소 모양과 서명 방식은 위 createDownloadUrl(S3Presigner)과 같음 (R2StorageAdapterTest에서 두 주소를 비교함)
     * 1. GET 요청 모양(계정 주소/버킷/파일 이름) → 2. 주소 뒤 쿼리에 서명을 붙이는 방식으로 signedAt에 서명
     * 본문이 없는 GET이라 본문 해시 대신 UNSIGNED-PAYLOAD를 씀 (S3Presigner와 같음)
     */
    @Override
    public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key, Instant signedAt) {
        Store store = properties.store(purpose);
        SdkHttpRequest request = SdkHttpRequest.builder()
                .method(SdkHttpMethod.GET)
                .uri(properties.endpoint())
                .encodedPath("/" + store.bucket() + "/" + SdkHttpUtils.urlEncodeIgnoreSlashes(key))
                .build();
        AwsCredentialsIdentity credentials =
                AwsCredentialsIdentity.create(properties.accessKeyId(), properties.secretAccessKey());
        String url = SIGNER.sign(sign -> sign
                        .identity(credentials)
                        .request(request)
                        .putProperty(AwsV4HttpSigner.SERVICE_SIGNING_NAME, "s3")
                        .putProperty(AwsV4HttpSigner.REGION_NAME, "auto")
                        .putProperty(AwsV4HttpSigner.AUTH_LOCATION, AuthLocation.QUERY_STRING)
                        .putProperty(AwsV4HttpSigner.EXPIRATION_DURATION, store.downloadUrlTtl())
                        .putProperty(AwsV4HttpSigner.PAYLOAD_SIGNING_ENABLED, false)
                        // S3는 경로를 한 번만 인코딩하고 정리(normalize)하지 않음
                        .putProperty(AwsV4HttpSigner.DOUBLE_URL_ENCODE, false)
                        .putProperty(AwsV4HttpSigner.NORMALIZE_PATH, false)
                        .putProperty(HttpSigner.SIGNING_CLOCK, Clock.fixed(signedAt, ZoneOffset.UTC)))
                .request()
                .getUri()
                .toString();
        return new DownloadUrl(url, store.downloadUrlTtl());
    }
}
