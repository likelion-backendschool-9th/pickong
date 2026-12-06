"use client";

import { CheckCircle2, Undo2 } from "lucide-react";
import { useUpdateSavedPlaces, type SavedPlace } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { useToast } from "@/shared/ui/Toast";
import { toggledVisitStatus } from "../_lib/visitStatus";

/** 지도 장소 카드의 방문 상태 전환: 가고 싶은 곳 → [방문 완료로 표시], 방문 완료 → [방문 취소] */
export function VisitToggleButton({ saved }: { saved: SavedPlace }) {
  const update = useUpdateSavedPlaces();
  const toast = useToast();
  const visited = saved.visitStatus === "VISITED";
  const next = toggledVisitStatus(saved.visitStatus);
  return (
    <Button
      block
      size="md"
      variant="outline"
      loading={update.isPending}
      icon={visited ? <Undo2 size={16} /> : <CheckCircle2 size={16} />}
      onClick={() =>
        update.mutate(
          { ids: [saved.id], visitStatus: next },
          {
            onSuccess: () => toast({ message: visited ? "가고 싶은 곳으로 되돌렸어요" : "방문 완료로 표시했어요" }),
            onError: (e) => toast({ message: errorMessage(e) }),
          },
        )
      }
    >
      {visited ? "방문 취소" : "방문 완료로 표시"}
    </Button>
  );
}
