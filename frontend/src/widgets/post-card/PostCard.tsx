"use client";

import { Ban, Flag, MapPinPlus, MessageCircle, MoreHorizontal, Pencil, Send, Share, Trash2 } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useState } from "react";
import { PlaceInfoBar, type Place } from "@/entities/place";
import { firstPhotoUrl, placeOfItem, type Post } from "@/entities/post";
import { useMe } from "@/entities/user";
import { BlockUserSheet } from "@/features/block-user";
import { BookmarkButton } from "@/features/bookmark-post";
import { DeletePostSheet } from "@/features/delete-post";
import { ReportSheet } from "@/features/report-content";
import { LikeButton } from "@/features/like-post";
import { SavePlaceSheet } from "@/features/save-place";
import { SendDmSheet, type DmShare } from "@/features/send-dm";
import { routes } from "@/shared/config/routes";
import { cn } from "@/shared/lib/cn";
import { formatRelative } from "@/shared/lib/date";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Carousel, Dots } from "@/shared/ui/Carousel";
import { Avatar, Photo } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { CommentSheet } from "./CommentSheet";
import { PlaceMapSheet } from "./PlaceMapSheet";

type Sheet =
  | { type: "map"; place: Place }
  | { type: "save"; single?: Place }
  | { type: "comments" }
  | { type: "share" }
  | { type: "dm" }
  | { type: "menu" }
  | { type: "delete" }
  | { type: "block" }
  | { type: "report" }
  | null;

/** DM으로 보낼 게시물 카드. 받는 사람은 자기 권한으로 보고, 볼 수 없으면 작성자만 보입니다 (common 5.13) */
function postShare(post: Post): DmShare {
  const { id, username, nickname, profileImageUrl } = post.author;
  const firstLine = post.previewText.split("\n")[0];
  return {
    attachment: { type: "POST", postId: post.id },
    preview: {
      type: "POST",
      author: { id, username, nickname, profileImageUrl },
      post: { id: post.id, imageUrl: firstPhotoUrl(post), excerpt: firstLine.slice(0, 100) },
    },
    summary: firstLine ? `${username}님의 게시물 · ${firstLine}` : `${username}님의 게시물`,
  };
}

/**
 * 피드 카드. 사진 · 텍스트 항목을 넘겨 보고(#324), 넘기면 아래 장소 정보와 한마디도 함께 바뀝니다.
 * - 사진 장면: 사진 + (있으면) 한마디 / 텍스트 장면: 사진 자리에 메모지 모양 글 카드
 * - 항목이 없는 글만 있는 게시물은 넘기는 영역을 숨기고, 본문이 없으면 본문 줄을 숨김
 * - preview: 게시 전 미리보기. 아직 없는 게시물이라 넘겨 보기만 되고 나머지는 눌리지 않게(inert) 함
 *   장소 바도 막음: 지도 시트의 [찜콩하기]가 없는 게시물(id "preview")을 출처로 저장하려 하고, [장소 상세 보기]는 작성 화면을 떠나 써 둔 내용이 사라짐
 * 사진 번호와 시트 상태를 카드가 가지고 있어서, 시트를 닫거나 저장한 뒤에도 보던 사진이 유지됩니다.
 */
export function PostCard({
  post,
  priority,
  preview = false,
  focusCommentId,
}: {
  post: Post;
  priority?: boolean;
  preview?: boolean;
  focusCommentId?: string | null;
}) {
  const [index, setIndex] = useState(0);
  // focusCommentId(알림에서 바로 간 댓글, #319)가 있으면 댓글 시트를 연 채로 시작하고, 닫으면 다음부터는 평소처럼 엶
  const [sheet, setSheet] = useState<Sheet>(focusCommentId ? { type: "comments" } : null);
  const [focus, setFocus] = useState(focusCommentId ?? null);
  const toast = useToast();
  const currentPlace = placeOfItem(post, index);
  const current = post.items[index];
  const caption = current?.type === "photo" ? current.caption : null;
  const close = () => {
    setSheet(null);
    setFocus(null);
  };
  const { data: me } = useMe();
  const router = useRouter();
  const pathname = usePathname();
  // ⋯ 메뉴 (#327): 내 글이면 수정 · 삭제, 남의 글이면 신고 · 작성자 차단. 작성자 공개 id와 내 공개 id(users.public_id)로 비교
  // 메뉴는 화면에서만 나누고, 남의 글 수정 · 삭제는 백엔드가 403으로 다시 막음. 비로그인 · 미리보기는 ⋯ 숨김
  const mine = !!me && me.id === post.author.id;
  // 상세 화면에서 지웠으면 피드로 (목록에서는 카드가 캐시에서 빠져 사라짐)
  const afterDelete = () => {
    if (pathname === routes.post(post.id)) router.replace(routes.feed());
  };

  /** 다른 앱으로 공유: 기기 공유 시트가 있으면 열고, 없으면 링크 복사 */
  const shareLink = async () => {
    const url = `${window.location.origin}${routes.post(post.id)}`;
    try {
      if (navigator.share) await navigator.share({ title: "찜콩", url });
      else {
        await navigator.clipboard.writeText(url);
        toast({ message: "링크를 복사했어요" });
      }
    } catch {
      /* 공유 취소 */
    }
  };

  return (
    <article className="pb-5" aria-label={`${post.author.username}님의 게시물`}>
      <header inert={preview} className="flex items-center gap-2.5 px-4 py-2.5">
        <Link href={routes.user(post.author.username)} className="flex min-w-0 flex-1 items-center gap-2.5">
          <Avatar src={post.author.profileImageUrl} name={post.author.username} size={36} />
          <span className="min-w-0">
            <span className="block truncate text-[14px] font-bold">{post.author.username}</span>
            <span className="block truncate text-[12px] text-ink-faint">
              {post.author.region} · {formatRelative(post.createdAt)}
            </span>
          </span>
        </Link>
        {me && !preview && (
          <button
            type="button"
            aria-label="더 보기"
            aria-haspopup="dialog"
            onClick={() => setSheet({ type: "menu" })}
            className="inline-flex size-10 items-center justify-center rounded-full text-ink-sub active:bg-fill"
          >
            <MoreHorizontal size={20} />
          </button>
        )}
      </header>

      {post.items.length > 0 && (
        <>
          <Carousel
            className="aspect-[13/10] w-full bg-fill"
            count={post.items.length}
            index={index}
            onIndexChange={setIndex}
            label={`${post.author.username}님의 사진 · 텍스트`}
            renderSlide={(i) => {
              const item = post.items[i];
              return item.type === "photo" ? (
                <Photo src={item.url} alt={placeOfItem(post, i)?.name ?? "게시물 사진"} priority={priority && i === 0} />
              ) : (
                // 텍스트: 사진 자리에 메모지 모양 글 카드. 최대 500자라 길면 카드 안에서 스크롤
                <div className="h-full overflow-y-auto bg-warning-soft px-6 py-8">
                  <p className="text-[17px] leading-relaxed font-bold whitespace-pre-line wrap-anywhere text-ink">{item.text}</p>
                </div>
              );
            }}
          />

          <div inert={preview}>
            <PlaceInfoBar place={currentPlace} onClick={() => currentPlace && setSheet({ type: "map", place: currentPlace })} />
          </div>
          {/* 한마디: 지금 보는 사진의 글. 넘기면 바뀜 */}
          {caption && <p className="px-4 pt-1.5 text-[14px] leading-relaxed whitespace-pre-line wrap-anywhere text-ink">{caption}</p>}
          <Dots count={post.items.length} index={index} />
        </>
      )}

      <div inert={preview} className="mt-1 flex items-center px-1.5">
        <LikeButton post={post} />
        <button
          type="button"
          aria-label="댓글"
          onClick={() => setSheet({ type: "comments" })}
          className="inline-flex size-11 items-center justify-center rounded-full active:bg-fill"
        >
          <MessageCircle size={23} strokeWidth={1.6} />
        </button>
        <button
          type="button"
          aria-label="공유"
          onClick={() => setSheet({ type: "share" })}
          className="inline-flex size-11 items-center justify-center rounded-full active:bg-fill"
        >
          <Send size={22} strokeWidth={1.6} />
        </button>

        <div className="ml-auto flex items-center gap-1">
          <button
            type="button"
            onClick={() => setSheet({ type: "save" })}
            disabled={post.places.length === 0}
            aria-label="장소 찜콩"
            className={cn(
              "inline-flex h-11 min-w-11 flex-col items-center justify-center rounded-full px-1 active:bg-fill disabled:opacity-40",
            )}
          >
            <MapPinPlus size={22} strokeWidth={1.6} className="text-primary-deep" />
            <span className="text-[10px] text-ink-sub">장소 찜콩</span>
          </button>
          <BookmarkButton post={post} />
        </div>
      </div>

      <div inert={preview} className="px-4">
        <p className="text-[13px] font-bold">좋아요 {post.likeCount.toLocaleString()}개</p>
        {/* 본문: 게시물 전체 글. 아이디 아래 줄에 보여 줌. 본문 없이 한마디 · 텍스트만 쓴 게시물은 숨김
            전역 word-break: keep-all이라 띄어쓰기 없는 긴 글이 화면 밖으로 밀려서 넘칠 때만 끊음(wrap-anywhere) */}
        {post.content.trim() && (
          <div className="mt-1 text-[14px] leading-relaxed">
            <Link href={routes.user(post.author.username)} className="font-bold">
              {post.author.username}
            </Link>
            <p className="mt-0.5 whitespace-pre-line wrap-anywhere">{post.content}</p>
          </div>
        )}
        {post.commentCount > 0 && (
          <button type="button" onClick={() => setSheet({ type: "comments" })} className="mt-1.5 text-[13px] text-ink-faint">
            댓글 {post.commentCount}개 보기
          </button>
        )}
      </div>

      <PlaceMapSheet
        place={sheet?.type === "map" ? sheet.place : null}
        onClose={close}
        onSave={(place) => setSheet({ type: "save", single: place })}
      />
      <SavePlaceSheet
        open={sheet?.type === "save"}
        onClose={close}
        places={sheet?.type === "save" && sheet.single ? [sheet.single] : post.places}
        currentPlace={sheet?.type === "save" && sheet.single ? undefined : currentPlace}
        source={{ type: "POST", refId: post.id, label: `${post.author.username}님의 게시물에서 발견` }}
      />
      <CommentSheet
        postId={post.id}
        count={post.commentCount}
        open={sheet?.type === "comments"}
        onClose={close}
        focusCommentId={focus}
      />
      <BottomSheet open={sheet?.type === "share"} onClose={close} title="공유">
        <div className="grid gap-1 pb-2">
          <button
            type="button"
            onClick={() => setSheet({ type: "dm" })}
            className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold active:bg-fill"
          >
            <Send size={20} strokeWidth={1.8} /> DM으로 보내기
          </button>
          <button
            type="button"
            onClick={() => {
              close();
              void shareLink();
            }}
            className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold active:bg-fill"
          >
            <Share size={20} strokeWidth={1.8} /> 다른 앱으로 공유
          </button>
        </div>
      </BottomSheet>
      <SendDmSheet open={sheet?.type === "dm"} onClose={close} share={postShare(post)} title="게시물을 DM으로 보내기" />
      <BottomSheet open={sheet?.type === "menu"} onClose={close} title={mine ? "내 게시물" : `${post.author.username}님의 게시물`}>
        <div className="grid gap-1 pb-2">
          {mine ? (
            <>
              <button
                type="button"
                onClick={() => {
                  close();
                  router.push(routes.editPost(post.id));
                }}
                className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold active:bg-fill"
              >
                <Pencil size={20} strokeWidth={1.8} /> 수정
              </button>
              <button
                type="button"
                onClick={() => setSheet({ type: "delete" })}
                className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold text-danger active:bg-fill"
              >
                <Trash2 size={20} strokeWidth={1.8} /> 삭제
              </button>
            </>
          ) : (
            <>
            <button
              type="button"
              onClick={() => setSheet({ type: "report" })}
              className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold active:bg-fill"
            >
              <Flag size={20} strokeWidth={1.8} /> 신고
            </button>
            <button
              type="button"
              onClick={() => setSheet({ type: "block" })}
              className="flex h-12 items-center gap-3 rounded-card px-2 text-[15px] font-bold text-danger active:bg-fill"
            >
              <Ban size={20} strokeWidth={1.8} /> 작성자 차단
            </button>
            </>
          )}
        </div>
      </BottomSheet>
      {mine && <DeletePostSheet post={post} open={sheet?.type === "delete"} onClose={close} onDeleted={afterDelete} />}
      {!mine && <ReportSheet target={{ type: "POST", id: post.id }} open={sheet?.type === "report"} onClose={close} />}
      {!mine && <BlockUserSheet username={post.author.username} open={sheet?.type === "block"} onClose={close} />}
    </article>
  );
}
