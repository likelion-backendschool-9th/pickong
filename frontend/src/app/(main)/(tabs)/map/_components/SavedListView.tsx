"use client";

import { Camera, CheckCircle2, Flag, FolderInput, Trash2, Undo2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useMyCollections } from "@/entities/collection";
import { PlaceListItem, placeWithDisplayPhoto, useDeleteSavedPlaces, useUpdateSavedPlaces, type SavedPlace } from "@/entities/place";
import { CollectionPicker } from "@/features/save-place";
import { SavedPlacePhotoEditor } from "@/features/saved-place-photo";
import { routes } from "@/shared/config/routes";
import { isUuid } from "@/shared/lib/uuid";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { CheckMark, Chip, Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, Notice } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import type { SavedPlaceFilter } from "../_lib/filterSavedPlaces";
import { bulkVisitTarget } from "../_lib/visitStatus";

type Action = "collection" | "delete" | "photo" | null;

const managementButtonClass =
  "h-12! w-full min-w-0 flex-col gap-1! px-0.5! text-[11px]! leading-none whitespace-nowrap " +
  "disabled:bg-fill disabled:text-ink-faint focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-deep sm:text-xs!";

/** 저장 장소 목록: 지도와 같은 데이터. 선택 관리로 컬렉션 변경 · 방문 상태 변경 · 사진(한 곳만, #301) · 삭제 */
export function SavedListView({
  saved,
  total,
  filter,
  onFilter,
}: {
  saved: SavedPlace[];
  total: number;
  filter: SavedPlaceFilter;
  onFilter: (patch: Partial<SavedPlaceFilter>) => void;
}) {
  const [managing, setManaging] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const [action, setAction] = useState<Action>(null);
  const { data: collections = [] } = useMyCollections();
  const update = useUpdateSavedPlaces();
  const toast = useToast();

  const toggle = (id: string) => setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]));
  const finish = () => {
    setSelected([]);
    setManaging(false);
    setAction(null);
  };
  /** 사진은 한 곳씩만 다룹니다 (장소당 1장, 여러 곳 한꺼번에 올리기는 보류) */
  const photoTarget = selected.length === 1 ? saved.find((s) => s.id === selected[0]) ?? null : null;
  const submitPlaceId = photoTarget?.canSubmitPlace === true && isUuid(photoTarget.place.id) ? photoTarget.place.id : null;
  const collectionNames = (ids: string[]) =>
    ids.map((id) => collections.find((c) => c.id === id)?.title).filter(Boolean).join(", ");

  // 고른 곳이 모두 방문 완료면 [방문 취소](가고 싶은 곳으로 되돌림), 아니면 [방문 완료]
  const visitTarget = bulkVisitTarget(saved.filter((s) => selected.includes(s.id)));
  const changeVisit = () =>
    update.mutate(
      { ids: selected, visitStatus: visitTarget },
      {
        onSuccess: () => {
          toast({
            message:
              visitTarget === "VISITED"
                ? `${selected.length}곳을 방문 완료로 표시했어요`
                : `${selected.length}곳을 가고 싶은 곳으로 되돌렸어요`,
          });
          finish();
        },
      },
    );

  return (
    <div>
      <div className="flex items-center justify-between px-4 pt-1">
        <Tabs
          size="sm"
          items={[
            { value: "ALL", label: `전체 ${total}` },
            { value: "WANT_TO_GO", label: "가고 싶은 곳" },
            { value: "VISITED", label: "방문 완료" },
          ]}
          value={filter.visit}
          onChange={(v) => onFilter({ visit: v })}
        />
        <Chip selected={managing} onClick={() => (managing ? finish() : setManaging(true))}>
          {managing ? "완료" : "선택 관리"}
        </Chip>
      </div>
      <p className="px-4 pt-2 text-[12px] text-ink-faint">최근 저장순 · {saved.length}곳</p>

      {total === 0 ? (
        <EmptyState title="아직 저장한 장소가 없어요" description="위에서 장소를 검색하거나 지도에서 골라 찜콩해 보세요." />
      ) : saved.length === 0 ? (
        <EmptyState title="조건에 맞는 장소가 없어요" description="필터를 바꾸거나 검색어를 지워 보세요." />
      ) : (
        <ul className={managing ? "divide-y divide-line px-4 pb-20" : "divide-y divide-line px-4 pb-24"}>
          {saved.map((s) => (
            <li key={s.id} className="flex items-center gap-3">
              {managing && (
                <button type="button" role="checkbox" aria-checked={selected.includes(s.id)} aria-label={`${s.place.name} 선택`} onClick={() => toggle(s.id)} className="py-3">
                  <CheckMark checked={selected.includes(s.id)} round />
                </button>
              )}
              <div className="min-w-0 flex-1">
                {managing ? (
                  <PlaceListItem
                    place={placeWithDisplayPhoto(s)}
                    onClick={() => toggle(s.id)}
                    meta={collectionNames(s.collectionIds) || "컬렉션 없음"}
                  />
                ) : (
                  <Link href={routes.place(s.place.id)}>
                    <PlaceListItem
                      place={placeWithDisplayPhoto(s)}
                      meta={`${collectionNames(s.collectionIds) || "컬렉션 없음"} · ${s.source.label}`}
                      trailing={s.visitStatus === "VISITED" ? <Badge tone="neutral">방문 완료</Badge> : null}
                    />
                  </Link>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}

      {managing && (
        <div
          role="group"
          aria-label="선택 장소 관리"
          className="fixed inset-x-0 bottom-[calc(61px+env(safe-area-inset-bottom))] z-30 mx-auto w-full max-w-[480px] border-t border-line bg-bg px-3 py-2"
        >
          <p className="mb-1.5 flex items-center justify-between gap-2 text-[13px] leading-4 font-bold">
            <span>선택한 장소 {selected.length}곳</span>
            {selected.length > 1 && <span className="text-[11px] font-normal text-ink-sub">사진은 한 곳만 선택해 주세요</span>}
          </p>
          <div className="grid grid-cols-5 gap-1.5">
            <Button size="sm" variant="secondary" className={managementButtonClass} disabled={!selected.length}
              onClick={() => setAction("collection")} icon={<FolderInput size={16} aria-hidden />}>
              컬렉션
            </Button>
            <Button size="sm" variant="secondary" className={managementButtonClass} disabled={!selected.length}
              loading={update.isPending} onClick={changeVisit} icon={visitTarget === "VISITED" ? <CheckCircle2 size={16} aria-hidden /> : <Undo2 size={16} aria-hidden />}>
              {visitTarget === "VISITED" ? "방문 완료" : "방문 취소"}
            </Button>
            <Button size="sm" variant="secondary" className={managementButtonClass} disabled={!photoTarget}
              onClick={() => setAction("photo")} icon={<Camera size={16} aria-hidden />}
              aria-label={photoTarget ? "사진" : "사진 (한 곳만 골라 주세요)"}>
              사진
            </Button>
            {submitPlaceId ? (
              <ButtonLink href={routes.submitPlace(submitPlaceId)} size="sm" variant="secondary"
                className={managementButtonClass} icon={<Flag size={16} aria-hidden />}>
                장소 제보
              </ButtonLink>
            ) : (
              <Button size="sm" variant="secondary" className={managementButtonClass} icon={<Flag size={16} aria-hidden />}
                disabled title="제보 가능한 장소 한 곳을 선택해 주세요.">
                장소 제보
              </Button>
            )}
            <Button size="sm" variant="danger" className={managementButtonClass} disabled={!selected.length}
              onClick={() => setAction("delete")} icon={<Trash2 size={16} aria-hidden />}>
              삭제
            </Button>
          </div>
        </div>
      )}

      <BottomSheet open={action === "collection"} onClose={() => setAction(null)} title={`${selected.length}곳을 컬렉션에 추가`}>
        {action === "collection" && <MoveToCollection ids={selected} onDone={finish} />}
      </BottomSheet>
      <BottomSheet open={action === "photo" && !!photoTarget} onClose={() => setAction(null)} title={photoTarget ? `${photoTarget.place.name} · 내 사진` : "내 사진"}>
        {/* 사진을 바꿔도 선택 관리는 그대로 두어, 다른 장소를 이어서 고를 수 있습니다 */}
        {action === "photo" && photoTarget && (
          <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
            <SavedPlacePhotoEditor saved={photoTarget} />
          </div>
        )}
      </BottomSheet>
      <BottomSheet open={action === "delete"} onClose={() => setAction(null)} title={`${selected.length}곳을 내 지도에서 삭제할까요?`}>
        {action === "delete" && <ConfirmDelete ids={selected} onDone={finish} onCancel={() => setAction(null)} />}
      </BottomSheet>
    </div>
  );
}

function MoveToCollection({ ids, onDone }: { ids: string[]; onDone: () => void }) {
  const [collectionIds, setCollectionIds] = useState<string[]>([]);
  const [mode, setMode] = useState<"add" | "move">("add");
  const update = useUpdateSavedPlaces();
  const toast = useToast();
  return (
    <div className="pb-[env(safe-area-inset-bottom)]">
      <Tabs
        size="sm"
        className="mb-3"
        items={[
          { value: "add", label: "기존 컬렉션 유지 + 추가" },
          { value: "move", label: "선택한 컬렉션으로 이동" },
        ]}
        value={mode}
        onChange={setMode}
      />
      <CollectionPicker selected={collectionIds} onChange={setCollectionIds} />
      <Button
        block
        className="mt-4 mb-3"
        disabled={collectionIds.length === 0}
        loading={update.isPending}
        onClick={() =>
          update.mutate(
            mode === "add" ? { ids, addCollectionIds: collectionIds } : { ids, setCollectionIds: collectionIds },
            { onSuccess: () => { toast({ message: mode === "add" ? "컬렉션에 추가했어요" : "컬렉션을 옮겼어요" }); onDone(); } },
          )
        }
      >
        {mode === "add" ? "컬렉션에 추가" : "컬렉션 이동"}
      </Button>
    </div>
  );
}

function ConfirmDelete({ ids, onDone, onCancel }: { ids: string[]; onDone: () => void; onCancel: () => void }) {
  const remove = useDeleteSavedPlaces();
  const toast = useToast();
  return (
    <div className="pb-[calc(12px+env(safe-area-inset-bottom))]">
      <Notice tone="warning">삭제한 장소는 내 지도와 모든 컬렉션에서 빠져요. 일정에 넣어 둔 장소는 그대로 남아요.</Notice>
      <div className="mt-4 grid grid-cols-2 gap-2">
        <Button variant="outline" onClick={onCancel}>취소</Button>
        <Button
          variant="danger"
          loading={remove.isPending}
          onClick={() => remove.mutate(ids, { onSuccess: () => { toast({ message: `${ids.length}곳을 삭제했어요` }); onDone(); } })}
        >
          삭제
        </Button>
      </div>
    </div>
  );
}
