"use client";

import { useEffect, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { DEFAULT_VIEW, type CropView } from "@/shared/lib/crop";
import { cropImage } from "@/shared/lib/image";
import { BottomSheet } from "./BottomSheet";
import { Button } from "./Button";
import { Notice } from "./display";
import { ImageCropper } from "./ImageCropper";

/**
 * 고른 사진의 위치를 맞춰 정사각형으로 자르는 시트. 프로필 사진 · 그룹 대표 사진에서 씀
 * [완료]를 누르면 자른 사진 파일(JPEG)을 onDone으로 넘김. 올리기(압축 · 업로드)는 부르는 쪽이 하던 대로 함
 *
 * @param file 자를 사진. null이면 닫힘
 */
export function ImageCropSheet({
  file,
  title = "사진 위치 맞추기",
  shape = "circle",
  onCancel,
  onDone,
}: {
  file: File | null;
  title?: string;
  shape?: "rect" | "circle";
  onCancel: () => void;
  onDone: (cropped: File) => void;
}) {
  return (
    <BottomSheet open={file !== null} onClose={onCancel} title={title} description="사진을 끌어 위치를 맞추고, 두 손가락으로 크기를 바꿀 수 있어요.">
      {/* 사진마다 위치 · 미리보기 주소를 새로 만듦 */}
      {file && <CropBody key={`${file.name}-${file.size}-${file.lastModified}`} file={file} shape={shape} onCancel={onCancel} onDone={onDone} />}
    </BottomSheet>
  );
}

function CropBody({
  file,
  shape,
  onCancel,
  onDone,
}: {
  file: File;
  shape: "rect" | "circle";
  onCancel: () => void;
  onDone: (cropped: File) => void;
}) {
  const [url, setUrl] = useState<string | null>(null);
  const [view, setView] = useState<CropView>(DEFAULT_VIEW);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    const next = URL.createObjectURL(file);
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 브라우저 임시 주소는 화면에 붙은 동안만 만들고 닫으면 지움
    setUrl(next);
    return () => URL.revokeObjectURL(next);
  }, [file]);

  const done = async () => {
    setBusy(true);
    setError(null);
    try {
      onDone(await cropImage(file, view));
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
      <div className="mx-auto w-full max-w-[360px]">
        {url ? <ImageCropper src={url} view={view} onViewChange={setView} shape={shape} className="w-full rounded-card" /> : <div className="aspect-square w-full rounded-card bg-fill" />}
      </div>
      {error != null && (
        <Notice tone="danger" className="mt-3">
          {errorMessage(error)}
        </Notice>
      )}
      <div className="mt-4 grid grid-cols-2 gap-2">
        <Button variant="outline" block onClick={onCancel} disabled={busy}>
          취소
        </Button>
        <Button block onClick={done} loading={busy}>
          완료
        </Button>
      </div>
    </div>
  );
}
