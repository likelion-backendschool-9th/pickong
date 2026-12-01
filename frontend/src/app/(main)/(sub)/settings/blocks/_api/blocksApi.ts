import { useInfiniteQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { BlockedUser, BlockedUserPage } from "../_lib/blockedList";

/* 내 차단 목록 (GET /me/blocks, #179). 백엔드 BlockedUserPageResponse 모양 그대로 */

interface BlockedUserDto {
  id: string;
  username: string;
  /** 표시 이름. 없으면 아이디 (서버 계산) */
  nickname: string;
  profileImageUrl: string | null;
  blockedAt: string;
}

interface BlockedUserPageDto {
  users: BlockedUserDto[];
  nextCursor: number | null;
  hasNext: boolean;
}

/** 한 번에 불러오는 수 (백엔드 limit은 1~50) */
const PAGE_SIZE = 20;

const toBlockedUser = (dto: BlockedUserDto): BlockedUser => ({
  id: dto.id,
  username: dto.username,
  profileImageUrl: dto.profileImageUrl,
  blockedAt: dto.blockedAt,
});

export const blockKeys = { list: ["me", "blocks"] as const };

/** 최근 차단순 커서 페이지. 다음 페이지는 nextCursor로 부름 */
export const useBlockedUsers = () =>
  useInfiniteQuery({
    queryKey: blockKeys.list,
    queryFn: async ({ pageParam }): Promise<BlockedUserPage> => {
      const dto = await http.get<BlockedUserPageDto>("/me/blocks", {
        // 첫 페이지는 cursor 없이 (http가 undefined 값을 빼고 보냄)
        query: { limit: PAGE_SIZE, cursor: pageParam },
      });
      return { users: dto.users.map(toBlockedUser), nextCursor: dto.nextCursor };
    },
    initialPageParam: undefined as number | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  });
