import { toPlace } from "@/entities/place";
import type { Plan, PlanItem, RouteLegs, RouteSuggestion } from "../model/types";
import type { PlanDto, PlanItemDto, RouteLegsDto, RouteSuggestionDto } from "./dto";

const toPlanItem = (dto: PlanItemDto): PlanItem => ({
  id: dto.id,
  place: toPlace(dto.place),
  fixedTime: dto.fixedTime,
  visited: dto.visited,
});

export const toPlan = (dto: PlanDto): Plan => ({
  id: dto.id,
  title: dto.title,
  date: dto.date,
  region: dto.region,
  memo: dto.memo ?? "",
  status: dto.status,
  items: dto.items.map(toPlanItem),
  routeLegs: (dto.routeLegs ?? []).map((leg) => ({
    fromItemId: leg.fromItemId,
    toItemId: leg.toItemId,
    minutes: leg.minutes,
    meters: leg.meters,
    estimated: false,
    path: leg.path.map((p) => ({ lat: p.lat, lng: p.lng })),
  })),
});

/** 저장 요청 본문: 장소는 id만 보냅니다. 새 항목(tmp-)은 서버가 id를 만듭니다. */
export const toPlanItemInput = (item: PlanItem) => ({
  id: item.id,
  placeId: item.place.id,
  fixedTime: item.fixedTime,
  visited: item.visited,
});

export const toRouteSuggestion = (dto: RouteSuggestionDto): RouteSuggestion => ({
  itemIds: dto.itemIds,
  currentMinutes: dto.currentMinutes,
  suggestedMinutes: dto.suggestedMinutes,
  improved: dto.improved,
  estimated: dto.estimated,
  walkingLimited: dto.walkingLimited ?? false,
});

export const toRouteLegs = (dto: RouteLegsDto): RouteLegs => ({
  legs: dto.legs.map((leg) => ({
    fromItemId: leg.fromItemId,
    toItemId: leg.toItemId,
    minutes: leg.minutes,
    meters: leg.meters,
    estimated: leg.estimated,
    path: leg.path.map((p) => ({ lat: p.lat, lng: p.lng })),
  })),
  totalMinutes: dto.totalMinutes,
  estimated: dto.estimated,
});
