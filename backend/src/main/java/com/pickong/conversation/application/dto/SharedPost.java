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
     * 게시물 대표 사진(첫 사진)을 여는 우리 API 주소 (GET /feeds/{id}/cover). 바뀌지 않는 주소라 내역 · 실시간 메시지가 만료되지 않고,
     * 열 때마다 서버가 볼 수 있는지 확인한 뒤 서명된 저장소 주소로 302 리다이렉트합니다. 앞부분 /api/v1은 서블릿 경로입니다.
     */
    public static String coverPath(String publicId) {
        return "/api/v1/feeds/" + publicId + "/cover";
    }

    /**
     * @param imageUrl 첫 사진을 여는 주소({@link #coverPath}). 사진이 없으면 null
     * @param excerpt  본문의 첫 줄, 100자까지 (본문이 없으면 빈 문자열)
     */
    public record Preview(String imageUrl, String excerpt) {
    }
}
