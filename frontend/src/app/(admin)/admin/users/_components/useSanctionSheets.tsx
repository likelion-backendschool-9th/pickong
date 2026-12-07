"use client";

import { useState } from "react";
import { RadioMark } from "@/shared/ui/controls";
import { useToast } from "@/shared/ui/Toast";
import { useLiftSanction, useSanctionUser } from "../../_api/adminApi";
import { ReasonSheet } from "../../_components/ReasonSheet";
import { useAdminSession } from "../../_lib/adminSession";
import { sanctionSummary, sanctionTypesFor } from "../../_lib/labels";
import { can } from "../../_lib/permissions";
import type { AdminUser, Sanction, SanctionType } from "../../_lib/models";
import { canSanction } from "../_lib/sanctionPolicy";

/** 회원 목록과 상세가 같이 쓰는 제재, 해제 창. 스태프는 영구 정지와 해제를 할 수 없음 (#502) */
export function useSanctionSheets() {
  const role = useAdminSession()?.role;
  const sanction = useSanctionUser();
  const lift = useLiftSanction();
  const toast = useToast();
  const [target, setTarget] = useState<AdminUser | null>(null);
  const [type, setType] = useState<SanctionType>("WARNING");
  const [revokeTarget, setRevokeTarget] = useState<{ user: AdminUser; sanction: Sanction } | null>(null);

  return {
    pending: sanction.isPending || lift.isPending,
    /** 제재 해제 버튼을 보여 줄지 */
    canRevoke: can(role, "SEVERE_SANCTION"),
    openSanction: (user: AdminUser) => { sanction.reset(); setType("WARNING"); setTarget(user); },
    openRevoke: (user: AdminUser, active: Sanction) => { lift.reset(); setRevokeTarget({ user, sanction: active }); },
    sheets: (
      <>
      <ReasonSheet
        open={!!target}
        title={`${target?.nickname ?? ""}님 제재`}
        placeholder="제재 사유 (필수)"
        description="제재 사유를 이력에 저장해요. 경고는 이용을 제한하지 않아요."
        confirmLabel="제재 적용"
        danger
        loading={sanction.isPending}
        error={sanction.isError ? sanction.error : null}
        onClose={() => {
          setTarget(null);
          sanction.reset();
        }}
        onConfirm={(reason) =>
          target &&
          sanction.mutate(
            { id: target.id, type, reason },
            {
              onSuccess: () => {
                toast({ message: `${target.nickname}님에게 제재를 적용했어요` });
                setTarget(null);
              },
            },
          )
        }
      >
        <div className="mb-3 space-y-1" role="radiogroup" aria-label="제재 종류">
          {sanctionTypesFor(role).map((t) => (
            <button key={t.value} type="button" role="radio" disabled={!target || !canSanction(target.status, t.value, target.sanctions.find((s) => s.type !== "WARNING")?.type ?? null)} aria-checked={type === t.value} onClick={() => setType(t.value)} className="flex w-full items-center gap-3 py-2 text-left disabled:opacity-40">
              <RadioMark checked={type === t.value} />
              <span>
                <span className="block text-[14px] font-bold">{t.label}</span>
                <span className="block text-[12px] text-ink-sub">{t.desc}</span>
              </span>
            </button>
          ))}
        </div>
      </ReasonSheet>
      <ReasonSheet
        open={!!revokeTarget}
        title={`${revokeTarget?.user.nickname ?? ""}님 제재 해제`}
        description={revokeTarget ? `${sanctionSummary(revokeTarget.sanction)} 이력만 해제해요. 다른 유효한 제재는 유지돼요.` : ""}
        placeholder="해제 사유 (선택)"
        required={false}
        confirmLabel="해제"
        loading={lift.isPending}
        error={lift.isError ? lift.error : null}
        onClose={() => { setRevokeTarget(null); lift.reset(); }}
        onConfirm={(reason) => revokeTarget && lift.mutate(
          { userId: revokeTarget.user.id, sanctionId: revokeTarget.sanction.id, reason },
          { onSuccess: () => { toast({ message: "선택한 제재를 해제했어요" }); setRevokeTarget(null); } },
        )}
      />
      </>
    ),
  };
}
