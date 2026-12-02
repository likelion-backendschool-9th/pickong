"use client";

import { useMutation } from "@tanstack/react-query";
import { useId, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { Field, Textarea } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { reportContent, type ReportTarget } from "./reportApi";
import { REPORT_DETAIL_MAX, REPORT_REASONS, reportDetailError, type ReportReason } from "./reportRules";

const TARGET_LABEL: Record<ReportTarget["type"], string> = { POST: "게시물", COMMENT: "댓글" };

interface ReportSheetProps {
  target: ReportTarget;
  open: boolean;
  onClose: () => void;
}

/** 게시물 · 댓글 신고 창. 사유를 고르고(기타면 내용 필수) 신고합니다. 신고한 사실은 상대에게 알리지 않습니다. */
export function ReportSheet(props: ReportSheetProps) {
  // 열 때마다 새로 그려서 고른 사유 · 내용 · 오류가 남지 않게 함
  return props.open ? <OpenReportSheet {...props} /> : null;
}

function OpenReportSheet({ target, open, onClose }: ReportSheetProps) {
  const toast = useToast();
  const detailId = useId();
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [detail, setDetail] = useState("");
  const report = useMutation({
    mutationFn: () => reportContent(target, reason!, detail),
    onSuccess: () => {
      toast({ message: "신고했어요", detail: "운영팀이 확인한 뒤 조치할게요." });
      onClose();
    },
  });

  const detailError = reportDetailError(reason, detail);
  const canSubmit = reason !== null && detailError === null && !report.isPending;

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title={`${TARGET_LABEL[target.type]} 신고`}
      description="신고 사유를 골라 주세요. 신고한 사실은 상대에게 알리지 않아요."
      footer={
        <div className="space-y-2">
          {report.isError && (
            <p className="text-[12px] text-danger" role="alert">
              {errorMessage(report.error)}
            </p>
          )}
          <Button variant="danger" block disabled={!canSubmit} onClick={() => report.mutate()}>
            {report.isPending ? "신고하는 중" : "신고하기"}
          </Button>
        </div>
      }
    >
      <div role="radiogroup" aria-label="신고 사유" className="-mx-2 pb-3">
        {REPORT_REASONS.map((r) => (
          <button
            key={r.value}
            type="button"
            role="radio"
            aria-checked={reason === r.value}
            onClick={() => setReason(r.value)}
            className="flex h-12 w-full items-center gap-3 rounded-card px-2 text-left text-[15px] active:bg-fill"
          >
            <span
              aria-hidden
              className={cn(
                "flex size-5 shrink-0 items-center justify-center rounded-full border-2",
                reason === r.value ? "border-primary-deep" : "border-line",
              )}
            >
              {reason === r.value && <span className="size-2.5 rounded-full bg-primary-deep" />}
            </span>
            {r.label}
          </button>
        ))}
      </div>
      <Field
        label="자세한 내용"
        htmlFor={detailId}
        optional={reason !== "ETC"}
        // 기타의 '내용 필수'는 버튼을 막고 안내 문구로 알림. 빨간 오류는 쓰기 시작한 뒤(길이 초과)에만
        error={detail.trim() ? detailError : null}
        hint={`${[...detail.trim()].length}/${REPORT_DETAIL_MAX}`}
        className="pb-2"
      >
        <Textarea
          id={detailId}
          value={detail}
          onChange={(e) => setDetail(e.target.value)}
          placeholder={reason === "ETC" ? "어떤 문제인지 적어 주세요. (기타는 꼭 적어야 해요)" : "필요하면 적어 주세요."}
        />
      </Field>
    </BottomSheet>
  );
}
