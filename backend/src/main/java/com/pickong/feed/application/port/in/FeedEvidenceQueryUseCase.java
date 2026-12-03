package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.FeedEvidence;
import java.util.Optional;

/**
 * 다른 모듈이 게시물의 "지금 모습"을 그대로 받아 갈 때 쓰는 in-port (#362, 예: 신고 접수 스냅샷)
 * 본문뿐 아니라 사진 한마디, 텍스트 항목, 사진 id까지 보이는 순서대로 줍니다.
 */
public interface FeedEvidenceQueryUseCase {

    /**
     * feedId 게시물의 지금 모습. 없거나 삭제된 게시물이면 빈 값
     * 숨김 게시물도 그대로 돌려줍니다. 볼 수 있는지는 부르는 쪽이 FeedAccessQueryUseCase.isReadableBy로 따로 판단합니다.
     */
    Optional<FeedEvidence> evidenceOf(Long feedId);
}
