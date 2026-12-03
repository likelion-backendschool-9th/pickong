import { Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { routes } from "@/shared/config/routes";

export default function LoadingSubmission() {
  return (
    <Screen>
      <TopBar title="장소 제보" backHref={routes.map("list")} />
      <div role="status" aria-label="장소 정보를 불러오는 중" className="space-y-4 px-5 py-5">
        <Skeleton className="h-20" />
        <Skeleton className="h-48" />
        <Skeleton className="h-24" />
      </div>
    </Screen>
  );
}
