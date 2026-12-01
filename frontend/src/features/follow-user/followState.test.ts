import { describe, expect, it } from "vitest";
import type { User } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { isAlreadyInState, withFollowing } from "./followState";

const user = (over: Partial<User> = {}): User => ({
  id: "u1",
  username: "jimin",
  nickname: "지민",
  name: null,
  profileImageUrl: null,
  bio: "",
  region: "",
  postCount: 0,
  followerCount: 3,
  followingCount: 0,
  isFollowing: false,
  isBlocked: false,
  isMe: false,
  isCreator: false,
  usernameChangeableAt: null,
  ...over,
});

describe("withFollowing", () => {
  it("팔로우하면 isFollowing이 true, 팔로워 수 +1", () => {
    expect(withFollowing(user(), true)).toMatchObject({ isFollowing: true, followerCount: 4 });
  });

  it("취소하면 isFollowing이 false, 팔로워 수 -1", () => {
    expect(withFollowing(user({ isFollowing: true }), false)).toMatchObject({ isFollowing: false, followerCount: 2 });
  });

  it("이미 그 상태면 그대로 (수를 두 번 바꾸지 않음)", () => {
    const following = user({ isFollowing: true });
    expect(withFollowing(following, true)).toBe(following);
  });

  it("팔로워 수는 0 아래로 내려가지 않음", () => {
    expect(withFollowing(user({ isFollowing: true, followerCount: 0 }), false).followerCount).toBe(0);
  });
});

describe("isAlreadyInState", () => {
  it("팔로우인데 이미 팔로우(409 ALREADY_FOLLOWING)면 성공으로 봄", () => {
    expect(isAlreadyInState(new ApiError(409, "ALREADY_FOLLOWING", ""), true)).toBe(true);
  });

  it("취소인데 이미 안 함(404 FOLLOW_NOT_FOUND)면 성공으로 봄", () => {
    expect(isAlreadyInState(new ApiError(404, "FOLLOW_NOT_FOUND", ""), false)).toBe(true);
  });

  it("차단 · 없는 회원 · 네트워크 오류는 실패", () => {
    expect(isAlreadyInState(new ApiError(409, "CANNOT_FOLLOW_BLOCKED", ""), true)).toBe(false);
    expect(isAlreadyInState(new ApiError(404, "USER_NOT_FOUND", ""), true)).toBe(false);
    expect(isAlreadyInState(new ApiError(409, "ALREADY_FOLLOWING", ""), false)).toBe(false);
    expect(isAlreadyInState(new Error("network"), true)).toBe(false);
  });
});
