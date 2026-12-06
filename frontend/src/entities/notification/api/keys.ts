export const notificationKeys = {
  all: ["notifications"] as const,
  list: () => [...notificationKeys.all, "list"] as const,
  /** 종 아이콘 점. 목록과 따로 불러옵니다 */
  unread: () => [...notificationKeys.all, "unread"] as const,
};
