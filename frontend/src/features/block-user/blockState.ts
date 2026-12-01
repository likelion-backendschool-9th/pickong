import type { User } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";

/**
 * 차단 상태를 바꾼 사용자 (화면을 먼저 바꿀 때 씀, #179)
 * 차단하면 서버가 서로의 팔로우를 끊으므로 내 팔로우도 끊고 상대 팔로워 수를 1 줄임(0 아래로는 안 내려감)
 * 해제해도 끊긴 팔로우는 되살리지 않음 (백엔드와 같음). 상대가 나를 팔로우하던 것 등 나머지 숫자는 다시 불러와 맞춤
 */
export function withBlocked(user: User, blocked: boolean): User {
  if (user.isBlocked === blocked) return user;
  if (!blocked) return { ...user, isBlocked: false };
  const followerCount = user.isFollowing ? Math.max(0, user.followerCount - 1) : user.followerCount;
  return { ...user, isBlocked: true, isFollowing: false, followerCount };
}

/**
 * 서버 오류 중 "이미 원하는 상태"라서 성공으로 봐도 되는 것
 * 다른 기기에서 먼저 바꿨거나 화면이 오래된 경우: 차단인데 이미 차단(409), 해제인데 이미 안 함(404 BLOCK_NOT_FOUND)
 * 해제의 404라도 회원이 없어진 경우(USER_NOT_FOUND)는 실패로 봄
 */
export function isAlreadyBlockState(error: unknown, blocking: boolean): boolean {
  if (!(error instanceof ApiError)) return false;
  return blocking ? error.code === "ALREADY_BLOCKED" : error.code === "BLOCK_NOT_FOUND";
}
