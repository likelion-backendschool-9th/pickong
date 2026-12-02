import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { DEFAULT_MAP_SCOPE, toMapScope, type MapScope } from "../_lib/mapScope";

/* 내 지도 설정 (#300): 지도 표시 범위. 지도탭에서만 쓰여 이 페이지에 둡니다 */

interface MapSettingsDto {
  mapScope: string;
}

export interface MapSettings {
  mapScope: MapScope;
}

const mapSettingsKey = ["me", "map-settings"] as const;
const toMapSettings = (dto: MapSettingsDto): MapSettings => ({ mapScope: toMapScope(dto.mapScope) });

/** 불러오기 전에는 기본값(내 장소 + 게시물 장소)으로 그립니다 */
export const useMapSettings = () =>
  useQuery({
    queryKey: mapSettingsKey,
    queryFn: async () => toMapSettings(await http.get<MapSettingsDto>("/me/map-settings")),
    placeholderData: { mapScope: DEFAULT_MAP_SCOPE },
  });

/**
 * 고르는 즉시 지도에 반영하고(낙관적), 실패하면 되돌립니다. 잘못된 값은 400 INVALID_INPUT.
 * 설정을 불러오지 못해 되돌릴 값이 없으면, 저장하지 않은 값이 남지 않게 조회를 처음 상태로 돌려 다시 불러옵니다.
 * 실패 안내(토스트)는 화면이 합니다.
 */
export function useSaveMapSettings() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (settings: MapSettings) => toMapSettings(await http.patch<MapSettingsDto>("/me/map-settings", settings)),
    onMutate: async (settings) => {
      await qc.cancelQueries({ queryKey: mapSettingsKey });
      const previous = qc.getQueryData<MapSettings>(mapSettingsKey);
      qc.setQueryData(mapSettingsKey, settings);
      return { previous };
    },
    onError: (_error, _settings, context) => {
      if (context?.previous) qc.setQueryData(mapSettingsKey, context.previous);
      else void qc.resetQueries({ queryKey: mapSettingsKey });
    },
    onSuccess: (saved) => qc.setQueryData(mapSettingsKey, saved),
  });
}
