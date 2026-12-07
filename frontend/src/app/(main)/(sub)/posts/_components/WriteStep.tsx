"use client";

import { useState } from "react";
import type { Post } from "@/entities/post";
import { errorMessage } from "@/shared/api/errors";
import { visibilityLabel, type Visibility } from "@/shared/config/visibility";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Notice, Photo } from "@/shared/ui/display";
import { Field, SelectTrigger, Textarea } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { VisibilitySheet } from "@/shared/ui/VisibilitySheet";
import { PostCard } from "@/widgets/post-card";
import {
  photosOf,
  publishError,
  summarizeItems,
  type DraftItem,
} from "../_lib/draft";

/**
 * 게시물 본문 · 공개 범위 → 게시 (#308)
 * 게시물 본문은 한마디 · 텍스트와 따로 저장되는 전체 설명글. 본문 나누기를 끄면 필수, 켜면 선택
 * [미리보기](#324): 피드 카드 그대로 지금 내용을 보여 줌(읽기 전용). 거기서 바로 게시하거나 닫고 고침
 */
export function WriteStep({
  items,
  split,
  preview,
  content,
  onContent,
  visibility,
  visibilityHint,
  onVisibility,
  onBack,
  onPublish,
  submitLabel = "게시하기",
  publishing,
  progress,
  error,
}: {
  items: DraftItem[];
  split: boolean;
  /** 미리보기에 보여 줄 게시물 (작성 중인 내용을 피드 게시물 모양으로) */
  preview: Post;
  content: string;
  onContent: (v: string) => void;
  visibility: Visibility;
  /** 공개 범위 아래 안내 (기본 공개 범위를 불러오지 못했을 때) */
  visibilityHint?: string;
  onVisibility: (v: Visibility) => void;
  onBack: () => void;
  onPublish: () => void;
  /** 게시 버튼 글자. 수정 화면은 "수정 완료" (#327) */
  submitLabel?: string;
  publishing: boolean;
  /** 사진 업로드 진행 (올리는 중일 때만) */
  progress: { done: number; total: number } | null;
  error: unknown;
}) {
  const [visibilityOpen, setVisibilityOpen] = useState(false);
  const [previewOpen, setPreviewOpen] = useState(false);
  // 본문을 한 번 건드린 뒤에만 안내를 보여 줌 (처음부터 빨간 글씨가 뜨지 않게)
  const [touched, setTouched] = useState(false);
  const photos = photosOf(items);
  const invalid = publishError(content, split, items);

  return (
    <Screen>
      <TopBar title="게시물 작성" onBack={onBack} />
      {photos.length > 0 && (
        <div className="scrollbar-none flex gap-1.5 overflow-x-auto px-5 pt-1">
          {photos.map((p, i) => (
            <div
              key={p.key}
              className="relative size-16 shrink-0 overflow-hidden rounded-lg bg-fill"
            >
              <Photo src={p.url} alt={`사진 ${i + 1}`} sizes="64px" />
            </div>
          ))}
        </div>
      )}
      <div className="space-y-6 px-5 pt-5 pb-6">
        {items.length > 0 && (
          <div>
            <p className="text-[13px] text-ink-sub">{summarizeItems(items)}</p>
            <button
              type="button"
              onClick={onBack}
              className="mt-1 text-[13px] font-bold text-primary-deep"
            >
              사진 · 장소 다시 정리 →
            </button>
          </div>
        )}
        <Field
          label="게시물 본문"
          htmlFor="post-content"
          optional={split}
          hint={
            touched && !split && !content.trim()
              ? "본문을 입력해 주세요."
              : split
                ? "한마디를 썼다면 비워 둬도 돼요."
                : undefined
          }
        >
          <Textarea
            id="post-content"
            data-guide="post-body"
            value={content}
            onChange={(e) => onContent(e.target.value)}
            onBlur={() => setTouched(true)}
            placeholder={
              "오늘 다녀온 이야기를 남겨 주세요.\n예: 주말엔 성수 한 바퀴, 커피부터 산책까지!"
            }
            className="min-h-36"
            maxLength={2000}
          />
        </Field>
        <Field label="공개 범위" htmlFor="post-vis" hint={visibilityHint}>
          <div data-guide="post-visibility">
            <SelectTrigger
              id="post-vis"
              value={visibilityLabel(visibility)}
              onClick={() => setVisibilityOpen(true)}
            />
          </div>
        </Field>
        {!!error && (
          <Notice tone="danger">
            {errorMessage(error)}
            {/* 일부 사진만 올라갔으면 다시 누를 때 나머지만 올린다는 걸 알려 줌 */}
            {progress &&
              progress.done > 0 &&
              progress.done < progress.total &&
              ` (올린 사진 ${progress.done}장은 다시 올리지 않아요)`}
          </Notice>
        )}
      </div>
      <BottomCta>
        {invalid && touched && (
          <p className="mb-2 text-center text-[12px] text-ink-faint">
            {invalid}
          </p>
        )}
        <div className="grid grid-cols-[auto_1fr] gap-2">
          <Button
            variant="outline"
            data-guide="post-preview"
            onClick={() => setPreviewOpen(true)}
            disabled={publishing}
          >
            미리보기
          </Button>
          <Button
            block
            data-guide="post-submit"
            onClick={onPublish}
            loading={publishing}
            disabled={!!invalid}
          >
            {publishing && progress && progress.done < progress.total
              ? `사진 올리는 중 ${progress.done + 1}/${progress.total}`
              : error
                ? "다시 시도"
                : submitLabel}
          </Button>
        </div>
      </BottomCta>
      <BottomSheet
        open={previewOpen}
        onClose={() => setPreviewOpen(false)}
        title="피드에서 이렇게 보여요"
        className="h-[92dvh]"
        footer={
          <div className="flex flex-col gap-2">
            {invalid && (
              <p className="text-center text-[12px] text-ink-faint">
                {invalid}
              </p>
            )}
            <div className="grid grid-cols-2 gap-2">
              <Button variant="outline" onClick={() => setPreviewOpen(false)}>
                수정 하기
              </Button>
              <Button
                disabled={!!invalid || publishing}
                onClick={() => {
                  setPreviewOpen(false);
                  onPublish();
                }}
              >
                {submitLabel}
              </Button>
            </div>
          </div>
        }
      >
        {previewOpen && <PostCard post={preview} preview />}
      </BottomSheet>
      <VisibilitySheet
        open={visibilityOpen}
        value={visibility}
        onClose={() => setVisibilityOpen(false)}
        onChange={onVisibility}
      />
    </Screen>
  );
}
