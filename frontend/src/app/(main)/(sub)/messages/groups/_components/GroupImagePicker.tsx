"use client";

import { Camera, Users } from "lucide-react";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Avatar } from "@/shared/ui/display";
import { ImageCropSheet } from "@/shared/ui/ImageCropSheet";

/**
 * 그룹 대표 사진 고르기 (선택). 그룹 만들기 · 채팅방 설정에서 씁니다.
 * 사진이 없으면 누르자마자 사진을 고르고, 있으면 '사진 바꾸기 · 사진 지우기'를 고르는 창을 띄웁니다.
 * 고른 사진은 원 안에서 위치를 맞춘 뒤 정사각형으로 잘라 onPick으로 넘깁니다(ImageCropSheet).
 *
 * @param src      지금 보여 줄 사진(고른 사진의 미리보기 또는 대화방 사진 주소). 없으면 null
 * @param fallback 사진이 없을 때 보여 줄 것. 기본은 사람 아이콘
 */
export function GroupImagePicker({
  src,
  fallback,
  size = 80,
  busy = false,
  onPick,
  onRemove,
}: {
  src: string | null;
  fallback?: ReactNode;
  size?: number;
  busy?: boolean;
  onPick: (file: File) => void;
  onRemove: () => void;
}) {
  const fileRef = useRef<HTMLInputElement>(null);
  const [menuOpen, setMenuOpen] = useState(false);
  // 고른 사진: 위치를 맞춘 뒤(정사각형으로 자름) onPick으로 넘김
  const [cropping, setCropping] = useState<File | null>(null);

  const pick = (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = ""; // 같은 사진을 다시 골라도 onChange가 오게
    if (file) setCropping(file);
  };
  const openFiles = () => fileRef.current?.click();

  return (
    <>
      <button
        type="button"
        onClick={() => (src ? setMenuOpen(true) : openFiles())}
        disabled={busy}
        aria-label={src ? "채팅방 사진 바꾸기" : "채팅방 사진 고르기 (선택)"}
        className="relative inline-block shrink-0 rounded-full disabled:opacity-60"
        style={{ width: size, height: size }}
      >
        {src ? (
          <Avatar src={src} name="" size={size} />
        ) : (
          (fallback ?? (
            <span className="flex size-full items-center justify-center rounded-full bg-fill text-ink-faint">
              <Users size={Math.round(size * 0.4)} />
            </span>
          ))
        )}
        <span className="absolute right-0 bottom-0 flex size-7 items-center justify-center rounded-full border-2 border-bg bg-ink text-bg">
          <Camera size={14} />
        </span>
      </button>
      <input ref={fileRef} type="file" accept="image/*" onChange={pick} className="hidden" aria-hidden tabIndex={-1} />

      <BottomSheet open={menuOpen} onClose={() => setMenuOpen(false)} title="채팅방 사진">
        <div className="grid gap-2 pb-[calc(12px+env(safe-area-inset-bottom))]">
          <Button
            variant="outline"
            block
            onClick={() => {
              setMenuOpen(false);
              openFiles();
            }}
          >
            사진 바꾸기
          </Button>
          <Button
            variant="danger"
            block
            onClick={() => {
              setMenuOpen(false);
              onRemove();
            }}
          >
            사진 지우기
          </Button>
        </div>
      </BottomSheet>
      <ImageCropSheet
        file={cropping}
        onCancel={() => setCropping(null)}
        onDone={(cropped) => {
          setCropping(null);
          onPick(cropped);
        }}
      />
    </>
  );
}
