package com.pickong.media.domain.vo;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;

/**
 * 사진을 어디에 쓰려고 올리는지 (media_files.purpose). 용도마다 저장소(공개 · 비공개)와 파일 이름 앞부분이 정해짐.
 * 다른 용도의 사진은 연결할 수 없음: 공개 게시물에 비공개 사진이 붙으면 깨지고, 채팅에 공개 사진이 붙으면 주소만으로 열림
 */
public enum MediaPurpose {
    /** 게시물 사진: 비공개 버킷 feeds/… (게시물을 볼 수 있는 사람만 게시물 응답의 1시간 서명 주소로 봄, #231) */
    FEED("feeds/", MediaAccess.PRIVATE),
    /** 채팅 사진: 비공개 버킷 messages/… (대화방 참여자만 서명된 주소로 봄) */
    MESSAGE("messages/", MediaAccess.PRIVATE),
    /** 그룹 채팅방 대표 사진: 채팅 사진과 같은 비공개 저장소 group-images/… (참여 중인 사람만 서명된 주소로 봄) */
    GROUP_IMAGE("group-images/", MediaAccess.PRIVATE),
    /** 관리자 장소 대표 사진: 공개 버킷 admin-places/… */
    ADMIN_PLACE_IMAGE("admin-places/", MediaAccess.PUBLIC),
    /**
     * 저장 장소 사진(#292): 게시물 사진과 같은 비공개 버킷 saved-places/…
     * 회원이 장소를 비공개로 하면 숨겨야 해서, 응답에는 게시물 사진처럼 서명된 주소를 씀
     * ({@link com.pickong.media.application.port.in.MediaDownloadUseCase#savedPlacePhotoUrls}).
     */
    SAVED_PLACE("saved-places/", MediaAccess.PRIVATE),
    /**
     * 프로필 사진(#459): 공개 버킷 profiles/…
     * 피드 · 댓글 · 채팅 등 여러 화면에서 누구나 보므로 서명 주소가 아니라 공개 주소를 users.profile_image_url에 저장함.
     * 공개 주소로 바로 열리므로 업로드 확인 때 게시물 사진처럼 파일 내용(형식 · 가로세로)도 검사함
     */
    PROFILE_IMAGE("profiles/", MediaAccess.PUBLIC);

    private final String keyPrefix;
    private final MediaAccess access;

    MediaPurpose(String keyPrefix, MediaAccess access) {
        this.keyPrefix = keyPrefix;
        this.access = access;
    }

    public String keyPrefix() {
        return keyPrefix;
    }

    public MediaAccess access() {
        return access;
    }

    /**
     * 요청 값 → 용도. 비어 있으면 게시물(FEED)로 봄 (용도가 생기기 전 클라이언트와 호환)
     *
     * @throws BusinessException 400 INVALID_INPUT — 모르는 용도
     */
    public static MediaPurpose parse(String value) {
        if (value == null || value.isBlank()) {
            return FEED;
        }
        for (MediaPurpose purpose : values()) {
            if (purpose != ADMIN_PLACE_IMAGE && purpose.name().equalsIgnoreCase(value.trim())) {
                return purpose;
            }
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
