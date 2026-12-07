import type { Metadata } from "next";
import { LocationSettingsScreen } from "./LocationSettingsScreen";

export const metadata: Metadata = { title: "위치 권한" };

export default function LocationSettingsPage() {
  return <LocationSettingsScreen />;
}
