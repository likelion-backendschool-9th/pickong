import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { PlaceDetailScreen } from "./PlaceDetailScreen";
import { PublicPlaceDetailScreen } from "./PublicPlaceDetailScreen";

export default function PlacePage({ params, searchParams }: PageProps<"/places/[placeId]">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {Promise.all([params, searchParams]).then(([{ placeId }, query]) => (
        process.env.BACKEND_URL && process.env.MEMBER_MAP_BACKEND === "1" && query._map === "member"
          ? <PublicPlaceDetailScreen id={placeId} />
          : <PlaceDetailScreen id={placeId} />
      ))}
    </Suspense>
  );
}
