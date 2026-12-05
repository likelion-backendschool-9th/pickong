import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { SplashPreview } from "./SplashPreview";

export const metadata: Metadata = { title: "스플래시 미리보기", robots: { index: false } };

/**
 * 개발 전용: 스플래시를 반복 재생 · 느리게 보기 · 원하는 시점에 멈춰 보기(?t=800).
 * 운영 빌드에서는 없는 주소(404)입니다. 실제 진입 흐름은 아무 화면 주소에 ?splash를 붙여 확인합니다.
 * 시점(?t=)을 주소에서 읽으므로 Suspense 안에서 그립니다.
 */
export default function SplashPreviewPage() {
  if (process.env.NODE_ENV === "production") notFound();
  return (
    <Suspense>
      <SplashPreview />
    </Suspense>
  );
}
