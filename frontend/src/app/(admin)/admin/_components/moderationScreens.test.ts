import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ToastProvider } from "@/shared/ui/Toast";
import { ApiError } from "@/shared/api/errors";
import type { AdminContent, AdminUser } from "../_lib/models";
import { AdminUsersScreen } from "../users/AdminUsersScreen";
import { actionLabel, targetLabel } from "../_lib/auditLabels";
import { ContentsScreen } from "../contents/ContentsScreen";
import { daysLeft, SuspendedUsersScreen } from "../users/suspended/SuspendedUsersScreen";

const state = vi.hoisted(() => ({
  search: "", users: [] as AdminUser[], contents: [] as AdminContent[], pending: false, error: null as unknown,
  role: "OPERATOR" as string,
}));
vi.mock("../_lib/adminSession", () => ({ useAdminSession: () => ({ id: "1", username: "ops", role: state.role, sessionKey: "s" }) }));
vi.mock("next/navigation", () => ({
  useSearchParams: () => new URLSearchParams(state.search), useRouter: () => ({ back: vi.fn(), push: vi.fn() }),
}));
vi.mock("../_api/adminApi", () => {
  const query = (data: unknown) => ({ data, isPending: state.pending, isError: !!state.error, error: state.error, refetch: vi.fn(), isPlaceholderData: false });
  const mutation = () => ({ isPending: false, isError: false, mutate: vi.fn(), reset: vi.fn() });
  return {
    useAdminUsers: () => query(state.users), useAdminContents: () => query(state.contents),
    useSanctionUser: mutation, useLiftSanction: mutation, useSetContentHidden: mutation,
  };
});

function user(patch: Partial<AdminUser> = {}): AdminUser {
  return { id: "1", username: "member", nickname: "회원", profileImageUrl: null, isCreator: null,
    status: "ACTIVE", reportCount: 7, postCount: 9, sanction: null, sanctions: [], ...patch };
}
function render(component: typeof AdminUsersScreen | typeof ContentsScreen | typeof SuspendedUsersScreen) {
  return renderToStaticMarkup(createElement(ToastProvider, null, createElement(component)));
}
beforeEach(() => { state.search = ""; state.users = []; state.contents = []; state.pending = false; state.error = null; state.role = "OPERATOR"; });

describe("실제 응답을 표시하는 관리자 화면", () => {
  it("탈퇴 상태와 확인 불가를 표시하고 신규 제재를 막는다", () => {
    state.users = [user({ status: "WITHDRAWN_PENDING" }), user({ id: "2", status: "WITHDRAWN" })];
    const html = render(AdminUsersScreen);
    expect(html).toContain("탈퇴 진행 중");
    expect(html).toContain("탈퇴 완료");
    expect(html).toContain("크리에이터 여부 확인 불가");
    expect(html).toContain(">9</td>");
    expect(html).toContain(">7</td>");
    expect(html.match(/disabled=""/g)).toHaveLength(2);
  });

  it("대표 제재에 가리지 않고 모든 유효한 제재에 해제 버튼을 보여 준다", () => {
    const warning = { id: "3", type: "WARNING" as const, reason: "경고 사유", startedAt: "2026-11-25T00:00:00Z", until: null };
    const ban = { ...warning, id: "4", type: "BAN" as const, reason: "정지 사유" };
    state.users = [user({ status: "BANNED", sanction: ban, sanctions: [ban, warning] })];
    const html = render(AdminUsersScreen);
    expect(html).toContain("경고 사유");
    expect(html).toContain("정지 사유");
    expect(html).toContain('aria-label="회원 경고 해제"');
    expect(html).toContain('aria-label="회원 영구 정지 해제"');
  });

  it("스태프에게는 제재 해제 버튼을 보여 주지 않는다 (#502)", () => {
    const ban = { id: "4", type: "BAN" as const, reason: "정지 사유", startedAt: "2026-11-25T00:00:00Z", until: null };
    state.role = "STAFF";
    state.users = [user({ status: "BANNED", sanction: ban, sanctions: [ban] })];
    const html = render(AdminUsersScreen);
    expect(html).toContain("정지 사유");
    expect(html).not.toContain("해제</button>");
  });

  it("정지 회원 화면은 이용이 막힌 회원만 보여 주고 경고만 받은 회원은 뺀다", () => {
    const warning = { id: "3", type: "WARNING" as const, reason: "경고 사유", startedAt: "2026-11-25T00:00:00Z", until: null };
    const ban = { ...warning, id: "4", type: "BAN" as const, reason: "정지 사유" };
    state.users = [
      user({ nickname: "경고회원", sanction: warning, sanctions: [warning] }),
      user({ id: "2", nickname: "정지회원", status: "BANNED", sanction: ban, sanctions: [ban, warning] }),
    ];
    const html = render(SuspendedUsersScreen);
    expect(html).toContain("정지회원");
    expect(html).toContain("정지 사유");
    expect(html).not.toContain("경고회원");
    expect(html).not.toContain("경고 사유");
    expect(daysLeft("2026-12-06T00:00:00Z", Date.parse("2026-12-04T12:00:00Z"))).toBe(2);
  });

  it("감사 기록은 작업과 대상을 읽기 쉬운 말로 바꾸고, 모르는 값은 그대로 둔다", () => {
    expect(actionLabel("SANCTION_USER")).toBe("회원 제재");
    expect(actionLabel("NEW_ACTION")).toBe("NEW_ACTION");
    expect(targetLabel({ targetType: "USER", targetId: 2, targetName: "@kim" })).toBe("회원 @kim");
    expect(targetLabel({ targetType: "FEED", targetId: 11, targetName: null })).toBe("게시물 #11");
    expect(targetLabel({ targetType: null, targetId: null, targetName: null })).toBe("-");
  });

  it("nullable 콘텐츠 링크를 강제로 생성하지 않는다", () => {
    state.contents = [{ id: "uuid", type: "POST", title: "비공개 게시물", author: null, imageUrl: null, link: null,
      visibility: "PRIVATE", hidden: true, price: null, reportCount: 2, createdAt: "2026-11-25T00:00:00Z" }];
    const html = render(ContentsScreen);
    expect(html).toContain("비공개 게시물");
    expect(html).toContain("알 수 없음");
    expect(html).toContain('aria-checked="true"');
    expect(html).not.toContain("/posts/");
  });

  it("게시물 화면에는 컬렉션 탭이 없다", () => {
    const html = render(ContentsScreen);
    expect(html).not.toContain('role="tab"');
    expect(html).not.toContain("컬렉션");
  });

  it("URL의 사용자 검색·필터를 복원한다", () => {
    state.search = "q=%ED%9A%8C%EC%9B%90&filter=SANCTIONED";
    const html = render(AdminUsersScreen);
    expect(html).toContain('value="회원"');
    expect(html).toContain('aria-pressed="true"');
  });

  it("빈 데이터와 로딩을 구분한다", () => {
    expect(render(AdminUsersScreen)).toContain("해당하는 사용자가 없어요");
    state.pending = true;
    const html = render(AdminUsersScreen);
    expect(html).toContain("animate-pulse");
    expect(html).not.toContain("해당하는 사용자가 없어요");
  });

  it("관리자 권한 오류는 목록 대신 메시지로 표시한다", () => {
    state.error = new ApiError(403, "FORBIDDEN", "관리자 권한이 필요합니다");
    expect(render(ContentsScreen)).toContain("관리자 권한이 필요합니다");
    expect(render(AdminUsersScreen)).toContain("관리자 권한이 필요합니다");
  });
});
