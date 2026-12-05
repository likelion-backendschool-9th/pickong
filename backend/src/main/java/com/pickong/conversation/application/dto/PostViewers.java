package com.pickong.conversation.application.dto;

import java.util.Set;

/**
 * 게시물 첨부를 실시간으로 받을 회원들이 그 게시물을 어떻게 보는지 (#241).
 *
 * @param readers 게시물을 볼 수 있는 회원 (사진 · 첫 줄까지)
 * @param blocked 작성자와 차단 사이인 회원 (작성자도 빼고 '볼 수 없는 게시물'). 그 밖의 회원은 작성자만 봅니다
 */
public record PostViewers(Set<Long> readers, Set<Long> blocked) {

    public static final PostViewers NONE = new PostViewers(Set.of(), Set.of());

    public PostViewers {
        readers = Set.copyOf(readers);
        blocked = Set.copyOf(blocked);
    }
}
