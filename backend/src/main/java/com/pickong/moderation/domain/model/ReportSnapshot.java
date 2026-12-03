package com.pickong.moderation.domain.model;

/**
 * 신고 당시 전체 본문 스냅샷. 비교용 정규화를 하지 않고, 이미지는 담지 않습니다.
 * JSON 직렬화는 이 객체가 하지 않습니다.
 *
 * @param textFormat 글을 어떻게 만들었는지. null이면 대상 본문 그대로(댓글, #362 이전 게시물),
 *                   FEED_ITEMS면 feed가 이어 준 본문 + [사진 n] · [텍스트 n] 줄 (#362).
 *                   관리자 미리보기가 지금 글을 같은 형식으로 만들어 비교하는 데 씁니다.
 */
public record ReportSnapshot(String text, String imageUrl, long reportedUserId, String textScope, String textFormat) {

    public static final String FULL = "FULL";
    public static final String FEED_ITEMS = "FEED_ITEMS";

    public ReportSnapshot {
        if (reportedUserId <= 0) {
            throw new IllegalArgumentException("작성자 id가 필요합니다.");
        }
        if (!FULL.equals(textScope)) {
            throw new IllegalArgumentException("전체 본문 스냅샷만 만듭니다.");
        }
        if (imageUrl != null) {
            throw new IllegalArgumentException("이미지는 스냅샷에 넣지 않습니다.");
        }
        if (textFormat != null && !FEED_ITEMS.equals(textFormat)) {
            throw new IllegalArgumentException("알 수 없는 글 형식입니다.");
        }
    }

    /** 대상 본문 그대로. text가 null이면 본문 누락이고, 빈 문자열이면 빈 본문입니다. */
    public static ReportSnapshot full(String text, long reportedUserId) {
        return new ReportSnapshot(text, null, reportedUserId, FULL, null);
    }

    /** 게시물 본문 + 사진 · 텍스트 항목 줄 (feed의 FeedEvidence.fullText, #362) */
    public static ReportSnapshot feedItems(String text, long reportedUserId) {
        return new ReportSnapshot(text, null, reportedUserId, FULL, FEED_ITEMS);
    }
}
