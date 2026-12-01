import type { Metadata } from "next";
import { MapSettingsScreen } from "./MapSettingsScreen";

export const metadata: Metadata = { title: "지도 공개 범위" };

export default function MapSettingsPage() {
  return <MapSettingsScreen />;
}
