import type { Visibility } from "@/shared/config/visibility";

export interface User {
  id: string;
  /** 아이디 (영문, 중복 불가). 프로필 주소에 쓰입니다. */
  username: string;
  /** 표시 이름: 이름이 있으면 이름, 없으면 아이디. 회원 화면은 아이디(username)만 보여 주므로 관리자 화면에서만 씁니다 */
  nickname: string;
  /** 사용자가 정한 이름(중복 가능). 정하지 않았으면 null */
  name: string | null;
  profileImageUrl: string | null;
  bio: string;
  region: string;
  postCount: number;
  followerCount: number;
  followingCount: number;
  isFollowing: boolean;
  /** 내가 이 회원을 차단했는지 (#179). 상대만 나를 차단했으면 프로필이 404라 여기까지 오지 않음 */
  isBlocked: boolean;
  isMe: boolean;
  /** 유료 컬렉션을 판매할 수 있는 크리에이터 */
  isCreator: boolean;
  /** 내 정보에만 있음: 아이디를 다시 바꿀 수 있는 시각(ISO). 지금 바꿀 수 있거나 다른 사람이면 null */
  usernameChangeableAt: string | null;
}

/** 다른 엔티티에 포함되는 작성자·소유자 요약 */
export interface UserSummary {
  id: string;
  username: string;
  nickname: string;
  profileImageUrl: string | null;
}

/**
 * 새 게시물 · 새 컬렉션의 기본 공개 범위 (#482). 설정 화면이 고르고, 게시물 작성 · 컬렉션 만들기 ·
 * 장소 저장 중 바로 만드는 컬렉션이 처음 값으로 씁니다.
 */
export interface DefaultVisibility {
  post: Visibility;
  collection: Visibility;
}
