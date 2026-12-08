import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";

export type InquiryType = "ACCOUNT" | "PLACE" | "CONTENT" | "PAYMENT" | "OTHER";
export type InquiryStatus = "PENDING" | "RESOLVED" | "CANCELLED";
export type Inquiry = { id: string; type: InquiryType; content: string; status: InquiryStatus; createdAt: string; processedAt: string | null };
export type InquiryPage = { items: Inquiry[]; hasNext: boolean };

export const inquiryLabels: Record<InquiryType, string> = {
  ACCOUNT: "계정", PLACE: "장소", CONTENT: "콘텐츠", PAYMENT: "결제", OTHER: "기타",
};
export const inquiryStatusLabels: Record<InquiryStatus, string> = {
  PENDING: "접수됨", RESOLVED: "처리 완료", CANCELLED: "취소됨",
};

const key = ["my-inquiries"] as const;

export function useMyInquiries(page: number) {
  return useQuery({ queryKey: [...key, page], queryFn: () => http.get<InquiryPage>("/inquiries", { query: { page } }) });
}

export function useInquiry(inquiryId: string) {
  return useQuery({ queryKey: [...key, "detail", inquiryId], queryFn: () => http.get<Inquiry>(`/inquiries/${encodeURIComponent(inquiryId)}`) });
}

export function useCreateInquiry() {
  const client = useQueryClient();
  return useMutation({ mutationFn: (body: { type: InquiryType; content: string }) => http.post<Inquiry>("/inquiries", body),
    onSuccess: () => client.invalidateQueries({ queryKey: key }) });
}

export function useCancelInquiry(inquiryId: string) {
  const client = useQueryClient();
  return useMutation({ mutationFn: () => http.delete<void>(`/inquiries/${encodeURIComponent(inquiryId)}`),
    onSuccess: () => client.invalidateQueries({ queryKey: key }) });
}
