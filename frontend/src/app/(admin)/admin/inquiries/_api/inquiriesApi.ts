import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type AdminInquiryStatus = "PENDING" | "RESOLVED" | "CANCELLED";
export type AdminInquiryFilter = AdminInquiryStatus | "ALL";
export type AdminInquiry = {
  id: string;
  username: string;
  type: string;
  content: string;
  status: AdminInquiryStatus;
  createdAt: string;
};

const key = ["admin-inquiries"] as const;

export function useAdminInquiries(status: AdminInquiryFilter) {
  return useQuery({ queryKey: [...key, status],
    queryFn: () => http.get<AdminInquiry[]>("/admin/inquiries", { query: { status } }) });
}

export function useResolveInquiry() {
  const client = useQueryClient();
  return useMutation({ mutationFn: (id: string) => http.post<void>(`/admin/inquiries/${encodeURIComponent(id)}/resolve`, {}),
    onSuccess: () => client.invalidateQueries({ queryKey: key }) });
}
