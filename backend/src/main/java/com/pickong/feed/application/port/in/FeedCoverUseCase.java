package com.pickong.feed.application.port.in;

import com.pickong.feed.domain.model.Feed;
import java.util.Optional;

/** 게시물 대표 사진(첫 사진) 주소. GET /feeds/{id}/cover가 302로 보낼 곳 */
public interface FeedCoverUseCase {

    /**
     * 게시물 대표 사진(첫 사진)의 서명 주소. 게시물 응답의 사진과 같은 주소(30분 단위로 맞춤, 1시간 유효, #231)
     * 공개 범위 검사는 하지 않음. 이미 볼 수 있다고 판단한 게시물만 넘겨야 됨
     *
     * @return 확인이 끝난 사진이 없으면 빈 값
     */
    Optional<String> coverPhotoUrl(Feed feed);
}
