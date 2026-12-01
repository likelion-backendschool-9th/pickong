"use client";

import { ImagePlus, Trash2 } from "lucide-react";
import { useRef, type ChangeEvent } from "react";
import { displayPhoto, type SavedPlace } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { Badge, Notice, Photo } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { useChangeSavedPlacePhoto, useRemoveSavedPlacePhoto } from "./useSavedPlacePhoto";

const ACCEPT = "image/jpeg,image/png,image/webp";

/**
 * 저장한 장소 한 곳의 내 사진 올리기 · 바꾸기 · 삭제 (#301). 지금은 장소당 1장입니다.
 * 장소 기본 사진이 있어도 내 사진을 따로 둘 수 있고, 내 사진이 있으면 그 사진을 보여 줍니다.
 */
export function SavedPlacePhotoEditor({ saved }: { saved: Pick<SavedPlace, "id" | "photo" | "place"> }) {
  const change = useChangeSavedPlacePhoto();
  const remove = useRemoveSavedPlacePhoto();
  const toast = useToast();
  const fileRef = useRef<HTMLInputElement>(null);
  const shown = displayPhoto(saved);
  const busy = change.isPending || remove.isPending;

  const pick = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    const replacing = !!saved.photo;
    change.mutate({ saved, file }, { onSuccess: () => toast({ message: replacing ? "사진을 바꿨어요" : "사진을 올렸어요" }) });
  };

  const removeMine = () => {
    if (!saved.photo) return;
    remove.mutate({ savedPlaceId: saved.id, photoId: saved.photo.id }, { onSuccess: () => toast({ message: "내 사진을 삭제했어요" }) });
  };

  return (
    <div>
      <div className="relative aspect-[4/3] w-full overflow-hidden rounded-card bg-fill">
        {shown ? (
          <Photo src={shown.url} alt={`${saved.place.name} 사진`} sizes="(max-width: 480px) 100vw, 480px" />
        ) : (
          <div className="flex h-full items-center justify-center text-[13px] text-ink-faint">아직 사진이 없어요</div>
        )}
        {shown && (
          <Badge tone="neutral" className="absolute top-2 left-2">
            {shown.source === "mine" ? "내 사진" : "기본 사진"}
          </Badge>
        )}
      </div>
      <p className="mt-2 text-[12px] text-ink-faint">
        {saved.photo ? "사진은 한 장만 둘 수 있어요. 바꾸면 기존 사진은 지워져요." : "기본 사진 대신 내가 찍은 사진을 보여 줄 수 있어요."}
      </p>

      <input ref={fileRef} type="file" accept={ACCEPT} className="hidden" onChange={pick} aria-label="사진 고르기" />
      <div className={saved.photo ? "mt-3 grid grid-cols-2 gap-2" : "mt-3"}>
        <Button block variant="secondary" icon={<ImagePlus size={16} />} loading={change.isPending} disabled={busy} onClick={() => fileRef.current?.click()}>
          {saved.photo ? "사진 바꾸기" : "사진 올리기"}
        </Button>
        {saved.photo && (
          <Button block variant="danger" icon={<Trash2 size={16} />} loading={remove.isPending} disabled={busy} onClick={removeMine}>
            내 사진 삭제
          </Button>
        )}
      </div>

      {change.isError && <Notice tone="danger" className="mt-3">{errorMessage(change.error)}</Notice>}
      {remove.isError && <Notice tone="danger" className="mt-3">{errorMessage(remove.error)}</Notice>}
    </div>
  );
}
