import { ME_ID } from "../db.ts";
import { HttpError, RawResponse, type Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";

type Inquiry = { id: string; type: string; content: string; status: "PENDING" | "RESOLVED" | "CANCELLED"; username: string; userId: string; createdAt: string; processedAt: string | null; issueKind: string | null; rootCause: string | null; improvementId: string | null };
const inquiries: Inquiry[] = [];
type Improvement = { id: string; title: string; status: string; releasedAt: string | null };
const improvements: Improvement[] = [];
const types = ["ACCOUNT", "PLACE", "CONTENT", "PAYMENT", "OTHER"];
const memberView = ({ id, type, content, status, createdAt, processedAt }: Inquiry) =>
  ({ id, type, content, status, createdAt, processedAt });
const adminView = ({ id, type, content, status, username, createdAt, processedAt, issueKind, rootCause, improvementId }: Inquiry) =>
  ({ id, type, content, status, username, createdAt, processedAt, issueKind, rootCause, improvementId });

export const inquiryRoutes: Route[] = [
  { method: "POST", path: "/api/v1/inquiries", handler: ({ body }) => {
    const type = body?.type;
    const content = typeof body?.content === "string" ? body.content.trim() : "";
    if (!types.includes(type) || !content || [...content].length > 2000)
      throw new HttpError(400, "INVALID_INPUT", "문의 유형과 내용을 확인해 주세요.");
    const item: Inquiry = { id: crypto.randomUUID(), type, content, status: "PENDING", username: "홍길동", userId: ME_ID,
      createdAt: new Date().toISOString(), processedAt: null, issueKind: null, rootCause: null, improvementId: null };
    inquiries.unshift(item);
    return new RawResponse(201, { "Content-Type": "application/json" }, JSON.stringify(memberView(item)));
  } },
  { method: "GET", path: "/api/v1/inquiries", handler: ({ query }) => {
    const page = Number(query.get("page") ?? "0");
    if (!Number.isInteger(page) || page < 0 || page > 10_000) throw new HttpError(400, "INVALID_INPUT", "페이지를 확인해 주세요.");
    const rows = inquiries.filter((item) => item.userId === ME_ID);
    return { items: rows.slice(page * 20, page * 20 + 20).map(memberView), hasNext: rows.length > (page + 1) * 20 };
  } },
  { method: "GET", path: "/api/v1/inquiries/:id", handler: ({ params }) => {
    const item = inquiries.find((candidate) => candidate.id === params.id && candidate.userId === ME_ID);
    if (!item) throw new HttpError(404, "NOT_FOUND", "문의를 찾을 수 없어요.");
    return memberView(item);
  } },
  { method: "DELETE", path: "/api/v1/inquiries/:id", handler: ({ params }) => {
    const item = inquiries.find((candidate) => candidate.id === params.id && candidate.userId === ME_ID);
    if (!item) throw new HttpError(404, "NOT_FOUND", "문의를 찾을 수 없어요.");
    if (item.status !== "PENDING") throw new HttpError(409, "NOT_CANCELLABLE", "접수 중인 문의만 취소할 수 있어요.");
    item.status = "CANCELLED";
  } },
  ...([
    { method: "GET", path: "/api/v1/admin/voc/improvements", handler: () =>
      improvements.map((item) => ({ ...item, linkedInquiries: inquiries.filter((inquiry) => inquiry.improvementId === item.id).length })) },
    { method: "POST", path: "/api/v1/admin/voc/improvements", handler: ({ body }) => {
      const title = typeof body?.title === "string" ? body.title.trim() : "";
      if (!title || [...title].length > 160) throw new HttpError(400, "INVALID_INPUT", "제목을 확인해 주세요.");
      const item: Improvement = { id: crypto.randomUUID(), title, status: "OPEN", releasedAt: null };
      improvements.unshift(item);
      return new RawResponse(201, { "Content-Type": "application/json" }, JSON.stringify({ id: item.id }));
    } },
    { method: "PATCH", path: "/api/v1/admin/voc/improvements/:id", handler: ({ params, body }) => {
      if (!["OPEN", "IN_PROGRESS", "RELEASED"].includes(body?.status)) throw new HttpError(400, "INVALID_INPUT", "상태를 확인해 주세요.");
      const item = improvements.find((task) => task.id === params.id);
      if (!item) throw new HttpError(404, "VOC_IMPROVEMENT_NOT_FOUND", "개선 과제를 찾을 수 없어요.");
      if (item.status !== body.status) {
        item.status = body.status;
        item.releasedAt = item.status === "RELEASED" ? new Date().toISOString() : null;
      }
      // 백엔드는 상태를 저장할 때마다 updated_at 을 바꾸고 그 내림차순으로 보여 줌. 저장한 과제를 맨 앞으로 옮김
      improvements.splice(improvements.indexOf(item), 1);
      improvements.unshift(item);
    } },
    { method: "PUT", path: "/api/v1/admin/inquiries/:id/improvement", handler: ({ params, body }) => {
      const improvementId = body?.improvementId ?? null;
      if (improvementId !== null && !improvements.some((task) => task.id === improvementId))
        throw new HttpError(404, "VOC_IMPROVEMENT_NOT_FOUND", "개선 과제를 찾을 수 없어요.");
      const item = inquiries.find((inquiry) => inquiry.id === params.id);
      if (!item) throw new HttpError(404, "INQUIRY_NOT_FOUND", "문의를 찾을 수 없어요.");
      item.improvementId = improvementId;
    } },
    { method: "GET", path: "/api/v1/admin/inquiries", handler: ({ query }) => {
      const status = query.get("status") ?? "ALL";
      if (!["ALL", "PENDING", "RESOLVED", "CANCELLED"].includes(status)) throw new HttpError(400, "INVALID_INPUT", "상태를 확인해 주세요.");
      return inquiries.filter((item) => status === "ALL" || item.status === status).slice(0, 100).map(adminView);
    } },
    { method: "POST", path: "/api/v1/admin/inquiries/:id/resolve", handler: ({ params }) => {
      const item = inquiries.find((candidate) => candidate.id === params.id && candidate.status === "PENDING");
      if (!item) throw new HttpError(409, "NOT_RESOLVABLE", "접수 중인 문의만 처리할 수 있어요.");
      item.status = "RESOLVED";
      item.processedAt = new Date().toISOString();
    } },
    { method: "PATCH", path: "/api/v1/admin/inquiries/:id/analysis", handler: ({ params, body }) => {
      const item = inquiries.find((candidate) => candidate.id === params.id);
      if (!item) throw new HttpError(404, "INQUIRY_NOT_FOUND", "문의를 찾을 수 없어요.");
      if (!["BUG", "USABILITY", "POLICY", "FEATURE_REQUEST", "OTHER"].includes(body?.issueKind) ||
          !["PRODUCT", "INFORMATION", "POLICY", "EXTERNAL", "UNKNOWN"].includes(body?.rootCause))
        throw new HttpError(400, "INVALID_INPUT", "문제 종류와 원인을 확인해 주세요.");
      item.issueKind = body.issueKind;
      item.rootCause = body.rootCause;
    } },
  ] satisfies Route[]).map(requireAdmin),
];
