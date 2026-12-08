import type { RefreshReuse } from "../../_api/operationsApi";
import { revokedReasons } from "../_lib/status";

/** 폐기 후 다시 오기까지 걸린 시간 구간 이름. 30초 미만이 지금 재시도 유예 안 */
const BUCKETS: Record<string, string> = {
  UNDER_30S: "30초 미만",
  UNDER_5M: "30초 ~ 5분",
  UNDER_1H: "5분 ~ 1시간",
  UNDER_1D: "1시간 ~ 1일",
  OVER_1D: "1일 이상",
};

/**
 * 로그인 세션 끊김(#540): 폐기된 Refresh Token이 다시 온 경우를 최근 7일로 보여 줌.
 * 재시도 유예(30초)가 적당한지 보려는 것. 30초 ~ 5분에 끊긴 세션이 많으면 유예를 늘리면 살릴 수 있고, 몇 시간 뒤라면 유예로는 해결되지 않음
 */
export function RefreshReuseSection({ reuse }: { reuse: RefreshReuse }) {
  return (
    <section className="mt-4">
      <h2 className="text-[14px] font-bold">로그인 세션 끊김 (최근 {reuse.days}일)</h2>
      <p className="mt-0.5 text-[12px] text-ink-faint">이미 바뀐 로그인 토큰이 다시 온 경우예요. 30초 안이면 응답을 못 받은 재시도로 보고 로그인을 유지해요.</p>
      <dl className="mt-2 grid grid-cols-2 gap-4 lg:grid-cols-5">
        <Tile label="재시도로 유지" value={reuse.graceRetries} />
        <Tile label="세션 끊음" value={reuse.revoked} />
        {revokedReasons(reuse).map((r) => (
          <Tile key={r.reason} label={`└ ${r.label}`} value={r.count} />
        ))}
      </dl>
      <div className="admin-scroll mt-2 overflow-hidden rounded-lg border border-line">
        <table className="admin-table">
          <thead>
            <tr>
              <th>폐기 후 다시 오기까지</th>
              <th className="text-right">재시도로 유지</th>
              <th className="text-right">세션 끊음</th>
            </tr>
          </thead>
          <tbody>
            {reuse.elapsed.map((row) => (
              <tr key={row.bucket}>
                <td className="font-medium">{BUCKETS[row.bucket] ?? row.bucket}</td>
                <td className="text-right tabular-nums">{row.graceRetries.toLocaleString()}건</td>
                <td className="text-right tabular-nums">{row.revoked.toLocaleString()}건</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function Tile({ label, value }: { label: string; value: number }) {
  return (
    <div className="rounded-lg border border-line px-4 py-3">
      <dt className="text-[12px] text-ink-faint">{label}</dt>
      <dd className="mt-1 text-[16px] font-bold tabular-nums">{value.toLocaleString()}건</dd>
    </div>
  );
}
