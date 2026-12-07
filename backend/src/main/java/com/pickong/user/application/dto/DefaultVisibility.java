package com.pickong.user.application.dto;

import com.pickong.common.domain.Visibility;
import java.util.Objects;

/**
 * 기본 공개 범위 (#482). 새 게시물 · 새 컬렉션 화면이 처음 고르는 값이고, 만들 때마다 바꿀 수 있습니다.
 *
 * @param post       새 게시물
 * @param collection 새 컬렉션 (장소 저장 중 바로 만드는 컬렉션 포함)
 */
public record DefaultVisibility(Visibility post, Visibility collection) {

    /** 한 번도 저장하지 않은 회원의 값: 게시물 = 전체 공개, 컬렉션 = 비공개. 컬럼 기본값과 같습니다 */
    public static final DefaultVisibility DEFAULT = new DefaultVisibility(Visibility.PUBLIC, Visibility.PRIVATE);

    public DefaultVisibility {
        Objects.requireNonNull(post, "post");
        Objects.requireNonNull(collection, "collection");
    }
}
