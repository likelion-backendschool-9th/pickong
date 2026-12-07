import type { Metadata } from "next";
import { DefaultVisibilityScreen } from "./DefaultVisibilityScreen";

export const metadata: Metadata = { title: "기본 공개 범위" };

export default function DefaultVisibilityPage() {
  return <DefaultVisibilityScreen />;
}
