import Link from "next/link";
import { routes } from "@/shared/config/routes";
import { EmptyState } from "@/shared/ui/display";

export default function NotFound() {
  return (
    <div className="p-8">
      <EmptyState title="게시물을 찾을 수 없어요" />
      <Link href={routes.adminContents()} className="text-sm font-bold text-primary-deep hover:underline">
        게시물 목록으로
      </Link>
    </div>
  );
}
