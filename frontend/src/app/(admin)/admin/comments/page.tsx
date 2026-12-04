import type { Metadata } from "next";
import { ComingSoon } from "../_components/ComingSoon";

export const metadata: Metadata = { title: "댓글 관리 · 관리자" };

export const instant = false;

export default function Page() {
  return (
    <ComingSoon
      title="댓글 관리"
      status="지금 있는 데이터로 만들 수 있어요."
      items={["댓글 검색 (내용, 작성자)", "신고된 댓글과 숨김 댓글 필터", "숨김과 해제"]}
    />
  );
}
