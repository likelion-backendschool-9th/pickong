/** 차단 목록의 회원 한 명 (화면 모델) */
export interface BlockedUser {
  /** 공개 id (users.public_id) */
  id: string;
  username: string;
  profileImageUrl: string | null;
  /** 차단한 시각 (ISO) */
  blockedAt: string;
}

export interface BlockedUserPage {
  users: BlockedUser[];
  /** 다음 페이지 cursor. 더 없으면 null */
  nextCursor: number | null;
}

/**
 * 해제한 회원을 불러온 페이지들에서 뺌 (#179)
 * 페이지 수와 각 페이지의 nextCursor는 그대로 둠: cursor는 차단 행 id라 한 명을 빼도 다음 페이지 위치는 같음
 */
export function withoutBlockedUser(pages: BlockedUserPage[], userId: string): BlockedUserPage[] {
  return pages.map((page) => ({ ...page, users: page.users.filter((u) => u.id !== userId) }));
}
