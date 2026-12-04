import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import type { SanctionType, UserStatus } from "../_lib/models";
import type { AdminUserDto } from "./dto";
import { toAdminUser } from "./mapper";
import { adminKey } from "./cache";

/**
 * 회원 상세 계약 (#445). GET /admin/users/{id}/overview, 백엔드 연결 전
 * - 없는 회원은 404
 * - posts, comments, reports는 최신 20건. 삭제한 글은 빼고, 숨긴 글은 hidden=true로 포함
 * - sanctionHistory는 끝났거나 해제한 제재까지 최신순
 * - 신고자는 누구인지 보내지 않음. 이메일 같은 연락처도 보내지 않음
 * - 어떤 관리자 role이 볼 수 있는지는 서버에서 정함
 */
export interface MemberDetailDto {
  user: AdminUserDto;
  joinedAt: string | null;
  followerCount: number;
  followingCount: number;
  commentCount: number;
  posts: { id: string; title: string; imageUrl: string | null; createdAt: string; hidden: boolean; reportCount: number }[];
  comments: { id: string; postId: string; content: string; createdAt: string; hidden: boolean }[];
  reports: { id: string; targetType: string; reason: string; detail: string | null; status: string; createdAt: string }[];
  sanctionHistory: { id: string; type: SanctionType; reason: string; startedAt: string; until: string | null; endedAt: string | null }[];
}

export type MemberDetail = Omit<MemberDetailDto, "user"> & { user: ReturnType<typeof toAdminUser> };
export type MemberStatus = UserStatus;

export const useMemberDetail = (id: string) =>
  useQuery({
    // adminKey 아래에 두어 제재하거나 해제하면 다시 불러옴
    queryKey: [...adminKey, "users", "detail", id],
    queryFn: async (): Promise<MemberDetail> => {
      const dto = await http.get<MemberDetailDto>(`/admin/users/${encodeURIComponent(id)}/overview`);
      return { ...dto, user: toAdminUser(dto.user) };
    },
    retry: false,
  });
