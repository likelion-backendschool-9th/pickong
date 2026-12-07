import { Badge } from "@/shared/ui/display";
import type { AdminCollection } from "../_api/collectionsApi";

export const visibilityLabel: Record<AdminCollection["visibility"], string> = {
  PUBLIC: "전체 공개",
  FOLLOWERS: "팔로워 공개",
  PRIVATE: "비공개",
};

export const won = (amount: number) => `${amount.toLocaleString("ko-KR")}원`;

export function CollectionState({ collection }: { collection: AdminCollection }) {
  return (
    <div className="flex flex-wrap gap-1">
      {collection.hidden && <Badge tone="danger">숨김</Badge>}
      {collection.saleBlocked ? <Badge tone="danger">관리자 판매 중지</Badge>
        : collection.saleEnabled ? <Badge tone="lime">판매 중</Badge>
          : collection.price !== null ? <Badge tone="neutral">판매 꺼짐</Badge>
            : !collection.hidden && <Badge tone="neutral">무료</Badge>}
    </div>
  );
}
