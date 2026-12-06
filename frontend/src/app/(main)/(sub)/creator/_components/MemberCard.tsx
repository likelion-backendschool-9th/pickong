import { BadgeCheck } from "lucide-react";
import Link from "next/link";
import type { User } from "@/entities/user";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Avatar, Badge } from "@/shared/ui/display";
import type { CreatorApplication } from "../_api/creatorApi";
import { CREATOR_CATEGORIES } from "../_lib/creator";

/** 크리에이터 화면 맨 위의 내 회원 정보. 승인 뒤에는 활동 분야와 승인일도 보여 줌 */
export function MemberCard({ me, approved, application }: { me: User; approved: boolean; application: CreatorApplication | null }) {
  const active = approved && application?.status === "APPROVED" ? application : null;
  const category = CREATOR_CATEGORIES.find((c) => c.value === active?.category)?.label;
  // 회원이 적은 주소라 http(s)만 링크로 만듦
  const channel = active?.channelUrl && /^https?:\/\//i.test(active.channelUrl) ? active.channelUrl : null;

  return (
    <section className="mb-4 rounded-card border border-line px-4 py-4">
      <div className="flex items-center gap-3">
        <Avatar src={me.profileImageUrl} name={me.username} size={52} />
        <div className="min-w-0 flex-1">
          <p className="flex items-center gap-1.5">
            <span className="truncate text-[16px] font-bold">{me.username}</span>
            {approved && (
              <Badge tone="lime">
                <BadgeCheck size={12} className="mr-0.5" aria-hidden />
                크리에이터
              </Badge>
            )}
          </p>
          <p className="mt-0.5 text-[12px] text-ink-sub">
            게시물 {me.postCount.toLocaleString()} · 팔로워 {me.followerCount.toLocaleString()}
            {me.region && ` · ${me.region}`}
          </p>
        </div>
        <Link href={routes.editProfile()} className="shrink-0 text-[12px] font-bold text-primary-deep">
          프로필 수정
        </Link>
      </div>
      {me.bio && <p className="mt-3 line-clamp-2 text-[13px] text-ink-sub">{me.bio}</p>}
      {active && (
        <dl className="mt-3 grid grid-cols-[72px_1fr] gap-y-1 border-t border-line pt-3 text-[12px]">
          {category && (
            <>
              <dt className="text-ink-faint">활동 분야</dt>
              <dd>{category}</dd>
            </>
          )}
          {active.reviewedAt && (
            <>
              <dt className="text-ink-faint">승인일</dt>
              <dd className="tabular-nums">{formatDotDate(active.reviewedAt)}</dd>
            </>
          )}
          {channel && (
            <>
              <dt className="text-ink-faint">활동 채널</dt>
              <dd className="truncate">
                <a href={channel} target="_blank" rel="noopener noreferrer" className="underline">{channel}</a>
              </dd>
            </>
          )}
        </dl>
      )}
    </section>
  );
}
