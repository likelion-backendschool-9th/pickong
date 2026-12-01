"use client";

import { ImagePlus, MapPin, MapPinned, Plus, StickyNote } from "lucide-react";
import { useRef, useState } from "react";
import type { Place } from "@/entities/place";
import { CustomPlaceFlow } from "@/features/create-custom-place";
import { PlaceSearchPanel } from "@/features/place-search";
import { cn } from "@/shared/lib/cn";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Photo } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { newPhotoKey, type DraftPhoto, type DraftStop } from "../_lib/draft";

/** 기기 갤러리 대신 보여주는 예시 사진. 실제 앱에서는 기기 사진 선택으로 대체됩니다. */
const SAMPLE_GALLERY = [
  "/images/photos/cafe.jpg",
  "/images/photos/shop-people.jpg",
  "/images/photos/shop.jpg",
  "/images/photos/park.jpg",
  "/images/photos/street.jpg",
];

/** 저장한 뒤 갈 곳: 다음 장소 사진 고르기 · 본문 쓰기 · 장소 목록(고치기였을 때) */
export type AfterSave = "next" | "write" | "list";

/**
 * 장소 하나 넣기 · 고치기 (#308)
 *   사진 선택 화면에서 [다음 · 장소 연결]을 누르면 아래에서 장소 연결 시트가 올라옴
 *   시트: 장소 검색(지도에서 직접 지정 · 장소 없이 사진만) → 고르면 같은 시트에서 [장소 추가하기] · [다음 · 본문 쓰기]
 * 사진은 게시물 전체에서 10장까지라 다른 장소에 쓴 만큼 덜 고를 수 있고, 다른 장소에 쓴 사진은 목록에서 뺌
 * 사진 없이 장소만, 장소 없이 사진만도 됨. 둘 다 없으면 저장할 수 없음
 */
export function StopEditor({
  initial,
  order,
  editing,
  canAddMore,
  photosLeft,
  usedUrls,
  recent,
  backHref,
  saved,
  onJump,
  onSave,
  onCancel,
  onTextOnly,
}: {
  initial: DraftStop;
  /** 몇 번째 장소인지 (1부터) */
  order: number;
  /** 이미 넣은 장소를 고치는 중 (저장하면 장소 목록으로) */
  editing: boolean;
  /** 이 장소를 넣고도 더 넣을 수 있는지 (장소 10곳) */
  canAddMore: boolean;
  /** 이 장소에서 고를 수 있는 사진 수 */
  photosLeft: number;
  /** 다른 장소에 이미 쓴 사진 주소 */
  usedUrls: Set<string>;
  recent: { place: Place; note: string }[];
  /** 첫 장소를 넣기 전에 사진 선택에서 뒤로 가면 갈 곳 (그 뒤에는 onCancel) */
  backHref?: string;
  /** 이미 넣은 장소 (위쪽 장소 줄) */
  saved: DraftStop[];
  /** 장소 줄에서 다른 장소를 누름: 지금 장소(사진 · 장소가 있으면 저장)와 누른 장소 key */
  /** 장소 줄에서 다른 장소로: 지금 장소, 누른 장소 key, 지금 장소를 뺄지 (넣은 장소를 비운 채 이동할 때) */
  onJump: (current: DraftStop, targetKey: string, removeCurrent: boolean) => void;
  onSave: (stop: DraftStop, then: AfterSave) => void;
  onCancel: () => void;
  /** 사진도 장소도 없이 글만 쓰기 (첫 장소를 넣기 전에만) */
  onTextOnly?: () => void;
}) {
  const [photos, setPhotos] = useState<DraftPhoto[]>(initial.photos);
  const [place, setPlace] = useState<Place | null>(initial.place);
  // 장소 연결 시트: search(장소 고르기) · confirm(고른 장소 확인 + 다음 버튼) · custom(지도에서 직접 지정)
  const [sheet, setSheet] = useState<"search" | "confirm" | "custom" | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const orderOf = (url: string) => photos.findIndex((p) => p.url === url);
  const full = photos.length >= photosLeft;
  const empty = !place && photos.length === 0;

  const toggle = (url: string) => {
    const i = orderOf(url);
    if (i >= 0) setPhotos(photos.filter((_, k) => k !== i));
    else if (!full) setPhotos([...photos, { key: newPhotoKey(), url }]);
  };
  const addFiles = (files: FileList | null) => {
    if (!files) return;
    const added = [...files].slice(0, Math.max(0, photosLeft - photos.length)).map((f) => ({
      key: newPhotoKey(),
      url: URL.createObjectURL(f),
      file: f,
    }));
    setPhotos([...photos, ...added]);
  };
  // 장소를 고르거나(장소 없이 사진만이면 null) 시트를 확인 화면으로 바꿈
  const choose = (picked: Place | null) => {
    setPlace(picked);
    setSheet("confirm");
  };
  // 시트 열기: 이미 장소가 있으면(고치기) 확인 화면부터
  const openLink = () => setSheet(place ? "confirm" : "search");
  const save = (then: AfterSave) => onSave({ ...initial, place, photos }, then);

  // 위쪽 장소 줄: 넣은 장소 + (새 장소면) 지금 장소. 누르면 그 장소로 바로 감 (뒤로 여러 번 가지 않게)
  const isNew = !saved.some((s) => s.key === initial.key);
  // 넣은 장소에서 사진 · 장소를 다 뺀 채 다른 장소로 가려 하면 먼저 물어봄 (말없이 예전 내용으로 되돌리지 않게)
  const [emptyJump, setEmptyJump] = useState<string | null>(null);
  const jump = (targetKey: string) => {
    if (!isNew && empty) setEmptyJump(targetKey);
    else onJump({ ...initial, place, photos }, targetKey, false);
  };
  const tabs = saved.length > 0 && (
    <nav aria-label="넣은 장소" className="scrollbar-none flex gap-1.5 overflow-x-auto px-4 pt-1 pb-2">
      {[...saved, ...(isNew ? [initial] : [])].map((s, i) => {
        const current = s.key === initial.key;
        const thumb = current ? photos[0] : s.photos[0];
        const name = (current ? place : s.place)?.name ?? (current ? "지금 장소" : "장소 없음");
        return (
          <button
            key={s.key}
            type="button"
            aria-current={current ? "step" : undefined}
            onClick={() => !current && jump(s.key)}
            className={cn(
              "flex h-10 max-w-36 shrink-0 items-center gap-1.5 rounded-full border pr-3 pl-1 text-[12px] font-bold",
              current ? "border-primary-deep bg-soft text-primary-deep" : "border-line text-ink-sub",
            )}
          >
            <span className="relative flex size-8 shrink-0 items-center justify-center overflow-hidden rounded-full bg-fill">
              {thumb ? <Photo src={thumb.url} alt="" sizes="32px" /> : <StickyNote size={14} className="text-warning" />}
            </span>
            <span className="truncate">
              {i + 1}. {name}
            </span>
          </button>
        );
      })}
    </nav>
  );

  // ── 1. 사진 선택 ──
  const deviceOnly = photos.filter((p) => !SAMPLE_GALLERY.includes(p.url));
  const gallery = [...deviceOnly.map((p) => p.url), ...SAMPLE_GALLERY.filter((url) => !usedUrls.has(url))];
  const preview = photos.at(-1)?.url ?? null;

  return (
    <Screen>
      <TopBar
        title={order === 1 ? "사진 선택" : `${order}번째 장소 사진`}
        backHref={backHref}
        onBack={backHref ? undefined : onCancel}
      />
      {tabs}
      <div className="relative aspect-[13/10] w-full bg-fill">
        {preview ? (
          <Photo src={preview} alt="선택한 사진 미리보기" priority />
        ) : (
          <div className="flex h-full items-center justify-center px-8 text-center text-[13px] text-ink-sub">
            {order === 1 ? "한 장소에서 찍은 사진을 골라 주세요." : `${order}번째 장소에서 찍은 사진을 골라 주세요.`}
            <br />
            다른 장소 사진은 다음에 따로 골라요.
          </div>
        )}
      </div>
      <div className="flex items-center justify-between px-4 py-3">
        <span className="text-[14px] font-bold">최근 항목</span>
        <span className="text-[12px] text-ink-sub">
          {photos.length}장 선택 · {Math.max(0, photosLeft - photos.length)}장 더 고를 수 있어요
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
      <p className="px-4 pt-3 text-[12px] text-ink-faint">사진은 모든 장소 합쳐 10장까지 올릴 수 있어요.</p>

      <BottomCta>
        <Button block onClick={openLink}>
          {photos.length ? `다음 · 장소 연결 (사진 ${photos.length}장)` : "사진 없이 장소만 넣기"}
        </Button>
        {onTextOnly && photos.length === 0 && (
          <button type="button" onClick={onTextOnly} className="mt-2 h-10 w-full text-[14px] font-bold text-ink-sub">
            사진 · 장소 없이 글만 쓰기 →
          </button>
        )}
      </BottomCta>
      {/* 장소 연결 시트 */}
      <BottomSheet
        open={sheet === "search" || sheet === "confirm"}
        onClose={() => setSheet(null)}
        title={`${order}번째 장소 연결${photos.length ? ` · 사진 ${photos.length}장` : ""}`}
        className={sheet === "search" ? "h-[85dvh]" : undefined}
      >
        {sheet === "search" && (
          <PlaceSearchPanel
            autoFocus
            recent={recent}
            onSelect={choose}
            footer={
              <div className="flex flex-col">
                <button type="button" onClick={() => setSheet("custom")} className="flex h-11 items-center gap-2 text-[14px] font-bold text-primary-deep">
                  <MapPinned size={17} /> 지도에서 직접 지정 →
                </button>
                {photos.length > 0 && (
                  <button type="button" onClick={() => choose(null)} className="flex h-11 items-center text-[14px] font-bold text-ink-sub">
                    장소 없이 사진만 넣기 →
                  </button>
                )}
              </div>
            }
          />
        )}
        {sheet === "confirm" && (
          <div className="space-y-4 px-5 pb-2">
            {photos.length > 0 && (
              <div className="scrollbar-none flex gap-1.5 overflow-x-auto">
                {photos.map((p, i) => (
                  <div key={p.key} className="relative size-14 shrink-0 overflow-hidden rounded-lg bg-fill">
                    <Photo src={p.url} alt={`사진 ${i + 1}`} sizes="56px" />
                  </div>
                ))}
              </div>
            )}
            <div className="flex items-center gap-2 rounded-card bg-soft px-4 py-3">
              <MapPin size={18} className="shrink-0 text-primary-deep" />
              <div className="min-w-0 flex-1">
                <div className="truncate text-[14px] font-bold">{place?.name ?? "장소 없이 사진만"}</div>
                {place?.region && <div className="text-[12px] text-ink-sub">{place.region}</div>}
              </div>
              <button type="button" onClick={() => setSheet("search")} className="h-9 px-2 text-[13px] font-bold text-primary-deep">
                변경
              </button>
            </div>
            {photos.length === 0 && (
              <p className="flex items-center gap-1.5 text-[12px] text-ink-faint">
                <StickyNote size={14} className="text-warning" /> 사진 없는 장소는 피드에서 본문이 메모지 모양으로 보여요.
              </p>
            )}
            {editing ? (
              <Button block disabled={empty} onClick={() => save("list")}>
                저장
              </Button>
            ) : (
              <div className="flex flex-col gap-2">
                <Button variant="outline" block icon={<Plus size={16} />} disabled={empty || !canAddMore} onClick={() => save("next")}>
                  장소 추가하기
                </Button>
                <Button block disabled={empty} onClick={() => save("write")}>
                  다음 · 본문 쓰기
                </Button>
              </div>
            )}
          </div>
        )}
      </BottomSheet>
      <BottomSheet open={sheet === "custom"} onClose={() => setSheet("search")} title="지도에서 직접 지정" className="h-[92dvh]">
        {sheet === "custom" && <CustomPlaceFlow hideDetails onCreated={choose} submitLabel="이 장소로" />}
      </BottomSheet>
      <BottomSheet
        open={emptyJump !== null}
        onClose={() => setEmptyJump(null)}
        title="이 장소를 뺄까요?"
        description="사진과 장소를 모두 뺐어요. 빼고 이동하거나, 돌아가서 다시 골라 주세요."
        footer={
          <div className="flex flex-col gap-2">
            <Button
              variant="danger"
              block
              onClick={() => {
                const target = emptyJump;
                setEmptyJump(null);
                if (target) onJump({ ...initial, place, photos }, target, true);
              }}
            >
              장소 빼고 이동
            </Button>
            <Button variant="outline" block onClick={() => setEmptyJump(null)}>
              돌아가기
            </Button>
          </div>
        }
      >
        {null}
      </BottomSheet>
    </Screen>
  );
}
