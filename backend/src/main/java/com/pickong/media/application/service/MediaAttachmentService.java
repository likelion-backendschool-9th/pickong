package com.pickong.media.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MediaAttachmentService implements MediaAttachmentUseCase {

    private final MediaPersistencePort mediaPersistencePort;

    public MediaAttachmentService(MediaPersistencePort mediaPersistencePort) {
        this.mediaPersistencePort = mediaPersistencePort;
    }

    // 잠금을 게시물 저장까지 유지해야 돼서 부르는 쪽 트랜잭션이 없으면 바로 오류를 냄
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureAttachable(Long userId, Collection<Long> mediaIds) {
        ensure(userId, mediaIds, MediaPurpose.FEED);
    }

    // 메시지 저장까지 잠금을 유지함 (같은 사진으로 두 메시지를 동시에 보내면 뒤 요청이 기다렸다가 conversation의 '이미 보낸 사진'에 걸림)
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureAttachableToMessage(Long userId, Long mediaId) {
        ensure(userId, List.of(mediaId), MediaPurpose.MESSAGE);
    }

    // 저장 장소 사진 연결까지 잠금을 유지함 (같은 사진을 두 장소에 동시에 붙이면 뒤 요청이 기다렸다가 savedplace의 '이미 붙은 사진'에 걸림)
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String ensureAttachableToSavedPlace(Long userId, Long mediaId) {
        return ensure(userId, List.of(mediaId), MediaPurpose.SAVED_PLACE).getFirst().getStorageKey();
    }

    // 대화방에 사진을 연결할 때까지 잠금을 유지함
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureAttachableToGroupImage(Long userId, Long mediaId) {
        ensure(userId, List.of(mediaId), MediaPurpose.GROUP_IMAGE);
    }

    // 회원 정보에 공개 주소를 저장할 때까지 잠금을 유지함
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String ensureAttachableToProfileImage(Long userId, Long mediaId) {
        return ensure(userId, List.of(mediaId), MediaPurpose.PROFILE_IMAGE).getFirst().getUrl();
    }

    // 1. 잠그고 읽기 → 2. 하나라도 없으면 404 → 3. 전체 소유자(404) → 4. 전체 상태(실패 409, 확인 전 400) → 5. 전체 용도(400)
    private List<MediaFile> ensure(Long userId, Collection<Long> mediaIds, MediaPurpose purpose) {
        if (mediaIds.isEmpty()) {
            return List.of();
        }
        List<MediaFile> found = mediaPersistencePort.findAllByIdsForUpdate(mediaIds);
        if (found.size() != mediaIds.stream().distinct().count()) {
            throw new BusinessException(MediaErrorCode.MEDIA_NOT_FOUND);
        }
        // 소유자 확인을 모든 사진에 먼저 끝내야 함
        // 사진마다 소유자 → 상태 순서로 보면 앞 사진의 상태 오류(400, 409)가 먼저 나가서
        // 뒤에 섞인 남의 사진 id가 있다는 사실이 응답 차이(404와 다름)로 드러남
        for (MediaFile media : found) {
            media.ensureOwnedBy(userId);
        }
        // 전부 내 사진일 때만 상태 확인
        for (MediaFile media : found) {
            if (media.isFailed()) {
                throw new BusinessException(MediaErrorCode.MEDIA_UPLOAD_FAILED);
            }
            if (!media.isConfirmed()) {
                throw new BusinessException(MediaErrorCode.MEDIA_NOT_UPLOADED);
            }
        }
        // 내 사진이고 확인이 끝났는데 용도가 다르면 (저장소가 달라 연결할 수 없음)
        for (MediaFile media : found) {
            media.ensurePurpose(purpose);
        }
        return found;
    }
}
