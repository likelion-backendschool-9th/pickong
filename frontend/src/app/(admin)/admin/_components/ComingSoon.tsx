/** 아직 만들지 않은 관리 화면. 들어갈 내용과 지금 상태만 보여 주고 숫자는 만들지 않음 */
export function ComingSoon({ title, status, items }: { title: string; status: string; items: string[] }) {
  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">{title}</h1>
        <span className="rounded-md border border-line px-2 py-0.5 text-[12px] text-ink-sub">준비 중</span>
      </div>
      <p className="mt-2 text-[13px] text-ink-sub">{status}</p>
      <section className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <h2 className="border-b border-line px-5 py-3 text-[14px] font-bold">들어갈 내용</h2>
        <ul>
          {items.map((item) => (
            <li key={item} className="border-b border-line px-5 py-3 text-[13px] text-ink-sub last:border-0">
              {item}
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}
