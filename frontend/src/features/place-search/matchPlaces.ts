import { categoryLabel, type Place } from "@/entities/place";

/**
 * 저장한 장소를 검색어로 거릅니다. 이름 · 지역 · 주소 · 카테고리 이름에 검색어가 들어 있으면 남깁니다.
 * 공백으로 나눈 낱말이 모두 들어 있어야 하고, 대소문자는 가리지 않습니다. 검색어가 없으면 전부입니다.
 */
export function matchPlaces(places: Place[], query: string): Place[] {
  const words = query.trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (words.length === 0) return places;
  return places.filter((p) => {
    const text = [p.name, p.region, p.address, categoryLabel(p.category)].join(" ").toLowerCase();
    return words.every((w) => text.includes(w));
  });
}
