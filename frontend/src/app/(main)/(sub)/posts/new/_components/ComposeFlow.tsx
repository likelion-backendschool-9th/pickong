"use client";

import { useSearchParams } from "next/navigation";
import { useRef, useState } from "react";
import { readImage, uploadPhoto } from "@/entities/media";
import { useCreatePost, type Post } from "@/entities/post";
import { usePlan } from "@/entities/plan";
import { useMe } from "@/entities/user";
import { routes } from "@/shared/config/routes";
import type { Visibility } from "@/shared/config/visibility";
import { prepareImage } from "@/shared/lib/image";
import {
  moveItem,
  noteItem,
  photosOf,
  publishError as draftError,
  removeItem,
  syncPhotos,
  toItemInputs,
  toPreviewPost,
  updateItem,
  type DraftItem,
  type DraftPhoto,
} from "../_lib/draft";
import { publishError, shouldReuploadAfter } from "../_lib/publishError";
import { uploadPhotosInOrder } from "../_lib/uploadPhotos";
import { DoneStep } from "./DoneStep";
import { ItemsStep } from "./ItemsStep";
import { SelectStep } from "./SelectStep";
import { WriteStep } from "./WriteStep";

type Step = "select" | "items" | "write" | "done";

/** 사진 한 장: 원본 읽기 → EXIF 제거 · 축소(prepareImage) → 업로드 · 확인 → mediaId */
async function uploadDraftPhoto(photo: DraftPhoto): Promise<number> {
  const source = photo.file ?? (await readImage(photo.url));
  return (await uploadPhoto(await prepareImage(source))).mediaId;
}

/**
 * 게시물 작성 (#308): 사진 선택 → 항목 정리(사진마다 장소 · 한마디, 텍스트) → 게시물 본문 · 공개 범위 → 게시 완료
 * 게시물은 사진 · 텍스트 항목을 순서대로 나열하고, 장소는 항목마다 붙이는 속성 (장소로 묶지 않음)
 */
export function ComposeFlow() {
  const params = useSearchParams();
  const fromPlan = params.get("fromPlan");
  const { data: plan } = usePlan(fromPlan ?? "");
  const visitedPlaces = fromPlan && plan ? plan.items.filter((i) => i.visited).map((i) => i.place) : [];

  const [step, setStep] = useState<Step>("select");
  // 사진 선택에서 뒤로 갈 곳: 처음 · 항목 정리에서 뒤로 왔으면 피드(작성 취소), [사진 추가·변경]으로 왔으면 항목 정리
  // 항목 수로만 정하면 항목 정리 ↔ 사진 선택을 뒤로가기로 계속 오가며 피드로 못 나감
  const [selectReturnsToItems, setSelectReturnsToItems] = useState(false);
  const [items, setItems] = useState<DraftItem[]>([]);
  // 본문 나누기: 켜면 사진마다 한마디 (게시물 본문은 선택)
  const [split, setSplit] = useState(false);
  const [content, setContent] = useState("");
  const [visibility, setVisibility] = useState<Visibility>("PUBLIC");
  // 미리보기 작성자 = 나 (불러오기 전이면 빈 이름)
  const { data: me } = useMe();
  const [created, setCreated] = useState<Post | null>(null);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [uploadError, setUploadError] = useState<unknown>(null);
  // 이미 올린 사진(key → mediaId). 일부만 실패하고 다시 누르면 나머지만 올림
  const uploaded = useRef(new Map<string, number>());
  const create = useCreatePost();

  // 0. 글 확인 → 1. 사진 업로드(항목 순서대로) → 2. 게시물 작성(항목). 업로드 중 · 작성 중에는 버튼이 로딩이라 두 번 눌리지 않음
  // 글을 업로드보다 먼저 봐야 사진을 다 올린 뒤에 백엔드 400으로 실패하지 않음
  const publish = async () => {
    if (draftError(content, split, items)) return;
    setUploadError(null);
    setUploading(true);
    try {
      await uploadPhotosInOrder(photosOf(items), uploaded.current, uploadDraftPhoto, (done, total) =>
        setProgress({ done, total }),
      );
    } catch (error) {
      setUploadError(error);
      return;
    } finally {
      setUploading(false);
    }
    create.mutate(
      {
        // 본문 나누기를 켜고 비워 두면 게시물 본문 없이 보냄
        content: content.trim() ? content : null,
        visibility,
        splitContent: split,
        items: toItemInputs(items, uploaded.current, split),
      },
      {
        onSuccess: (post) => {
          uploaded.current.clear();
          setCreated(post);
          setStep("done");
        },
        // 사진 · 사진 연결 오류면 다음에 새로 올리게 기억을 비움 (같은 id로는 같은 오류만 반복됨)
        onError: (error) => {
          if (shouldReuploadAfter(error)) uploaded.current.clear();
        },
      },
    );
  };

  // 장소 검색의 최근 사용: 이 게시물의 다른 항목에 붙인 장소 + 일정의 방문 기록 장소
  const recentFor = (exceptKey: string) => {
    const used = items
      .map((item, i) => ({ item, order: i + 1 }))
      .filter(({ item }) => item.place && item.key !== exceptKey);
    const seen = new Set<string>();
    return [
      ...used
        .filter(({ item }) => !seen.has(item.place!.id) && seen.add(item.place!.id))
        .map(({ item, order }) => ({ place: item.place!, note: `${order}번째 항목에서 사용` })),
      ...visitedPlaces.filter((vp) => !seen.has(vp.id)).map((place) => ({ place, note: "방문 기록에서" })),
    ];
  };

  switch (step) {
    case "select":
      return (
        <SelectStep
          initial={photosOf(items)}
          backHref={selectReturnsToItems ? undefined : routes.feed()}
          onBack={() => setStep("items")}
          onNext={(photos) => {
            setItems(syncPhotos(items, photos));
            setStep("items");
          }}
        />
      );
    case "items":
      return (
        <ItemsStep
          items={items}
          split={split}
          recent={recentFor}
          onSplit={setSplit}
          onChange={(key, patch) => setItems(updateItem(items, key, patch))}
          onMove={(from, to) => setItems(moveItem(items, from, to))}
          onRemove={(key) => setItems(removeItem(items, key))}
          onAddNote={() => setItems([...items, noteItem()])}
          onAddPhotos={() => {
            setSelectReturnsToItems(true);
            setStep("select");
          }}
          onBack={() => {
            setSelectReturnsToItems(false);
            setStep("select");
          }}
          onNext={() => setStep("write")}
        />
      );
    case "write":
      return (
        <WriteStep
          items={items}
          split={split}
          preview={toPreviewPost(
            { items, content, split, visibility },
            {
              id: me?.id ?? "me",
              username: me?.username ?? "",
              nickname: me?.nickname ?? "",
              profileImageUrl: me?.profileImageUrl ?? null,
              region: me?.region ?? "",
            },
          )}
          content={content}
          onContent={setContent}
          visibility={visibility}
          onVisibility={setVisibility}
          onBack={() => setStep("items")}
          onPublish={publish}
          publishing={uploading || create.isPending}
          progress={progress}
          error={uploadError ?? publishError(create.error)}
        />
      );
    case "done":
      return created ? <DoneStep post={created} /> : null;
  }
}
