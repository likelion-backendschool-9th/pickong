import type { Visibility } from "@/shared/config/visibility";

export interface AdminUserSummary {
  id: string;
  username: string;
  nickname: string;
  profileImageUrl: string | null;
}

export type SanctionType = "WARNING" | "SUSPEND_7" | "SUSPEND_30" | "BAN";
export type UserStatus = "ACTIVE" | "SUSPENDED" | "BANNED" | "WITHDRAWN_PENDING" | "WITHDRAWN";
export type AdminUserFilter = "ALL" | "REPORTED" | "SANCTIONED";

export interface Sanction {
  id: string;
  type: SanctionType;
  reason: string;
  startedAt: string;
  until: string | null;
}

export interface AdminUser extends AdminUserSummary {
  isCreator: boolean | null;
  reportCount: number;
  postCount: number;
  status: UserStatus;
  sanction: Sanction | null;
  sanctions: Sanction[];
}

/** 관리자 게시물 상세 (#578). 항목은 게시물에 보이는 순서 */
export interface AdminFeedDetail {
  id: string;
  author: AdminUserSummary | null;
  visibility: Visibility;
  hidden: boolean;
  reportCount: number;
  content: string | null;
  items: ({ type: "PHOTO"; url: string | null; caption: string | null; placeName: string | null } | { type: "NOTE"; text: string; placeName: string | null })[];
  places: { id: string; name: string; address: string | null }[];
  likeCount: number;
  commentCount: number;
  sponsorName: string | null;
  createdAt: string;
  updatedAt: string | null;
}

export interface AdminContent {
  id: string;
  type: "POST" | "COLLECTION";
  title: string;
  author: AdminUserSummary | null;
  imageUrl: string | null;
  visibility: Visibility;
  price: number | null;
  hidden: boolean;
  reportCount: number;
  createdAt: string;
  link: string | null;
}
