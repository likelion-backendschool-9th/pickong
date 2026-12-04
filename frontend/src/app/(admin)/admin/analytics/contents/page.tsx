import type { Metadata } from "next";
import { ComingSoon } from "../../_components/ComingSoon";

export const metadata: Metadata = { title: "콘텐츠 성과 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="콘텐츠 성과"
      status="지금 있는 데이터로 만들 수 있어요."
      items={["많이 저장하고 좋아요 받은 게시물", "인기 장소와 지역 순위", "게시물을 많이 올린 회원"]}
    />
  );
}
