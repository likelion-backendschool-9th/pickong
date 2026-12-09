import { collectionMemberActive, db, findUser } from "../db.ts";
import { creatorGradeAssignments, creatorGrades, gradeOf } from "../lib/creatorGrades.ts";
import { HttpError, RawResponse } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";
import { qualificationOf } from "./creator.ts";

function validateRate(value: unknown) {
  if (typeof value !== "number") throw new HttpError(400, "INVALID_INPUT", "수수료를 확인해 주세요.");
  if (!Number.isFinite(value) || value < 0 || value > 1 || Math.abs(value * 100 - Math.round(value * 100)) > 1e-9) {
    throw new HttpError(400, "INVALID_INPUT", "수수료는 0~100% 사이의 정수로 입력해 주세요.");
  }
  return value;
}

function findGrade(id: number) {
  const grade = creatorGrades.find((item) => item.id === id);
  if (!grade) throw new HttpError(404, "CREATOR_GRADE_NOT_FOUND", "등급을 찾을 수 없어요.");
  return grade;
}

function assignment(userId: string) {
  const status = qualificationOf(userId);
  const user = findUser(userId);
  if (!user || !status) throw new HttpError(404, "CREATOR_NOT_FOUND", "크리에이터를 찾을 수 없어요.");
  const grade = gradeOf(userId);
  const id = db.users.indexOf(user) + 1;
  return { creatorId: id, userId: id, status, gradeId: grade.id, feeRate: grade.feeRate };
}

export const adminCreatorGradeRoutes = [
  requireAdmin({ method: "GET", path: "/api/v1/admin/creator-grades", handler: () => creatorGrades }),
  requireAdmin({ method: "POST", path: "/api/v1/admin/creator-grades", handler: ({ body }) => {
    const name = typeof body?.name === "string" ? body.name.trim() : "";
    if (!name || [...name].length > 255) throw new HttpError(400, "INVALID_INPUT", "등급명을 확인해 주세요.");
    const feeRate = validateRate(body.feeRate);
    if (creatorGrades.some((item) => item.name === name)) {
      throw new HttpError(409, "CREATOR_GRADE_NAME_TAKEN", "이미 사용 중인 등급명이에요.");
    }
    const grade = { id: creatorGrades.length + 1, name, feeRate, createdAt: new Date().toISOString() };
    creatorGrades.push(grade);
    return new RawResponse(201, { "Content-Type": "application/json" }, JSON.stringify(grade));
  } }),
  requireAdmin({ method: "PATCH", path: "/api/v1/admin/creator-grades/:gradeId", handler: ({ params, body }) => {
    if (!/^[1-9]\d*$/.test(params.gradeId)) throw new HttpError(400, "INVALID_INPUT", "등급을 확인해 주세요.");
    const rate = validateRate(body?.feeRate);
    const grade = findGrade(Number(params.gradeId));
    grade.feeRate = rate;
    return grade;
  } }),
  requireAdmin({ method: "GET", path: "/api/v1/admin/creators/:userId/grade", handler: ({ params }) => assignment(params.userId) }),
  requireAdmin({ method: "PUT", path: "/api/v1/admin/creators/:userId/grade", handler: ({ params, body }) => {
    if (!Number.isSafeInteger(body?.gradeId) || body.gradeId <= 0) throw new HttpError(400, "INVALID_INPUT", "등급을 확인해 주세요.");
    if (assignment(params.userId).status !== "APPROVED" || !collectionMemberActive(params.userId)) {
      throw new HttpError(409, "CREATOR_GRADE_NOT_ASSIGNABLE", "이 크리에이터에게 등급을 배정할 수 없어요.");
    }
    const grade = findGrade(body.gradeId);
    creatorGradeAssignments.set(params.userId, grade.id);
    return assignment(params.userId);
  } }),
];
