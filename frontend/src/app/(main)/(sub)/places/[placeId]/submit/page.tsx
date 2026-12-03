import { notFound } from "next/navigation";
import { isUuid } from "@/shared/lib/uuid";
import { PlaceSubmissionScreen } from "./PlaceSubmissionScreen";

export default async function SubmitPlacePage({ params }: PageProps<"/places/[placeId]/submit">) {
  const { placeId } = await params;
  if (!isUuid(placeId)) notFound();
  return <PlaceSubmissionScreen key={placeId} placeId={placeId.toLowerCase()} />;
}
