import { CREATOR_FEE_RATE } from "../feeRate.ts";

export const creatorGrades = [{ id: 1, name: "일반", feeRate: CREATOR_FEE_RATE, createdAt: "2026-01-01T00:00:00Z" }];
export const creatorGradeAssignments = new Map<string, number>();
export const gradeOf = (userId: string) => creatorGrades.find((grade) => grade.id === (creatorGradeAssignments.get(userId) ?? 1))!;
