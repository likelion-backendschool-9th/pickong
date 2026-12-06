import { Avatar } from "@/shared/ui/display";

export type CreatorRef = { id: string; nickname: string; profileImageUrl: string | null };

/** 누르면 판매 집계를 여는 크리에이터 이름 */
export function CreatorButton({ creator, onOpen }: { creator: CreatorRef | null; onOpen: (creator: CreatorRef) => void }) {
  if (!creator) return <span className="text-ink-faint">알 수 없음</span>;
  return (
    <button type="button" aria-label={`${creator.nickname} 판매 집계 보기`} onClick={() => onOpen(creator)}
      className="flex items-center gap-2.5 text-left hover:text-primary-deep">
      <Avatar src={creator.profileImageUrl} name={creator.nickname} size={28} />
      <span className="font-bold whitespace-nowrap underline-offset-2 hover:underline">{creator.nickname}</span>
    </button>
  );
}
