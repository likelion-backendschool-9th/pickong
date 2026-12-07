/** 수집이 끝난 뒤에만 기록을 남기고, 기록이 성공한 뒤에만 파일을 만듭니다. */
export async function exportAuditCsv<T>(steps: {
  collect: () => Promise<{ items: T[]; truncated: boolean }>;
  record: (summary: { rowCount: number; truncated: boolean }) => Promise<void>;
  download: (items: T[], truncated: boolean) => void;
}) {
  const collected = await steps.collect();
  await steps.record({ rowCount: collected.items.length, truncated: collected.truncated });
  steps.download(collected.items, collected.truncated);
}

/** 같은 버튼의 겹친 클릭은 앞 요청이 끝날 때까지 무시합니다. */
export function createExportGate() {
  let busy = false;
  return async function run(task: () => Promise<void>) {
    if (busy) return;
    busy = true;
    try {
      await task();
    } finally {
      busy = false;
    }
  };
}
