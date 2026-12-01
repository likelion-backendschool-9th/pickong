import type { IncomingMessage, ServerResponse } from "node:http";
import { ADMIN_PLACE_MEDIA_ID_MAX, ADMIN_PLACE_PHOTO_MAX_BYTES } from "../../src/app/(admin)/admin/places/_lib/models.ts";
import { adminPlaceMedia, adminPlaceMediaUrl, adminPlacePutSize, confirmAdminPlaceMedia, issueAdminPlaceMedia, putAdminPlaceMedia, saveAdminPlaceMedia } from "../lib/adminPlaceMedia.ts";
import { HttpError, parseCookies, RawResponse, type Route } from "../router.ts";
import { requireAdminWrite } from "./adminAuth.ts";

const PREFIX = "/api/v1/admin/places/mock-media";
const UPLOAD_PATH = /^\/api\/v1\/admin\/media\/([1-9][0-9]{0,18})\/upload$/;
const MAX_BYTES = ADMIN_PLACE_PHOTO_MAX_BYTES;
const ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const MAX_LONG = BigInt(ADMIN_PLACE_MEDIA_ID_MAX);

function parsePresignedJson(text: string): unknown {
  // Node 24 exposes the original numeric spelling so JSON 1.0 and 1e0 can be rejected like Spring.
  return JSON.parse(text, (key: string, value: unknown, context?: { source: string }) => {
    const source = context?.source;
    if (key !== "sizeBytes" || typeof value !== "number" || !source || !/^-?\d{1,19}$/.test(source)) return value;
    const size = BigInt(source);
    return size >= -MAX_LONG - 1n && size <= MAX_LONG ? size : value;
  });
}

export const adminPlaceMediaRoutes: Route[] = [
  {
    method: "POST", path: "/api/v1/admin/media/presigned", delay: 0, includeErrorStatus: true, parseJson: parsePresignedJson,
    handler: ({ body, adminAccountId }) => {
      if (!adminAccountId) throw new HttpError(401, "UNAUTHORIZED", "관리자 로그인이 필요해요.");
      if (!body || typeof body.contentType !== "string" || typeof body.sizeBytes !== "bigint"
          || Object.keys(body).length !== 2) {
        throw new HttpError(400, "INVALID_INPUT", "요청 형식을 확인해 주세요.");
      }
      return new RawResponse(201, { "Content-Type": "application/json; charset=utf-8" },
        JSON.stringify(issueAdminPlaceMedia(adminAccountId, body.contentType, body.sizeBytes)));
    },
  },
  {
    method: "POST", path: "/api/v1/admin/media/:mediaId/confirm", delay: 0, includeErrorStatus: true,
    handler: ({ params, adminAccountId }) => confirmAdminPlaceMedia(adminAccountId, params.mediaId),
  },
];

/**
 * 관리자 장소 사진 Mock. 실제 백엔드 미디어 API가 아닙니다.
 * JSON 라우터 앞에서 바이너리를 처리해 회원 미디어 저장소와 분리합니다.
 */
export async function handleAdminPlaceMedia(req: IncomingMessage, res: ServerResponse): Promise<boolean> {
  const url = new URL(req.url ?? "/", "http://localhost");
  const upload = UPLOAD_PATH.exec(url.pathname);
  if (req.method === "PUT" && upload) {
    await putMedia(req, res, upload[1], url.search);
    return true;
  }
  if (url.pathname !== PREFIX && !url.pathname.startsWith(`${PREFIX}/`)) return false;

  if (req.method === "POST" && url.pathname === PREFIX) {
    await postMedia(req, res);
    return true;
  }
  if (req.method === "GET" && url.pathname.startsWith(`${PREFIX}/`)) {
    getMedia(url.pathname.slice(PREFIX.length + 1), res);
    return true;
  }
  sendJson(res, 404, { code: "NOT_FOUND", message: "사진을 찾을 수 없어요." });
  return true;
}

async function putMedia(req: IncomingMessage, res: ServerResponse, mediaId: string, search: string) {
  const token = /^\?token=([A-Za-z0-9_-]{43})$/.exec(search)?.[1] ?? "";
  const request = {
    mediaId, token, contentType: String(req.headers["content-type"] ?? ""),
    ifNoneMatch: String(req.headers["if-none-match"] ?? ""),
  };
  try {
    const expectedSize = adminPlacePutSize(request);
    const declared = req.headers["content-length"];
    const bytes = declared !== undefined && Number(declared) !== expectedSize ? undefined : await readLimited(req, expectedSize);
    if (!bytes) throw new HttpError(400, "MEDIA_FILE_MISMATCH", "올린 파일의 크기가 달라요.");
    putAdminPlaceMedia(request, bytes);
    res.writeHead(200).end();
  } catch (error) {
    sendRequestError(req, res, error);
  }
}

function sendRequestError(req: IncomingMessage, res: ServerResponse, error: unknown) {
  req.resume();
  const failure = error instanceof HttpError ? error : new HttpError(400, "INVALID_INPUT", "요청 형식을 확인해 주세요.");
  sendJson(res, failure.status, { status: failure.status, code: failure.code, message: failure.message });
}

async function postMedia(req: IncomingMessage, res: ServerResponse) {
  let owner: string;
  try {
    owner = requireAdminWrite({ cookies: parseCookies(req.headers.cookie), headers: req.headers }).accountId;
  } catch (error) {
    sendRequestError(req, res, error);
    return;
  }
  const declared = Number(req.headers["content-length"]);
  if (Number.isFinite(declared) && declared > MAX_BYTES) {
    req.resume();
    sendJson(res, 400, { code: "INVALID_INPUT", message: "사진은 10MB까지 올릴 수 있어요." });
    return;
  }
  const bytes = await readLimited(req);
  if (!bytes) {
    sendJson(res, 400, { code: "INVALID_INPUT", message: "사진은 10MB까지 올릴 수 있어요." });
    return;
  }
  try {
    const saved = saveAdminPlaceMedia(bytes, String(req.headers["content-type"] ?? ""), owner);
    sendJson(res, 201, { imageUrl: adminPlaceMediaUrl(saved.id) });
  } catch (error) {
    const code = error instanceof Error ? error.message : "";
    const message = code === "EMPTY" ? "빈 파일은 올릴 수 없어요." : code === "TOO_LARGE" ? "사진은 10MB까지 올릴 수 있어요." : "JPEG, PNG, WEBP 사진만 올릴 수 있어요.";
    sendJson(res, 400, { code: "INVALID_INPUT", message });
  }
}

function getMedia(id: string, res: ServerResponse) {
  if (!ID.test(id) || id.includes("/") || id.includes("..")) {
    sendJson(res, 404, { code: "NOT_FOUND", message: "사진을 찾을 수 없어요." });
    return;
  }
  const media = adminPlaceMedia(id);
  if (!media) {
    sendJson(res, 404, { code: "NOT_FOUND", message: "사진을 찾을 수 없어요." });
    return;
  }
  res.writeHead(200, { "Content-Type": media.contentType, "Content-Length": String(media.bytes.length) });
  res.end(media.bytes);
}

async function readLimited(req: IncomingMessage, limit = MAX_BYTES): Promise<Buffer | undefined> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of req.iterator({ destroyOnReturn: false })) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > limit) {
      req.resume();
      return undefined;
    }
    chunks.push(buf);
  }
  return Buffer.concat(chunks);
}

function sendJson(res: ServerResponse, status: number, data: unknown) {
  res.writeHead(status, { "Content-Type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(data));
}
