package com.pickong.collection.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** 컬렉션 상세를 어디까지 보여 줄지: 소유자 → 숨김 → 공개 범위 · 차단 → 유료 잠금 순서 */
class CollectionAccessPolicyTest {

    private static final Integer FREE = null;
    private static final Integer PAID = 3000;

    @ParameterizedTest
    @EnumSource(Visibility.class)
    @DisplayName("소유자는 공개 범위 · 숨김 · 유료와 관계없이 전체를 본다")
    void ownerSeesEverything(Visibility visibility) {
        assertThat(CollectionAccessPolicy.decide(visibility, ViewerRelation.OWNER, true, PAID, false))
                .isEqualTo(AccessLevel.FULL);
    }

    @ParameterizedTest
    @CsvSource({
            // 공개 범위, 관계, 결과 (무료 · 숨김 아님)
            "PUBLIC,    FOLLOWER,  FULL",
            "PUBLIC,    OTHER,     FULL",
            "PUBLIC,    ANONYMOUS, FULL",
            "PUBLIC,    BLOCKED,   NONE",
            "FOLLOWERS, FOLLOWER,  FULL",
            "FOLLOWERS, OTHER,     NONE",
            "FOLLOWERS, ANONYMOUS, NONE",
            "FOLLOWERS, BLOCKED,   NONE",
            "PRIVATE,   FOLLOWER,  NONE",
            "PRIVATE,   OTHER,     NONE",
            "PRIVATE,   ANONYMOUS, NONE",
            "PRIVATE,   BLOCKED,   NONE",
    })
    @DisplayName("소유자가 아니면 공개 범위가 허용할 때만 보고, 차단 사이는 전체 공개도 못 본다")
    void visibilityDecides(Visibility visibility, ViewerRelation relation, AccessLevel expected) {
        assertThat(CollectionAccessPolicy.decide(visibility, relation, false, FREE, false)).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = ViewerRelation.class, names = "OWNER", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("관리자가 숨긴 컬렉션은 소유자가 아니면 전체 공개여도 볼 수 없다")
    void hiddenIsNoneForOthers(ViewerRelation relation) {
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, relation, true, FREE, false))
                .isEqualTo(AccessLevel.NONE);
    }

    @Test
    @DisplayName("유료: 구매하지 않았으면 미리보기, 구매했으면 전체")
    void paidPreviewUntilPurchased() {
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, ViewerRelation.OTHER, false, PAID, false))
                .isEqualTo(AccessLevel.PREVIEW);
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, ViewerRelation.ANONYMOUS, false, PAID, false))
                .isEqualTo(AccessLevel.PREVIEW);
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, ViewerRelation.OTHER, false, PAID, true))
                .isEqualTo(AccessLevel.FULL);
    }

    @Test
    @DisplayName("유료여도 볼 수 없는 사이(차단 · 공개 범위 밖 · 숨김)면 미리보기도 없다")
    void paidButNotVisibleIsNone() {
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, ViewerRelation.BLOCKED, false, PAID, false))
                .isEqualTo(AccessLevel.NONE);
        assertThat(CollectionAccessPolicy.decide(Visibility.PRIVATE, ViewerRelation.OTHER, false, PAID, false))
                .isEqualTo(AccessLevel.NONE);
        assertThat(CollectionAccessPolicy.decide(Visibility.PUBLIC, ViewerRelation.OTHER, true, PAID, true))
                .isEqualTo(AccessLevel.NONE);
    }
}
