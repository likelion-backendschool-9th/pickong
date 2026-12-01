package com.pickong.feed.application.dto;

import java.util.List;

/**
 * 화면에 보여 줄 장소 카드 하나 (#308)
 *
 * @param placePublicId 카드 장소의 공개 id. 장소가 없거나 보는 사람이 볼 수 없으면(삭제 · 남의 비공개) null
 * @param content       카드 본문. 본문 나누기를 껐으면 null (게시물 본문을 씀)
 * @param photos        카드의 사진 (올린 순서). 없으면 빈 목록 → 화면이 본문을 포스트잇으로 그림
 */
public record FeedViewSection(String placePublicId, String content, List<FeedViewPhoto> photos) {
}
