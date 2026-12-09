import type { SanctionType, UserStatus } from "../_lib/models";
import type { Visibility } from "@/shared/config/visibility";

interface UserSummaryDto {
  id: string;
  username: string;
  nickname: string;
  profileImageUrl: string | null;
}

export interface SanctionDto {
  id: string;
  type: SanctionType;
  reason: string;
  startedAt: string;
  until: string | null;
}

export interface AdminUserDto extends UserSummaryDto {
  isCreator: boolean | null;
  reportCount: number;
  postCount: number;
  status: UserStatus;
  sanction: SanctionDto | null;
  sanctions: SanctionDto[];
}

/** GET /admin/feeds/{id} 관리자 게시물 상세 (#578). 공개 범위 · 숨김과 관계없이 내려옴 */
export interface AdminFeedDetailDto {
  id: string;
  author: UserSummaryDto | null;
  visibility: Visibility;
  hidden: boolean;
  reportCount: number;
  content: string | null;
  items: { type: "PHOTO" | "NOTE"; url: string | null; placeId: string | null; caption: string | null; text: string | null }[];
  places: { id: string; name: string; address: string | null }[];
  likeCount: number;
  commentCount: number;
  sponsored: boolean;
  sponsorName: string | null;
  createdAt: string;
  updatedAt: string | null;
}

export interface AdminFeedDto {
  id: string;
  type: "POST";
  title: string;
  author: UserSummaryDto | null;
  imageUrl: string | null;
  visibility: Visibility;
  price: number | null;
  hidden: boolean;
  reportCount: number;
  createdAt: string;
  link: string | null;
}
