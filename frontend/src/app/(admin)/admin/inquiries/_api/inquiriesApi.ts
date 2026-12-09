import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type AdminInquiryStatus = "PENDING" | "RESOLVED" | "CANCELLED";
export type AdminInquiryFilter = AdminInquiryStatus | "ALL";
export type InquiryIssueKind = "BUG" | "USABILITY" | "POLICY" | "FEATURE_REQUEST" | "OTHER";
export type InquiryRootCause = "PRODUCT" | "INFORMATION" | "POLICY" | "EXTERNAL" | "UNKNOWN";
export type AdminInquiry = {
  id: string;
  username: string;
  type: string;
  content: string;
  status: AdminInquiryStatus;
  createdAt: string;
  issueKind: InquiryIssueKind | null;
  rootCause: InquiryRootCause | null;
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

export function useClassifyInquiry() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: ({ id, issueKind, rootCause }: { id: string; issueKind: InquiryIssueKind; rootCause: InquiryRootCause }) =>
      http.patch<void>(`/admin/inquiries/${encodeURIComponent(id)}/analysis`, { issueKind, rootCause }),
    onSuccess: () => client.invalidateQueries({ queryKey: key }),
  });
}
