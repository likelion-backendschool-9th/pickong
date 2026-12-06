import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";
import { routes } from "@/shared/config/routes";
import { ContentsScreen } from "./ContentsScreen";

export const metadata: Metadata = { title: "게시물 관리 · 관리자" };

export const instant = false;

export default async function Page({ searchParams }: PageProps<"/admin/contents">) {
  // 게시물과 컬렉션이 한 화면의 탭이던 때의 주소는 컬렉션 화면으로 보냄
  if ((await searchParams).type === "COLLECTION") redirect(routes.adminCollections());
  return <Suspense fallback={<p className="p-5">게시물 목록을 불러오는 중이에요.</p>}><ContentsScreen /></Suspense>;
}
