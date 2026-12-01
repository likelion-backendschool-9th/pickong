"use client";

import { StickyNote } from "lucide-react";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { visibilityLabel, type Visibility } from "@/shared/config/visibility";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice, Photo } from "@/shared/ui/display";
import { Field, SelectTrigger, Textarea } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { VisibilitySheet } from "@/shared/ui/VisibilitySheet";
import { allPhotos, contentError, hasNotes, splitContentError, summarizeStops, type DraftStop } from "../_lib/draft";

/**
 * 본문 · 공개 범위 → 게시 (#308)
 * 기본은 모든 장소에 본문 하나. 장소가 2곳 이상이면 [장소마다 본문 다르게]로 장소마다 따로 씀(켜면 모두 필수)
 * 켠 상태에서 써 둔 장소 본문이 있는데 끄면 [합치기](빈 줄로 이어 본문으로) · [지우기] 중 고름
 */
export function WriteStep({
  stops,
  content,
  onContent,
  split,
  onSplit,
  onNote,
  onMergeNotes,
  onClearNotes,
  visibility,
  onVisibility,
  onBack,
  onPublish,
  publishing,
  progress,
  error,
}: {
  stops: DraftStop[];
  content: string;
  onContent: (v: string) => void;
  /** 장소마다 본문 다르게 */
  split: boolean;
  onSplit: (on: boolean) => void;
  onNote: (key: string, value: string) => void;
  /** 끌 때 [합치기]: 장소 본문을 이어 게시물 본문으로 */
  onMergeNotes: () => void;
  /** 끌 때 [지우기]: 장소 본문을 비움 */
  onClearNotes: () => void;
  visibility: Visibility;
  onVisibility: (v: Visibility) => void;
  onBack: () => void;
  onPublish: () => void;
  publishing: boolean;
  /** 사진 업로드 진행 (올리는 중일 때만) */
  progress: { done: number; total: number } | null;
  error: unknown;
}) {
  const [visibilityOpen, setVisibilityOpen] = useState(false);
  const [confirmOff, setConfirmOff] = useState(false);
  // 본문을 한 번 건드린 뒤에만 '본문을 입력해 주세요'를 보여 줌 (처음부터 빨간 글씨가 뜨지 않게)
  const [touched, setTouched] = useState(false);
  const photos = allPhotos(stops);
  const canSplit = stops.length >= 2;
  const invalid = split ? splitContentError(stops) : contentError(content);

  // 끌 때 써 둔 장소 본문이 있으면 먼저 물어봄 (말없이 지우지 않게)
  const toggleSplit = (on: boolean) => {
    if (!on && hasNotes(stops)) setConfirmOff(true);
    else onSplit(on);
  };

  return (
    <Screen>
      <TopBar title="게시물 작성" onBack={onBack} />
      {photos.length > 0 && (
        <div className="scrollbar-none flex gap-1.5 overflow-x-auto px-5 pt-1">
          {photos.map((p, i) => (
            <div key={p.key} className="relative size-16 shrink-0 overflow-hidden rounded-lg bg-fill">
              <Photo src={p.url} alt={`사진 ${i + 1}`} sizes="64px" />
              <span className="absolute bottom-0.5 left-0.5 rounded bg-black/55 px-1 text-[10px] font-bold text-white">{i + 1}</span>
            </div>
          ))}
        </div>
      )}
      <div className="space-y-6 px-5 pt-5 pb-6">
        {stops.length > 0 && (
          <div>
            <h3 className="text-[13px] font-bold">넣은 장소</h3>
            <p className="mt-1 text-[13px] text-ink-sub">{summarizeStops(stops)}</p>
            <button type="button" onClick={onBack} className="mt-2 text-[13px] font-bold text-primary-deep">
              장소 · 사진 다시 편집 →
            </button>
          </div>
        )}

        {canSplit && (
          <label className="flex cursor-pointer items-start gap-2.5 rounded-card bg-soft px-4 py-3">
            <input
              type="checkbox"
              checked={split}
              onChange={(e) => toggleSplit(e.target.checked)}
              className="mt-0.5 size-4 accent-primary-deep"
            />
            <span>
              <span className="block text-[14px] font-bold">장소마다 본문 다르게 쓰기</span>
              <span className="block text-[12px] text-ink-sub">
                {split ? "장소마다 본문을 따로 써요. 모든 장소에 본문이 있어야 해요." : "지금은 모든 장소에 같은 본문 하나를 써요."}
              </span>
            </span>
          </label>
        )}

        {split ? (
          <ul className="space-y-3">
            {stops.map((s, i) => (
              <li key={s.key}>
                <label htmlFor={`note-${s.key}`} className="flex items-center gap-2 text-[13px] font-bold">
                  {s.photos.length ? (
                    <span className="relative size-7 shrink-0 overflow-hidden rounded-md bg-fill">
                      <Photo src={s.photos[0].url} alt="" sizes="28px" />
                    </span>
                  ) : (
                    <span className="flex size-7 shrink-0 items-center justify-center rounded-md bg-warning-soft">
                      <StickyNote size={14} className="text-warning" />
                    </span>
                  )}
                  {i + 1}. {s.place?.name ?? "장소 없음"}
                </label>
                <Textarea
                  id={`note-${s.key}`}
                  value={s.note}
                  onChange={(e) => onNote(s.key, e.target.value)}
                  placeholder={s.photos.length ? "이 장소 이야기를 남겨 주세요." : "사진이 없어서 이 글이 메모지로 보여요."}
                  className="mt-1.5 min-h-20"
                  maxLength={2000}
                />
              </li>
            ))}
          </ul>
        ) : (
          <Field label="본문" htmlFor="post-content" hint={touched ? (contentError(content) ?? undefined) : undefined}>
            <Textarea
              id="post-content"
              value={content}
              onChange={(e) => onContent(e.target.value)}
              onBlur={() => setTouched(true)}
              placeholder={"오늘 다녀온 장소 이야기를 남겨 주세요.\n예: 주말엔 성수 한 바퀴, 커피부터 산책까지!"}
              className="min-h-36"
              maxLength={2000}
            />
          </Field>
        )}

        <Field label="공개 범위" htmlFor="post-vis">
          <SelectTrigger id="post-vis" value={visibilityLabel(visibility)} onClick={() => setVisibilityOpen(true)} />
        </Field>
        {!!error && (
          <Notice tone="danger">
            {errorMessage(error)}
            {/* 일부 사진만 올라갔으면 다시 누를 때 나머지만 올린다는 걸 알려 줌 */}
            {progress && progress.done > 0 && progress.done < progress.total && ` (올린 사진 ${progress.done}장은 다시 올리지 않아요)`}
          </Notice>
        )}
      </div>
      <BottomCta>
        {split && invalid && <p className="mb-2 text-center text-[12px] text-ink-faint">{invalid}</p>}
        <Button block onClick={onPublish} loading={publishing} disabled={!!invalid}>
          {publishing && progress && progress.done < progress.total
            ? `사진 올리는 중 ${progress.done + 1}/${progress.total}`
            : error
              ? "다시 시도"
              : "게시하기"}
        </Button>
      </BottomCta>
      <VisibilitySheet open={visibilityOpen} value={visibility} onClose={() => setVisibilityOpen(false)} onChange={onVisibility} />
      <BottomSheet
        open={confirmOff}
        onClose={() => setConfirmOff(false)}
        title="장소 본문을 어떻게 할까요?"
        description="장소마다 써 둔 본문이 있어요. 본문 하나로 바꾸기 전에 골라 주세요."
        footer={
          <div className="flex flex-col gap-2">
            <Button
              block
              onClick={() => {
                setConfirmOff(false);
                onMergeNotes();
              }}
            >
              합치기 · 장소 순서대로 이어서 본문으로
            </Button>
            <Button
              variant="danger"
              block
              onClick={() => {
                setConfirmOff(false);
                onClearNotes();
              }}
            >
              지우기 · 본문을 새로 쓸게요
            </Button>
            <Button variant="outline" block onClick={() => setConfirmOff(false)}>
              취소
            </Button>
          </div>
        }
      >
        {null}
      </BottomSheet>
    </Screen>
  );
}
