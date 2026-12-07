import { ApiError } from "@/shared/api/errors";

/**
 * 서버가 아직 이 API를 만들지 않았는지. 경로가 서버로 가는데 서버에 없으면 404가 옴.
 * 백엔드보다 화면이 먼저 배포돼도 오류 화면 대신 준비 중으로 보이게 하려고 구분함. 다른 오류는 그대로 오류 화면
 */
export const isBackendMissing = (error: unknown) => error instanceof ApiError && error.isNotFound;
