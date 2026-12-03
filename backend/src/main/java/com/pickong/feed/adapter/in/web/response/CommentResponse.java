package com.pickong.feed.adapter.in.web.response;

import com.pickong.feed.application.dto.CommentView;
import com.pickong.feed.domain.model.Comment;
import java.time.OffsetDateTime;

/**
 * 댓글 응답. 프론트 {@code entities/post/api/dto.ts}의 CommentDto 모양 + 목록 화면용 값(좋아요 수, 대댓글 수)
 * 내부 순번 작성자 id(userId)는 내보내지 않고 author.id(users.public_id)만 내보냄
 *
 * @param id       댓글 id (숫자 id의 문자열). 댓글은 게시물 공개 id 경로 아래에서만 열려서 숫자로 둠 (#303)
 * @param postId   게시물 공개 id (게시물 응답의 id와 같은 값, #200)
 * @param parentId 대댓글이면 부모 댓글 id, 아니면 null
 * @param content  삭제된 댓글이면 null (대댓글이 남아 있어 목록에 보이는 경우)
 * @param deleted  삭제된 댓글 여부. true면 프론트에서 "삭제된 댓글입니다" 표시
 * @param hidden   관리자가 숨긴 댓글 여부. 작성자 본인과 관리자가 아니면 author, content가 null이고 likeCount는 0 (#233)
 */
public record CommentResponse(
        String id,
        String postId,
        String parentId,
        FeedResponse.Author author,
        String content,
        boolean deleted,
        boolean hidden,
        long likeCount,
        long replyCount,
        boolean reply,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    // postId: 게시물 공개 id. 댓글은 게시물 경로 아래에서만 다뤄서 컨트롤러가 경로 값을 넘김 (#200)
    public static CommentResponse from(CommentView view, String postId, Long viewerId, boolean admin) {
        Comment comment = view.comment();
        boolean deleted = comment.getDeletedAt() != null;
        boolean masked = comment.isMaskedFor(viewerId, admin);
        return new CommentResponse(
                String.valueOf(comment.getId()),
                postId,
                comment.getParentId() == null ? null : String.valueOf(comment.getParentId()),
                masked ? null : FeedResponse.Author.from(view.author()),
                deleted || masked ? null : comment.getContent(),
                deleted,
                !deleted && comment.getHiddenAt() != null,
                masked ? 0 : comment.getLikeCount(),
                comment.getReplyCount(),
                comment.isReply(),
                comment.getCreatedAt(),
                comment.getUpdatedAt());
    }
}
