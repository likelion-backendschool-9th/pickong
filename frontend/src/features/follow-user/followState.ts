import type { User } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";

/**
 * 팔로우 상태를 바꾼 사용자 (화면을 먼저 바꿀 때 씀)
 * isFollowing을 바꾸고 상대의 팔로워 수를 1 늘리거나 줄임. 이미 그 상태면 그대로, 0 아래로는 내려가지 않음
 */
export function withFollowing(user: User, following: boolean): User {
  if (user.isFollowing === following) return user;
  const followerCount = Math.max(0, user.followerCount + (following ? 1 : -1));
  return { ...user, isFollowing: following, followerCount };
}

/**
 * 서버 오류 중 "이미 원하는 상태"라서 성공으로 봐도 되는 것
 * 다른 기기에서 먼저 팔로우했거나, 화면이 오래돼 상태가 달랐던 경우: 팔로우인데 이미 팔로우(409), 취소인데 이미 안 함(404)
 */
export function isAlreadyInState(error: unknown, following: boolean): boolean {
  if (!(error instanceof ApiError)) return false;
  return following ? error.code === "ALREADY_FOLLOWING" : error.code === "FOLLOW_NOT_FOUND";
}
