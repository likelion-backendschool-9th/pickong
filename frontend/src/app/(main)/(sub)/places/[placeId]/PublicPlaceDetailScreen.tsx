"use client";

import { categoryLabel, usePublicPlaceDetail } from "@/entities/place";
import Image from "next/image";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { MapView } from "@/shared/map";
import { ErrorState, SectionTitle, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";

function displayedTime(minutes: number) {
  if (minutes === 1440) return "24:00";
  const hour = String(Math.floor(minutes / 60) % 24).padStart(2, "0");
  const minute = String(minutes % 60).padStart(2, "0");
  return `${minutes > 1440 ? "다음 날 " : ""}${hour}:${minute}`;
}

export function PublicPlaceDetailScreen({ id }: { id: string }) {
  const detail = usePublicPlaceDetail(id);
  if (detail.isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (detail.isError) return <ErrorState message={errorMessage(detail.error)} />;
  const place = detail.data;

  return (
    <Screen>
      <TopBar title="장소 상세" backHref={routes.map()} />
      {place.imageUrl && <div className="relative aspect-[16/10] w-full bg-fill"><Image src={place.imageUrl} alt={place.name} fill unoptimized className="object-cover" /></div>}
      <div className="space-y-4 px-5 py-4">
        <h2 className="text-[22px] font-bold">{place.name}</h2>
        <p className="text-sm text-ink-sub">{[place.address, place.category && categoryLabel(place.category)].filter(Boolean).join(" · ")}</p>
        <p className="text-sm text-ink-sub">{place.saved ? "내 지도에 저장됨" : "내 지도에 저장하지 않은 장소"}</p>
        <MapView className="h-48" markers={[{ id, position: place.location, title: place.name }]} selectedId={id} />
        <section className="space-y-2">
          <SectionTitle>영업시간</SectionTitle>
          {place.businessHours.length === 0 ? <p className="text-sm text-ink-sub">영업시간 정보가 없어요.</p> : (
            <ul className="space-y-1 text-sm text-ink-sub">
              {place.businessHours.map((hours) => <li key={hours.dayOfWeek}>{"일월화수목금토"[hours.dayOfWeek]} · {hours.closed ? "휴무" : `${displayedTime(hours.openTime)}~${displayedTime(hours.closeTime)}`}</li>)}
            </ul>
          )}
        </section>
        {place.hoursExceptions.length > 0 && <section className="space-y-2">
          <SectionTitle>예외 영업시간</SectionTitle>
          <ul className="space-y-1 text-sm text-ink-sub">
            {place.hoursExceptions.map((hours) => <li key={hours.exceptionDate}>{hours.exceptionDate} · {hours.closed || hours.openTime === null || hours.closeTime === null ? "휴무" : `${displayedTime(hours.openTime)}~${displayedTime(hours.closeTime)}`}{hours.note && ` · ${hours.note}`}</li>)}
          </ul>
        </section>}
      </div>
    </Screen>
  );
}
