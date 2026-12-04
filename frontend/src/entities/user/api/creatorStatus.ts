import { useQuery } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export interface CreatorQualification {
  status: "NONE" | "PENDING" | "APPROVED" | "REJECTED" | "SUSPENDED";
}

export const creatorKey = ["me", "creator"] as const;

export function creatorOverviewQuery<T extends CreatorQualification>() {
  return {
    queryKey: creatorKey,
    queryFn: () => http.get<T>("/me/creator"),
    staleTime: 0,
    refetchOnWindowFocus: true,
  };
}

export const useCreatorQualification = () => useQuery(creatorOverviewQuery<CreatorQualification>());
