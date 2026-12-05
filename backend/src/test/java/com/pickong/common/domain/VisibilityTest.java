package com.pickong.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VisibilityTest {

    @Test
    @DisplayName("전체 공개: 차단한 사이(BLOCKED) 말고는 누구나")
    void publicAllowsAllButBlocked() {
        assertThat(Visibility.PUBLIC.allows(ViewerRelation.OWNER)).isTrue();
        assertThat(Visibility.PUBLIC.allows(ViewerRelation.FOLLOWER)).isTrue();
        assertThat(Visibility.PUBLIC.allows(ViewerRelation.OTHER)).isTrue();
        assertThat(Visibility.PUBLIC.allows(ViewerRelation.ANONYMOUS)).isTrue();
        assertThat(Visibility.PUBLIC.allows(ViewerRelation.BLOCKED)).isFalse();
    }

    @Test
    @DisplayName("팔로워 공개: 본인 · 팔로워만")
    void followersOnly() {
        assertThat(Visibility.FOLLOWERS.allows(ViewerRelation.OWNER)).isTrue();
        assertThat(Visibility.FOLLOWERS.allows(ViewerRelation.FOLLOWER)).isTrue();
        assertThat(Visibility.FOLLOWERS.allows(ViewerRelation.OTHER)).isFalse();
        assertThat(Visibility.FOLLOWERS.allows(ViewerRelation.ANONYMOUS)).isFalse();
        assertThat(Visibility.FOLLOWERS.allows(ViewerRelation.BLOCKED)).isFalse();
    }

    @Test
    @DisplayName("나만 보기: 본인만")
    void privateOnlyOwner() {
        assertThat(Visibility.PRIVATE.allows(ViewerRelation.OWNER)).isTrue();
        assertThat(Visibility.PRIVATE.allows(ViewerRelation.FOLLOWER)).isFalse();
        assertThat(Visibility.PRIVATE.allows(ViewerRelation.BLOCKED)).isFalse();
    }
}
