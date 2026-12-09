"use client";

import { Camera } from "lucide-react";
import { useRef, useState, type ChangeEvent } from "react";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Avatar } from "@/shared/ui/display";
import { ImageCropSheet } from "@/shared/ui/ImageCropSheet";

/**
 * 프로필 사진 고르기 (#459). 프로필 편집과 온보딩에서 씁니다.
 * 사진이 없으면 누르자마자 앨범을 열고, 있으면 '앨범에서 고르기 · 기본 이미지로'를 고르는 창을 띄웁니다.
 * 고른 사진은 원 안에서 위치를 맞춘 뒤 정사각형으로 잘라 onPick으로 넘깁니다(ImageCropSheet).
 *
 * @param src      지금 보여 줄 사진(프로필 사진 주소 또는 고른 사진의 미리보기). 없으면 null(이름 첫 글자)
 * @param name     사진이 없을 때 첫 글자를 보여 줄 이름
 * @param onRemove 없으면 '기본 이미지로'를 보여 주지 않음
 */
export function ProfileImagePicker({
  src,
  name,
  size = 84,
  busy = false,
  onPick,
  onRemove,
}: {
  src: string | null;
  name: string;
  size?: number;
  busy?: boolean;
  onPick: (file: File) => void;
  onRemove?: () => void;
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
        onClick={() => (src && onRemove ? setMenuOpen(true) : openFiles())}
        disabled={busy}
        aria-label={src ? "프로필 사진 바꾸기" : "프로필 사진 고르기"}
        aria-busy={busy || undefined}
        className="relative inline-block shrink-0 rounded-full disabled:opacity-60"
        style={{ width: size, height: size }}
      >
        <Avatar src={src} name={name} size={size} />
        <span className="absolute right-0 bottom-0 flex size-7 items-center justify-center rounded-full border-2 border-bg bg-ink text-bg">
          <Camera size={14} />
        </span>
      </button>
      <input ref={fileRef} type="file" accept="image/*" onChange={pick} className="hidden" aria-hidden tabIndex={-1} />

      <BottomSheet open={menuOpen} onClose={() => setMenuOpen(false)} title="프로필 사진">
        <div className="grid gap-2 pb-[calc(12px+env(safe-area-inset-bottom))]">
          <Button
            variant="outline"
            block
            onClick={() => {
              setMenuOpen(false);
              openFiles();
            }}
          >
            앨범에서 고르기
          </Button>
          {onRemove && (
            <Button
              variant="outline"
              block
              onClick={() => {
                setMenuOpen(false);
                onRemove();
              }}
            >
              기본 이미지로
            </Button>
          )}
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
