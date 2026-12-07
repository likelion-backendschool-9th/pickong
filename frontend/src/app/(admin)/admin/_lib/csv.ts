type Cell = string | number | null | undefined;

/** 회원이 쓴 글이 엑셀에서 수식으로 실행되지 않게 앞에 작은따옴표를 붙임. 숫자 값은 그대로 */
function escape(cell: Cell) {
  if (typeof cell === "number") return String(cell);
  const text = cell ?? "";
  const safe = /^[\t\r\n]|^\s*[=+@＝＋－＠-]/u.test(text) ? `'${text}` : text;
  return /[",\r\n]/.test(safe) ? `"${safe.replaceAll('"', '""')}"` : safe;
}

export const toCsv = (header: string[], rows: Cell[][]) => [header, ...rows].map((row) => row.map(escape).join(",")).join("\r\n");

/** 파일 이름에 한국 날짜를 붙여 내려받음. BOM은 엑셀에서 한글이 깨지지 않게 함 */
export function downloadCsv(name: string, header: string[], rows: Cell[][]) {
  const url = URL.createObjectURL(new Blob(["\uFEFF", toCsv(header, rows)], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = `${name}_${new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul" }).format(new Date())}.csv`;
  link.click();
  URL.revokeObjectURL(url);
}

/**
 * 쪽 단위 목록을 끝까지 모음. 모으는 중에 새 항목이 생기면 같은 항목이 다음 쪽에 다시 나와 식별자로 거름
 * maxPages에서 멈추면 truncated=true
 */
export async function collectPages<T extends { id: string | number }>(load: (page: number) => Promise<{ items: T[]; hasNext: boolean }>, maxPages = 200) {
  const found = new Map<T["id"], T>();
  for (let page = 0; page < maxPages; page++) {
    const { items, hasNext } = await load(page);
    for (const item of items) found.set(item.id, item);
    if (!hasNext) return { items: [...found.values()], truncated: false };
  }
  return { items: [...found.values()], truncated: true };
}
