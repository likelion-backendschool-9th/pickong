import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { EmptyState } from "@/shared/ui/display";

export default function NotFound() {
  return (
    <EmptyState title="관리자 계정을 찾을 수 없어요" description="주소를 확인해 주세요.">
      <Link href={routes.adminAccounts()} className="text-[13px] font-bold underline">관리자 계정으로</Link>
    </EmptyState>
  );
}
