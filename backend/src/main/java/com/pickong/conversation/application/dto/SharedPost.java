package com.pickong.conversation.application.dto;

/**
 * 메시지에 붙은 게시물 카드 (#241). 볼 때마다 feeds의 지금 값을, 보는 사람의 권한으로 읽습니다.
 * 작성자는 게시물을 볼 수 없어도 보여 줘서 프로필로 가 팔로우할 수 있게 합니다. 다만 작성자와 차단 사이면 작성자도 뺍니다.
 *
 * @param feedId   게시물 내부 id (받을 사람 권한 확인 등 안에서만 씀)
 * @param publicId 게시물 공개 id. 카드에 내보내는 id (게시물 API가 쓰는 id, #200)
 * @param author  작성자. 보는 사람과 작성자가 차단 사이면 null
 * @param preview 보는 사람이 볼 수 있으면 사진 · 본문, 볼 수 없으면(삭제 · 숨김 · 공개 범위 밖) null
 */
public record SharedPost(long feedId, String publicId, ConversationPartner author, Preview preview) {

    /** 작성자와 차단 사이인 사람의 카드 (작성자도 없음) */
    public static SharedPost blocked(long feedId, String publicId) {
        return new SharedPost(feedId, publicId, null, null);
    }

    /** 볼 수 없는 사람에게 보낼 카드 (작성자만) */
    public SharedPost hidden() {
        return preview == null ? this : new SharedPost(feedId, publicId, author, null);
    }

    /**
     * @param imageUrl 첫 사진의 공개 주소. 사진이 없으면 null
     * @param excerpt  본문의 첫 줄, 100자까지 (본문이 없으면 빈 문자열)
     */
    public record Preview(String imageUrl, String excerpt) {
    }
}
