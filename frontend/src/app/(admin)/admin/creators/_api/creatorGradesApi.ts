import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { moderationApi } from "../../_api/moderationApi";

export interface CreatorGrade {
  id: number;
  name: string;
  feeRate: number;
  createdAt: string;
}

interface Assignment {
  status: "APPROVED" | "SUSPENDED";
  gradeId: number | null;
  feeRate: number | null;
}

const key = ["admin", "creator-grades"];
const assignmentPath = (userId: string) => "/admin/creators/" + encodeURIComponent(userId) + "/grade";

export function useCreatorGrades() {
  return useQuery({ queryKey: key, queryFn: () => http.get<CreatorGrade[]>("/admin/creator-grades"), retry: false });
}

export function useCreatorGradeAssignment(username: string) {
  return useQuery({
    queryKey: [...key, "assignment", username],
    queryFn: async () => {
      const matches = await moderationApi.users(username, "ALL");
      const user = matches.find((item) => item.username === username);
      return user ? { userId: user.id, value: await http.get<Assignment>(assignmentPath(user.id)) } : null;
    },
    retry: false,
  });
}

type GradeChange =
  | { name: string; feeRate: number }
  | { gradeId: number; feeRate: number }
  | { userId: string; gradeId: number };

export function useChangeCreatorGrade() {
  const client = useQueryClient();
  return useMutation<CreatorGrade | Assignment, Error, GradeChange>({
    mutationFn: (change: GradeChange) => {
      if ("userId" in change) return http.put<Assignment>(assignmentPath(change.userId), { gradeId: change.gradeId });
      if ("name" in change) return http.post<CreatorGrade>("/admin/creator-grades", change);
      return http.patch<CreatorGrade>("/admin/creator-grades/" + change.gradeId, { feeRate: change.feeRate });
    },
    onSuccess: () => client.invalidateQueries({ queryKey: key }),
  });
}
