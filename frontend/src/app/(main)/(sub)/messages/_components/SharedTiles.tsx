"use client";

import { MapPin } from "lucide-react";
import Link from "next/link";
import type { Message } from "@/entities/conversation";
import { routes } from "@/shared/config/routes";
import { Photo } from "@/shared/ui/display";

/** 공유한 사진 · 장소 네모 (3칸 격자). 대화방 메뉴의 미리보기와 모아 보기 화면이 함께 씁니다 */
export function SharedTiles({ messages, onNavigate }: { messages: Message[]; onNavigate?: () => void }) {
  return (
    <ul className="grid grid-cols-3 gap-1">
      {messages.map((m) => (
        <li key={m.id}>
          <SharedTile message={m} onNavigate={onNavigate} />
        </li>
      ))}
    </ul>
  );
}

const tile = "relative block aspect-square overflow-hidden rounded-[6px] bg-fill active:opacity-80";

function SharedTile({ message, onNavigate }: { message: Message; onNavigate?: () => void }) {
  const a = message.attachment;
  if (a?.type === "IMAGE") {
    // 채팅 사진은 대화방 사진 주소(참여자만 열림)를 새 창으로 엽니다 (말풍선과 같음)
    return (
      <a href={a.url} target="_blank" rel="noreferrer" className={tile} aria-label="공유한 사진 크게 보기">
        <Photo src={a.url} alt="" sizes="160px" />
      </a>
    );
  }
  if (a?.type === "PLACE" && a.place) {
    const place = a.place;
    return (
      <Link href={routes.place(place.id)} onClick={onNavigate} className={tile} aria-label={`${place.name} 장소 보기`}>
        {place.imageUrl ? (
          <>
            <Photo src={place.imageUrl} alt="" sizes="160px" />
            <span className="absolute inset-x-0 bottom-0 truncate bg-gradient-to-t from-black/60 to-transparent px-1.5 pt-4 pb-1 text-[11px] font-bold text-white">
              {place.name}
            </span>
          </>
        ) : (
          <span className="flex size-full flex-col items-center justify-center gap-1 px-1.5 text-center">
            <MapPin size={18} className="text-ink-faint" />
            <span className="line-clamp-2 text-[11px] font-bold text-ink">{place.name}</span>
          </span>
        )}
      </Link>
    );
  }
  return null;
}
