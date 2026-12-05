import { routes } from "@/shared/config/routes";
import { ButtonLink } from "@/shared/ui/Button";
import { EmptyState } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";

export default function SubmissionNotFound() {
  return (
    <Screen>
      <TopBar title="장소 제보" backHref={routes.map("list")} />
      <EmptyState title="장소를 찾을 수 없어요" description="내 지도에서 제보할 장소를 다시 선택해 주세요.">
        <ButtonLink variant="secondary" size="md" href={routes.map("list")}>내 지도로 가기</ButtonLink>
      </EmptyState>
    </Screen>
  );
}
