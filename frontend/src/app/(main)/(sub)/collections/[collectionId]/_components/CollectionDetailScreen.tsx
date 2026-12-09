"use client";

import { Pencil, Plus, Share2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { paidRatingText, paidSalesText, useCollection, useReorderCollectionPlaces } from "@/entities/collection";
import { PlaceListItem } from "@/entities/place";
import { SavePlaceButton } from "@/features/save-place";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { visibilityLabel } from "@/shared/config/visibility";
import { formatWon } from "@/shared/lib/money";
import { applyOrder, isSameOrder, moveId } from "@/shared/lib/order";
import { fitPlaces, MapView } from "@/shared/map";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Badge, EmptyState, ErrorState, Notice, Photo, Skeleton } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { SortableList } from "@/shared/ui/SortableList";
import { ClosedLock } from "@/shared/ui/VisibilityIcon";
import { useToast } from "@/shared/ui/Toast";
import { AddPlacesSheet } from "./AddPlacesSheet";
import { CollectionRatingPicker } from "./CollectionRatingPicker";
import { CollectionSaleControls } from "./CollectionSaleControls";

/**
 * 컬렉션 상세 (공유 링크). 다른 사람의 공개 컬렉션에서도 장소를 내 지도에 저장할 수 있습니다.
 * 유료 컬렉션을 아직 사지 않았으면 미리보기 장소만 보이고, 나머지는 잠겨 있어 구매 후 열람합니다.
 */
export function CollectionDetailScreen({ id }: { id: string }) {
  const { data: c, isPending, isError, error, isSignedIn } = useCollection(id);
  const [mapOpen, setMapOpen] = useState(false);
  const [adding, setAdding] = useState(false);
  /** 소유자가 끌어서 바꾼 장소 순서(장소 id). null이면 서버 순서. '위치 변경 완료'로 저장하기 전까지는 화면에만 있음 */
  const [order, setOrder] = useState<string[] | null>(null);
  const reorder = useReorderCollectionPlaces(id);
  const toast = useToast();
  const router = useRouter();
  const orderChanged = !!c?.isMine && !isSameOrder(c.places, order);
  /** 순서를 바꾼 채 나가려 할 때 미뤄 둔 이동. 있으면 "순서 변경을 그만둘까요?"를 띄움 */
  const [pendingExit, setPendingExit] = useState<(() => void) | null>(null);

  // 새로고침 · 탭 닫기: 브라우저 기본 확인 창 (게시물 작성 화면과 같음, #335)
  useEffect(() => {
    if (!orderChanged) return;
    const warn = (e: BeforeUnloadEvent) => {
      e.preventDefault();
      e.returnValue = "";
    };
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [orderChanged]);

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError || !c) return <ErrorState message={errorMessage(error)} />;

  const places = c.isMine ? applyOrder(c.places, order) : c.places;
  /** 화면을 떠나는 이동: 저장하지 않은 순서가 있으면 먼저 묻고, 없으면 바로 이동 */
  const leave = (go: () => void) => {
    if (orderChanged) setPendingExit(() => go);
    else go();
  };
  const back = () => {
    if (window.history.length > 1) router.back();
    else router.push(routes.collections());
  };
  const move = (activeId: string, overId: string) => setOrder(moveId(places.map((p) => p.id), activeId, overId));
  const revertOrder = () => {
    setOrder(null);
    reorder.reset();
  };
  const saveOrder = () =>
    reorder.mutate(
      places.map((p) => p.id),
      {
        onSuccess: () => {
          // 다시 불러온 서버 순서가 곧 저장한 순서
          setOrder(null);
          toast({ message: "장소 순서를 바꿨어요" });
        },
      },
    );

  const renderPlace = (p: (typeof places)[number]) => (
    <PlaceListItem
      place={p}
      onClick={() => leave(() => router.push(routes.place(p.id)))}
      meta={p.savedByMe ? "내 지도에 저장됨" : undefined}
      trailing={isSignedIn ? (
        <SavePlaceButton place={p} source={c.isLocked ? undefined : { type: "COLLECTION", refId: c.id, label: `${c.owner.username}님의 ‘${c.title}’에서 발견` }} />
      ) : undefined}
    />
  );

  const share = async () => {
    const url = window.location.href;
    try {
      if (navigator.share) await navigator.share({ title: c.title, url });
      else {
        await navigator.clipboard.writeText(url);
        toast({ message: "컬렉션 링크를 복사했어요" });
      }
    } catch {
      /* 취소 */
    }
  };

  return (
    <Screen>
      <TopBar
        title={c.isMine ? "내 컬렉션" : c.price !== null ? "유료 컬렉션" : "공개 컬렉션"}
        backHref={routes.collections()}
        onBack={() => leave(back)}
      />
      {c.coverImageUrl && (
        <div className="relative aspect-[2/1] w-full bg-fill">
          <Photo src={c.coverImageUrl} alt="" priority />
        </div>
      )}
      <div className="px-5 pt-4">
        <div className="flex items-center gap-2">
          <h2 className="min-w-0 truncate text-[22px] font-bold">{c.title}</h2>
          {c.price !== null && (c.isPurchased ? <Badge tone="neutral">구매함</Badge> : <Badge>{formatWon(c.price)}</Badge>)}
        </div>
        <p className="mt-1 text-[12px] text-ink-sub">
          <Link
            href={routes.user(c.owner.username)}
            onClick={(e) => {
              if (!orderChanged) return;
              e.preventDefault();
              leave(() => router.push(routes.user(c.owner.username)));
            }}
            className="font-bold text-ink"
          >{c.owner.username}</Link> · {c.placeCount}곳 ·{" "}
          {c.price !== null ? "유료 컬렉션 · 전체 공개" : visibilityLabel(c.visibility)}
        </p>
        {c.price !== null && (
          <p className="mt-1 text-[12px] text-ink-sub">
            {paidRatingText(c.ratingAverage, c.ratingCount)} · {paidSalesText(c.salesCount)}
          </p>
        )}
        {c.price !== null && c.isPurchased && <CollectionRatingPicker collectionId={c.id} myRating={c.myRating} />}
        {c.description && <p className="mt-3 text-[14px] leading-relaxed text-ink-sub">{c.description}</p>}

        {c.isMine && (c.saleStatus === "PAUSED" || c.saleStatus === "ON_SALE") && <CollectionSaleControls collection={c} />}
        {c.isMine && (
          <div className="mt-4 grid grid-cols-2 gap-2">
            <Button variant="secondary" size="md" icon={<Plus size={17} />} onClick={() => setAdding(true)}>
              장소 추가
            </Button>
            <Button variant="outline" size="md" icon={<Pencil size={16} />} onClick={() => leave(() => router.push(routes.editCollection(c.id)))}>
              컬렉션 수정
            </Button>
          </div>
        )}

        <button
          type="button"
          onClick={() => setMapOpen((v) => !v)}
          className="mt-4 flex w-full items-center justify-between rounded-card bg-soft px-4 py-3.5 text-left text-[13px] font-bold text-primary-deep"
          aria-expanded={mapOpen}
        >
          {c.isLocked ? `미리보기 ${c.places.length}곳` : `장소 ${c.places.length}곳`} {mapOpen ? "지도 접기" : "지도 보기 →"}
        </button>
        {mapOpen && (
          <MapView
            className="-mx-5 mt-3 h-64"
            // 담긴 장소가 모두 보이게 맞춥니다. 없으면 기본 지역에서 시작해 어느 지역 장소인지 알 수 없습니다 (#573)
            {...fitPlaces(places)}
            markers={places.map((p, i) => ({ id: p.id, position: p.location, label: String(i + 1), title: p.name }))}
          />
        )}

        {c.places.length === 0 ? (
          <EmptyState
            title="아직 담긴 장소가 없어요"
            description={c.isMine ? "장소 추가를 눌러 내 지도에 저장한 장소를 담아 보세요." : undefined}
          />
        ) : (
          <>
            {c.isMine && places.length > 1 && (
              <p className="mt-3 text-[12px] text-ink-faint">오른쪽 손잡이를 끌어 장소 순서를 바꿀 수 있어요.</p>
            )}
            {c.isMine ? (
              <SortableList items={places} onMove={move} renderItem={renderPlace} itemLabel={(p) => p.name} className="mt-3" />
            ) : (
              <ul className="mt-3 divide-y divide-line">
                {places.map((p) => (
                  <li key={p.id}>{renderPlace(p)}</li>
                ))}
              </ul>
            )}
            {reorder.isError && <Notice tone="danger" className="mt-3">{errorMessage(reorder.error)}</Notice>}
          </>
        )}

        {c.isLocked && c.lockedPlaceCount > 0 && (
          <div className="mt-2 rounded-card border border-dashed border-line px-4 py-5 text-center">
            <span className="mx-auto flex size-10 items-center justify-center rounded-full bg-fill text-ink-sub">
              <ClosedLock size={18} strokeWidth={2.25} />
            </span>
            <p className="mt-2 text-[15px] font-bold">{c.lockedPlaceCount}곳이 더 있어요</p>
            <p className="mt-1 text-[12px] text-ink-sub">
              {c.isPurchased ? "지금 보이는 장소는 미리보기예요. 구매한 내용은 구매 당시 스냅샷에서 볼 수 있어요." : "공개된 미리보기 장소만 볼 수 있어요."}
            </p>
          </div>
        )}
      </div>
      <BottomCta className={orderChanged || c.isLocked ? "grid grid-cols-[auto_1fr] gap-2" : undefined}>
        {orderChanged ? (
          <>
            <Button variant="outline" onClick={revertOrder} disabled={reorder.isPending}>
              되돌리기
            </Button>
            <Button block onClick={saveOrder} loading={reorder.isPending}>
              위치 변경 완료
            </Button>
          </>
        ) : c.isLocked ? (
          <>
            <Button variant="secondary" onClick={share} icon={<Share2 size={17} />} aria-label="컬렉션 공유하기" />
            {c.isPurchased && c.purchaseId ? (
              <ButtonLink href={routes.purchaseSnapshot(c.purchaseId)} block>
                구매 콘텐츠 보기
              </ButtonLink>
            ) : c.isMine ? (
              <Button block disabled>내 컬렉션은 구매할 수 없어요</Button>
            ) : c.saleStatus !== "ON_SALE" ? (
              <Button block disabled>지금은 판매하지 않아요</Button>
            ) : c.canPurchase && !isSignedIn ? (
              <ButtonLink href={routes.login()} block>로그인하고 구매하기</ButtonLink>
            ) : c.canPurchase ? (
              <ButtonLink href={routes.checkout(c.id)} block>구매하기</ButtonLink>
            ) : (
              <Button block disabled icon={<ClosedLock size={17} strokeWidth={2.25} />}>
                구매 기능 준비 중
              </Button>
            )}
          </>
        ) : (
          <Button block variant={c.isMine ? "primary" : "secondary"} onClick={share} icon={<Share2 size={17} />} disabled={c.visibility === "PRIVATE"}>
            {c.visibility === "PRIVATE" ? "비공개 컬렉션은 공유할 수 없어요" : "컬렉션 공유하기"}
          </Button>
        )}
      </BottomCta>
      <BottomSheet
        open={pendingExit !== null}
        onClose={() => setPendingExit(null)}
        title="순서 변경을 그만둘까요?"
        description="바꾼 장소 순서는 저장되지 않아요."
        footer={
          <div className="grid grid-cols-2 gap-2">
            <Button variant="outline" block onClick={() => setPendingExit(null)}>
              계속 바꾸기
            </Button>
            <Button
              variant="danger"
              block
              onClick={() => {
                const go = pendingExit;
                setPendingExit(null);
                setOrder(null);
                go?.();
              }}
            >
              그만두기
            </Button>
          </div>
        }
      >
        {null}
      </BottomSheet>
      {c.isMine && <AddPlacesSheet open={adding} onClose={() => setAdding(false)} collectionId={c.id} placeIds={c.places.map((p) => p.id)} />}
    </Screen>
  );
}
