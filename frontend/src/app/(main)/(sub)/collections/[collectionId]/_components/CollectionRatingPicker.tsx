"use client";

import { Star } from "lucide-react";
import { useRateCollection } from "@/entities/collection";
import { errorMessage } from "@/shared/api/errors";
import { Notice } from "@/shared/ui/display";

const scores = [1, 2, 3, 4, 5];

/** 구매를 유지한 사람이 상세에서 별점을 남기거나 바꿉니다. 지우기는 없고, 같은 점수를 다시 눌러도 유지됩니다. */
export function CollectionRatingPicker({ collectionId, myRating }: { collectionId: string; myRating: number | null }) {
  const rate = useRateCollection(collectionId);
  const selected = myRating;
  return (
    <div className="mt-3">
      <p className="text-[12px] font-bold text-ink-sub">내 별점</p>
      <div className="mt-1 flex items-center gap-1" role="group" aria-label="내 별점">
        {scores.map((score) => {
          const filled = selected != null && score <= selected;
          return (
            <button
              key={score}
              type="button"
              aria-label={`${score}점`}
              aria-pressed={selected === score}
              disabled={rate.isPending}
              onClick={() => rate.mutate(score)}
              className={filled ? "text-primary-deep" : "text-ink-faint"}
            >
              <Star size={18} fill={filled ? "currentColor" : "none"} />
            </button>
          );
        })}
      </div>
      {rate.isError && <Notice tone="danger" className="mt-2">{errorMessage(rate.error)}</Notice>}
    </div>
  );
}
