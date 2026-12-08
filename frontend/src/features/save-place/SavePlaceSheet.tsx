"use client";

import { ChevronRight, MapPin, MapPinOff } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import { savedPlacesByPlaceId, useSavedPlaces, useSavePlaces, type Place, type SavePlacesInput, type SaveResult } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { SelectRow } from "@/shared/ui/controls";
import { Badge, Notice } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { CollectionAddStep } from "./CollectionAddStep";
import { describeSaveResult } from "./model";

type SaveCandidate = Pick<Place, "id" | "name" | "region">;

interface SavePlaceSheetProps {
  open: boolean;
  onClose: () => void;
  /** 저장 후보 장소 (중복 제거된 목록) */
  places: SaveCandidate[];
  /**
   * 게시물에서 열 때: 지금 보고 있는 사진의 장소 (없으면 null).
   * 지정하면 "현재 장소 / 전체 장소" 선택 단계부터 시작합니다.
   */
  currentPlace?: SaveCandidate | null;
  source?: SavePlacesInput["source"];
  /** 저장한 뒤 시트를 닫을 때(컬렉션 단계를 마친 뒤) 부릅니다. 장소 직접 추가가 사진 단계를 이어 붙일 때 씀 (#301) */
  onSaved?: (result: SaveResult) => void;
}

type Step =
  | { name: "choose" }
  | { name: "places"; mode: "current" | "all" }
  | { name: "collection"; placeIds: string[]; result: SaveResult };

/**
 * 장소 찜콩 (#548): 저장할 장소 고르기 → 내 지도에 저장 → 담을 컬렉션 고르기(건너뛰기 가능).
 * - 게시물에서 열면 "현재 장소 / 전체 장소"를 먼저 고릅니다.
 * - 장소 하나면 시트를 열 때 바로 저장하고 컬렉션 단계를 보여 줍니다. 이미 저장된 장소는 서버가 다시 만들지 않습니다.
 * - 컬렉션 담기는 저장과 따로 컬렉션 API로 합니다(서버의 저장 API는 컬렉션을 받지 않음).
 */
export function SavePlaceSheet(props: SavePlaceSheetProps) {
  return (
    <BottomSheet open={props.open} onClose={props.onClose} showClose={false}>
      {props.open && <SaveFlow {...props} />}
    </BottomSheet>
  );
}

function initialStep({ places, currentPlace }: SavePlaceSheetProps): Step {
  if (currentPlace !== undefined && places.length > 1) return { name: "choose" };
  if (places.length === 1) return { name: "places", mode: "current" };
  return { name: "places", mode: "all" };
}

function SaveFlow(props: SavePlaceSheetProps) {
  const { places, currentPlace, onClose, source, onSaved } = props;
  const toast = useToast();
  const [step, setStep] = useState<Step>(() => initialStep(props));
  const { data: saved = [] } = useSavedPlaces();
  // 남의 장소를 가져와 복제본으로 저장했어도 원래 장소를 "이미 저장"으로 봅니다 (#509)
  const savedByPlace = useMemo(() => savedPlacesByPlaceId(saved), [saved]);
  const alreadyCount = places.filter((p) => savedByPlace.has(p.id)).length;

  const afterSave = (placeIds: string[], result: SaveResult) => {
    const { message, detail } = describeSaveResult(result);
    toast({ message, detail, action: { label: "내 지도", href: routes.map() } });
    setStep({ name: "collection", placeIds, result });
  };
  /** 저장한 뒤 닫으면(담기 · 건너뛰기 · ×) 저장 결과를 알립니다. 장소 직접 추가는 여기서 사진 단계로 넘어갑니다 (#301) */
  const close = () => {
    if (step.name === "collection") onSaved?.(step.result);
    onClose();
  };

  if (step.name === "choose") {
    return (
      <div className="pb-2">
        <SheetHeader title="어떤 장소를 찜콩할까요?" description="사진마다 연결된 장소가 달라요." onClose={onClose} />
        <div className="space-y-2">
          <ChoiceCard
            disabled={!currentPlace}
            icon={currentPlace ? <MapPin size={20} /> : <MapPinOff size={20} />}
            title="현재 장소 찜콩하기"
            description={
              currentPlace
                ? `${currentPlace.name} · 지금 보고 있는 사진`
                : "이 사진에는 연결된 장소가 없어요"
            }
            onClick={() => setStep({ name: "places", mode: "current" })}
          />
          <ChoiceCard
            icon={<MapPin size={20} />}
            title="전체 장소 찜콩하기"
            description={`중복 제외 ${places.length}곳${alreadyCount ? ` · 이미 저장된 장소 ${alreadyCount}곳` : ""}`}
            onClick={() => setStep({ name: "places", mode: "all" })}
          />
        </div>
        <p className="mt-4 text-[12px] text-ink-faint">게시물 저장(북마크)과는 별개로, 실제 장소를 내 지도에 저장해요.</p>
      </div>
    );
  }

  if (step.name === "collection") {
    return (
      <div className="pb-[env(safe-area-inset-bottom)]">
        <SheetHeader
          title="컬렉션에도 담을까요?"
          description={step.placeIds.length === 1 ? undefined : `내 지도에 저장한 ${step.placeIds.length}곳을 함께 담아요`}
          onClose={close}
        />
        {step.placeIds.length === 1 && (
          <div className="mb-4 rounded-card bg-soft px-4 py-3">
            <div className="text-[15px] font-bold">{places.find((p) => p.id === step.placeIds[0])?.name}</div>
            <div className="mt-0.5 text-[12px] text-ink-sub">내 지도에 있어요</div>
          </div>
        )}
        <CollectionAddStep placeIds={step.placeIds} onDone={close} />
      </div>
    );
  }

  const onBack = initialStep(props).name === "choose" ? () => setStep({ name: "choose" }) : undefined;
  if (step.mode === "current") {
    const target = currentPlace ?? places[0];
    if (!target) return null;
    return (
      <SingleSave
        place={target}
        source={source}
        onClose={onClose}
        onBack={onBack}
        onSaved={(result) => afterSave([target.id], result)}
      />
    );
  }
  return (
    <PlacesStep
      targets={places}
      savedByPlace={savedByPlace}
      source={source}
      onClose={onClose}
      onBack={onBack}
      onSaved={afterSave}
    />
  );
}

/**
 * 장소 하나: 찜콩을 누른 것이 곧 저장이라 시트를 열면 바로 저장합니다.
 * 이미 저장된 장소도 같은 요청을 보냅니다. 서버가 다시 만들지 않고 linkedPlaceIds로 알려 줍니다.
 */
function SingleSave({
  place,
  source,
  onClose,
  onBack,
  onSaved,
}: {
  place: SaveCandidate;
  source?: SavePlacesInput["source"];
  onClose: () => void;
  onBack?: () => void;
  onSaved: (result: SaveResult) => void;
}) {
  const save = useSavePlaces();
  const started = useRef(false);
  const run = () => {
    save.mutate({ placeIds: [place.id], collectionIds: [], source }, { onSuccess: onSaved });
  };
  useEffect(() => {
    // 개발 모드에서 effect가 두 번 돌아도 한 번만 저장합니다
    if (started.current) return;
    started.current = true;
    run();
    // eslint-disable-next-line react-hooks/exhaustive-deps -- 시트를 열 때 한 번만 저장합니다
  }, []);

  return (
    <div className="pb-[env(safe-area-inset-bottom)]">
      <SheetHeader title="내 지도에 저장" onClose={onClose} onBack={onBack} />
      <div className="mb-4 rounded-card bg-soft px-4 py-3">
        <div className="text-[15px] font-bold">{place.name}</div>
        <div className="mt-0.5 text-[12px] text-ink-sub">{save.isError ? "저장하지 못했어요" : "저장하는 중…"}</div>
      </div>
      {save.isError && (
        <>
          <Notice tone="danger">{errorMessage(save.error)}</Notice>
          <Button block className="mt-4 mb-3" onClick={run} loading={save.isPending}>
            다시 시도
          </Button>
        </>
      )}
    </div>
  );
}

/** 게시물 속 여러 장소: 저장할 장소를 고른 뒤 저장합니다. 이미 저장된 장소는 다시 만들지 않습니다. */
function PlacesStep({
  targets,
  savedByPlace,
  source,
  onClose,
  onBack,
  onSaved,
}: {
  targets: SaveCandidate[];
  savedByPlace: Map<string, unknown>;
  source?: SavePlacesInput["source"];
  onClose: () => void;
  onBack?: () => void;
  onSaved: (placeIds: string[], result: SaveResult) => void;
}) {
  const save = useSavePlaces();
  const [selectedPlaces, setSelectedPlaces] = useState<string[]>(targets.map((p) => p.id));
  const togglePlace = (id: string) =>
    setSelectedPlaces((prev) => (prev.includes(id) ? prev.filter((p) => p !== id) : [...prev, id]));
  const count = selectedPlaces.length;

  return (
    <div className="pb-[env(safe-area-inset-bottom)]">
      <SheetHeader
        title={`게시물 속 장소 ${targets.length}곳`}
        description="사진 순서 · 중복 장소는 한 번만 저장돼요. 저장한 뒤 컬렉션을 고를 수 있어요."
        onClose={onClose}
        onBack={onBack}
      />
      <div className="-mx-3 mb-3">
        {targets.map((p) => {
          const already = savedByPlace.has(p.id);
          return (
            <SelectRow
              key={p.id}
              checked={selectedPlaces.includes(p.id)}
              onToggle={() => togglePlace(p.id)}
              title={p.name}
              description={already ? "이미 저장됨" : `${p.region} · 새로 저장`}
              trailing={already ? <Badge tone="neutral">저장됨</Badge> : null}
            />
          );
        })}
      </div>

      {save.isError && (
        <Notice tone="danger" className="mt-3">
          {errorMessage(save.error)}
        </Notice>
      )}

      <Button
        block
        className="mt-4 mb-3"
        onClick={() =>
          save.mutate({ placeIds: selectedPlaces, collectionIds: [], source }, { onSuccess: (result) => onSaved(selectedPlaces, result) })
        }
        loading={save.isPending}
        disabled={count === 0}
      >
        선택한 {count}곳 저장
      </Button>
    </div>
  );
}

function SheetHeader({
  title,
  description,
  onClose,
  onBack,
}: {
  title: string;
  description?: string;
  onClose: () => void;
  onBack?: () => void;
}) {
  return (
    <div className="mb-4 flex items-start gap-2 pt-1">
      <div className="min-w-0 flex-1">
        {onBack && (
          <button type="button" onClick={onBack} className="mb-1 text-[12px] font-medium text-ink-sub">
            ← 다시 선택
          </button>
        )}
        <h2 className="text-[18px] font-bold">{title}</h2>
        {description && <p className="mt-1 text-[13px] text-ink-sub">{description}</p>}
      </div>
      <button type="button" onClick={onClose} aria-label="닫기" className="-mr-2 inline-flex size-10 items-center justify-center rounded-full text-[22px] leading-none text-ink active:bg-fill">
        ×
      </button>
    </div>
  );
}

function ChoiceCard({
  icon,
  title,
  description,
  onClick,
  disabled,
}: {
  icon: React.ReactNode;
  title: string;
  description: string;
  onClick: () => void;
  disabled?: boolean;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      className={cn(
        "flex w-full items-center gap-3 rounded-card px-4 py-4 text-left transition-colors",
        disabled ? "cursor-not-allowed bg-fill text-ink-faint" : "bg-soft active:bg-selected",
      )}
    >
      <span className={cn("shrink-0", disabled ? "text-ink-faint" : "text-primary-deep")}>{icon}</span>
      <span className="min-w-0 flex-1">
        <span className="block text-[15px] font-bold">{title}</span>
        <span className={cn("mt-0.5 block text-[12px]", disabled ? "text-ink-faint" : "text-ink-sub")}>{description}</span>
      </span>
      {!disabled && <ChevronRight size={18} className="shrink-0 text-ink-faint" />}
    </button>
  );
}
