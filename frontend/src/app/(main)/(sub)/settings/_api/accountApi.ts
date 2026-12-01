import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { providerSlug, type SocialProvider } from "@/shared/auth/socialProviders";

/* 계정 설정: 로그인 수단 · 약관 동의 · 푸시 알림 · 지도 공개 범위 · 디바이스 · 탈퇴 */

export type TermsType = "SERVICE" | "PRIVACY" | "MARKETING";

export interface Agreement {
  type: TermsType;
  title: string;
  required: boolean;
  version: string;
  agreed: boolean;
  agreedAt: string | null;
}

export type NotificationItem = "like" | "comment" | "follow" | "message" | "planReminder";

/** 푸시 알림 설정. 마케팅 수신(이벤트 · 혜택)은 여기에 없습니다. 약관 동의 기록이 기준이라 화면이 약관 API(useUpdateAgreement)로 바꿉니다. */
export interface NotificationSettings {
  pushEnabled: boolean;
  items: Record<NotificationItem, boolean>;
}

/** 지도 공개 범위. PUBLIC이면 내 저장 장소 · 게시물에 첨부한 장소가 다른 회원의 지도에 보이고, PRIVATE이면 보이지 않습니다. */
export type MapVisibility = "PUBLIC" | "PRIVATE";

/** GET · PATCH /me/map-settings. 저장한 적이 없으면 서버가 기본값 PUBLIC을 줍니다. */
export interface MapSettings {
  mapVisibility: MapVisibility;
}

export interface Device {
  id: string;
  name: string;
  platform: "IOS" | "ANDROID" | "WEB";
  appVersion: string;
  lastActiveAt: string;
  isCurrent: boolean;
  pushEnabled: boolean;
}

/** 연결된 소셜 로그인 수단. 이메일은 제공자가 주지 않으면 null. 목록은 연결한 순서입니다. */
export interface SocialAccount {
  provider: SocialProvider;
  email: string | null;
  connectedAt: string;
  /** 해제할 수 있는지. 가입할 때 사용한 수단(가장 먼저 연결된 것)은 서버가 false로 줍니다. */
  canUnlink: boolean;
}

export const accountKeys = {
  socialAccounts: ["me", "social-accounts"] as const,
  agreements: ["me", "agreements"] as const,
  notifications: ["me", "notification-settings"] as const,
  map: ["me", "map-settings"] as const,
  devices: ["me", "devices"] as const,
};

export const useSocialAccounts = () =>
  useQuery({ queryKey: accountKeys.socialAccounts, queryFn: () => http.get<SocialAccount[]>("/me/social-accounts") });

/**
 * 계정 추가 연결 시작. 로그인한 상태에서 서버가 이 회원 전용의 1회용 연결 주소를 만들어 주고,
 * 그 주소로 이동해 제공자 인증(추가 인증)을 마치면 서버가 /settings/login-methods?linked= 또는 ?error=로 돌려보냅니다.
 */
export const useStartSocialLink = () =>
  useMutation({
    mutationFn: (provider: SocialProvider) =>
      http.post<{ authorizationUrl: string }>(`/me/social-accounts/${providerSlug(provider)}`),
  });

/** 연결 해제. 가입할 때 사용한 수단이면 409 SIGNUP_METHOD_CANNOT_BE_UNLINKED, 연결되지 않았으면 404 SOCIAL_ACCOUNT_NOT_LINKED */
export function useUnlinkSocialAccount() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (provider: SocialProvider) => http.delete<void>(`/me/social-accounts/${providerSlug(provider)}`),
    onSettled: () => qc.invalidateQueries({ queryKey: accountKeys.socialAccounts }),
  });
}

export const useAgreements = () => useQuery({ queryKey: accountKeys.agreements, queryFn: () => http.get<Agreement[]>("/me/agreements") });

export function useUpdateAgreement() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { type: TermsType; agreed: boolean }) => http.patch<Agreement[]>("/me/agreements", input),
    onSuccess: (list) => qc.setQueryData(accountKeys.agreements, list),
  });
}

export const useNotificationSettings = () =>
  useQuery({ queryKey: accountKeys.notifications, queryFn: () => http.get<NotificationSettings>("/me/notification-settings") });

export function useSaveNotificationSettings() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (settings: NotificationSettings) => http.put<NotificationSettings>("/me/notification-settings", settings),
    onSuccess: (s) => qc.setQueryData(accountKeys.notifications, s),
  });
}

export const useMapSettings = () =>
  useQuery({ queryKey: accountKeys.map, queryFn: () => http.get<MapSettings>("/me/map-settings") });

/** 값이 PUBLIC · PRIVATE가 아니면 400 INVALID_INPUT */
export function useSaveMapSettings() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (settings: MapSettings) => http.patch<MapSettings>("/me/map-settings", settings),
    onSuccess: (s) => qc.setQueryData(accountKeys.map, s),
  });
}

export const useDevices = () => useQuery({ queryKey: accountKeys.devices, queryFn: () => http.get<Device[]>("/me/devices") });

export function useUpdateDevice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, pushEnabled }: { id: string; pushEnabled: boolean }) => http.patch<Device>(`/me/devices/${id}`, { pushEnabled }),
    onSuccess: () => qc.invalidateQueries({ queryKey: accountKeys.devices }),
  });
}

export function useRemoveDevice() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => http.delete<void>(`/me/devices/${id}`),
    onSuccess: () => qc.invalidateQueries({ queryKey: accountKeys.devices }),
  });
}

export const useWithdraw = () =>
  useMutation({ mutationFn: (input: { reason: string; detail: string }) => http.post<void>("/me/withdrawal", input) });
