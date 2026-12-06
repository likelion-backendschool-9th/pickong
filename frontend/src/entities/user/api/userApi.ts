import { http } from "@/shared/api/http";
import type { UserDto } from "./dto";
import { toUser } from "./mapper";

export const userApi = {
  me: async () => toUser(await http.get<UserDto>("/me")),
  /** 프로필 수정. username은 아이디, name은 이름(중복 가능, null이면 이름 없음)입니다. */
  updateMe: async (input: { username: string; name: string | null; bio: string; region: string }) =>
    toUser(await http.patch<UserDto>("/me", input)),
  /** 프로필 사진 바꾸기 (#459). mediaId는 PROFILE_IMAGE로 올리고 확인까지 끝난 사진 */
  changeProfileImage: async (mediaId: number) =>
    toUser(await http.put<UserDto>("/me/profile-image", { mediaId: String(mediaId) })),
  /** 기본 이미지로 되돌리기 (#459) */
  removeProfileImage: async () => toUser(await http.delete<UserDto>("/me/profile-image")),
  /** 아이디 중복 확인. 대소문자를 무시하고 비교합니다. 가입 전 온보딩에서도 부를 수 있습니다. */
  nicknameAvailability: (nickname: string, signal?: AbortSignal) =>
    http.get<{ available: boolean }>("/auth/username-availability", { query: { username: nickname }, signal }),
  get: async (username: string) => toUser(await http.get<UserDto>(`/users/${username}`)),
  followers: async (username: string) => (await http.get<UserDto[]>(`/users/${username}/followers`)).map(toUser),
  following: async (username: string) => (await http.get<UserDto[]>(`/users/${username}/following`)).map(toUser),
  // 팔로우 201 · 취소 204: 응답 본문 없음 (백엔드 SocialController). 화면은 FollowButton이 먼저 바꾸고 다시 불러옴
  follow: async (username: string) => http.post<void>(`/users/${username}/follow`),
  unfollow: async (username: string) => http.delete<void>(`/users/${username}/follow`),
  // 차단 201 · 해제 204: 응답 본문 없음 (백엔드 BlockController, #179). 화면은 프로필 차단 버튼이 먼저 바꾸고 다시 불러옴
  block: async (username: string) => http.post<void>(`/users/${username}/block`),
  unblock: async (username: string) => http.delete<void>(`/users/${username}/block`),
  /** 사용자 검색 (아이디만, 맨 앞의 `@` 하나는 서버가 뗌, 최대 50개, common 5.20) */
  search: async (q: string, signal?: AbortSignal) =>
    (await http.get<{ items: UserDto[] }>("/search", { query: { q, type: "user" }, signal })).items.map(toUser),
};
