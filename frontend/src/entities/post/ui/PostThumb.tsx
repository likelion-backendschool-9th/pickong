import { cn } from "@/shared/lib/cn";
import { Photo } from "@/shared/ui/display";
import { firstNoteText, firstPhotoUrl, type Post } from "../model";

/**
 * 게시물 썸네일 (#324): 첫 사진, 사진 없이 텍스트만 있으면 첫 텍스트를 메모지 모양으로, 둘 다 없으면 빈 칸
 * 그리드 · 검색 결과 · 장소 게시물 줄 · 게시 완료 화면이 같이 씀 (예전에는 photos[0]을 바로 읽어 사진 없는 글에서 깨졌음)
 *
 * @param url 따로 고른 사진 주소 (예: 장소가 찍힌 사진). 없으면 첫 사진
 * className으로 크기만 정함 (예: size-16, size-full). 안쪽 사진이 칸을 채우도록 relative를 늘 붙이므로 absolute를 함께 주지 않음 (cn은 겹친 클래스를 정리하지 않음)
 */
export function PostThumb({
  post,
  url,
  sizes = "160px",
  priority,
  className,
}: {
  post: Post;
  url?: string | null;
  sizes?: string;
  priority?: boolean;
  className?: string;
}) {
  const photo = url ?? firstPhotoUrl(post);
  if (photo) {
    return (
      <div className={cn("relative overflow-hidden bg-fill", className)}>
        <Photo src={photo} alt="" sizes={sizes} priority={priority} />
      </div>
    );
  }
  const text = firstNoteText(post);
  return (
    <div className={cn("relative flex overflow-hidden bg-warning-soft p-2", className)}>
      {text && <p className="line-clamp-4 text-[12px] leading-snug font-bold wrap-anywhere text-ink">{text}</p>}
    </div>
  );
}
