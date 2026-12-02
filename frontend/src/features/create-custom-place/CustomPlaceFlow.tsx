"use client";

import { Crosshair, ImagePlus, X } from "lucide-react";
import { useRef, useState, type ReactNode } from "react";
import { CATEGORY_LABEL, FILTER_CATEGORIES, useCreateCustomPlace, type Place, type PlaceCategory } from "@/entities/place";
import { useSubmitPlace, type PlaceSubmission } from "@/entities/place-submission";
import { errorMessage } from "@/shared/api/errors";
import { MapView, type LatLng } from "@/shared/map";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Notice, Photo } from "@/shared/ui/display";
import { Field, Input, Textarea } from "@/shared/ui/form";

const DEFAULT_CENTER: LatLng = { lat: 37.5446, lng: 127.0525 };

type FlowBase = {
  initialName?: string;
  submitLabel?: string;
  /** 입력 단계 하단에 추가로 보여줄 내용 (예: 컬렉션 선택) */
  extra?: ReactNode;
  /** 바깥에서 이미 위치를 골랐으면 지도 단계를 건너뛰고 바로 입력 단계로 */
  location?: LatLng;
  /** 위치를 바깥에서 고른 경우 ‘좌표 다시 선택’을 눌렀을 때 */
  onRepick?: () => void;
  /** 설명 칸을 숨김. 게시물 작성처럼 글을 이미 따로 받는 곳에서 씀 (#308). 사진 칸은 원래 제보 모드에만 있음(#313) */
  hideDetails?: boolean;
};

type CustomPlaceFlowProps = FlowBase &
  (
    | {
        /**
         * 내 장소를 바로 만들고 내 지도에 저장합니다 (POST /places, #312). 내 장소는 항상 비공개라 공개 범위를 고르지 않고,
         * 사진은 만든 뒤 저장 장소 사진(features/saved-place-photo)으로 올립니다.
         */
        mode?: "save";
        onCreated: (place: Place) => void | Promise<void>;
      }
    | {
        /** 관리자 심사 대기 제보만 만듭니다. 공개 지도에는 바로 나오지 않습니다. */
        mode: "report";
        onSubmitted: (submission: PlaceSubmission) => void | Promise<void>;
      }
  );

/**
 * 미등록 장소 직접 추가: 지도에서 좌표 확정 → 이름 · 설명 · 카테고리 입력.
 * save는 곧바로 내 장소(비공개)를 만들어 내 지도에 저장하고, report는 관리자 심사 제보만 접수합니다(제보만 사진 칸이 있음).
 */
export function CustomPlaceFlow({
  initialName = "",
  submitLabel,
  extra,
  location,
  onRepick,
  hideDetails = false,
  ...modeProps
}: CustomPlaceFlowProps) {
  const [step, setStep] = useState<"pick" | "form">(location ? "form" : "pick");
  const [center, setCenter] = useState<LatLng>(location ?? DEFAULT_CENTER);
  const [confirmed, setConfirmed] = useState<LatLng | null>(location ?? null);
  const reporting = modeProps.mode === "report";

  if (step === "pick" || !confirmed) {
    return (
      <div>
        <h2 className="text-[18px] font-bold">지도를 움직여 위치를 맞춰 주세요</h2>
        <p className="mt-1 text-[13px] text-ink-sub">가운데 핀이 가리키는 곳으로 {reporting ? "제보해요" : "저장돼요"}.</p>
        <MapView
          className="-mx-5 mt-4 h-[46dvh] min-h-72"
          center={confirmed ?? DEFAULT_CENTER}
          metersPerPixel={2.4}
          crosshair
          onCenterChange={setCenter}
          caption="예시 지도 · 좌표 지정"
        />
        <div className="mt-4 flex items-center gap-2 rounded-card bg-soft px-4 py-3 text-[13px]">
          <Crosshair size={16} className="text-primary-deep" />
          <span className="font-bold">선택한 좌표</span>
          <span className="text-ink-sub tabular-nums">
            {center.lat.toFixed(5)}, {center.lng.toFixed(5)}
          </span>
        </div>
        <Button
          block
          className="mt-4"
          onClick={() => {
            setConfirmed(center);
            setStep("form");
          }}
        >
          이 위치로 지정
        </Button>
      </div>
    );
  }

  const form = {
    location: confirmed,
    onRepick: onRepick ?? (() => setStep("pick")),
    initialName,
    submitLabel: submitLabel ?? (reporting ? "제보하기" : "내 지도에 저장"),
    extra,
    hideDetails,
  };

  if (modeProps.mode === "report") {
    return <DetailsForm {...form} mode="report" onSubmitted={modeProps.onSubmitted} />;
  }
  return <DetailsForm {...form} mode="save" onCreated={modeProps.onCreated} />;
}

function DetailsForm({
  location,
  onRepick,
  initialName,
  submitLabel,
  extra,
  hideDetails,
  ...action
}: {
  location: LatLng;
  onRepick: () => void;
  initialName: string;
  submitLabel: string;
  extra?: ReactNode;
  hideDetails: boolean;
} & (
  | { mode: "save"; onCreated: (place: Place) => void | Promise<void> }
  | { mode: "report"; onSubmitted: (submission: PlaceSubmission) => void | Promise<void> }
)) {
  const create = useCreateCustomPlace();
  const report = useSubmitPlace();
  const [name, setName] = useState(initialName);
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState<PlaceCategory>("ETC");
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [finishing, setFinishing] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const pending = action.mode === "report" ? report : create;

  const submit = () => {
    const input = { name: name.trim(), lat: location.lat, lng: location.lng, description, category, imageUrl };
    if (action.mode === "report") {
      report.mutate(input, {
        onSuccess: async (submission) => {
          setFinishing(true);
          try {
            await action.onSubmitted(submission);
          } finally {
            setFinishing(false);
          }
        },
      });
      return;
    }
    // 내 장소는 공개 범위 · 사진 주소를 보내지 않습니다 (항상 비공개, 사진은 만든 뒤 저장 장소 사진으로)
    create.mutate(
      { name: input.name, lat: input.lat, lng: input.lng, description: input.description, category: input.category },
      {
        onSuccess: async (place) => {
          setFinishing(true);
          try {
            await action.onCreated(place);
          } finally {
            setFinishing(false);
          }
        },
      },
    );
  };

  return (
    <div className="space-y-6">
      <Field label="장소 이름" htmlFor="cp-name">
        <Input id="cp-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="예: 노을이 예쁜 서울숲 벤치" maxLength={40} autoFocus />
      </Field>
      <Field label="선택 위치">
        <div className="flex items-center justify-between rounded-control bg-soft px-4 py-3 text-[13px]">
          <span className="tabular-nums text-ink-sub">
            {location.lat.toFixed(5)}, {location.lng.toFixed(5)}
          </span>
          <button type="button" onClick={onRepick} className="font-bold text-primary-deep">
            좌표 다시 선택 →
          </button>
        </div>
      </Field>
      {/* 설명은 장소 자체의 소개. 게시물 작성에서는 숨김(글을 따로 받음, #308). 사진 칸은 제보 모드에만 있음(#313) */}
      {!hideDetails && (
        <Field label="설명" htmlFor="cp-desc" optional>
          <Textarea id="cp-desc" value={description} onChange={(e) => setDescription(e.target.value)} placeholder="나무 사이로 햇살이 들어오는 자리" className="min-h-20" maxLength={200} />
        </Field>
      )}
      {action.mode === "report" && (
      <Field label="사진" optional>
        <input
          ref={fileRef}
          type="file"
          accept="image/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) setImageUrl(URL.createObjectURL(file));
          }}
        />
        {imageUrl ? (
          <div className="relative size-24 overflow-hidden rounded-card">
            <Photo src={imageUrl} alt="선택한 사진" sizes="96px" />
            <button type="button" aria-label="사진 삭제" onClick={() => setImageUrl(null)} className="absolute top-1 right-1 rounded-full bg-black/50 p-0.5 text-white">
              <X size={14} />
            </button>
          </div>
        ) : (
          <button type="button" onClick={() => fileRef.current?.click()} className="flex size-24 flex-col items-center justify-center gap-1 rounded-card border border-dashed border-line text-[12px] text-ink-sub">
            <ImagePlus size={20} /> 사진 추가
          </button>
        )}
      </Field>
      )}
      <Field label="카테고리">
        <div className="flex flex-wrap gap-1.5">
          {[...FILTER_CATEGORIES, "ETC" as const].map((c) => (
            <Chip key={c} selected={category === c} onClick={() => setCategory(c)}>
              {CATEGORY_LABEL[c]}
            </Chip>
          ))}
        </div>
      </Field>
      {/* 장소 직접 추가 · 게시물 장소 연결 · 링크 가져오기가 함께 쓰는 입력이라, 만든 장소가 어떻게 되는지 여기서 알려 줍니다 (#312) */}
      {action.mode === "save" && (
        <p className="text-[13px] leading-relaxed text-ink-sub">
          만든 장소는 내 지도에 저장되고 나만 볼 수 있어요. 게시물에 올리면 그 게시물을 볼 수 있는 사람에게 보여요.
        </p>
      )}
      {extra}
      {action.mode === "report" && <p className="text-[13px] leading-relaxed text-ink-sub">관리자 검토 후 승인되면 지도에 표시됩니다.</p>}
      {pending.isError && <Notice tone="danger">{errorMessage(pending.error)}</Notice>}
      <Button block onClick={submit} disabled={!name.trim()} loading={pending.isPending || finishing}>
        {submitLabel}
      </Button>
    </div>
  );
}
