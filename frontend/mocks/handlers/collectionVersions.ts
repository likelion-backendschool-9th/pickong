import { canReadCollection, db } from "../db.ts";
import type { CollectionVersionRow } from "../fixtures/types.ts";
import { HttpError, type Route } from "../router.ts";
import { requireUser } from "./auth.ts";

/**
 * 판매 버전 목록 · 상세 (#290 · #291, common 5.22). 백엔드처럼 로그인 필수 · 소유자 전용입니다.
 * 볼 수 있는 남의 컬렉션은 403 COLLECTION_VERSIONS_OWNER_ONLY, 볼 수 없으면 404 COLLECTION_NOT_FOUND입니다.
 */
function ownedCollectionId(id: string, userId: string) {
  const c = db.collections.find((col) => col.id === id);
  if (!c || !canReadCollection(c, userId)) {
    throw new HttpError(404, "COLLECTION_NOT_FOUND", "컬렉션을 찾을 수 없어요.");
  }
  if (c.ownerId !== userId) {
    throw new HttpError(403, "COLLECTION_VERSIONS_OWNER_ONLY", "판매 버전은 내 컬렉션에서만 볼 수 있어요.");
  }
  return c.id;
}

/** 1 이상 정수의 표준 표기만 받습니다 (백엔드와 같이 "01", "+1"은 없는 번호). */
function versionNoOrNull(raw: string) {
  return /^[1-9]\d{0,8}$/.test(raw) ? Number(raw) : null;
}

const summaryDto = (v: CollectionVersionRow) => ({
  versionNo: v.versionNo,
  title: v.title,
  description: v.description,
  placeCount: v.places.length,
  createdAt: v.createdAt,
});

export const collectionVersionRoutes: Route[] = [
  {
    method: "GET",
    path: "/api/v1/collections/:id/versions",
    includeErrorStatus: true,
    handler: (ctx) => {
      const id = ownedCollectionId(ctx.params.id, requireUser(ctx));
      return db.collectionVersions
        .filter((v) => v.collectionId === id)
        .sort((a, b) => b.versionNo - a.versionNo)
        .map(summaryDto);
    },
  },
  {
    method: "GET",
    path: "/api/v1/collections/:id/versions/:versionNo",
    includeErrorStatus: true,
    handler: (ctx) => {
      const id = ownedCollectionId(ctx.params.id, requireUser(ctx));
      const versionNo = versionNoOrNull(ctx.params.versionNo);
      const v = db.collectionVersions.find((row) => row.collectionId === id && row.versionNo === versionNo);
      if (!v) throw new HttpError(404, "COLLECTION_VERSION_NOT_FOUND", "판매 버전을 찾을 수 없어요.");
      return {
        ...summaryDto(v),
        pinColor: v.pinColor,
        pinIcon: v.pinIcon,
        places: v.places.map((p, position) => ({ position, ...p })),
      };
    },
  },
];
