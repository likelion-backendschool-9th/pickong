"use client";

import { useSearchParams } from "next/navigation";
import { useRef, useState } from "react";
import { readImage, uploadPhoto } from "@/entities/media";
import { useCreatePost, type Post } from "@/entities/post";
import { usePlan } from "@/entities/plan";
import type { Visibility } from "@/shared/config/visibility";
import { prepareImage } from "@/shared/lib/image";
import { contentError, type DraftPhoto } from "../_lib/draft";
import { publishError, shouldReuploadAfter } from "../_lib/publishError";
import { uploadPhotosInOrder } from "../_lib/uploadPhotos";
import { DoneStep } from "./DoneStep";
import { LinkStep } from "./LinkStep";
import { SelectStep } from "./SelectStep";
import { WriteStep } from "./WriteStep";

type Step = "select" | "link" | "write" | "done";

/** 사진 한 장: 원본 읽기 → EXIF 제거 · 축소(prepareImage) → 업로드 · 확인 → mediaId */
async function uploadDraftPhoto(photo: DraftPhoto): Promise<number> {
  const source = photo.file ?? (await readImage(photo.url));
  return (await uploadPhoto(await prepareImage(source))).mediaId;
}

/** 게시물 작성: 사진 선택 → 사진별 장소 연결 → 본문·공개 범위 → 게시 완료 */
export function ComposeFlow() {
  const params = useSearchParams();
  const fromPlan = params.get("fromPlan");
  const { data: plan } = usePlan(fromPlan ?? "");
  const visitedPlaces = fromPlan && plan ? plan.items.filter((i) => i.visited).map((i) => i.place) : [];

  const [step, setStep] = useState<Step>("select");
  const [photos, setPhotos] = useState<DraftPhoto[]>([]);
  const [content, setContent] = useState("");
  const [visibility, setVisibility] = useState<Visibility>("PUBLIC");
  const [created, setCreated] = useState<Post | null>(null);
  const [uploading, setUploading] = useState(false);
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null);
  const [uploadError, setUploadError] = useState<unknown>(null);
  // 이미 올린 사진(key → mediaId). 일부만 실패하고 다시 누르면 나머지만 올림
  const uploaded = useRef(new Map<string, number>());
  const create = useCreatePost();

  // 0. 본문 확인 → 1. 사진 업로드(순서대로) → 2. 게시물 작성(mediaFileIds). 업로드 중 · 작성 중에는 버튼이 로딩이라 두 번 눌리지 않음
  // 본문을 업로드보다 먼저 봐야 사진을 다 올린 뒤에 백엔드 400(본문 필수)으로 실패하지 않음
  const publish = async () => {
    if (contentError(content)) return;
    setUploadError(null);
    setUploading(true);
    let mediaFileIds: number[];
    try {
      mediaFileIds = await uploadPhotosInOrder(photos, uploaded.current, uploadDraftPhoto, (done, total) =>
        setProgress({ done, total }),
      );
    } catch (error) {
      setUploadError(error);
      return;
    } finally {
      setUploading(false);
    }
    // 사진별 장소 연결은 백엔드가 장소 공개 id를 받게 되면 보냄 (#214). 지금 백엔드 placeIds는 내부 숫자 id라 보낼 수 없음
    create.mutate(
      { content, visibility, mediaFileIds },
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

  switch (step) {
    case "select":
      return <SelectStep photos={photos} onChange={setPhotos} onNext={() => setStep("link")} />;
    case "link":
      return (
        <LinkStep
          photos={photos}
          onChange={setPhotos}
          suggestedPlaces={visitedPlaces}
          onBack={() => setStep("select")}
          onNext={() => setStep("write")}
        />
      );
    case "write":
      return (
        <WriteStep
          photos={photos}
          content={content}
          onContent={setContent}
          visibility={visibility}
          onVisibility={setVisibility}
          onBack={() => setStep("link")}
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
