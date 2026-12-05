import type { PostComment } from "./model";

/** 댓글 · 답글 한 페이지. nextCursor가 null이면 마지막 페이지 */
export interface CommentPage {
  items: PostComment[];
  nextCursor: string | null;
}

/**
 * 불러온 페이지들을 한 줄로 펼침. 같은 id는 처음 나온 것만 남김 (#233)
 * 방금 쓴 댓글을 맨 위에 먼저 넣어 두면, 스크롤해서 원래 자리 페이지를 받을 때 같은 댓글이 또 오므로 한 번만 보이게 함
 */
export function flattenComments(pages: CommentPage[] | undefined): PostComment[] {
  const seen = new Set<string>();
  const result: PostComment[] = [];
  for (const page of pages ?? []) {
    for (const comment of page.items) {
      if (seen.has(comment.id)) continue;
      seen.add(comment.id);
      result.push(comment);
    }
  }
  return result;
}

/** 첫 페이지 맨 앞에 넣음 (방금 쓴 최상위 댓글은 정렬과 상관없이 맨 위, #233). 페이지가 없으면 한 페이지를 만듦 */
export function prependComment(pages: CommentPage[], comment: PostComment): CommentPage[] {
  if (pages.length === 0) return [{ items: [comment], nextCursor: null }];
  const [first, ...rest] = pages;
  return [{ ...first, items: [comment, ...first.items] }, ...rest];
}

/** 마지막으로 불러온 페이지 끝에 넣음 (답글은 오래된순이라 새 답글이 끝). 더 불러올 페이지에 또 오면 flattenComments가 한 번만 보여 줌 */
export function appendComment(pages: CommentPage[], comment: PostComment): CommentPage[] {
  if (pages.length === 0) return [{ items: [comment], nextCursor: null }];
  const last = pages[pages.length - 1];
  return [...pages.slice(0, -1), { ...last, items: [...last.items, comment] }];
}

/** 모든 페이지의 댓글에 같은 변환을 적용 (수정된 댓글 바꿔 끼우기 등) */
export function mapComments(pages: CommentPage[], update: (comment: PostComment) => PostComment): CommentPage[] {
  return pages.map((page) => ({ ...page, items: page.items.map(update) }));
}

/** 한 댓글의 답글 수를 delta만큼 바꿈 (0 아래로는 안 내려감) */
export function changeReplyCount(pages: CommentPage[], commentId: string, delta: number): CommentPage[] {
  return mapComments(pages, (c) => (c.id === commentId ? { ...c, replyCount: Math.max(0, c.replyCount + delta) } : c));
}

/**
 * 삭제한 댓글을 페이지에서 반영 (백엔드는 대상 댓글 하나만 소프트 삭제)
 * - 살아 있는 답글이 있는 최상위 댓글 → "삭제된 댓글입니다"로 자리를 남김
 * - 그 밖(답글, 답글 없는 댓글) → 목록에서 뺌
 * 게시물 댓글 수는 항상 1만 줄어듦. 화면은 이후 서버 기준으로 다시 불러와 맞춤
 */
export function deleteFromPages(pages: CommentPage[], commentId: string): CommentPage[] {
  return pages.map((page) => ({
    ...page,
    items: page.items.flatMap((c) => {
      if (c.id !== commentId) return [c];
      return c.replyCount > 0 ? [{ ...c, deleted: true, hidden: false, content: null }] : [];
    }),
  }));
}

/**
 * 서버에서 불러온 답글 + 방금 쓴 답글 (#304 리뷰)
 * 방금 쓴 답글은 서버 목록에 끼워 넣지 않고 항상 맨 뒤에 둠
 * - 앞 페이지만 불러온 상태여도 바로 보이고 (답글이 20개를 넘어도)
 * - "답글 더 보기"로 불러온 답글은 항상 그 위에 들어가 순서가 섞이지 않음
 * - 마지막 페이지까지 불러와 서버 목록에 나오면 그 자리에서 한 번만 보임
 */
export function withRecentReplies(loaded: PostComment[], recent: PostComment[]): PostComment[] {
  const ids = new Set(loaded.map((c) => c.id));
  return [...loaded, ...recent.filter((c) => !ids.has(c.id))];
}
