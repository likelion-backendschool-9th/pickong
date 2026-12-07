import { notFound } from "next/navigation";
import { isUuid } from "@/shared/lib/uuid";
import { PlaceSubmissionScreen } from "./PlaceSubmissionScreen";

export default async function SubmitPlacePage({ params, searchParams }: PageProps<"/places/[placeId]/submit">) {
  const { placeId } = await params;
  if (!isUuid(placeId)) notFound();
  // 장소 상세에서 들어왔으면 제보 뒤 상세로 돌아갑니다 (#524)
  const { from } = await searchParams;
  return <PlaceSubmissionScreen key={placeId} placeId={placeId.toLowerCase()} fromPlace={from === "place"} />;
}
