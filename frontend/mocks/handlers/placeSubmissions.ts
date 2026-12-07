import { randomUUID } from "node:crypto";
import { db, findPlace, findUser } from "../db.ts";
import { placeSubmissions, type PlaceSubmissionRow } from "../fixtures/placeSubmissions.ts";
import type { PlaceRow } from "../fixtures/types.ts";
import { PLACE_CATEGORIES } from "../lib/placeCategories.ts";
import { HttpError, RawResponse, type Ctx, type Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";
import { currentUserId, requireUser } from "./auth.ts";

const submissions = structuredClone(placeSubmissions);
const uuid = /^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i;

function isSubmissionSource(place: PlaceRow | undefined, userId: string | null): place is PlaceRow {
  return !!place && !!userId && place.isCustom === true && place.ownerId === userId &&
    place.visibility === "PRIVATE" && uuid.test(place.id);
}

function hasActiveSubmission(id: string) {
  return submissions.some((row) => row.sourcePlaceId === id &&
    (row.status === "PENDING" || row.status === "APPROVED"));
}

export function canSubmitPlace(place: PlaceRow | undefined, userId: string | null) {
  return isSubmissionSource(place, userId) && !hasActiveSubmission(place.id);
}

/** 본인 장소를 원본으로 한 가장 최근 제보. 제보한 적이 없거나 남의 장소면 null (#519, 백엔드와 같은 규칙) */
export function latestSubmission(place: PlaceRow | undefined, userId: string | null) {
  if (!place || !userId || place.ownerId !== userId) return null;
  // 새 제보는 배열 앞에 넣으므로, 접수 시각이 같으면 앞쪽(나중에 접수한 쪽)을 씁니다
  let latest: PlaceSubmissionRow | null = null;
  for (const row of submissions) {
    if (row.sourcePlaceId === place.id && (!latest || row.submittedAt > latest.submittedAt)) latest = row;
  }
  return latest ? { status: latest.status, rejectReason: latest.status === "REJECTED" ? latest.rejectReason : null } : null;
}

function placeFrom(row: PlaceSubmissionRow, id: string, legacy = false): PlaceRow {
  return {
    id, name: row.name, address: row.address ?? "", region: row.region, lat: row.lat, lng: row.lng,
    category: row.category, isCustom: legacy, ownerId: legacy ? row.submitterId : null,
    visibility: "PUBLIC", description: row.description ?? "", imageUrl: row.imageUrl, businessHours: null,
  };
}

// 이전 승인 시드의 공개 장소 유형과 식별자는 유지합니다.
for (const row of submissions) {
  if (row.status !== "APPROVED" || !row.placeId || findPlace(row.placeId)) continue;
  db.places.push(placeFrom(row, row.placeId, true));
}

function toDto(row: PlaceSubmissionRow) {
  const user = findUser(row.submitterId);
  return {
    id: row.id,
    name: row.name,
    category: row.category,
    address: row.address,
    lat: row.lat,
    lng: row.lng,
    description: row.description,
    imageUrl: row.imageUrl,
    submitter: user ? { id: user.id, username: user.username, nickname: user.nickname } : null,
    submittedAt: row.submittedAt,
    status: row.status,
    reviewedAt: row.reviewedAt,
    rejectReason: row.rejectReason,
    placeId: row.placeId,
  };
}

function findSubmission(id: string) {
  const row = submissions.find((item) => item.id === id);
  if (row) return row;
  if (!/^[1-9]\d*$/.test(id)) invalidInput();
  throw new HttpError(404, "PLACE_SUBMISSION_NOT_FOUND", "제보를 찾을 수 없어요.");
}

function assertPending(row: PlaceSubmissionRow) {
  if (row.status !== "PENDING") throw new HttpError(409, "ALREADY_REVIEWED", "이미 처리한 제보예요.");
}

function validLocation({ lat, lng }: Pick<PlaceRow, "lat" | "lng">) {
  return Number.isFinite(lat) && Number.isFinite(lng) && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
}

function invalidInput(): never {
  throw new HttpError(400, "INVALID_INPUT", "요청 형식을 확인해 주세요.");
}

function text(value: unknown) {
  if (value === null || value === undefined) return "";
  if (typeof value !== "string") invalidInput();
  return value.trim();
}

function assertCsrf(ctx: Ctx) {
  const token = ctx.cookies["XSRF-TOKEN"];
  if (token && token === ctx.headers["x-xsrf-token"]) return;
  const cookies = token ? [] : ["XSRF-TOKEN=" + randomUUID() + "; Path=/; SameSite=Lax"];
  throw new HttpError(403, "INVALID_CSRF_TOKEN", "요청을 확인할 수 없어요. 페이지를 새로고침한 뒤 다시 시도해 주세요.", cookies);
}

function adminRoute(route: Route): Route {
  const protectedRoute = requireAdmin(route);
  return {
    ...protectedRoute,
    includeErrorStatus: true,
    handler: (ctx) => {
      if (route.method === "POST") assertCsrf(ctx);
      try {
        return protectedRoute.handler(ctx);
      } catch (error) {
        if (error instanceof HttpError && error.status === 401 && currentUserId(ctx)) {
          throw new HttpError(403, "FORBIDDEN", "접근 권한이 없어요.");
        }
        throw error;
      }
    },
  };
}

export const placeSubmissionRoutes: Route[] = [
  adminRoute({
    method: "GET",
    path: "/api/v1/admin/place-submissions",
    delay: 250,
    handler: () => submissions.map(toDto),
  }),
  adminRoute({
    method: "GET",
    path: "/api/v1/admin/place-submissions/:id",
    handler: ({ params }) => toDto(findSubmission(params.id)),
  }),
  adminRoute({
    method: "POST",
    path: "/api/v1/admin/place-submissions/:id/approve",
    delay: 300,
    handler: ({ params }) => {
      const row = findSubmission(params.id);
      assertPending(row);
      if (!validLocation(row)) throw new HttpError(400, "SUBMISSION_NO_LOCATION", "좌표가 없어 승인할 수 없어요.");
      const placeId = randomUUID();
      db.places.push(placeFrom(row, placeId));
      row.status = "APPROVED";
      row.reviewedAt = new Date().toISOString();
      row.placeId = placeId;
      return toDto(row);
    },
  }),
  adminRoute({
    method: "POST",
    path: "/api/v1/admin/place-submissions/:id/reject",
    delay: 300,
    handler: ({ params, body }) => {
      const row = findSubmission(params.id);
      assertPending(row);
      const reason = text(body?.reason);
      if (!reason) throw new HttpError(400, "REJECT_REASON_REQUIRED", "반려 사유를 입력해 주세요.");
      if ([...reason].length > 200) throw new HttpError(400, "REJECT_REASON_TOO_LONG", "반려 사유는 200자까지 쓸 수 있어요.");
      row.status = "REJECTED";
      row.reviewedAt = new Date().toISOString();
      row.rejectReason = reason;
      return toDto(row);
    },
  }),
  {
    method: "POST",
    path: "/api/v1/place-submissions",
    delay: 400,
    includeErrorStatus: true,
    handler: (ctx) => {
      assertCsrf(ctx);
      const submitterId = requireUser(ctx);
      const { body } = ctx;
      if (typeof body?.sourcePlaceId !== "string" || !uuid.test(body.sourcePlaceId)) invalidInput();
      const source = findPlace(body.sourcePlaceId.toLowerCase());
      if (!isSubmissionSource(source, submitterId)) {
        throw new HttpError(404, "PLACE_NOT_FOUND", "장소를 찾을 수 없어요.");
      }
      if (!validLocation(source)) throw new HttpError(400, "INVALID_COORDINATES", "위치를 지정해 주세요.");
      const name = text(body.name);
      if (!name) throw new HttpError(400, "SUBMISSION_NAME_REQUIRED", "장소 이름을 입력해 주세요.");
      if ([...name].length > 40) throw new HttpError(400, "NAME_TOO_LONG", "장소 이름은 40자까지 쓸 수 있어요.");
      const categoryCode = text(body.category);
      if (!categoryCode) throw new HttpError(400, "CATEGORY_REQUIRED", "카테고리를 선택해 주세요.");
      const description = text(body.description);
      if ([...description].length > 200) throw new HttpError(400, "DESCRIPTION_TOO_LONG", "설명은 200자까지 쓸 수 있어요.");
      const category = PLACE_CATEGORIES.find((value) => value === categoryCode);
      if (!category) throw new HttpError(400, "INVALID_CATEGORY", "카테고리를 다시 선택해 주세요.");
      if (hasActiveSubmission(source.id)) {
        throw new HttpError(409, "PLACE_SUBMISSION_ALREADY_EXISTS", "이미 제보한 장소예요.");
      }
      const row: PlaceSubmissionRow = {
        id: String(submissions.length + 1),
        sourcePlaceId: source.id,
        name, category,
        address: text(source.address) || null,
        region: source.region,
        lat: source.lat,
        lng: source.lng,
        description: description || null,
        imageUrl: null,
        submitterId,
        submittedAt: new Date().toISOString(),
        status: "PENDING",
        reviewedAt: null,
        rejectReason: null,
        placeId: null,
      };
      // 검사와 삽입 사이에 await가 없어 같은 Mock 프로세스에서 활성 제보가 중복되지 않습니다.
      submissions.unshift(row);
      return new RawResponse(201, { "Content-Type": "application/json; charset=utf-8" }, JSON.stringify(toDto(row)));
    },
  },
];
