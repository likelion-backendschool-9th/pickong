import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, it } from "vitest";
import { AdminSessionGate, useAdminSession } from "./adminSession";

function Content() {
  const session = useAdminSession();
  return createElement("span", null, session?.role);
}

function render(session: null | { id: string; username: string; role: "STAFF"; sessionKey: string }) {
  const client = new QueryClient();
  client.setQueryData(["adminSession"], session);
  return renderToStaticMarkup(createElement(QueryClientProvider, { client },
    createElement(AdminSessionGate, null, createElement(Content))));
}

it("실제 세션이 없으면 관리자 콘텐츠 대신 별도 로그인 폼을 표시합니다", () => {
  const html = render(null);
  expect(html).toContain("관리자 로그인");
  expect(html).toContain('type="password"');
});

it("게이트에서 현재 서버 세션의 역할을 사용합니다", () => {
  expect(render({ id: "3", username: "staff01", role: "STAFF", sessionKey: "fixture" })).toBe("<span>STAFF</span>");
});
