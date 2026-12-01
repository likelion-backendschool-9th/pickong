import type { Metadata } from "next";
import { BlockedUsersScreen } from "./BlockedUsersScreen";

export const metadata: Metadata = { title: "차단한 계정" };

export default function BlockedUsersPage() {
  return <BlockedUsersScreen />;
}
