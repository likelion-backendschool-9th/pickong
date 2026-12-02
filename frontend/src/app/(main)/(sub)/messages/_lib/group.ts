import { GROUP_MAX_MEMBERS, GROUP_MIN_MEMBERS, groupTitleError } from "@/entities/conversation";

/*
 * 그룹 채팅 화면 규칙 (백엔드와 같음): 방장 없음, 나 포함 3~10명, 초대는 아이디로.
 * 이름 길이 · 인원 숫자는 @/entities/conversation의 상수를 씁니다.
 */

/** 초대할 때 고른 사람 (아이디로 찾은 회원) */
export interface PickedUser {
  username: string;
  profileImageUrl: string | null;
}

/** 입력한 아이디를 정리합니다: 앞뒤 공백 · 맨 앞 @ 제거, 소문자 (아이디는 대소문자를 구분하지 않음) */
export const normalizeUsername = (raw: string) => raw.trim().replace(/^@/, "").toLowerCase();

/** 고를 수 없는 사람: 나 · 이미 참여 중인 사람 · 이미 고른 사람 (1:1 대화 여부와는 관계없음) */
export interface PickContext {
  me?: string;
  members?: string[];
  picked: string[];
}

/**
 * 아이디를 추가하기 전에 확인합니다. 문제가 없으면 null. 아이디는 대소문자를 구분하지 않습니다.
 *
 * @param seats 더 고를 수 있는 사람 수 (이미 고른 사람은 뺀 값)
 */
export function pickError(username: string, { me, members = [], picked }: PickContext, seats: number): string | null {
  if (!username) return "아이디를 입력해 주세요.";
  const same = (other: string) => other.toLowerCase() === username;
  if (me && same(me)) return "나 자신은 추가할 수 없어요.";
  if (members.some(same)) return "이미 참여 중인 사람이에요.";
  if (picked.some(same)) return "이미 추가한 사람이에요.";
  if (seats <= 0) return `그룹 채팅은 ${GROUP_MAX_MEMBERS}명까지 참여할 수 있어요.`;
  return null;
}

/**
 * 만들기 버튼: 무엇이 빠졌는지 문구로 알려 줍니다 (이름 → 인원 순).
 * 버튼이 꺼져 있는데 '2명과 만들기'처럼 보여 이유를 알 수 없던 문제를 막습니다.
 */
export function createButton(title: string, pickedCount: number): { ready: boolean; label: string } {
  const minInvites = GROUP_MIN_MEMBERS - 1;
  if (!title.trim()) return { ready: false, label: "채팅방 이름을 입력해 주세요" };
  if (groupTitleError(title)) return { ready: false, label: "채팅방 이름을 20자 이하로 줄여 주세요" };
  if (pickedCount < minInvites) return { ready: false, label: `${minInvites - pickedCount}명 더 초대해 주세요` };
  return { ready: true, label: `${pickedCount}명과 채팅방 만들기` };
}

/** 지금 인원(나 포함)에 더 초대할 수 있는 사람 수 */
export const remainingSeats = (memberCount: number) => Math.max(0, GROUP_MAX_MEMBERS - memberCount);
