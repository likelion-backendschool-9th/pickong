"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { getCurrentPosition } from "@/shared/lib/geo";
import { Button } from "@/shared/ui/Button";
import { Switch } from "@/shared/ui/controls";
import { Notice, SectionTitle, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { getServerAutoLocate, readAutoLocate, subscribeAutoLocate, writeAutoLocate } from "../../../_lib/locationPreference";
import { describeLocationPermission, toLocationPermission, type LocationPermission } from "./_lib/locationPermission";

const TONE = {
  ok: "bg-selected text-primary-deep",
  warning: "bg-warning-soft text-warning",
  neutral: "bg-fill text-ink-sub",
} as const;

/** 브라우저 위치 권한 상태. 권한이 바뀌면(다른 탭 · 브라우저 설정) 따라 바뀝니다. refresh로 다시 읽습니다 */
function useLocationPermission(): [LocationPermission | null, () => void] {
  const [state, setState] = useState<LocationPermission | null>(null);
  const [version, setVersion] = useState(0);
  useEffect(() => {
    let cancelled = false;
    let status: PermissionStatus | null = null;
    const onChange = () => {
      if (!cancelled && status) setState(toLocationPermission(status.state));
    };
    const read = async (): Promise<LocationPermission> => {
      if (!navigator.geolocation) return "unavailable";
      if (!navigator.permissions?.query) return "unknown";
      try {
        status = await navigator.permissions.query({ name: "geolocation" });
        status.addEventListener("change", onChange);
        return toLocationPermission(status.state);
      } catch {
        return "unknown";
      }
    };
    void read().then((s) => {
      if (!cancelled) setState(s);
    });
    return () => {
      cancelled = true;
      status?.removeEventListener("change", onChange);
    };
  }, [version]);
  return [state, () => setVersion((v) => v + 1)];
}

/**
 * 위치 권한 (#482). 브라우저 권한은 웹이 끄거나 되돌릴 수 없어서, 상태 · 요청 · 바꾸는 방법을 보여 주고
 * 앱이 위치를 저절로 읽을지('지도를 열 때 내 위치로 이동', 이 기기에 저장)만 여기서 정합니다.
 */
export function LocationSettingsScreen() {
  const [permission, refresh] = useLocationPermission();
  const autoLocate = useSyncExternalStore(subscribeAutoLocate, readAutoLocate, getServerAutoLocate);
  const [requesting, setRequesting] = useState(false);
  const [requestError, setRequestError] = useState<string | null>(null);
  // 권한 상태를 알려 주지 않는 브라우저에서 요청이 성공하면 허용된 것으로 보여 줌
  const [granted, setGranted] = useState(false);
  const toast = useToast();

  const shown: LocationPermission | null = granted && permission === "unknown" ? "granted" : permission;
  const view = shown ? describeLocationPermission(shown) : null;

  const request = async () => {
    setRequesting(true);
    setRequestError(null);
    try {
      // 권한을 묻기 위해 한 번 읽기만 하고, 위치는 쓰지 않음
      await getCurrentPosition();
      setGranted(true);
      toast({ message: "위치 권한을 허용했어요" });
    } catch (e) {
      setRequestError(e instanceof Error ? e.message : "위치를 불러오지 못했어요.");
    } finally {
      setRequesting(false);
      refresh();
    }
  };

  return (
    <div className="pb-10">
      <TopBar title="위치 권한" backHref={routes.settings()} />
      <div className="px-5 pt-2">
        <div className="rounded-card bg-soft px-4 py-4">
          <div className="flex items-center gap-2">
            <p className="flex-1 text-[15px] font-bold">브라우저 위치 권한</p>
            {view ? (
              <span className={cn("rounded-full px-2.5 py-1 text-[12px] font-bold", TONE[view.tone])}>{view.label}</span>
            ) : (
              <Skeleton className="h-6 w-16 rounded-full" />
            )}
          </div>
          {view && <p className="mt-1 text-[12px] text-ink-sub">{view.description}</p>}
          {view?.canRequest && (
            <Button size="sm" className="mt-3" onClick={request} loading={requesting} disabled={requesting}>
              위치 권한 요청
            </Button>
          )}
          {requestError && <Notice tone="danger" className="mt-3">{requestError}</Notice>}
        </div>

        {shown === "denied" && (
          <section className="mt-6">
            <SectionTitle className="mb-1">허용하는 방법</SectionTitle>
            <ul className="list-disc space-y-1 pl-5 text-[13px] text-ink-sub">
              <li>컴퓨터(Chrome · Edge · Safari): 주소창 왼쪽의 사이트 정보 아이콘 → 위치 → 허용</li>
              <li>Android(Chrome): 주소창 오른쪽 ⋮ → 설정 → 사이트 설정 → 위치</li>
              <li>iPhone(Safari): 설정 앱 → Safari → 위치 → 묻기 또는 허용</li>
            </ul>
            <p className="mt-2 text-[12px] text-ink-faint">바꾼 뒤 이 화면으로 돌아오면 상태가 바뀌어요.</p>
          </section>
        )}

        <section className="mt-6">
          <SectionTitle className="mb-1">지도</SectionTitle>
          <div className="flex min-h-14 items-center gap-3 py-2.5">
            <div className="min-w-0 flex-1">
              <p className="text-[14px] font-bold">지도를 열 때 내 위치로 이동</p>
              <p className="text-[12px] text-ink-sub">
                {autoLocate ? "처음 지도를 열 때 위치를 읽어 내 주변을 보여 줘요" : "'내 위치' 버튼을 누를 때만 위치를 읽어요"}
              </p>
            </div>
            <Switch label="지도를 열 때 내 위치로 이동" hideLabel checked={autoLocate} onChange={writeAutoLocate} />
          </div>
          <p className="text-[12px] text-ink-faint">이 기기에만 저장돼요.</p>
        </section>

        <section className="mt-6">
          <SectionTitle className="mb-1">위치는 이렇게 써요</SectionTitle>
          <ul className="list-disc space-y-1 pl-5 text-[13px] text-ink-sub">
            <li>지도에서 내 위치를 보여 주고 그곳으로 옮길 때만 써요.</li>
            <li>위치는 이 기기에서만 쓰고, 서버에 저장하거나 다른 사람에게 보여 주지 않아요.</li>
          </ul>
        </section>
      </div>
    </div>
  );
}
