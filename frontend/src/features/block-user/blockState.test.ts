import { describe, expect, it } from "vitest";
import type { User } from "@/entities/user";
import { ApiError } from "@/shared/api/errors";
import { isAlreadyBlockState, withBlocked } from "./blockState";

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

describe("withBlocked", () => {
  it("팔로우하던 사람을 차단하면 팔로우가 끊기고 팔로워 수 -1", () => {
    expect(withBlocked(user({ isFollowing: true }), true)).toMatchObject({
      isBlocked: true,
      isFollowing: false,
      followerCount: 2,
    });
  });

  it("팔로우하지 않던 사람을 차단하면 팔로워 수는 그대로", () => {
    expect(withBlocked(user(), true)).toMatchObject({ isBlocked: true, followerCount: 3 });
  });

  it("해제해도 끊긴 팔로우는 되살리지 않음", () => {
    expect(withBlocked(user({ isBlocked: true }), false)).toMatchObject({ isBlocked: false, isFollowing: false, followerCount: 3 });
  });

  it("이미 그 상태면 그대로 (수를 두 번 바꾸지 않음)", () => {
    const blocked = user({ isBlocked: true, followerCount: 2 });
    expect(withBlocked(blocked, true)).toBe(blocked);
  });

  it("팔로워 수는 0 아래로 내려가지 않음", () => {
    expect(withBlocked(user({ isFollowing: true, followerCount: 0 }), true).followerCount).toBe(0);
  });
});

describe("isAlreadyBlockState", () => {
  it("차단인데 이미 차단(409 ALREADY_BLOCKED)이면 성공으로 봄", () => {
    expect(isAlreadyBlockState(new ApiError(409, "ALREADY_BLOCKED", "이미 차단된 회원입니다"), true)).toBe(true);
  });

  it("해제인데 이미 안 함(404 BLOCK_NOT_FOUND)이면 성공으로 봄", () => {
    expect(isAlreadyBlockState(new ApiError(404, "BLOCK_NOT_FOUND", "차단 관계를 찾을 수 없습니다"), false)).toBe(true);
  });

  it("회원이 없어짐(404 USER_NOT_FOUND) · 자기 자신(400) · 네트워크 오류는 실패", () => {
    expect(isAlreadyBlockState(new ApiError(404, "USER_NOT_FOUND", "없음"), false)).toBe(false);
    expect(isAlreadyBlockState(new ApiError(400, "CANNOT_BLOCK_SELF", "자기 자신"), true)).toBe(false);
    expect(isAlreadyBlockState(new Error("network"), true)).toBe(false);
  });

  it("방향이 반대인 코드는 성공으로 보지 않음", () => {
    expect(isAlreadyBlockState(new ApiError(409, "ALREADY_BLOCKED", "이미"), false)).toBe(false);
    expect(isAlreadyBlockState(new ApiError(404, "BLOCK_NOT_FOUND", "없음"), true)).toBe(false);
  });
});
