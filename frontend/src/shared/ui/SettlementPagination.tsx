import { Button } from "@/shared/ui/Button";

export function SettlementPagination({ page, hasNext, onChange, label }: {
  page: number;
  hasNext: boolean;
  onChange: (page: number) => void;
  label: string;
}) {
  if (page === 0 && !hasNext) return null;
  return (
    <nav aria-label={label} className="flex items-center justify-center gap-3 p-3 text-sm">
      <Button size="sm" variant="outline" disabled={page === 0} onClick={() => onChange(page - 1)}>이전</Button>
      <span>{page + 1}페이지</span>
      <Button size="sm" variant="outline" disabled={!hasNext} onClick={() => onChange(page + 1)}>다음</Button>
    </nav>
  );
}
