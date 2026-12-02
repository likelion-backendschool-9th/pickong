package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.PrivateMediaLink;
import java.util.Collection;
import java.util.Map;

/**
 * 비공개 사진을 잠깐 볼 수 있는 서명된 주소를 만듦 (채팅 사진, common 5.10)
 * <p><b>볼 권한은 부르는 모듈이 먼저 확인합니다.</b> media는 누가 볼 수 있는지 모릅니다
 * (채팅은 conversation이 참여자인지 · 그 메시지를 볼 수 있는지 확인한 뒤 부름)
 */
public interface MediaDownloadUseCase {

    /**
     * @throws com.pickong.common.error.BusinessException 404 MEDIA_NOT_FOUND — 없거나, 비공개 사진이 아니거나, 업로드 확인 전
     */
    PrivateMediaLink privateDownloadUrl(Long mediaId);

    /**
     * 게시물 사진 여러 장의 서명된 주소를 한 번에 만듦 (#231). 게시물 응답을 만들 때 씀
     * 서명 시각을 30분 단위로 맞춤 → 같은 30분 안에는 같은 주소라 브라우저 캐시를 그대로 씀.
     * 게시물 사진 유효 시간이 1시간이라 받는 순간 30분 넘게 남음
     * 볼 권한(게시물 공개 범위)은 부르는 쪽(feed)이 먼저 확인해야 됨. 저장소를 부르지 않고 서명만 계산함
     *
     * @param storageKeys 확인이 끝난 게시물 사진의 storage key (중복이면 한 번만 서명)
     * @return storage key → 서명된 주소. 빈 목록이면 빈 Map
     */
    Map<String, String> feedPhotoUrls(Collection<String> storageKeys);

    /**
     * 저장 장소 사진 여러 장의 서명된 주소를 한 번에 만듦 (#292). 서명 방식 · 유효 시간은 {@link #feedPhotoUrls}와 같음
     * 볼 권한(본인 · 장소 공개 여부)은 부르는 쪽(savedplace)이 먼저 확인해야 됨. 저장소를 부르지 않고 서명만 계산함
     *
     * @param storageKeys 확인이 끝난 저장 장소 사진의 storage key (중복이면 한 번만 서명)
     * @return storage key → 서명된 주소. 빈 목록이면 빈 Map
     */
    Map<String, String> savedPlacePhotoUrls(Collection<String> storageKeys);
}
