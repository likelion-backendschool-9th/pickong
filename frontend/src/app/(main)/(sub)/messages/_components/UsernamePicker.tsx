"use client";

import { X } from "lucide-react";
import { useState } from "react";
import { GROUP_MAX_MEMBERS } from "@/entities/conversation";
import { useFollowing, useUserSearch, type User } from "@/entities/user";
import { useDebounced } from "@/shared/lib/useDebounced";
import { CheckMark } from "@/shared/ui/controls";
import { Avatar } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { pickError, type PickedUser } from "../_lib/group";

/**
 * 그룹 채팅에 초대할 사람 고르기 (그룹 만들기 · 초대 공용). 새 메시지처럼 검색어가 없으면 내가 팔로우하는 사람을,
 * 있으면 사람 검색(GET /search?type=user, #367) 결과를 보여 주고 눌러서 고르거나 뺍니다.
 * 나는 목록에서 빼고, 이미 참여 중인 사람은 '참여 중'으로 보여 주며 고를 수 없습니다.
 *
 * @param me      내 아이디
 * @param members 이미 참여 중인 사람의 아이디 (초대할 때)
 * @param seats   더 고를 수 있는 사람 수 (이미 고른 사람 포함하지 않음)
 */
export function UsernamePicker({
  picked,
  onChange,
  me,
  members = [],
  seats,
}: {
  picked: PickedUser[];
  onChange: (users: PickedUser[]) => void;
  me?: string;
  members?: string[];
  seats: number;
}) {
  const [query, setQuery] = useState("");
  const [error, setError] = useState<string | null>(null);
  const q = query.trim();
  const debounced = useDebounced(q);
  const { data: following = [], isLoading: followingLoading } = useFollowing(me ?? "");
  const { data: found = [], isFetching } = useUserSearch(debounced);

  const people = (q ? found : following).filter((u) => !u.isMe);
  const lower = (s: string) => s.toLowerCase();
  const isPicked = (u: User) => picked.some((p) => lower(p.username) === lower(u.username));
  const isMember = (u: User) => members.some((m) => lower(m) === lower(u.username));
  const full = picked.length >= seats;

  const toggle = (u: User) => {
    if (isPicked(u)) {
      onChange(picked.filter((p) => lower(p.username) !== lower(u.username)));
      setError(null);
      return;
    }
    const problem = pickError(lower(u.username), { me, members, picked: picked.map((p) => p.username) }, seats - picked.length);
    if (problem) return setError(problem);
    onChange([...picked, { username: u.username, profileImageUrl: u.profileImageUrl }]);
    setError(null);
  };

  return (
    <div>
      {picked.length > 0 && (
        <ul className="mb-3 flex flex-wrap gap-2" aria-label="초대할 사람">
          {picked.map((p) => (
            <li key={p.username} className="flex items-center gap-1.5 rounded-full bg-soft py-1 pr-1 pl-1.5">
              <Avatar src={p.profileImageUrl} name={p.username} size={24} />
              <span className="text-[13px] font-bold">{p.username}</span>
              <button
                type="button"
                onClick={() => onChange(picked.filter((x) => x.username !== p.username))}
                aria-label={`${p.username} 빼기`}
                className="inline-flex size-6 items-center justify-center rounded-full text-ink-sub active:bg-selected"
              >
                <X size={14} />
              </button>
            </li>
          ))}
        </ul>
      )}
      <SearchInput
        value={query}
        onChange={(e) => {
          setQuery(e.target.value);
          setError(null);
        }}
        placeholder="아이디로 검색"
        aria-label="초대할 사람 검색"
        autoCapitalize="none"
        autoCorrect="off"
        spellCheck={false}
      />
      {error ? (
        <p className="mt-1.5 text-[12px] text-danger">{error}</p>
      ) : (
        full && <p className="mt-1.5 text-[12px] text-ink-faint">그룹 채팅은 {GROUP_MAX_MEMBERS}명까지 참여할 수 있어요.</p>
      )}
      <h3 className="mt-4 mb-1 text-[13px] font-bold">{q ? "검색 결과" : "팔로잉"}</h3>
      {people.length === 0 ? (
        <p className="py-6 text-center text-[13px] text-ink-sub">
          {q
            ? isFetching || debounced !== q
              ? "찾는 중…"
              : `‘${q}’와 일치하는 사람이 없어요`
            : !me || followingLoading // 내 아이디를 알기 전에는 팔로잉 조회가 꺼져 있어 isLoading이 false
              ? "불러오는 중…"
              : "아이디로 초대할 사람을 찾아 보세요."}
        </p>
      ) : (
        <ul>
          {people.map((u) => {
            const member = isMember(u);
            const checked = isPicked(u);
            const disabled = member || (!checked && full);
            return (
              <li key={u.id}>
                <button
                  type="button"
                  role="checkbox"
                  aria-checked={checked}
                  disabled={disabled}
                  onClick={() => toggle(u)}
                  className="flex w-full items-center gap-3 py-2.5 text-left active:bg-fill disabled:opacity-50"
                >
                  <Avatar src={u.profileImageUrl} name={u.username} size={40} />
                  <span className="min-w-0 flex-1 truncate text-[14px] font-bold">{u.username}</span>
                  {member ? (
                    <span className="shrink-0 text-[12px] text-ink-faint">참여 중</span>
                  ) : (
                    <CheckMark checked={checked} disabled={disabled} round />
                  )}
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
