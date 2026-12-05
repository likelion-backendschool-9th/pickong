package com.pickong.media.adapter.out.external.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pickong.media.adapter.out.external.storage.StorageProperties.Store;
import com.pickong.media.application.port.out.ObjectStoragePort;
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
 * Presigned URL 형식만 확인함. 서명은 저장소에 접속하지 않고 계산하므로 가짜 키로도 만들어짐
 * 실제 업로드가 되는지는 진짜 키가 있는 로컬에서 직접 확인해야 됨
 * 주소는 Supabase 모양(https://프로젝트ID.storage.supabase.co/storage/v1/s3, 경로가 있음)으로 확인함
 */
class S3StorageAdapterTest {

    private static final String HOST = "project-ref.storage.supabase.co";
    private static final String ENDPOINT = "https://" + HOST + "/storage/v1/s3";
    private static final String REGION = "ap-northeast-2";

    private final StorageProperties properties = new StorageProperties(ENDPOINT + "/", REGION, "test-access-key",
            "test-secret-key", Duration.ofMinutes(5),
            new Store("public-test", "https://project-ref.supabase.co/storage/v1/object/public/public-test/", null),
            new Store("feed-test", null, null), new Store("dm-test", null, null));
    private final StorageClientConfig config = new StorageClientConfig();
    private final S3StorageAdapter adapter = new S3StorageAdapter(
            config.storageClient(properties), config.storagePresigner(properties), properties);

    /** 주소 · 키는 채우고 버킷 설정만 바꾼 설정 */
    private static StorageProperties withStores(Store publicImages, Store feed, Store dm) {
        return new StorageProperties(ENDPOINT, REGION, "a", "b", null, publicImages, feed, dm);
    }

    @Test
    @DisplayName("Presigned PUT: S3 API 주소의 경로(/storage/v1/s3)/버킷/파일 이름, 5분(300초), 프로젝트 지역, Content-Type과 If-None-Match 서명")
    void createUploadUrl() {
        UploadUrl upload = adapter.createUploadUrl(MediaPurpose.FEED, "feeds/abc.jpg", "image/jpeg", 2048);
        URI url = URI.create(upload.url());

        assertThat(url.getScheme()).isEqualTo("https");
        assertThat(url.getHost()).isEqualTo(HOST);
        assertThat(url.getPath()).isEqualTo("/storage/v1/s3/feed-test/feeds/abc.jpg");
        assertThat(queryOf(upload.url()).get("X-Amz-Credential")).contains("%2F" + REGION + "%2Fs3%2Faws4_request");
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
    @DisplayName("관리자 장소 사진 PUT: 공개 버킷 경로, 크기 · 종류 · 덮어쓰기 금지 조건이 서명에 들어감")
    void administratorPutSignsAnExactLengthAndTheCreateOnlyConditionOffline() {
        var upload = adapter.createUploadUrl(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "image/png", 128);
        URI url = URI.create(upload.url());
        String signedHeaders = url.getQuery().split("X-Amz-SignedHeaders=")[1].split("&")[0];
        assertThat(url.getPath()).isEqualTo("/storage/v1/s3/public-test/admin-places/fixture.png");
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
            assertThat(request.bucket()).isEqualTo("public-test");
            assertThat(request.key()).isEqualTo("admin-places/fixture.png");
            assertThat(request.range()).isEqualTo("bytes=10-13");
            assertThat(request.ifMatch()).isEqualTo("\"etag\"");
            return new ResponseInputStream<>(GetObjectResponse.builder().contentRange("bytes 10-13/128")
                    .contentLength(4L).eTag("\"etag\"").build(), new ByteArrayInputStream(bytes));
        });
        var bounded = new S3StorageAdapter(storage, config.storagePresigner(properties), properties);
        assertThat(bounded.readRange(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "\"etag\"", 10, 4)).hasValueSatisfying(
                actual -> assertThat(actual).containsExactly(bytes));
        assertThatThrownBy(() -> bounded.readRange(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/fixture.png", "\"etag\"", 10, ObjectStoragePort.MAX_RANGE_BYTES + 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("용도별 버킷: 게시물 → feed-images, 채팅 · 그룹 대표 사진 → dm-images, 관리자 장소 → public-images")
    void storePerPurpose() {
        assertThat(properties.store(MediaPurpose.FEED).bucket()).isEqualTo("feed-test");
        assertThat(properties.store(MediaPurpose.MESSAGE).bucket()).isEqualTo("dm-test");
        assertThat(properties.store(MediaPurpose.GROUP_IMAGE).bucket()).isEqualTo("dm-test");
        assertThat(properties.isConfigured(MediaPurpose.GROUP_IMAGE)).isTrue();
        assertThat(URI.create(adapter.createDownloadUrl(MediaPurpose.GROUP_IMAGE, "group-images/abc.webp").url()).getPath())
                .isEqualTo("/storage/v1/s3/dm-test/group-images/abc.webp");
        assertThat(properties.store(MediaPurpose.ADMIN_PLACE_IMAGE).bucket()).isEqualTo("public-test");
    }

    @Test
    @DisplayName("설정 완료 여부: 비공개 용도는 주소 · 지역 · 키 · 버킷, 공개 용도는 공개 주소까지 있어야 true")
    void isConfigured() {
        assertThat(adapter.isConfigured(MediaPurpose.FEED)).isTrue();
        assertThat(adapter.isConfigured(MediaPurpose.MESSAGE)).isTrue();
        assertThat(adapter.isConfigured(MediaPurpose.ADMIN_PLACE_IMAGE)).isTrue();
        // 게시물은 비공개라 공개 주소가 없어도 됨
        assertThat(withStores(null, new Store("feed", null, null), null).isConfigured(MediaPurpose.FEED)).isTrue();
        // 공개 버킷은 공개 주소가 없으면 false
        assertThat(withStores(new Store("public", " ", null), null, null).isConfigured(MediaPurpose.ADMIN_PLACE_IMAGE)).isFalse();
        // 용도마다 따로: 채팅 버킷이 비면 채팅만 false
        StorageProperties feedOnly = withStores(null, new Store("feed", null, null), new Store(" ", null, null));
        assertThat(feedOnly.isConfigured(MediaPurpose.MESSAGE)).isFalse();
        assertThat(feedOnly.isConfigured(MediaPurpose.FEED)).isTrue();
        // 주소 · 지역 · 키 중 하나라도 비면 false
        Store feed = new Store("feed", null, null);
        assertThat(new StorageProperties(" ", REGION, "a", "b", null, null, feed, null).isConfigured(MediaPurpose.FEED)).isFalse();
        assertThat(new StorageProperties(ENDPOINT, "", "a", "b", null, null, feed, null).isConfigured(MediaPurpose.FEED)).isFalse();
        assertThat(new StorageProperties(ENDPOINT, REGION, "", "b", null, null, feed, null).isConfigured(MediaPurpose.FEED)).isFalse();
        assertThat(new StorageProperties(null, null, null, null, null, null, null, null).isConfigured(MediaPurpose.FEED)).isFalse();
    }

    @Test
    @DisplayName("채팅 사진 업로드: 채팅 버킷 경로로 서명함")
    void createMessageUploadUrl() {
        URI url = URI.create(adapter.createUploadUrl(MediaPurpose.MESSAGE, "messages/abc.webp", "image/webp", 2048).url());

        assertThat(url.getPath()).isEqualTo("/storage/v1/s3/dm-test/messages/abc.webp");
        assertThat(url.getQuery()).containsPattern("X-Amz-SignedHeaders=[^&]*if-none-match");
    }

    @Test
    @DisplayName("채팅 사진 보기: 채팅 버킷의 Presigned GET, 기본 10분(600초), 브라우저가 넣을 헤더 없이 Host만 서명")
    void createDownloadUrl() {
        DownloadUrl download = adapter.createDownloadUrl(MediaPurpose.MESSAGE, "messages/abc.webp");
        URI url = URI.create(download.url());

        assertThat(url.getHost()).isEqualTo(HOST);
        assertThat(url.getPath()).isEqualTo("/storage/v1/s3/dm-test/messages/abc.webp");
        assertThat(url.getQuery()).contains("X-Amz-Expires=600");
        assertThat(url.getQuery()).contains("X-Amz-SignedHeaders=host");
        assertThat(url.toString()).doesNotContain("test-secret-key");
        assertThat(download.validFor()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    @DisplayName("서명 시각 지정 GET: SDK의 S3Presigner와 같은 시각 · 같은 유효 시간이면 서명까지 똑같은 주소 (#231, 주소에 경로가 있어도)")
    void downloadUrlAtMatchesSdkPresigner() {
        // 1. SDK 공식 방식(지금 시각)으로 서명 → 2. 그 주소의 서명 시각을 꺼내 같은 시각으로 서명 → 3. 비교
        String sdk = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp").url();
        Instant signedAt = Instant.from(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
                .parse(queryOf(sdk).get("X-Amz-Date")));

        String ours = adapter.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", signedAt).url();

        // 쿼리 순서는 구현마다 다를 수 있어 주소 앞부분과 쿼리 값을 따로 비교함 (서명이 같으면 저장소도 똑같이 받아들임)
        assertThat(ours.substring(0, ours.indexOf('?'))).isEqualTo(sdk.substring(0, sdk.indexOf('?')));
        assertThat(queryOf(ours)).isEqualTo(queryOf(sdk));
    }

    @Test
    @DisplayName("서명 시각 지정 GET: 경로 없는 주소(AWS S3 · R2 모양)에서도 SDK 서명과 같음")
    void downloadUrlAtMatchesSdkPresignerWithoutBasePath() {
        StorageProperties plain = new StorageProperties("https://s3.ap-northeast-2.amazonaws.com", REGION, "a", "b",
                null, null, new Store("pickong-feed", null, null), null);
        S3StorageAdapter s3 = new S3StorageAdapter(config.storageClient(plain), config.storagePresigner(plain), plain);
        String sdk = s3.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp").url();
        Instant signedAt = Instant.from(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
                .parse(queryOf(sdk).get("X-Amz-Date")));

        String ours = s3.createDownloadUrl(MediaPurpose.FEED, "feeds/abc.webp", signedAt).url();

        assertThat(URI.create(ours).getPath()).isEqualTo("/pickong-feed/feeds/abc.webp");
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

        assertThat(URI.create(first).getPath()).isEqualTo("/storage/v1/s3/feed-test/feeds/abc.webp");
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
        assertThat(URI.create(feed.url()).getPath()).isEqualTo("/storage/v1/s3/feed-test/feeds/abc.jpg");
        assertThat(feed.url()).contains("X-Amz-Expires=3600");
        assertThat(feed.validFor()).isEqualTo(Duration.ofHours(1));

        StorageProperties custom = withStores(null, new Store("feed", null, Duration.ofMinutes(30)),
                new Store("dm", null, Duration.ofMinutes(3)));
        S3StorageAdapter customAdapter = new S3StorageAdapter(
                config.storageClient(custom), config.storagePresigner(custom), custom);
        assertThat(customAdapter.createDownloadUrl(MediaPurpose.FEED, "feeds/a.jpg").validFor())
                .isEqualTo(Duration.ofMinutes(30));
        assertThat(customAdapter.createDownloadUrl(MediaPurpose.MESSAGE, "messages/a.jpg").url())
                .contains("X-Amz-Expires=180");
    }

    @Test
    @DisplayName("공개 주소: 공개 버킷 주소 끝의 /를 떼고 파일 이름을 붙임")
    void publicUrl() {
        assertThat(adapter.publicUrl(MediaPurpose.ADMIN_PLACE_IMAGE, "admin-places/abc.jpg"))
                .isEqualTo("https://project-ref.supabase.co/storage/v1/object/public/public-test/admin-places/abc.jpg");
    }

    @Test
    @DisplayName(".env에 빈 줄(STORAGE_ENDPOINT=)이 있어도 클라이언트를 만들 수 있음 (키 없는 팀원의 앱 시작 보장)")
    void blankValuesStillBuildClients() {
        StorageProperties blank = new StorageProperties(" ", "", null, null, null, new Store("", "https://pub", null), null, null);

        assertThat(blank.endpoint()).isEqualTo(StorageProperties.NOT_CONFIGURED);
        assertThat(blank.region()).isEqualTo(StorageProperties.NOT_CONFIGURED);
        assertThat(blank.publicImages().bucket()).isEqualTo(StorageProperties.NOT_CONFIGURED);
        assertThat(blank.feedImages().bucket()).isEqualTo(StorageProperties.NOT_CONFIGURED);
        assertThat(blank.dmImages().bucket()).isEqualTo(StorageProperties.NOT_CONFIGURED);
        new S3StorageAdapter(config.storageClient(blank), config.storagePresigner(blank), blank);
    }

    @Test
    @DisplayName("유효 시간을 정하지 않으면 업로드 5분, 서명 주소는 채팅 10분 · 게시물 1시간")
    void defaultTtl() {
        StorageProperties noTtl = withStores(null, null, null);

        assertThat(noTtl.uploadUrlTtl()).isEqualTo(Duration.ofMinutes(5));
        assertThat(noTtl.dmImages().downloadUrlTtl()).isEqualTo(Duration.ofMinutes(10));
        assertThat(noTtl.feedImages().downloadUrlTtl()).isEqualTo(Duration.ofHours(1));
    }
}
