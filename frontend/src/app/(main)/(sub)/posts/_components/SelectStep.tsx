"use client";

import { ChevronLeft, ChevronRight, ImagePlus, Move } from "lucide-react";
import { useRef, useState } from "react";
import { readImage } from "@/entities/media";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import type { CropView } from "@/shared/lib/crop";
import { cropImage } from "@/shared/lib/image";
import { Button } from "@/shared/ui/Button";
import { Notice, Photo } from "@/shared/ui/display";
import { ImageCropper } from "@/shared/ui/ImageCropper";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { applyCrops, isCroppable, MAX_PHOTOS, newKey, POST_PHOTO_ASPECT, sourceUrlOf, viewOf, type DraftPhoto } from "../_lib/draft";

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
 * 사진 없이 텍스트 · 글만 올려도 되므로 [사진 없이 넘어가기]가 있음
 * 위쪽 미리보기는 정사각형 틀: 사진을 끌어 보일 위치를 고르고(두 손가락 · 휠로 확대), [다음]을 누르면 그대로 1:1로 잘라 넘김
 */
export function SelectStep({
  initial,
  onBack,
  onChange,
  onNext,
}: {
  initial: DraftPhoto[];
  onBack: () => void;
  /** 고른 사진이 바뀔 때마다 (나갈 때 "그만둘까요?" 판단용, #335) */
  onChange?: (photos: DraftPhoto[]) => void;
  onNext: (photos: DraftPhoto[]) => void;
}) {
  const [photos, setPhotosState] = useState<DraftPhoto[]>(initial);
  const setPhotos = (next: DraftPhoto[]) => {
    setPhotosState(next);
    onChange?.(next);
  };
  // 위쪽 미리보기에서 보고 있는 사진 번호. 고른 사진이 바뀌면 범위 안으로 맞춤
  const [preview, setPreview] = useState(Math.max(0, initial.length - 1));
  const shown = Math.min(preview, Math.max(0, photos.length - 1));
  const fileRef = useRef<HTMLInputElement>(null);
  // 사진마다 고른 위치 (key → 영역). [다음]에서 이 위치로 자름
  const [views, setViews] = useState<ReadonlyMap<string, CropView>>(() => new Map());
  const [cropping, setCropping] = useState(false);
  const [cropError, setCropError] = useState<unknown>(null);
  // 갤러리 칸과 고른 사진은 원본 주소로 맞춤 (자른 사진은 미리보기 주소가 바뀜)
  const orderOf = (url: string) => photos.findIndex((p) => sourceUrlOf(p) === url);
  const full = photos.length >= MAX_PHOTOS;

  const toggle = (url: string) => {
    const i = orderOf(url);
    if (i >= 0) {
      setPhotos(photos.filter((_, k) => k !== i));
      // 보던 사진보다 앞 사진을 빼면 같은 사진을 계속 보도록 한 칸 당김
      if (i < shown) setPreview(shown - 1);
    } else if (!full) {
      setPhotos([...photos, { key: newKey("photo"), url }]);
      // 새로 고른 사진을 바로 보여 줌
      setPreview(photos.length);
    }
  };
  const addFiles = (files: FileList | null) => {
    if (!files) return;
    const added = [...files].slice(0, MAX_PHOTOS - photos.length).map((file) => ({
      key: newKey("photo"),
      url: URL.createObjectURL(file),
      file,
    }));
    setPhotos([...photos, ...added]);
    if (added.length) setPreview(photos.length + added.length - 1);
  };

  const deviceOnly = photos.map(sourceUrlOf).filter((url) => !SAMPLE_GALLERY.includes(url));
  const gallery = [...deviceOnly, ...SAMPLE_GALLERY];

  const next = async () => {
    setCropError(null);
    setCropping(true);
    try {
      const cropped = await applyCrops(photos, views, {
        crop: async (source, view) => cropImage(source.file ?? (await readImage(source.url)), view, POST_PHOTO_ASPECT),
        toUrl: (file) => URL.createObjectURL(file),
      });
      onNext(cropped);
    } catch (error) {
      setCropError(error);
    } finally {
      setCropping(false);
    }
  };

  const current = photos[shown];

  return (
    <Screen>
      <TopBar title="사진 선택" onBack={onBack} />
      {/* 고른 사진 미리보기: 정사각형 틀에서 위치를 맞춤. 이전 · 다음 버튼과 번호(2 / 3)로 넘겨 봄 */}
      {current ? (
        <div className="relative w-full">
          {isCroppable(current) ? (
            <ImageCropper
              key={current.key}
              src={sourceUrlOf(current)}
              view={viewOf(current, views)}
              onViewChange={(view) => setViews(new Map(views).set(current.key, view))}
              aspect={POST_PHOTO_ASPECT}
              className="w-full"
            />
          ) : (
            // 이미 올린 사진(수정의 원래 사진)은 올린 그대로 씀
            <div className="relative aspect-square w-full bg-fill">
              <Photo src={current.url} alt={`고른 사진 ${shown + 1}`} priority />
            </div>
          )}
          {photos.length > 1 && (
            <span className="pointer-events-none absolute top-3 right-3 rounded-full bg-black/45 px-2.5 py-1 text-[12px] font-medium text-white tabular-nums">
              {shown + 1} / {photos.length}
            </span>
          )}
          <span className="pointer-events-none absolute bottom-2.5 left-1/2 inline-flex -translate-x-1/2 items-center gap-1 rounded-full bg-black/45 px-2.5 py-1 text-[12px] font-medium text-white">
            {isCroppable(current) ? (
              <>
                <Move size={13} aria-hidden /> 끌어서 위치 맞추기
              </>
            ) : (
              "올린 사진은 위치를 바꿀 수 없어요"
            )}
          </span>
          {shown > 0 && (
            <button
              type="button"
              aria-label="이전 사진"
              onClick={() => setPreview(shown - 1)}
              className="absolute top-1/2 left-2 flex size-8 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-ink"
            >
              <ChevronLeft size={18} />
            </button>
          )}
          {shown < photos.length - 1 && (
            <button
              type="button"
              aria-label="다음 사진"
              onClick={() => setPreview(shown + 1)}
              className="absolute top-1/2 right-2 flex size-8 -translate-y-1/2 items-center justify-center rounded-full bg-white/85 text-ink"
            >
              <ChevronRight size={18} />
            </button>
          )}
        </div>
      ) : (
        <div className="relative aspect-square w-full bg-fill">
          <div className="flex h-full items-center justify-center px-8 text-center text-[13px] text-ink-sub">
            게시물에 넣을 사진을 골라 주세요.
            <br />
            사진마다 장소와 한마디를 따로 붙일 수 있어요.
          </div>
        </div>
      )}
      <div className="flex items-center justify-between px-4 py-3">
        <span className="text-[14px] font-bold">최근 항목</span>
        <span className="text-[12px] text-ink-sub">
          {photos.length}/{MAX_PHOTOS}장
        </span>
      </div>
      <div className="grid grid-cols-3 gap-0.5">
        <button
          type="button"
          data-guide="pick-photo"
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
        {cropError != null && (
          <Notice tone="danger" className="mb-2">
            {errorMessage(cropError)}
          </Notice>
        )}
        <Button block onClick={next} loading={cropping}>
          {photos.length ? `다음 (사진 ${photos.length}장)` : "사진 없이 넘어가기"}
        </Button>
      </BottomCta>
    </Screen>
  );
}
