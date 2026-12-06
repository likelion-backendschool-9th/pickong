/** 하나씩 차례로 처리. 하나가 실패해도 나머지는 계속하고, 실패한 것을 돌려 줌 */
export async function runBulk<T>(items: T[], run: (item: T) => Promise<unknown>) {
  const failed: T[] = [];
  for (const item of items) {
    try {
      await run(item);
    } catch {
      failed.push(item);
    }
  }
  return { done: items.length - failed.length, failed };
}

/** 지금 화면에 보이고 숨길 수 있는 것만 남김. 검색이나 쪽을 바꾼 뒤 보이지 않는 항목을 처리하지 않게 함 */
export const visibleSelection = <T>(selected: ReadonlySet<T>, visible: T[]) => visible.filter((id) => selected.has(id));
