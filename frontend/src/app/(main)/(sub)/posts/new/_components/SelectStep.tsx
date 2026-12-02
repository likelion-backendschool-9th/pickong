"use client";

import { ImagePlus } from "lucide-react";
import { useRef, useState } from "react";
import { cn } from "@/shared/lib/cn";
import { Button } from "@/shared/ui/Button";
import { Photo } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { MAX_PHOTOS, newKey, type DraftPhoto } from "../_lib/draft";

/** 기기 갤러리 대신 보여주는 예시 사진. 실제 앱에서는 기기 사진 선택으로 대체됩니다. */
const SAMPLE_GALLERY = [
  "/images/photos/cafe.jpg",
  "/images/photos/shop-people.jpg",
  "/images/photos/shop.jpg",
  "/images/photos/park.jpg",
  "/images/photos/street.jpg",
];

/**
 * 사진 선택 (#308): 게시물에 넣을 사진을 고른 순서대로 (최대 10장)
 * 처음 들어올 때와 항목 편집에서 [사진 추가]로 다시 들어올 때 같이 씀. 다시 들어오면 이미 고른 사진이 선택된 채로 보임
 * 사진 없이 포스트잇 · 글만 올려도 되므로 [사진 없이 넘어가기]가 있음
 */
export function SelectStep({
  initial,
  backHref,
  onBack,
  onNext,
}: {
  initial: DraftPhoto[];
  /** 처음 들어왔을 때 뒤로 가면 갈 곳 (항목 편집에서 왔으면 onBack) */
  backHref?: string;
  onBack?: () => void;
  onNext: (photos: DraftPhoto[]) => void;
}) {
  const [photos, setPhotos] = useState<DraftPhoto[]>(initial);
  const fileRef = useRef<HTMLInputElement>(null);
  const orderOf = (url: string) => photos.findIndex((p) => p.url === url);
  const full = photos.length >= MAX_PHOTOS;

  const toggle = (url: string) => {
    const i = orderOf(url);
    if (i >= 0) setPhotos(photos.filter((_, k) => k !== i));
    else if (!full) setPhotos([...photos, { key: newKey("photo"), url }]);
  };
  const addFiles = (files: FileList | null) => {
    if (!files) return;
    const added = [...files].slice(0, MAX_PHOTOS - photos.length).map((file) => ({
      key: newKey("photo"),
      url: URL.createObjectURL(file),
      file,
    }));
    setPhotos([...photos, ...added]);
  };

  const deviceOnly = photos.filter((p) => !SAMPLE_GALLERY.includes(p.url));
  const gallery = [...deviceOnly.map((p) => p.url), ...SAMPLE_GALLERY];
  const preview = photos.at(-1)?.url ?? null;

  return (
    <Screen>
      <TopBar title="사진 선택" backHref={backHref} onBack={backHref ? undefined : onBack} />
      <div className="relative aspect-[13/10] w-full bg-fill">
        {preview ? (
          <Photo src={preview} alt="선택한 사진 미리보기" priority />
        ) : (
          <div className="flex h-full items-center justify-center px-8 text-center text-[13px] text-ink-sub">
            게시물에 넣을 사진을 골라 주세요.
            <br />
            사진마다 장소와 사진 본문을 따로 붙일 수 있어요.
          </div>
        )}
      </div>
      <div className="flex items-center justify-between px-4 py-3">
        <span className="text-[14px] font-bold">최근 항목</span>
        <span className="text-[12px] text-ink-sub">
          {photos.length}/{MAX_PHOTOS}장
        </span>
      </div>
      <div className="grid grid-cols-3 gap-0.5">
        <button
          type="button"
          onClick={() => fileRef.current?.click()}
          disabled={full}
          className="flex aspect-square flex-col items-center justify-center gap-1 bg-soft text-[12px] font-bold text-primary-deep disabled:opacity-50"
        >
          <ImagePlus size={22} /> 기기에서 선택
        </button>
        <input ref={fileRef} type="file" accept="image/*" multiple className="hidden" onChange={(e) => addFiles(e.target.files)} />
        {gallery.map((url) => {
          const n = orderOf(url);
          return (
            <button
              key={url}
              type="button"
              onClick={() => toggle(url)}
              aria-pressed={n >= 0}
              aria-label={n >= 0 ? `선택됨 ${n + 1}번` : "사진 선택"}
              disabled={n < 0 && full}
              className="relative aspect-square bg-fill disabled:opacity-50"
            >
              <Photo src={url} alt="" sizes="160px" />
              <span
                className={cn(
                  "absolute top-1.5 right-1.5 flex size-6 items-center justify-center rounded-full border-2 text-[12px] font-bold",
                  n >= 0 ? "border-white bg-primary text-on-primary" : "border-white/90 bg-black/20",
                )}
              >
                {n >= 0 ? n + 1 : ""}
              </span>
              {n >= 0 && <span className="absolute inset-0 ring-2 ring-primary ring-inset" />}
            </button>
          );
        })}
      </div>

      <BottomCta>
        <Button block onClick={() => onNext(photos)}>
          {photos.length ? `다음 (사진 ${photos.length}장)` : "사진 없이 넘어가기"}
        </Button>
      </BottomCta>
    </Screen>
  );
}
