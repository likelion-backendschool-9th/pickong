package com.pickong.social.application.port.in;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.social.application.dto.BlockedUserPage;
import java.util.List;

/** 팔로우·차단 조회 유스케이스. */
public interface RelationQueryUseCase {

    /** userId가 팔로우하는 사람들의 내부 id 목록. 피드 모듈이 팔로잉 피드 조회에 사용합니다. */
    List<Long> getFollowingIds(Long userId);

    /**
     * 콘텐츠를 보는 사람과 소유자의 관계. 공개 범위 판정(Visibility.allows)의 입력으로 씀
     * 1. viewerId가 null이면 ANONYMOUS → 2. 본인이면 OWNER → 3. 둘 중 누구든 차단했으면 BLOCKED
     * → 4. 소유자를 팔로우하면 FOLLOWER → 5. 그 외 OTHER
     * 요청마다 user_blocks · follows를 새로 읽어서 차단 · 팔로우를 바꾸면 바로 반영됨
     */
    ViewerRelation relationOf(Long viewerId, Long ownerId);

    /**
     * 둘 중 누구든 상대를 차단했는지 (차단 효과는 양방향). DM 1:1처럼 공개 범위 없이 차단만 확인할 때 씀
     * 둘 중 하나가 null이면 false
     */
    boolean isBlockedEitherWay(Long userA, Long userB);

    /**
     * blockerId가 blockedId를 차단했는지 (한쪽 방향만). 차단 효과는 양방향이지만, 누가 차단했는지에 따라 알리는 방식이 다를 때 씀
     * (팔로우처럼 내가 차단했으면 해제 안내, 상대가 나를 차단했으면 드러내지 않음. DM #256). 둘 중 하나가 null이면 false
     */
    boolean hasBlocked(Long blockerId, Long blockedId);

    /**
     * 나와 차단 사이인 회원 id (내가 차단했거나 나를 차단한 사람). 목록에서 그 사람들의 글 · 댓글을 뺄 때 씀
     * 팔로잉 탭의 getFollowingIds처럼 feed가 user_blocks를 직접 읽지 않고 이 목록을 받아 조건에 넣음 (blueprint 6.1)
     * userId가 null(비로그인)이면 빈 목록
     */
    List<Long> blockedUserIds(Long userId);

    /** 내가 차단한 회원 목록 (최근 차단순). cursor는 이전 페이지의 nextCursor */
    BlockedUserPage myBlocks(Long userId, Long cursor, int limit);
}
