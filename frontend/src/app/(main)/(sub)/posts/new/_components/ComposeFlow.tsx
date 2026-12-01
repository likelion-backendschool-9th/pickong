"use client";

import { useSearchParams } from "next/navigation";
import { useRef, useState } from "react";
import { readImage, uploadPhoto } from "@/entities/media";
import { useCreatePost, type Post } from "@/entities/post";
import { usePlan } from "@/entities/plan";
import { routes } from "@/shared/config/routes";
import type { Visibility } from "@/shared/config/visibility";
import { prepareImage } from "@/shared/lib/image";
import {
  allPhotos,
  contentError,
  MAX_PLACES,
  mergeNotes,
  moveStop,
  photosLeft,
  removeStop,
  saveStop,
  splitContentError,
  toSections,
  type DraftPhoto,
  type DraftStop,
} from "../_lib/draft";
import { publishError, shouldReuploadAfter } from "../_lib/publishError";
import { uploadPhotosInOrder } from "../_lib/uploadPhotos";
import { DoneStep } from "./DoneStep";
import { PlacesStep } from "./PlacesStep";
import { StopEditor } from "./StopEditor";
import { WriteStep } from "./WriteStep";

type Step = "places" | "stop" | "write" | "done";

/** 사진 한 장: 원본 읽기 → EXIF 제거 · 축소(prepareImage) → 업로드 · 확인 → mediaId */
async function uploadDraftPhoto(photo: DraftPhoto): Promise<number> {
  const source = photo.file ?? (await readImage(photo.url));
  return (await uploadPhoto(await prepareImage(source))).mediaId;
}

/**
 * 게시물 작성 (#308): + → 사진 고르기 → 장소 추가하기 → (장소 목록에서 [다음 장소 추가]로 반복) → 본문 · 공개 범위 → 게시 완료
 * 넣은 장소 순서가 게시물의 장소 순서이고, 장소 하나가 백엔드 sections 하나
 * 본문은 기본 하나, [장소마다 본문 다르게]를 켜면 장소마다 (splitContent)
 */
export function ComposeFlow() {
  const params = useSearchParams();
  const fromPlan = params.get("fromPlan");
  const { data: plan } = usePlan(fromPlan ?? "");
  const visitedPlaces = fromPlan && plan ? plan.items.filter((i) => i.visited).map((i) => i.place) : [];

  // 처음엔 바로 첫 장소의 사진 고르기
  const [step, setStep] = useState<Step>("stop");
  // 넣은 장소 (#308). 사진은 장소마다 따로 고르고, 업로드는 장소 순서 → 고른 순서
  const [stops, setStops] = useState<DraftStop[]>([]);
  // 지금 넣거나 고치는 장소 (장소 하나 화면)
  const [editing, setEditing] = useState<DraftStop | null>({ key: "stop-0", place: null, photos: [], note: "" });
  const stopSeq = useRef(0);
  // 장소마다 본문 다르게 (#308). 장소가 1곳이면 켤 수 없음
  const [split, setSplit] = useState(false);
  const splitOn = split && stops.length >= 2;
  const photos = allPhotos(stops);
  const [content, setContent] = useState("");
  const [visibility, setVisibility] = useState<Visibility>("PUBLIC");
  const [created, setCreated] = useState<Post | null>(null);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [uploadError, setUploadError] = useState<unknown>(null);
  // 이미 올린 사진(key → mediaId). 일부만 실패하고 다시 누르면 나머지만 올림
  const uploaded = useRef(new Map<string, number>());
  const create = useCreatePost();

  // 0. 본문 확인 → 1. 사진 업로드(순서대로) → 2. 게시물 작성(장소별 사진 id · 한마디). 업로드 중 · 작성 중에는 버튼이 로딩이라 두 번 눌리지 않음
  // 본문을 업로드보다 먼저 봐야 사진을 다 올린 뒤에 백엔드 400(본문 필수)으로 실패하지 않음
  const publish = async () => {
    if (splitOn ? splitContentError(stops) : contentError(content)) return;
    setUploadError(null);
    setUploading(true);
    try {
      await uploadPhotosInOrder(photos, uploaded.current, uploadDraftPhoto, (done, total) =>
        setProgress({ done, total }),
      );
    } catch (error) {
      setUploadError(error);
      return;
    } finally {
      setUploading(false);
    }
    // 장소마다 장소 · 사진 · 한마디를 보냄 (#308). 장소를 하나도 안 넣었으면 sections 없이 본문만 (백엔드가 빈 장소 하나로 저장)
    // 본문 다르게를 켜면 게시물 본문은 보내지 않음(백엔드가 장소 본문을 이어 만듦)
    const sections = stops.length ? toSections(stops, uploaded.current, splitOn) : undefined;
    create.mutate(
      splitOn ? { content: null, visibility, sections, splitContent: true } : { content, visibility, sections },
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

  // 장소 검색의 최근 사용: 이 게시물에 넣은 다른 장소 + 일정의 방문 기록 장소
  const recentFor = (exceptKey: string) => [
    // 번호는 걸러 내기 전 순서로 붙임 (고치는 장소를 빼고 세면 번호가 밀림)
    ...stops
      .map((s, i) => ({ s, order: i + 1 }))
      .filter(({ s }) => s.place && s.key !== exceptKey)
      .map(({ s, order }) => ({ place: s.place!, note: `${order}번째 장소에서 사용` })),
    ...visitedPlaces.filter((vp) => !stops.some((s) => s.place?.id === vp.id)).map((place) => ({ place, note: "방문 기록에서" })),
  ];
  // 다른 장소에 이미 쓴 사진 (같은 사진을 두 장소에 넣지 않게 목록에서 뺌)
  const usedUrlsExcept = (exceptKey: string) =>
    new Set(stops.filter((s) => s.key !== exceptKey).flatMap((s) => s.photos.map((p) => p.url)));

  switch (step) {
    case "places":
      return (
        <PlacesStep
          stops={stops}
          onAdd={() => {
            setEditing({ key: `stop-${++stopSeq.current}`, place: null, photos: [], note: "" });
            setStep("stop");
          }}
          onEdit={(stop) => {
            setEditing(stop);
            setStep("stop");
          }}
          onMove={(from, to) => setStops(moveStop(stops, from, to))}
          onRemove={(key) => setStops(removeStop(stops, key))}
          onNext={() => setStep("write")}
        />
      );
    case "stop":
      if (!editing) return null;
      // 이미 넣은 장소를 고치는 중인지 (아니면 새 장소)
      const editIndex = stops.findIndex((s) => s.key === editing.key);
      return (
        <StopEditor
          key={editing.key}
          initial={editing}
          order={editIndex >= 0 ? editIndex + 1 : stops.length + 1}
          editing={editIndex >= 0}
          canAddMore={stops.length + (editIndex >= 0 ? 0 : 1) < MAX_PLACES}
          photosLeft={photosLeft(stops, editing.key)}
          usedUrls={usedUrlsExcept(editing.key)}
          recent={recentFor(editing.key)}
          // 첫 장소를 넣기 전에는 뒤로 가면 작성 취소, 글만 쓰기도 이때만
          backHref={stops.length === 0 ? routes.feed() : undefined}
          onTextOnly={
            stops.length === 0
              ? () => {
                  setEditing(null);
                  setStep("write");
                }
              : undefined
          }
          // 저장 후: [장소 추가하기]면 다음 장소 사진 고르기, [다음 · 본문 쓰기]면 본문, 고치기였으면 장소 목록
          onSave={(stop, then) => {
            setStops(saveStop(stops, stop));
            if (then === "next") {
              setEditing({ key: `stop-${++stopSeq.current}`, place: null, photos: [], note: "" });
            } else {
              setEditing(null);
              setStep(then === "write" ? "write" : "places");
            }
          }}
          saved={stops}
          // 장소 줄에서 다른 장소로: 지금 장소는 사진 · 장소가 있으면 저장(빈 새 장소는 버림)하고 누른 장소를 고침
          onJump={(current, targetKey, removeCurrent) => {
            const next = removeCurrent
              ? removeStop(stops, current.key)
              : current.place || current.photos.length
                ? saveStop(stops, current)
                : stops;
            setStops(next);
            setEditing(next.find((s) => s.key === targetKey) ?? null);
          }}
          onCancel={() => {
            setEditing(null);
            setStep("places");
          }}
        />
      );
    case "write":
      return (
        <WriteStep
          stops={stops}
          content={content}
          onContent={setContent}
          split={splitOn}
          onSplit={setSplit}
          onNote={(key, note) => setStops(stops.map((s) => (s.key === key ? { ...s, note } : s)))}
          onMergeNotes={() => {
            setContent(mergeNotes(stops));
            setStops(stops.map((s) => ({ ...s, note: "" })));
            setSplit(false);
          }}
          onClearNotes={() => {
            setStops(stops.map((s) => ({ ...s, note: "" })));
            setSplit(false);
          }}
          visibility={visibility}
          onVisibility={setVisibility}
          // 장소를 하나도 안 넣었으면 사진 고르기로 돌아감
          onBack={() => {
            if (stops.length === 0) {
              setEditing({ key: `stop-${++stopSeq.current}`, place: null, photos: [], note: "" });
              setStep("stop");
            } else setStep("places");
          }}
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
