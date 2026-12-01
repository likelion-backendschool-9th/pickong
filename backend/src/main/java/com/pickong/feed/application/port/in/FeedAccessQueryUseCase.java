package com.pickong.feed.application.port.in;

import java.util.Optional;

/**
 * 다른 모듈이 게시물 열람 가능 여부만 확인할 때 쓰는 in-port (예: 신고 접수)
 * 판단은 상세 조회와 같은 Feed.ensureReadable 한 곳에서 해서, 공개 범위 규칙이 바뀌어도 다른 모듈이 따로 고칠 필요가 없음
 */
public interface FeedAccessQueryUseCase {

    /**
     * viewerId가 feedId 게시물을 볼 수 있으면 true
     * 없는 게시물, 삭제됨, 남의 숨김 글, 공개 범위 밖(팔로우하지 않은 사람의 FOLLOWERS, 남의 PRIVATE)이면 false
     * viewerId가 null이면 비로그인으로 판단함
     */
    boolean isReadableBy(Long feedId, Long viewerId);

    /**
     * 경로 · 요청으로 받은 게시물 공개 id(UUID 문자열) → 내부 id (#200)
     * 밖으로는 공개 id만 오가고, 안에서는 지금처럼 내부 id로 처리함
     * 형식이 틀리거나 없는 게시물이면 404 FEED_NOT_FOUND (형식 오류를 400으로 따로 알리면 "있는지"를 떠볼 수 있어서 같게 답함)
     * 볼 수 있는지는 여기서 보지 않음. 이어지는 처리가 지금처럼 Feed.ensureReadable로 판단함
     */
    Long idOf(String publicId);

    /**
     * idOf와 같지만 예외 대신 빈 값 (#302 리뷰)
     * 다른 모듈(DM · 신고)이 feed의 오류 코드를 몰라도 "없는 게시물"을 자기 오류 코드로 답할 수 있게 함
     * 형식이 틀리거나 없는 게시물이면 빈 값. 그 밖의 오류(DB 등)는 그대로 던짐
     */
    Optional<Long> findIdOf(String publicId);
}
