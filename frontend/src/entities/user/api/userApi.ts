import { http } from "@/shared/api/http";
import type { UserDto } from "./dto";
import { toUser } from "./mapper";

export const userApi = {
  me: async () => toUser(await http.get<UserDto>("/me")),
  /** 프로필 수정. username은 아이디, name은 이름(중복 가능, null이면 이름 없음)입니다. */
  updateMe: async (input: { username: string; name: string | null; bio: string; region: string }) =>
    toUser(await http.patch<UserDto>("/me", input)),
  /** 아이디 중복 확인. 대소문자를 무시하고 비교합니다. 가입 전 온보딩에서도 부를 수 있습니다. */
  nicknameAvailability: (nickname: string, signal?: AbortSignal) =>
    http.get<{ available: boolean }>("/auth/username-availability", { query: { username: nickname }, signal }),
  get: async (username: string) => toUser(await http.get<UserDto>(`/users/${username}`)),
  followers: async (username: string) => (await http.get<UserDto[]>(`/users/${username}/followers`)).map(toUser),
  following: async (username: string) => (await http.get<UserDto[]>(`/users/${username}/following`)).map(toUser),
  // 팔로우 201 · 취소 204: 응답 본문 없음 (백엔드 SocialController). 화면은 FollowButton이 먼저 바꾸고 다시 불러옴
  follow: async (username: string) => http.post<void>(`/users/${username}/follow`),
  unfollow: async (username: string) => http.delete<void>(`/users/${username}/follow`),
  /** 차단 201 (이미 차단했으면 409 ALREADY_BLOCKED). 서로의 팔로우도 끊김. 화면은 features/block-user의 BlockUserSheet */
  block: async (username: string) => http.post<void>(`/users/${encodeURIComponent(username)}/block`),
  /** 차단 해제 204 (내가 차단하지 않았으면 404 BLOCK_NOT_FOUND). 화면은 features/block-user의 UnblockButton · UnblockUserSheet(확인 창) */
  unblock: async (username: string) => http.delete<void>(`/users/${encodeURIComponent(username)}/block`),
  /** 사용자 검색 (아이디 · 이름 · 지역 · 소개) */
  search: async (q: string, signal?: AbortSignal) =>
    (await http.get<{ items: UserDto[] }>("/search", { query: { q, type: "user" }, signal })).items.map(toUser),
};
