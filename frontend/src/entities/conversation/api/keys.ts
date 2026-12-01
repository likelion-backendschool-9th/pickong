export const conversationKeys = {
  all: ["conversations"] as const,
  list: () => [...conversationKeys.all, "list"] as const,
  unread: () => [...conversationKeys.all, "unread"] as const,
  detail: (id: string) => [...conversationKeys.all, "detail", id] as const,
  /** 공유한 사진 · 장소. 상세 키 아래에 두어 새 메시지로 상세를 다시 불러올 때 함께 다시 불러옵니다 */
  shared: (id: string, type: "IMAGE" | "PLACE") => [...conversationKeys.detail(id), "shared", type] as const,
  /** 대화방 메시지 (MessageThread). 실시간 이벤트를 이 캐시에 직접 넣습니다 */
  messages: (id: string) => [...conversationKeys.all, "messages", id] as const,
};
