import type { AdminContent, AdminFeedDetail, AdminUser, Sanction } from "../_lib/models";
import type { AdminFeedDetailDto, AdminFeedDto, AdminUserDto, SanctionDto } from "./dto";

export function toSanction(dto: SanctionDto): Sanction {
  return { id: dto.id, type: dto.type, reason: dto.reason, startedAt: dto.startedAt, until: dto.until };
}

export function toAdminUser(dto: AdminUserDto): AdminUser {
  return {
    id: dto.id, username: dto.username, nickname: dto.nickname, profileImageUrl: dto.profileImageUrl,
    isCreator: dto.isCreator, reportCount: dto.reportCount, postCount: dto.postCount, status: dto.status,
    sanction: dto.sanction ? toSanction(dto.sanction) : null, sanctions: dto.sanctions.map(toSanction),
  };
}

/** 항목의 장소 id를 이름으로 바꿔 둠(게시물 장소 목록에 없는 장소면 null). 광고 표시는 광고주 이름 하나로 */
export function toAdminFeedDetail(dto: AdminFeedDetailDto): AdminFeedDetail {
  const placeName = (id: string | null) => (id ? dto.places.find((p) => p.id === id)?.name ?? null : null);
  return {
    id: dto.id, author: dto.author ? { ...dto.author } : null, visibility: dto.visibility, hidden: dto.hidden,
    reportCount: dto.reportCount, content: dto.content,
    items: dto.items.map((it) => it.type === "PHOTO"
      ? { type: "PHOTO" as const, url: it.url, caption: it.caption, placeName: placeName(it.placeId) }
      : { type: "NOTE" as const, text: it.text ?? "", placeName: placeName(it.placeId) }),
    places: dto.places.map((p) => ({ id: p.id, name: p.name, address: p.address })),
    likeCount: dto.likeCount, commentCount: dto.commentCount,
    sponsorName: dto.sponsored ? (dto.sponsorName ?? "광고") : null,
    createdAt: dto.createdAt, updatedAt: dto.updatedAt,
  };
}

export function toAdminContent(dto: AdminFeedDto): AdminContent {
  return {
    id: dto.id, type: dto.type, title: dto.title, author: dto.author ? { ...dto.author } : null,
    imageUrl: dto.imageUrl, visibility: dto.visibility, price: dto.price, hidden: dto.hidden,
    reportCount: dto.reportCount, createdAt: dto.createdAt, link: dto.link,
  };
}
