import type { Metadata } from "next";
import { ButtonLink } from "@/shared/ui/Button";
import { EmptyState } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { routes } from "@/shared/config/routes";

export const metadata: Metadata = { title: "결제 준비 중" };

export default function CheckoutPage() {
  return (
    <Screen>
      <TopBar title="결제" backHref={routes.collections()} />
      <EmptyState title="구매 기능 준비 중" description="지금은 컬렉션을 구매할 수 없어요.">
        <ButtonLink href={routes.collections()}>컬렉션으로 돌아가기</ButtonLink>
      </EmptyState>
    </Screen>
  );
}
