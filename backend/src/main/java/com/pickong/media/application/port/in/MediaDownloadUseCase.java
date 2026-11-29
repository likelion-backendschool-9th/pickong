package com.pickong.media.application.port.in;

import com.pickong.media.application.dto.PrivateMediaLink;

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
}
