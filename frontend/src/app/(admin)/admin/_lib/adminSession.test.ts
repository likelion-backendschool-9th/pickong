import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, it } from "vitest";
import { AdminSessionGate, useAdminSession } from "./adminSession";

function Content() {
  const session = useAdminSession();
  return createElement("span", null, session?.kind === "admin" ? session.role : session?.kind);
}

function render(mock: boolean, session: null | { role: "CS"; sessionKey: string }) {
  const client = new QueryClient();
  client.setQueryData(["adminSession"], session);
  return renderToStaticMarkup(createElement(QueryClientProvider, { client },
    createElement(AdminSessionGate, { mock }, createElement(Content))));
}

it("실제 세션이 없으면 관리자 콘텐츠 대신 별도 로그인 폼을 표시합니다", () => {
  const html = render(false, null);
  expect(html).toContain("관리자 로그인");
  expect(html).toContain('type="password"');
});

it("실제 권한과 Mock 접근을 별개로 유지합니다", () => {
  const session = { role: "CS", sessionKey: "fixture" } as const;
  expect(render(false, session)).toBe("<span>CS</span>");
  expect(render(true, session)).toBe("<span>mock</span>");
});
