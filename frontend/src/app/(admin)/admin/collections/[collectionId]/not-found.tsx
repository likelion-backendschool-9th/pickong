import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { EmptyState } from "@/shared/ui/display";

export default function NotFound() {
  return (
    <div className="p-8">
      <EmptyState title="컬렉션을 찾을 수 없어요" />
      <Link href={routes.adminCollections()} className="text-sm font-bold text-primary-deep hover:underline">
        컬렉션 목록으로
      </Link>
    </div>
  );
}
