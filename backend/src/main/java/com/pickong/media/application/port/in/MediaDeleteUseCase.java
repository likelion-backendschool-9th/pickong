package com.pickong.media.application.port.in;

/** 내가 올린 사진 지우기 (#172) */
public interface MediaDeleteUseCase {

    /**
     * 게시물에 붙지 않은 내 게시물 사진을 지움. 기록을 지운 뒤(커밋 뒤) 저장소 파일도 지움
     * 업로드 중 · 실패한 사진도 지울 수 있음 (정리 대상)
     *
     * @throws com.pickong.common.error.BusinessException 404 MEDIA_NOT_FOUND (없거나 남의 사진),
     *         400 MEDIA_PURPOSE_MISMATCH (게시물 사진이 아님), 409 MEDIA_IN_USE (게시물에 붙어 있음)
     */
    void delete(Long userId, Long mediaId);

    /**
     * 저장 장소 사진을 지움 (#293). savedplace가 연결(saved_place_photos)을 먼저 지운 뒤 같은 트랜잭션에서 부름
     * 기록을 지운 뒤(커밋 뒤) 저장소 파일도 지움. 연결 없이 남은 사진(저장 장소 삭제 · 업로드만 한 사진)은 정리 스케줄러(#307)가 지움
     *
     * @throws com.pickong.common.error.BusinessException 404 MEDIA_NOT_FOUND (없거나 남의 사진),
     *         400 MEDIA_PURPOSE_MISMATCH (저장 장소 사진이 아님), 409 MEDIA_IN_USE (아직 저장 장소에 붙어 있음)
     */
    void deleteSavedPlacePhoto(Long userId, Long mediaId);
}
