import { http } from "@/shared/api/http";
import type { ImportJobDto } from "./dto";
import { toImportJob } from "./mapper";

/** AI 링크 가져오기 (common_blueprint 5.18) */
export const importApi = {
  start: async (input: { url: string } | { text: string }) =>
    toImportJob(await http.post<ImportJobDto>("/place-imports", input)),
  get: async (id: string) => toImportJob(await http.get<ImportJobDto>(`/place-imports/${encodeURIComponent(id)}`)),
  cancel: (id: string) => http.delete<void>(`/place-imports/${encodeURIComponent(id)}`),
};
