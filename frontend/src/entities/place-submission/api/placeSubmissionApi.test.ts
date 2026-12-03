import { afterEach, describe, expect, it, vi } from "vitest";
import { placeSubmissionApi } from "./placeSubmissionApi";

const input = { sourcePlaceId: "56e143a4-d870-43de-ba9e-14c291196334", name: "서울숲", category: "PARK", description: null } as const;
const pending = {
  id: "42", status: "PENDING", placeId: null, reviewedAt: null, rejectReason: null, imageUrl: null,
  name: input.name, category: input.category, lat: 37.5, lng: 127, address: null,
  description: null, submitter: null, submittedAt: "2026-12-02T06:00:00Z",
};

afterEach(() => vi.unstubAllGlobals());

describe("회원 장소 제보 API", () => {
  it("201을 확인하고 공통 인증·CSRF와 네 개의 요청 필드만 사용한다", async () => {
    vi.stubGlobal("document", { cookie: "XSRF-TOKEN=submit-token" });
    const fetch = vi.fn().mockResolvedValue(Response.json(pending, { status: 201 }));
    vi.stubGlobal("fetch", fetch);
    const extra = { ...input, address: "개인 주소", lat: 1, lng: 2, imageUrl: "blob:photo", ownerId: "owner", memo: "개인 메모" };
    await expect(placeSubmissionApi.submit(extra)).resolves.toMatchObject({ id: "42", status: "PENDING", placeId: null });
    expect(fetch).toHaveBeenCalledExactlyOnceWith("/api/v1/place-submissions", expect.objectContaining({
      method: "POST", credentials: "include", headers: expect.objectContaining({ "X-XSRF-TOKEN": "submit-token" }),
      body: JSON.stringify(input),
    }));
  });

  it.each([200, 204])("%s 응답은 새 제보 성공으로 다루지 않는다", async (status) => {
    const response = status === 204 ? new Response(null, { status }) : Response.json(pending, { status });
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(response));
    await expect(placeSubmissionApi.submit(input)).rejects.toMatchObject({
      status, code: "UNEXPECTED_STATUS", message: "접수 결과를 확인할 수 없어요. 잠시 후 다시 시도해 주세요.",
    });
  });

  it.each([{ ...pending, status: "APPROVED" }, { ...pending, imageUrl: "blob:photo" }])("잘못된 201의 본문을 거절한다", async (dto) => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(Response.json(dto, { status: 201 })));
    await expect(placeSubmissionApi.submit(input)).rejects.toMatchObject({ code: "INVALID_SUBMISSION_RESPONSE" });
  });

  it.each([
    [400, "INVALID_INPUT"], [403, "FORBIDDEN"], [404, "PLACE_NOT_FOUND"],
    [409, "PLACE_SUBMISSION_ALREADY_EXISTS"], [500, "INTERNAL_ERROR"],
  ] as const)("%s와 %s를 그대로 넘긴다", async (status, code) => {
    const fetch = vi.fn().mockResolvedValue(Response.json({ code, message: "안내" }, { status }));
    vi.stubGlobal("fetch", fetch);
    await expect(placeSubmissionApi.submit(input)).rejects.toMatchObject({ status, code, message: "안내" });
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it("전송 결과를 모르는 네트워크 오류는 자동 재전송하지 않는다", async () => {
    const fetch = vi.fn().mockRejectedValue(new Error("network"));
    vi.stubGlobal("fetch", fetch);
    await expect(placeSubmissionApi.submit(input)).rejects.toMatchObject({ code: "NETWORK" });
    expect(fetch).toHaveBeenCalledTimes(1);
  });
});
