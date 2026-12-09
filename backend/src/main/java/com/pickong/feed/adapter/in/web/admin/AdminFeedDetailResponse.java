package com.pickong.feed.adapter.in.web.admin;

import com.pickong.common.domain.Visibility;
import com.pickong.feed.adapter.in.web.response.FeedResponse;
import com.pickong.feed.application.dto.AdminFeedDetail;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 관리자 게시물 상세(#578). 관리 정보는 목록({@link AdminFeedResponse})과 같고, 내용은 회원 게시물 응답과 같은 모양입니다.
 * 작성자 본인 기준으로 조립하지만 본인 전용 값(사진 id, 좋아요 · 북마크 여부)은 넣지 않습니다.
 *
 * @param author  작성자. id는 관리자 회원 상세에 쓰는 내부 id 문자열, 탈퇴로 없으면 null
 * @param items   사진 · 텍스트를 게시물에 보이는 순서대로
 * @param content 게시물 본문. 본문 나누기를 켜고 비워 두면 null
 */
public record AdminFeedDetailResponse(
        String id,
        AdminFeedResponse.AuthorResponse author,
        Visibility visibility,
        boolean hidden,
        long reportCount,
        String content,
        List<Item> items,
        List<FeedResponse.Place> places,
        long likeCount,
        long commentCount,
        boolean sponsored,
        String sponsorName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    /** 사진({@code PHOTO}: url · caption) 또는 텍스트({@code NOTE}: text). placeId는 붙인 장소, 없으면 null */
    public record Item(String type, String url, String placeId, String caption, String text) {
    }

    public static AdminFeedDetailResponse from(AdminFeedDetail detail) {
        FeedResponse post = FeedResponse.from(detail.view());
        AdminFeedResponse summary = AdminFeedResponse.from(detail.summary());
        List<Item> items = post.items().stream()
                .map(item -> new Item(item.type(), item.url(), item.placeId(), item.caption(), item.text()))
                .toList();
        return new AdminFeedDetailResponse(post.id(), summary.author(), post.visibility(), summary.hidden(),
                summary.reportCount(), post.content(), items, post.places(), post.likeCount(), post.commentCount(),
                post.sponsored(), post.sponsorName(), post.createdAt(), post.updatedAt());
    }
}
