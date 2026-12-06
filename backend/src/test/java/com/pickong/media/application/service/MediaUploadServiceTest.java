package com.pickong.media.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.pickong.common.error.BusinessException;
import com.pickong.media.TestImages;
import com.pickong.media.application.dto.UploadTicket;
import com.pickong.media.application.dto.UploadedMedia;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.application.port.out.ObjectStoragePort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import com.pickong.media.domain.vo.MediaStatus;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

/** 진짜 DB와 저장소 대신 메모리에서 동작하는 가짜 포트로 서비스 흐름만 확인함 (blueprint: 서비스 테스트는 Fake Port) */
class MediaUploadServiceTest {

    private static final long ME = 1L;
    private static final long OTHER = 2L;

    private FakeMediaPersistence persistence;
    private FakeObjectStorage storage;
    private MediaUploadService service;

    @BeforeEach
    void setUp() {
        persistence = new FakeMediaPersistence();
        storage = new FakeObjectStorage();
        // 트랜잭션 경계는 통합 테스트에서 확인하고, 여기서는 TransactionTemplate이 부를 껍데기만 넘김
        service = new MediaUploadService(persistence, storage, mock(PlatformTransactionManager.class));
    }

    @Test
    @DisplayName("10분에 30번을 넘겨 발급하면 429이고 사진 기록이 생기지 않음, 다른 회원은 발급됨 (#354)")
    void uploadLimit() {
        for (int i = 0; i < 30; i++) {
            service.issueUploadUrl(1L, "image/jpeg", 100, MediaPurpose.FEED);
        }

        assertThatThrownBy(() -> service.issueUploadUrl(1L, "image/jpeg", 100, MediaPurpose.FEED))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(MediaErrorCode.UPLOAD_LIMIT_EXCEEDED);
        assertThat(persistence.count()).isEqualTo(30);
        service.issueUploadUrl(2L, "image/jpeg", 100, MediaPurpose.FEED);
        assertThat(persistence.count()).isEqualTo(31);
    }

    @Test
    @DisplayName("24시간에 200번을 넘으면 429, 24시간이 지난 발급은 세지 않음 (#354)")
    void dailyUploadLimit() {
        OffsetDateTime now = OffsetDateTime.now();
        for (int i = 0; i < 200; i++) {
            persistence.recordIssue(1L, now.minusHours(2));
            persistence.recordIssue(2L, now.minusHours(25));
        }

        assertThatThrownBy(() -> service.issueUploadUrl(1L, "image/jpeg", 100, MediaPurpose.FEED))
                .extracting("errorCode").isEqualTo(MediaErrorCode.UPLOAD_LIMIT_EXCEEDED);
        service.issueUploadUrl(2L, "image/jpeg", 100, MediaPurpose.FEED);
        assertThat(persistence.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("발급: PENDING 기록을 저장하고 그 파일 이름 종류 크기로 Presigned URL을 만듦")
    void issue() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/jpeg", 2048, MediaPurpose.FEED);

        MediaFile saved = persistence.get(ticket.mediaId());
        assertThat(saved.getStatus()).isEqualTo(MediaStatus.PENDING);
        assertThat(saved.getUserId()).isEqualTo(ME);
        assertThat(ticket.uploadUrl()).isEqualTo("signed:" + saved.getStorageKey() + ":image/jpeg:2048");
        assertThat(ticket.uploadHeaders()).containsEntry("Content-Type", "image/jpeg").containsEntry("If-None-Match", "*");
    }

    @Test
    @DisplayName("발급: 저장소 설정이 없으면 503 MEDIA_STORAGE_UNAVAILABLE, PENDING 기록을 만들지 않음")
    void issueWithoutStorageConfig() {
        storage.configured = false;

        assertThatThrownBy(() -> service.issueUploadUrl(ME, "image/jpeg", 2048, MediaPurpose.FEED))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        assertThat(persistence.count()).isZero();
    }

    @Test
    @DisplayName("채팅 사진 발급: 비공개 저장소에 messages/ 파일 이름으로 서명, 용도 MESSAGE로 저장")
    void issuePrivate() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/webp", 2048, MediaPurpose.MESSAGE);

        MediaFile saved = persistence.get(ticket.mediaId());
        assertThat(saved.getPurpose()).isEqualTo(MediaPurpose.MESSAGE);
        assertThat(saved.getStorageKey()).startsWith("messages/").endsWith(".webp");
        assertThat(storage.purposes).containsExactly(MediaPurpose.MESSAGE);
    }

    @Test
    @DisplayName("채팅 사진 발급: 비공개 저장소 설정이 없으면 503, 게시물 사진은 그대로 발급")
    void issuePrivateWithoutConfig() {
        storage.messageConfigured = false;

        assertThatThrownBy(() -> service.issueUploadUrl(ME, "image/webp", 2048, MediaPurpose.MESSAGE))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        assertThat(persistence.count()).isZero();
        assertThat(service.issueUploadUrl(ME, "image/webp", 2048, MediaPurpose.FEED).mediaId()).isNotNull();
    }

    @Test
    @DisplayName("채팅 사진 확인: 비공개 저장소에 HEAD로 확인하고 공개 주소 없이 UPLOADED")
    void confirmPrivate() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/webp", 2048, MediaPurpose.MESSAGE);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 2048, "image/webp");

        UploadedMedia media = service.confirmUpload(ME, ticket.mediaId());

        assertThat(media.url()).isNull();
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.UPLOADED);
        assertThat(storage.purposes).containsExactly(MediaPurpose.MESSAGE, MediaPurpose.MESSAGE);
    }

    @Test
    @DisplayName("확인 성공: 저장소에 같은 크기와 종류로 있으면 UPLOADED. 게시물 사진은 비공개라 공개 주소 없음 (#231)")
    void confirmSuccess() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 2048, "image/png");

        UploadedMedia media = service.confirmUpload(ME, ticket.mediaId());

        assertThat(media.url()).isNull();
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.UPLOADED);
    }

    @Test
    @DisplayName("확인을 두 번 해도 같은 결과 (저장소에 다시 묻지 않음)")
    void confirmIsIdempotent() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");
        UploadedMedia first = service.confirmUpload(ME, ticket.mediaId());
        int headCalls = storage.headCalls;

        UploadedMedia second = service.confirmUpload(ME, ticket.mediaId());

        assertThat(second).isEqualTo(first);
        assertThat(storage.headCalls).isEqualTo(headCalls);
    }

    @Test
    @DisplayName("남의 사진 id로 확인하면 404, 상태는 그대로")
    void confirmOthersMedia() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");

        assertThatThrownBy(() -> service.confirmUpload(OTHER, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
    }

    @Test
    @DisplayName("없는 사진 id는 404")
    void confirmUnknownMedia() {
        assertThatThrownBy(() -> service.confirmUpload(ME, 999L))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
    }

    @Test
    @DisplayName("저장소에 파일이 아직 없으면 400 MEDIA_NOT_UPLOADED, PENDING 유지 (다시 올리고 확인 가능)")
    void confirmBeforeUpload() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
    }

    @Test
    @DisplayName("크기가 다르면 400 MEDIA_FILE_MISMATCH, FAILED 저장 + 저장소 파일 삭제")
    void confirmSizeMismatch() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 9999, "image/png");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(key);
    }

    @Test
    @DisplayName("종류가 다르면 400 MEDIA_FILE_MISMATCH, FAILED 저장 + 저장소 파일 삭제")
    void confirmTypeMismatch() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 2048, "text/html");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(key);
    }

    @Test
    @DisplayName("저장소 파일 삭제가 실패해도 FAILED는 그대로 저장되고 MEDIA_FILE_MISMATCH만 나감 (삭제 오류는 밖으로 내지 않음)")
    void confirmMismatchWhenDeleteFails() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 9999, "image/png");
        storage.failDelete = true;

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): JPEG · PNG · WebP 모두 머리 · 꼬리 · 가로세로가 맞으면 UPLOADED")
    void confirmFeedImageContent() {
        for (String type : List.of("image/jpeg", "image/png", "image/webp")) {
            UploadTicket ticket = service.issueUploadUrl(ME, type, 2048, MediaPurpose.FEED);
            storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, type);

            assertThat(service.confirmUpload(ME, ticket.mediaId()).mediaId()).isEqualTo(ticket.mediaId());
            assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.UPLOADED);
        }
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): 종류 · 크기는 맞지만 내용이 그 형식이 아니면 400 MEDIA_FILE_MISMATCH, FAILED + 파일 삭제")
    void confirmFeedNotAnImage() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, "image/png", new byte[2048], "\"etag\"");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(key);
    }

    @Test
    @DisplayName("프로필 사진 (#459): 공개 저장소의 profiles/에 올리고, 게시물 사진처럼 내용을 확인한 뒤 공개 주소를 남김")
    void confirmProfileImage() {
        UploadTicket ok = service.issueUploadUrl(ME, "image/webp", 2048, MediaPurpose.PROFILE_IMAGE);
        String okKey = persistence.get(ok.mediaId()).getStorageKey();
        storage.put(okKey, 2048, "image/webp");

        assertThat(okKey).startsWith("profiles/");
        assertThat(service.confirmUpload(ME, ok.mediaId()).url()).isEqualTo("https://pub.example/" + okKey);
        assertThat(storage.rangeCalls).isPositive();

        UploadTicket bad = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.PROFILE_IMAGE);
        String badKey = persistence.get(bad.mediaId()).getStorageKey();
        storage.put(badKey, "image/png", new byte[2048], "\"etag\"");

        assertThatThrownBy(() -> service.confirmUpload(ME, bad.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(bad.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(badKey);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): 머리는 맞는데 끝 표시(JPEG ff d9)가 없으면 400 MEDIA_FILE_MISMATCH")
    void confirmFeedTruncatedJpeg() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/jpeg", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        byte[] truncated = TestImages.jpeg(2048, 800, 600);
        truncated[2047] = 0;
        storage.put(key, "image/jpeg", truncated, "\"etag\"");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): 긴 변 4096px는 통과, 4097px는 400 MEDIA_IMAGE_TOO_LARGE + FAILED + 파일 삭제")
    void confirmFeedImageTooLarge() {
        UploadTicket edge = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(edge.mediaId()).getStorageKey(), "image/png", TestImages.png(2048, 4096, 10), "\"etag\"");
        UploadTicket over = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String overKey = persistence.get(over.mediaId()).getStorageKey();
        storage.put(overKey, "image/png", TestImages.png(2048, 10, 4097), "\"etag\"");

        assertThat(service.confirmUpload(ME, edge.mediaId()).mediaId()).isEqualTo(edge.mediaId());
        assertThatThrownBy(() -> service.confirmUpload(ME, over.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_IMAGE_TOO_LARGE);
        assertThat(persistence.get(over.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(overKey);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): JPEG 앞 64KB 안에서 가로세로(SOF)를 찾지 못하면 400 MEDIA_FILE_MISMATCH")
    void confirmFeedJpegWithoutSofInHead() {
        byte[] late = TestImages.jpegWithLateSof(800, 600);
        UploadTicket ticket = service.issueUploadUrl(ME, "image/jpeg", late.length, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), "image/jpeg", late, "\"etag\"");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): 저장소가 ETag를 주지 않으면 503, PENDING 유지 (읽는 사이 바뀌지 않았다고 보장할 수 없음)")
    void confirmFeedWithoutEtag() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), "image/png", TestImages.png(2048, 800, 600), null);

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): HEAD 뒤 파일이 사라졌으면 400 MEDIA_NOT_UPLOADED, PENDING 유지")
    void confirmFeedContentGoneAfterHead() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 2048, "image/png");
        storage.removeContent(key);

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_UPLOADED);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
    }

    @Test
    @DisplayName("게시물 사진 내용 확인 (#182): 채팅 사진은 내용을 읽지 않음 (지금처럼 종류 · 크기만)")
    void confirmMessageSkipsContentCheck() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.MESSAGE);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), "image/png", new byte[2048], null);

        assertThat(service.confirmUpload(ME, ticket.mediaId()).mediaId()).isEqualTo(ticket.mediaId());
        assertThat(storage.rangeCalls).isZero();
    }

    @Test
    @DisplayName("이미 실패한 사진을 다시 확인하면 409 MEDIA_UPLOAD_FAILED")
    void confirmFailedMedia() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 1, "image/png");
        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()));

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_UPLOAD_FAILED);
    }

    @Test
    @DisplayName("확인 순서 (#363): 저장소에 묻는 동안은 행을 잠그지 않고, 저장소 확인이 끝난 뒤 한 번만 잠금")
    void confirmLocksOnlyAfterStorageCheck() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");
        List<Integer> locksDuringStorage = new ArrayList<>();
        storage.onFindObject = () -> locksDuringStorage.add(persistence.lockCalls);
        storage.onReadRange = () -> locksDuringStorage.add(persistence.lockCalls);

        service.confirmUpload(ME, ticket.mediaId());

        assertThat(locksDuringStorage).isNotEmpty().containsOnly(0);
        assertThat(persistence.lockCalls).isEqualTo(1);
    }

    @Test
    @DisplayName("확인 순서 (#363): 실패하면 FAILED를 저장한 뒤에 저장소 파일을 지움")
    void confirmDeletesFileAfterFailedIsSaved() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 9999, "image/png");
        List<MediaStatus> statusAtDelete = new ArrayList<>();
        storage.onDelete = () -> statusAtDelete.add(persistence.get(ticket.mediaId()).getStatus());

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(statusAtDelete).containsExactly(MediaStatus.FAILED);
    }

    @Test
    @DisplayName("동시 확인 (#363): 저장소를 확인하는 사이 다른 요청이 먼저 UPLOADED로 바꿨으면 그 결과를 유지하고 파일을 지우지 않음")
    void confirmKeepsUploadedWinner() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 9999, "image/png");
        storage.onFindObject = () -> markInStore(ticket.mediaId(), MediaStatus.UPLOADED);

        UploadedMedia media = service.confirmUpload(ME, ticket.mediaId());

        assertThat(media.mediaId()).isEqualTo(ticket.mediaId());
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.UPLOADED);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("동시 확인 (#363): 이번 확인은 통과인데 다른 요청이 먼저 FAILED로 바꿨으면 409 MEDIA_UPLOAD_FAILED, FAILED 유지")
    void confirmKeepsFailedWinner() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");
        storage.onFindObject = () -> markInStore(ticket.mediaId(), MediaStatus.FAILED);

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_UPLOAD_FAILED);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("동시 확인 (#363): 둘 다 실패로 판단했으면 뒤 요청도 원래 실패 이유를 돌려줌 (파일을 다시 지워도 문제없음)")
    void confirmBothFailed() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 9999, "image/png");
        storage.onFindObject = () -> markInStore(ticket.mediaId(), MediaStatus.FAILED);

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_FILE_MISMATCH);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.FAILED);
        assertThat(storage.deletedKeys).containsExactly(key);
    }

    @Test
    @DisplayName("확인 (#363): 저장소를 확인하는 사이 사진 기록이 지워졌으면 404 MEDIA_NOT_FOUND")
    void confirmRecordGoneDuringStorageCheck() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");
        storage.onFindObject = () -> persistence.delete(persistence.get(ticket.mediaId()));

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_NOT_FOUND);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("저장소 오류 (#363): HEAD가 실패하면 503 MEDIA_STORAGE_UNAVAILABLE, PENDING 유지, 파일을 지우지 않음")
    void confirmHeadStorageError() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        storage.put(persistence.get(ticket.mediaId()).getStorageKey(), 2048, "image/png");
        storage.onFindObject = () -> {
            throw new IllegalStateException("저장소 연결 실패 흉내");
        };

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
        assertThat(storage.deletedKeys).isEmpty();
    }

    @Test
    @DisplayName("저장소 오류 (#363): HEAD 뒤 파일이 바뀌어 Range GET의 ETag가 맞지 않으면(412) 503, PENDING 유지")
    void confirmEtagChangedAfterHead() {
        UploadTicket ticket = service.issueUploadUrl(ME, "image/png", 2048, MediaPurpose.FEED);
        String key = persistence.get(ticket.mediaId()).getStorageKey();
        storage.put(key, 2048, "image/png");
        storage.onReadRange = () -> storage.put(key, "image/png", TestImages.png(2048, 800, 600), "\"changed\"");

        assertThatThrownBy(() -> service.confirmUpload(ME, ticket.mediaId()))
                .extracting("errorCode").isEqualTo(MediaErrorCode.MEDIA_STORAGE_UNAVAILABLE);
        assertThat(persistence.get(ticket.mediaId()).getStatus()).isEqualTo(MediaStatus.PENDING);
        assertThat(storage.deletedKeys).isEmpty();
    }

    /** 다른 요청이 먼저 끝나 저장된 상태를 흉내 냄 */
    private void markInStore(Long mediaId, MediaStatus status) {
        MediaFile other = persistence.findById(mediaId).orElseThrow();
        if (status == MediaStatus.UPLOADED) {
            other.markUploaded(null);
        } else {
            other.markFailed();
        }
        persistence.save(other);
    }

    /** media_files 대신 메모리 Map. 저장할 때 id를 1부터 붙임 */
    // 사진 연결 확인 테스트(MediaAttachmentServiceTest)도 같이 씀
    static class FakeMediaPersistence implements MediaPersistencePort {
        private final Map<Long, MediaFile> rows = new HashMap<>();
        private long nextId = 1;
        /** 행을 잠그고 읽은 횟수 (#363 저장소 확인 중 잠금 여부) */
        int lockCalls;
        /** 발급 이력 (회원, 시각). 횟수 제한 확인용 (#354) */
        private final List<Map.Entry<Long, OffsetDateTime>> issues = new ArrayList<>();

        @Override
        public void lockUploadsOf(Long userId) {
        }

        @Override
        public long countIssuedSince(Long userId, OffsetDateTime since) {
            return issues.stream().filter(i -> i.getKey().equals(userId) && !i.getValue().isBefore(since)).count();
        }

        @Override
        public void recordIssue(Long userId, OffsetDateTime issuedAt) {
            issues.add(Map.entry(userId, issuedAt));
        }

        @Override
        public void forgetIssuesBefore(Long userId, OffsetDateTime before) {
            issues.removeIf(i -> i.getKey().equals(userId) && i.getValue().isBefore(before));
        }

        @Override
        public MediaFile save(MediaFile media) {
            Long id = media.getId() != null ? media.getId() : nextId++;
            MediaFile saved = MediaFile.builder()
                    .id(id).userId(media.getUserId()).status(media.getStatus()).purpose(media.getPurpose())
                    .storageKey(media.getStorageKey())
                    .url(media.getUrl()).mimeType(media.getMimeType()).sizeBytes(media.getSizeBytes())
                    .retryCount(media.getRetryCount())
                    .ownerDeletedAt(media.getOwnerDeletedAt())
                    .build();
            rows.put(id, saved);
            return copy(saved);
        }

        @Override
        public void delete(MediaFile media) {
            rows.remove(media.getId());
        }

        @Override
        public Optional<MediaFile> findById(Long mediaId) {
            return Optional.ofNullable(rows.get(mediaId)).map(this::copy);
        }

        @Override
        public Optional<MediaFile> findByIdForUpdate(Long mediaId) {
            lockCalls++;
            return Optional.ofNullable(rows.get(mediaId)).map(this::copy);
        }

        @Override
        public java.util.List<MediaFile> findAllByIdsForUpdate(java.util.Collection<Long> mediaIds) {
            return mediaIds.stream().distinct().sorted().map(rows::get).filter(java.util.Objects::nonNull).map(this::copy).toList();
        }

        @Override
        public Optional<MediaFile> findAdminPlaceImage(long mediaId, long adminId) {
            throw new UnsupportedOperationException("Member-only fixture");
        }

        @Override
        public Optional<MediaFile> findAdminPlaceImageForUpdate(long mediaId, long adminId) {
            throw new UnsupportedOperationException("Member-only fixture");
        }

        MediaFile get(Long id) {
            return rows.get(id);
        }

        int count() {
            return rows.size();
        }

        // 서비스가 받은 객체를 바꿔도 저장된 값이 바뀌지 않게 복사본을 줌 (DB와 같은 동작)
        private MediaFile copy(MediaFile m) {
            return MediaFile.builder()
                    .id(m.getId()).userId(m.getUserId()).status(m.getStatus()).purpose(m.getPurpose())
                    .storageKey(m.getStorageKey())
                    .url(m.getUrl()).mimeType(m.getMimeType()).sizeBytes(m.getSizeBytes()).retryCount(m.getRetryCount())
                    .ownerDeletedAt(m.getOwnerDeletedAt())
                    .build();
        }
    }

    /** 저장소 대신 메모리 Map. Presigned URL은 넘겨받은 값을 이어 붙인 문자열로 대신함 */
    static class FakeObjectStorage implements ObjectStoragePort {
        private final Map<String, StoredObject> objects = new HashMap<>();
        /** 파일 내용 (#182 게시물 사진 확인이 앞뒤를 읽음) */
        private final Map<String, byte[]> contents = new HashMap<>();
        final List<String> deletedKeys = new ArrayList<>();
        int headCalls;
        int rangeCalls;
        /** 부른 저장소(용도) 순서 (발급 · HEAD · 삭제) */
        final List<MediaPurpose> purposes = new ArrayList<>();
        boolean configured = true;
        boolean messageConfigured = true;
        boolean failDelete;
        /** HEAD, Range GET, 삭제를 부를 때 먼저 실행할 일 (다른 요청이 끼어드는 상황 흉내, #363) */
        Runnable onFindObject = () -> { };
        Runnable onReadRange = () -> { };
        Runnable onDelete = () -> { };

        /** 그 종류에 맞는 사진 바이트로 저장 (가로 800, 세로 600) */
        void put(String key, long size, String type) {
            put(key, type, TestImages.of(type, (int) size), "\"etag\"");
        }

        /** 내용과 ETag를 직접 정해 저장. HEAD 크기는 내용 길이 */
        void put(String key, String type, byte[] content, String etag) {
            objects.put(key, new StoredObject(content.length, type, etag));
            contents.put(key, content);
        }

        @Override
        public boolean isConfigured(MediaPurpose purpose) {
            return purpose == MediaPurpose.FEED ? configured : messageConfigured;
        }

        @Override
        public UploadUrl createUploadUrl(MediaPurpose purpose, String key, String contentType, long contentLength) {
            purposes.add(purpose);
            return new UploadUrl("signed:" + key + ":" + contentType + ":" + contentLength,
                    Map.of("Content-Type", contentType, "If-None-Match", "*"));
        }

        @Override
        public Optional<StoredObject> findObject(MediaPurpose purpose, String key) {
            headCalls++;
            purposes.add(purpose);
            onFindObject.run();
            return Optional.ofNullable(objects.get(key));
        }

        /** 실제 어댑터처럼 길이 한도와 ETag를 확인하고, 파일이 없으면 빈 값 */
        @Override
        public Optional<byte[]> readRange(MediaPurpose purpose, String key, String etag, long offset, int length) {
            rangeCalls++;
            onReadRange.run();
            if (length < 1 || length > MAX_RANGE_BYTES) {
                throw new IllegalArgumentException("Invalid image verification range");
            }
            byte[] content = contents.get(key);
            if (content == null) {
                return Optional.empty();
            }
            if (!etag.equals(objects.get(key).etag())) {
                throw new IllegalStateException("ETag가 달라짐 흉내 (412)");
            }
            return Optional.of(Arrays.copyOfRange(content, (int) offset, (int) offset + length));
        }

        /** HEAD 뒤 파일이 지워진 상황 흉내: HEAD 정보는 남기고 내용만 지움 */
        void removeContent(String key) {
            contents.remove(key);
        }

        @Override
        public void deleteObject(MediaPurpose purpose, String key) {
            purposes.add(purpose);
            onDelete.run();
            if (failDelete) {
                throw new IllegalStateException("저장소 연결 실패 흉내");
            }
            objects.remove(key);
            contents.remove(key);
            deletedKeys.add(key);
        }

        @Override
        public String publicUrl(MediaPurpose purpose, String key) {
            return "https://pub.example/" + key;
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key) {
            return new DownloadUrl("https://private.example/" + key + "?signed", java.time.Duration.ofMinutes(10));
        }

        @Override
        public DownloadUrl createDownloadUrl(MediaPurpose purpose, String key, java.time.Instant signedAt) {
            return new DownloadUrl("https://private.example/" + key + "?at=" + signedAt.getEpochSecond(), java.time.Duration.ofHours(1));
        }
    }
}
