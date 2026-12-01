package com.pickong.media.adapter.out.external.r2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pickong.media.adapter.out.external.r2.R2Properties.Store;
import com.pickong.media.application.port.out.ObjectStoragePort.DownloadUrl;
import com.pickong.media.application.port.out.ObjectStoragePort.UploadUrl;
import com.pickong.media.domain.vo.MediaPurpose;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

/**
 * Presigned URL 형식만 확인함. 서명은 R2에 접속하지 않고 계산하므로 가짜 키로도 만들어짐
 * 실제 업로드가 되는지는 진짜 키가 있는 로컬에서 직접 확인해야 됨
 */
class R2StorageAdapterTest {

    private static final String ACCOUNT = "0123456789abcdef0123456789abcdef";

    private final R2Properties properties = new R2Properties(ACCOUNT, "test-access-key", "test-secret-key",
            Duration.ofMinutes(5), new Store("pickong-test", "https://pub-test.r2.dev/", null),
            new Store("pickong-message-test", null, null));
    private final R2ClientConfig config = new R2ClientConfig();
    private final R2StorageAdapter adapter = new R2StorageAdapter(
            config.r2Client(properties), config.r2Presigner(properties), properties);

    /** 계정 · 키는 채우고 버킷 설정만 바꾼 설정 */
    private static R2Properties withStores(Store feed, Store message) {
        return new R2Properties(ACCOUNT, "a", "b", null, feed, message);
    }

    @Test
    @DisplayName("Presigned URL: 계정 주소/버킷/파일 이름, 5분(300초) 유효, Content-Type과 If-None-Match가 서명에 들어감")
    void createUploadUrl() {
        UploadUrl upload = adapter.createUploadUrl(MediaPurpose.FEED, "feeds/abc.jpg", "image/jpeg", 2048);
        URI url = URI.create(upload.url());

        assertThat(url.getScheme()).isEqualTo("https");
        assertThat(url.getHost()).isEqualTo(ACCOUNT + ".r2.cloudflarestorage.com");
        assertThat(url.getPath()).isEqualTo("/pickong-test/feeds/abc.jpg");
        assertThat(url.getQuery()).contains("X-Amz-Expires=300");
        assertThat(url.getQuery()).contains("X-Amz-Signature=");
        assertThat(url.getQuery()).containsPattern("X-Amz-SignedHeaders=[^&]*content-type");
        assertThat(url.getQuery()).containsPattern("X-Amz-SignedHeaders=[^&]*if-none-match");
        // 브라우저가 PUT에 넣어야 하는 헤더. Host와 Content-Length는 브라우저가 자동으로 넣어서 빠짐
        assertThat(upload.headers()).containsOnly(
                Map.entry("Content-Type", "image/jpeg"), Map.entry("If-None-Match", "*"));
        // 비밀키는 주소에 들어가지 않음 (Access Key만 Credential에 들어감)
        assertThat(url.toString()).doesNotContain("test-secret-key");
    }

    @Test
    void administratorPutSignsAnExactLengthAndTheCreateOnlyConditionOffline() {
        var upload = adapter.createUploadUrl(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "image/png", 128);
        URI url = URI.create(upload.url());
        String signedHeaders = url.getQuery().split("X-Amz-SignedHeaders=")[1].split("&")[0];
        assertThat(url.getPath()).endsWith("/admin-places/fixture.png");
        assertThat(signedHeaders.split(";")).contains("content-length", "content-type", "if-none-match");
        assertThat(upload.headers()).containsEntry("If-None-Match", "*").containsEntry("Content-Type", "image/png");
        var response = new com.pickong.media.adapter.in.web.AdminMediaController.PresignedResponse(
                "1", upload.url(), upload.headers());
        assertThat(response.toString()).isEqualTo("PresignedResponse[mediaId=1]");
    }

    @Test
    void readsOnlyTheRequestedVersionAndByteRange() {
        byte[] bytes = {1, 2, 3, 4};
        S3Client storage = mock(S3Client.class);
        when(storage.getObject(org.mockito.ArgumentMatchers.<Consumer<GetObjectRequest.Builder>>any())).thenAnswer(call -> {
            Consumer<GetObjectRequest.Builder> configure = call.getArgument(0);
            var builder = GetObjectRequest.builder();
            configure.accept(builder);
            var request = builder.build();
            assertThat(request.bucket()).isEqualTo(properties.store(MediaPurpose.FEED).bucket());
            assertThat(request.key()).isEqualTo("admin-places/fixture.png");
            assertThat(request.range()).isEqualTo("bytes=10-13");
            assertThat(request.ifMatch()).isEqualTo("\"etag\"");
            return new ResponseInputStream<>(GetObjectResponse.builder().contentRange("bytes 10-13/128")
                    .contentLength(4L).eTag("\"etag\"").build(), new ByteArrayInputStream(bytes));
        });
        var bounded = new R2StorageAdapter(storage, config.r2Presigner(properties), properties);
        assertThat(bounded.readRange(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "\"etag\"", 10, 4)).hasValueSatisfying(
                actual -> assertThat(actual).containsExactly(bytes));
        assertThatThrownBy(() -> bounded.readRange(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "\"etag\"", 10, 65))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("게시물 설정 완료 여부: 계정 · 키 · 버킷 · 공개 주소가 모두 있으면 true, 하나라도 비면 false")
    void isConfigured() {
        assertThat(adapter.isConfigured(MediaPurpose.FEED)).isTrue();
        assertThat(withStores(new Store("bucket", " ", null), null).isConfigured(MediaPurpose.FEED)).isFalse();
        assertThat(new R2Properties(ACCOUNT, "", "b", null, new Store("bucket", "https://pub", null), null)
                .isConfigured(MediaPurpose.FEED)).isFalse();
        assertThat(new R2Properties(null, null, null, null, null, null).isConfigured(MediaPurpose.FEED)).isFalse();
    }

    @Test
    @DisplayName("채팅 사진 업로드: 채팅 버킷 경로로 서명함")
    void createMessageUploadUrl() {
        URI url = URI.create(adapter.createUploadUrl(MediaPurpose.MESSAGE, "messages/abc.webp", "image/webp", 2048).url());

        assertThat(url.getPath()).isEqualTo("/pickong-message-test/messages/abc.webp");
        assertThat(url.getQuery()).containsPattern("X-Amz-SignedHeaders=[^&]*if-none-match");
    }

    @Test
    @DisplayName("채팅 사진 보기: 채팅 버킷의 Presigned GET, 기본 10분(600초), 브라우저가 넣을 헤더 없이 Host만 서명")
    void createDownloadUrl() {
        DownloadUrl download = adapter.createDownloadUrl(MediaPurpose.MESSAGE, "messages/abc.webp");
        URI url = URI.create(download.url());

        assertThat(url.getHost()).isEqualTo(ACCOUNT + ".r2.cloudflarestorage.com");
        assertThat(url.getPath()).isEqualTo("/pickong-message-test/messages/abc.webp");
        assertThat(url.getQuery()).contains("X-Amz-Expires=600");
        assertThat(url.getQuery()).contains("X-Amz-SignedHeaders=host");
        assertThat(url.toString()).doesNotContain("test-secret-key");
        assertThat(download.validFor()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    @DisplayName("서명 시각 지정 GET: SDK의 S3Presigner와 같은 시각 · 같은 유효 시간이면 서명까지 똑같은 주소 (#231)")
    void downloadUrlAtMatchesSdkPresigner() {
        // 1. SDK 공식 방식(지금 시각)으로 서명 → 2. 그 주소의 서명 시각을 꺼내 같은 시각으로 서명 → 3. 비교
        String sdk = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp").url();
        Instant signedAt = Instant.from(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
                .parse(queryOf(sdk).get("X-Amz-Date")));

        String ours = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", signedAt).url();

        // 쿼리 순서는 구현마다 다를 수 있어 주소 앞부분과 쿼리 값을 따로 비교함 (서명이 같으면 R2도 똑같이 받아들임)
        assertThat(ours.substring(0, ours.indexOf('?'))).isEqualTo(sdk.substring(0, sdk.indexOf('?')));
        assertThat(queryOf(ours)).isEqualTo(queryOf(sdk));
    }

    @Test
    @DisplayName("서명 시각 지정 GET: 같은 시각이면 몇 번을 불러도 같은 주소, 시각이 다르면 다른 주소, 비밀키는 주소에 없음 (#231)")
    void downloadUrlAtIsStable() {
        Instant tenOClock = Instant.parse("2026-11-30T10:00:00Z");

        String first = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", tenOClock).url();
        String again = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", tenOClock).url();
        String later = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", tenOClock.plusSeconds(1800)).url();

        assertThat(URI.create(first).getPath()).isEqualTo("/pickong-test/feeds/abc.webp");
        assertThat(queryOf(first)).containsEntry("X-Amz-Date", "20261130T100000Z").containsEntry("X-Amz-Expires", "3600");
        assertThat(again).isEqualTo(first);
        assertThat(later).isNotEqualTo(first);
        assertThat(first).doesNotContain("test-secret-key");
    }

    // 쿼리를 이름 → 값으로 (값은 인코딩된 그대로 비교)
    private static Map<String, String> queryOf(String url) {
        return java.util.Arrays.stream(URI.create(url).getRawQuery().split("&"))
                .map(pair -> pair.split("=", 2))
                .collect(java.util.stream.Collectors.toMap(pair -> pair[0], pair -> pair.length > 1 ? pair[1] : ""));
    }

    @Test
    @DisplayName("서명 주소는 용도마다 버킷과 유효 시간이 다름: 게시물은 게시물 버킷 · 기본 1시간, 설정하면 그 시간")
    void downloadUrlPerPurpose() {
        DownloadUrl feed = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.jpg");
        assertThat(URI.create(feed.url()).getPath()).isEqualTo("/pickong-test/feeds/abc.jpg");
        assertThat(feed.url()).contains("X-Amz-Expires=3600");
        assertThat(feed.validFor()).isEqualTo(Duration.ofHours(1));

        R2Properties custom = withStores(new Store("feed", null, Duration.ofMinutes(30)),
                new Store("message", null, Duration.ofMinutes(3)));
        R2StorageAdapter customAdapter = new R2StorageAdapter(config.r2Client(custom), config.r2Presigner(custom), custom);
        assertThat(customAdapter.createDownloadUrl(MediaPurpose.FEED, "feeds/a.jpg").validFor())
                .isEqualTo(Duration.ofMinutes(30));
        assertThat(customAdapter.createDownloadUrl(MediaPurpose.MESSAGE, "messages/a.jpg").url())
                .contains("X-Amz-Expires=180");
    }

    @Test
    @DisplayName("채팅 사진 설정: 공개 주소 없이 계정 · 키 · 채팅 버킷만 있으면 됨, 채팅 버킷이 없으면 false (게시물과 따로)")
    void isMessageConfigured() {
        assertThat(withStores(null, new Store("message", null, null)).isConfigured(MediaPurpose.MESSAGE)).isTrue();
        R2Properties feedOnly = withStores(new Store("bucket", "https://pub", null), new Store(" ", null, null));
        assertThat(feedOnly.isConfigured(MediaPurpose.MESSAGE)).isFalse();
        assertThat(feedOnly.isConfigured(MediaPurpose.FEED)).isTrue();
    }

    @Test
    @DisplayName("공개 주소: 그 용도의 공개 주소 끝의 /를 떼고 파일 이름을 붙임")
    void publicUrl() {
        assertThat(adapter.publicUrl(MediaPurpose.FEED, "feeds/abc.jpg")).isEqualTo("https://pub-test.r2.dev/feeds/abc.jpg");
    }

    @Test
    @DisplayName(".env에 빈 줄(R2_ACCOUNT_ID=)이 있어도 클라이언트를 만들 수 있음 (키 없는 팀원의 앱 시작 보장)")
    void blankValuesStillBuildClients() {
        R2Properties blank = new R2Properties(" ", "", null, null, new Store("", "https://pub", null), null);

        assertThat(blank.accountId()).isEqualTo(R2Properties.NOT_CONFIGURED);
        assertThat(blank.feed().bucket()).isEqualTo(R2Properties.NOT_CONFIGURED);
        assertThat(blank.message().bucket()).isEqualTo(R2Properties.NOT_CONFIGURED);
        new R2StorageAdapter(config.r2Client(blank), config.r2Presigner(blank), blank);
    }

    @Test
    @DisplayName("유효 시간을 정하지 않으면 업로드 5분, 서명 주소는 채팅 10분 · 게시물 1시간")
    void defaultTtl() {
        R2Properties noTtl = withStores(null, null);

        assertThat(noTtl.uploadUrlTtl()).isEqualTo(Duration.ofMinutes(5));
        assertThat(noTtl.message().downloadUrlTtl()).isEqualTo(Duration.ofMinutes(10));
        assertThat(noTtl.feed().downloadUrlTtl()).isEqualTo(Duration.ofHours(1));
    }
}
