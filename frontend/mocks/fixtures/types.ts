/**
 * Mock 서버가 응답하는 DTO 형태.
 * 실제 백엔드(Spring Boot) 계약이 정해지면 이 형태를 계약에 맞추고,
 * 프론트 쪽 차이는 src/entities/<엔티티>/api/mapper.ts에서 흡수합니다.
 */
export type Visibility = "PUBLIC" | "FOLLOWERS" | "PRIVATE";

export type PlaceCategory =
  | "CAFE"
  | "RESTAURANT"
  | "PHOTO_SPOT"
  | "SHOP"
  | "EXHIBITION"
  | "STREET"
  | "PARK"
  | "ATTRACTION"
  | "STATION"
  | "ETC";

export interface UserRow {
  id: string;
  /** 아이디 */
  username: string;
  /** 표시 이름 = 이름 ?? username (관리자 화면용). 이름을 바꾸면 users.ts가 다시 계산합니다. 회원 화면은 username만 보여 줍니다. */
  nickname: string;
  /** 사용자가 정한 이름(중복 가능). undefined(기존 fixture)면 nickname을 이름으로 봅니다. null이면 이름 없음 */
  name?: string | null;
  profileImageUrl: string | null;
  bio: string;
  region: string;
  postCount: number;
  followerCount: number;
  followingCount: number;
  /** 유료 컬렉션을 판매할 수 있는 크리에이터 */
  isCreator?: boolean;
  /** 마지막으로 아이디(username)를 바꾼 시각(ISO). 없으면 아직 바꾼 적 없음 → 바로 바꿀 수 있음 */
  usernameChangedAt?: string;
}

export interface BusinessHoursDto {
  open: string; // HH:mm
  close: string; // HH:mm (24:00 = 자정)
  closedDays: number[]; // 0=일 ~ 6=토
}

export interface PlaceRow {
  id: string;
  name: string;
  address: string;
  region: string;
  lat: number;
  lng: number;
  category: PlaceCategory;
  isCustom: boolean;
  ownerId: string | null;
  visibility: Visibility;
  description: string;
  imageUrl: string | null;
  businessHours: BusinessHoursDto | null;
  /** 남이 공유한 내 장소를 가져와 만든 복제본이면 원본 장소 id (#509) */
  copiedFromPlaceId?: string | null;
}

/** 게시물 항목 (#308 · #324). 없으면(예전 예시 데이터) photos를 사진 항목으로 씀 */
export type PostItemRow =
  | { type: "PHOTO"; url: string; placeId: string | null; caption: string | null; mediaFileId?: number }
  | { type: "NOTE"; placeId: string | null; text: string };

export interface PostRow {
  id: string;
  authorId: string;
  photos: { url: string; placeId: string | null }[];
  items?: PostItemRow[];
  /** 사진마다 한마디 쓰기 (splitContent) */
  splitContent?: boolean;
  content: string;
  visibility: Visibility;
  likeCount: number;
  likedByMe: boolean;
  bookmarkedByMe: boolean;
  createdAt: string;
}

export interface CommentRow {
  id: string;
  postId: string;
  authorId: string;
  parentId: string | null;
  /** 소프트 삭제되면 null (대댓글이 남아 "삭제된 댓글입니다"로 보일 때) */
  content: string | null;
  /** 소프트 삭제 여부. fixture에는 없을 수 있어 선택값입니다 */
  deleted?: boolean;
  createdAt: string;
  /** 관리자가 숨긴 댓글 (#233) */
  hidden?: boolean;
}

export type VisitStatus = "WANT_TO_GO" | "VISITED";

export interface SavedPlaceRow {
  id: string;
  ownerId: string;
  placeId: string;
  collectionIds: string[];
  visitStatus: VisitStatus;
  memo: string;
  savedAt: string;
  source: { type: "POST" | "COLLECTION" | "LINK_IMPORT" | "SEARCH" | "CUSTOM"; refId: string | null; label: string };
  /** 내가 올린 사진 (#292). 지금은 장소당 1장. mediaId는 mock 업로드(handlers/media.ts)의 사진 id */
  photo?: { id: string; mediaId: number; url: string; createdAt: string } | null;
}

export interface CollectionRow {
  saleEnabled?: boolean;
  hiddenAt?: string | null;
  id: string;
  ownerId: string;
  title: string;
  description: string;
  coverImageUrl: string | null;
  visibility: Visibility;
  pinColor: "LIME" | "GREEN" | "BROWN";
  /** 지도 핀 아이콘 이름. 없으면 null */
  pinIcon?: string | null;
  /** 탐색 화면 노출 여부. 없으면 true (ERD 기본값) */
  isListed?: boolean;
  createdAt: string;
  /** 유료 컬렉션 가격(원). 없으면 무료. 크리에이터의 전체 공개 컬렉션만 유료로 설정할 수 있습니다. */
  price?: number | null;
  /**
   * 장소 순서(장소 id). 백엔드 collection_places.sort_order 역할입니다.
   * 담긴 장소(저장 장소의 collectionIds)만 이 순서로 보이고, 여기에 없는 장소는 저장한 순서대로 뒤에 붙습니다.
   */
  placeOrder?: string[];
  /** 회원별 컬렉션 순서 (백엔드 collections.sort_order, #584). 없으면 db가 최근에 만든 순서로 채움 */
  sortOrder?: number;
}

/** 유료 컬렉션 구매 기록 (단건 구매 · 한 번 사면 계속 열람) */
export interface PurchaseRow {
  id: string;
  userId: string;
  collectionId: string;
  amount: number;
  /** 판매 시점에 저장한 수수료(원). 정산과 매출은 이 값을 합치고 율로 다시 계산하지 않음 */
  fee?: number;
  /** TEST: 개발용 테스트 결제 / CARD: 카드 결제 (지금은 mock PG 승인) */
  method: "TEST" | "CARD";
  /** 카드 결제일 때 카드사 · 할부 개월 (0 = 일시불) */
  card?: { company: string; installment: number } | null;
  purchasedAt: string;
  /** 구매 콘텐츠를 처음 연 시각. 없으면 아직 열람하지 않음 */
  firstViewedAt?: string | null;
  status?: "PAID" | "REFUND_REQUESTED" | "REFUNDED" | "REFUND_REJECTED";
  refund?: { processingStatus?: "REQUESTED" | "PROCESSING" | "CANCEL_UNKNOWN" | "REJECTED" | "COMPLETED"; reason: string; detail: string; requestedAt: string; processedAt: string | null; processedBy?: string | null; rejectReason: string | null } | null;
}

export interface ReservationDto {
  type: "RESTAURANT" | "SHOW" | "EXHIBITION" | "STAY" | "ETC";
  startTime: string;
  endTime: string;
  people: number;
  reservationNumber: string;
  link: string;
  memo: string;
}

/** 일정 장소: 시간이 정해진 곳(영화 · 식당 예약 등)만 fixedTime(HH:mm) */
export interface PlanItemRow {
  id: string;
  placeId: string;
  fixedTime: string | null;
  visited: boolean;
}

/** PLANNING: 계획 중 / UPCOMING: 계획 완료 / DONE: 방문 기록 완료 */
export interface PlanRow {
  id: string;
  ownerId: string;
  title: string;
  date: string;
  region: string;
  memo: string;
  status: "PLANNING" | "UPCOMING" | "DONE";
  items: PlanItemRow[];
}

/** 앱 안 알림 (common_blueprint 5.16). id는 숫자 문자열(커서 비교), 받는 사람은 mock의 내 계정 */
export interface NotificationRow {
  id: string;
  type: "FOLLOW" | "FEED_LIKE" | "COMMENT" | "COMMENT_REPLY" | "COMMENT_LIKE" | "PLAN_REMINDER";
  /** 한 사람. 일정 알림은 null */
  actorId: string | null;
  postId: string | null;
  /** 일정 알림의 mock 일정(db.plans) id. 아니면 없음 */
  planId?: string;
  /** mock 댓글(db.comments) id. 본문은 그 댓글에서 읽음 */
  commentId: string | null;
  createdAt: string;
  read: boolean;
}

/** DM 대화방 (1:1). lastReadAt: 사용자별로 마지막으로 읽은 시각 */
/** 1:1과 그룹 (백엔드와 같은 규칙: 그룹은 방장 없이 나 포함 3~10명) */
export interface ConversationRow {
  id: string;
  type: "DIRECT" | "GROUP";
  /** 그룹 이름 */
  title?: string;
  /** 그룹 대표 사진 (mock 사진 id, GROUP_IMAGE). 없으면 참여자 얼굴 */
  imageMediaId?: number;
  /** 참여 중인 사람 (들어온 순) */
  memberIds: string[];
  lastReadAt: Record<string, string>;
  /** 알림을 끈 사람 */
  mutedBy?: string[];
  createdAt: string;
}

/** 그룹 안내 메시지 내용 (사람은 그때의 아이디) */
export interface SystemEventRow {
  event: "CREATED" | "INVITED" | "LEFT" | "RENAMED" | "IMAGE_CHANGED" | "IMAGE_REMOVED";
  actor: { id: string; username: string };
  targets: { id: string; username: string }[];
  title: string | null;
}

export type MessageAttachmentRow =
  | { type: "POST"; refId: string }
  | { type: "PLACE"; refId: string }
  /** 채팅 사진 (mock media의 사진 id). 주소는 대화방 사진 주소로 내려갑니다 */
  | { type: "IMAGE"; mediaId: number };

export interface MessageRow {
  id: string;
  conversationId: string;
  senderId: string;
  /** 없으면 TEXT */
  type?: "TEXT" | "SYSTEM";
  text: string;
  system?: SystemEventRow;
  attachment: MessageAttachmentRow | null;
  createdAt: string;
}

// ── 관리자 장소 (/admin/places, placeId는 places.public_id UUID) ──────────

export interface AdminPlaceBusinessHoursDto {
  dayOfWeek: number;
  openTime: number;
  closeTime: number;
  closed: boolean;
}

export interface AdminPlaceHoursExceptionDto {
  exceptionDate: string;
  closed: boolean;
  openTime: number | null;
  closeTime: number | null;
  note: string | null;
}

export interface AdminPlaceSummaryDto {
  id: string;
  name: string;
  address: string | null;
  category: string | null;
  sourceType: string;
  imageUrl: string | null;
}

export interface AdminPlaceDetailDto extends AdminPlaceSummaryDto {
  visibility: string | null;
  lat: number;
  lng: number;
  businessHours: AdminPlaceBusinessHoursDto[];
  hoursExceptions: AdminPlaceHoursExceptionDto[];
}

export interface AdminMediaTicketDto {
  mediaId: string;
  uploadUrl: string;
  uploadHeaders: Record<string, string>;
}

export interface AdminMediaConfirmationDto {
  mediaId: string;
  url: string;
  contentType: string;
  sizeBytes: number;
}

/** 판매 버전의 장소 (백엔드 collection_version_places). 구매 당시 값이라 원본 장소가 바뀌어도 그대로입니다. */
export interface CollectionVersionPlaceRow {
  placeId: string;
  name: string;
  address: string | null;
  lat: number;
  lng: number;
  category: string;
  phone: string | null;
  description: string | null;
  /** 구매 당시 장소 사진. 원본 사진이 바뀌어도 그대로 (#352) */
  imageUrl: string | null;
  /** 요일(0~6) 순. 시각은 자정부터의 분 */
  businessHours: { dayOfWeek: number; openTime: number; closeTime: number; closed: boolean }[];
}

/** 판매 버전 (백엔드 collection_versions). 구매가 승인될 때 내용이 바뀌었으면 하나씩 생깁니다. */
export interface CollectionVersionRow {
  collectionId: string;
  versionNo: number;
  title: string;
  description: string | null;
  pinColor: "LIME" | "GREEN" | "BROWN";
  pinIcon: string | null;
  createdAt: string;
  places: CollectionVersionPlaceRow[];
}
