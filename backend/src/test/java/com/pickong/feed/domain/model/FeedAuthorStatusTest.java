package com.pickong.feed.domain.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 활동 중이 아닌 작성자의 글 열람 (#103): 남에게는 없는 글처럼 404, 본인과 관리자는 봄 */
class FeedAuthorStatusTest {

    private static Feed publicFeed(boolean authorActive) {
        Feed feed = Feed.builder().id(1L).userId(3L).visibility(Visibility.PUBLIC).build();
        if (!authorActive) {
            feed.markAuthorInactive();
        }
        return feed;
    }

    @Test
    @DisplayName("작성자가 탈퇴 유예 · 정지 등이면 공개 글이어도 팔로워 · 다른 회원 · 비로그인에게 404")
    void hiddenFromOthers() {
        Feed feed = publicFeed(false);

        for (ViewerRelation viewer : new ViewerRelation[] {ViewerRelation.FOLLOWER, ViewerRelation.OTHER, ViewerRelation.ANONYMOUS, null}) {
            assertThatThrownBy(() -> feed.ensureReadable(viewer, false))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(FeedErrorCode.FEED_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("작성자 본인과 관리자는 볼 수 있고, 활동 중인 작성자의 글은 지금처럼 보임")
    void ownerAdminAndActiveAuthor() {
        assertThatCode(() -> publicFeed(false).ensureReadable(ViewerRelation.OWNER, false)).doesNotThrowAnyException();
        assertThatCode(() -> publicFeed(false).ensureReadable(null, true)).doesNotThrowAnyException();
        assertThatCode(() -> publicFeed(true).ensureReadable(ViewerRelation.ANONYMOUS, false)).doesNotThrowAnyException();
    }
}
