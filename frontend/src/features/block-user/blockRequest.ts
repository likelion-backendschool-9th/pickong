import { userApi } from "@/entities/user";
import { isAlreadyBlockState } from "./blockState";

/**
 * 차단 · 해제 요청 (#179). 프로필 ⋯ 메뉴와 설정의 차단 목록이 같이 씀
 * 이미 원하는 상태(다른 기기에서 먼저 바꿈 등)면 오류가 아니라 성공으로 봄. 그 밖의 오류는 그대로 던짐
 */
export async function requestBlockChange(username: string, blocking: boolean): Promise<void> {
  try {
    await (blocking ? userApi.block(username) : userApi.unblock(username));
  } catch (error) {
    if (!isAlreadyBlockState(error, blocking)) throw error;
  }
}
