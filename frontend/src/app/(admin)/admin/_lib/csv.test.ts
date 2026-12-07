import { describe, expect, it } from "vitest";
import { collectPages, toCsv } from "./csv";

describe("CSV", () => {
  it("쉼표, 따옴표, 줄바꿈은 감싸고 수식으로 시작하는 글은 막는다", () => {
    expect(toCsv(["a", "b"], [['x,"y"', "1\n2"], ["=SUM(A1)", "@user"], [-3, null]]))
      .toBe('a,b\r\n"x,""y""","1\n2"\r\n\'=SUM(A1),\'@user\r\n-3,');
  });

  it("공백 또는 줄바꿈 뒤의 수식 문자도 텍스트로 내보낸다", () => {
    expect(toCsv(["a"], [["  =1+1"], ["\ntext"], ["＠user"]]))
      .toBe("a\r\n'  =1+1\r\n\"'\ntext\"\r\n'＠user");
  });

  it("끝까지 모으면서 겹친 항목은 한 번만 남긴다", async () => {
    const pages = [[{ id: 3 }, { id: 2 }], [{ id: 2 }, { id: 1 }]];
    const result = await collectPages(async (page) => ({ items: pages[page], hasNext: page < 1 }));
    expect(result).toEqual({ items: [{ id: 3 }, { id: 2 }, { id: 1 }], truncated: false });
  });

  it("상한에서 멈추면 잘렸다고 알린다", async () => {
    const result = await collectPages(async (page) => ({ items: [{ id: page }], hasNext: true }), 2);
    expect(result.truncated).toBe(true);
    expect(result.items).toHaveLength(2);
  });
});
