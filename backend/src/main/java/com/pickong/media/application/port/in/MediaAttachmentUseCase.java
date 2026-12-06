package com.pickong.media.application.port.in;

import java.util.Collection;

/**
 * 다른 모듈이 사진을 게시물 · 메시지 · 저장 장소 · 프로필에 연결하기 전에 쓸 수 있는 사진인지 확인함
 * 확인한 사진 행은 호출한 트랜잭션이 끝날 때까지 잠김. 호출하는 쪽의 트랜잭션 안에서 불러야 됨
 * (잠금을 유지한 채 연결해야 같은 사진으로 동시에 들어온 요청을 막을 수 있음)
 */
public interface MediaAttachmentUseCase {

    /**
     * 게시물(feed): 사진들이 모두 이 회원의 것이고 업로드 확인이 끝난 게시물용(FEED) 사진인지 확인함
     *
     * @throws com.pickong.common.error.BusinessException 404 MEDIA_NOT_FOUND (없거나 남의 사진),
     *         400 MEDIA_NOT_UPLOADED (업로드 확인 전), 409 MEDIA_UPLOAD_FAILED (실패한 사진),
     *         400 MEDIA_PURPOSE_MISMATCH (채팅용 등 다른 용도의 사진)
     */
    void ensureAttachable(Long userId, Collection<Long> mediaIds);

    /**
     * 메시지(conversation): 사진이 이 회원의 것이고 업로드 확인이 끝난 채팅용(MESSAGE) 사진인지 확인함
     *
     * @throws com.pickong.common.error.BusinessException 오류는 {@link #ensureAttachable}와 같음 (게시물용 사진이면 MEDIA_PURPOSE_MISMATCH)
     */
    void ensureAttachableToMessage(Long userId, Long mediaId);

    /**
     * 저장 장소(savedplace, #292): 사진이 이 회원의 것이고 업로드 확인이 끝난 저장 장소용(SAVED_PLACE) 사진인지 확인함
     *
     * @return 사진의 storage key. 부르는 쪽이 {@link MediaDownloadUseCase#savedPlacePhotoUrls}로 보는 주소를 만들 때 씀
     * @throws com.pickong.common.error.BusinessException 오류는 {@link #ensureAttachable}와 같음 (다른 용도면 MEDIA_PURPOSE_MISMATCH)
     */
    String ensureAttachableToSavedPlace(Long userId, Long mediaId);

    /**
     * 그룹 채팅방 대표 사진(conversation): 사진이 이 회원의 것이고 업로드 확인이 끝난 그룹 사진(GROUP_IMAGE)인지 확인함
     *
     * @throws com.pickong.common.error.BusinessException 오류는 {@link #ensureAttachable}와 같음 (채팅 · 게시물용 사진이면 MEDIA_PURPOSE_MISMATCH)
     */
    void ensureAttachableToGroupImage(Long userId, Long mediaId);

    /**
     * 프로필 사진(user, #459): 사진이 이 회원의 것이고 업로드 확인이 끝난 프로필 사진(PROFILE_IMAGE)인지 확인함
     *
     * @return 사진의 공개 주소. 부르는 쪽(user)이 users.profile_image_url에 저장함
     * @throws com.pickong.common.error.BusinessException 오류는 {@link #ensureAttachable}와 같음 (다른 용도면 MEDIA_PURPOSE_MISMATCH)
     */
    String ensureAttachableToProfileImage(Long userId, Long mediaId);
}
