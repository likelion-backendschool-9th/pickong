"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { CheckMark, Chip } from "@/shared/ui/controls";
import { ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Field, Input, Textarea } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useApplyCreator, useCreator, type CreatorCategory } from "../_api/creatorApi";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { CREATOR_CATEGORIES, INTRO_MIN, applyPayload, channelUrlError, introError, planError, trimEdges } from "../_lib/creator";
import { CREATOR_FEE_PERCENT } from "@/shared/config/feeRate";

export function CreatorApplyScreen({ requireAccount = false }: { requireAccount?: boolean }) {
  const { data, isPending, isError, error } = useCreator();

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;
  if (data.status === "APPROVED" || data.status === "SUSPENDED" || data.status === "PENDING") {
    const message = data.status === "PENDING"
      ? "심사 중인 신청이 있어요. 결과는 크리에이터 화면에서 확인할 수 있어요."
      : data.status === "SUSPENDED"
        ? "크리에이터 자격이 정지되어 다시 신청할 수 없어요."
        : "이미 크리에이터로 활동 중이에요.";
    return (
      <Screen>
        <TopBar title="크리에이터 신청" backHref={routes.creator()} />
        <ErrorState message={message} />
      </Screen>
    );
  }
  return <ApplyForm previous={data.application} missingAccount={requireAccount && !data.account} />;
}

function ApplyForm({ previous, missingAccount }: { missingAccount: boolean; previous: { category: CreatorCategory | null; channelUrl: string | null; intro: string | null; plan: string | null } | null }) {
  const router = useRouter();
  const toast = useToast();
  const apply = useApplyCreator();
  // 반려 후 다시 신청할 때는 이전 내용을 채워 둡니다.
  const [category, setCategory] = useState<CreatorCategory | null>(previous?.category ?? null);
  const [channelUrl, setChannelUrl] = useState(previous?.channelUrl ?? "");
  const [intro, setIntro] = useState(previous?.intro ?? "");
  const [plan, setPlan] = useState(previous?.plan ?? "");
  const [agreed, setAgreed] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const submitting = useRef(false);

  const errors = {
    category: !category ? "활동 분야를 골라 주세요." : null,
    channelUrl: channelUrlError(channelUrl),
    intro: introError(intro),
    plan: planError(plan),
  };
  const show = (k: keyof typeof errors) => (submitted ? errors[k] : null);

  const submit = () => {
    setSubmitted(true);
    const payload = applyPayload({ category, channelUrl, intro, plan });
    if (!payload || !claimSubmit(submitting, !apply.isPending && agreed && !missingAccount)) return;
    apply.mutate(
      payload,
      {
        onSuccess: () => {
          toast({ message: "크리에이터 신청을 보냈어요", detail: "심사 결과는 크리에이터 화면에서 확인할 수 있어요" });
          router.replace(routes.creator());
        },
        onSettled: () => {
          submitting.current = false;
        },
      },
    );
  };

  return (
    <Screen>
      <TopBar title="크리에이터 신청" backHref={routes.creator()} />
      <div className="space-y-6 px-5 pt-2 pb-6">
        <div>
          <h2 className="text-[22px] leading-snug font-bold">어떤 장소를 소개하고 싶나요?</h2>
          <p className="mt-2 text-[13px] text-ink-sub">운영팀이 내용을 확인한 뒤 결과를 알려 드려요.</p>
        </div>

        {missingAccount && (
          <Notice tone="danger">
            정산 계좌를 먼저 등록해야 신청할 수 있어요.{" "}
            <Link href={routes.creatorAccount()} className="font-bold underline">계좌 등록하기</Link>
          </Notice>
        )}

        <div>
          <p className="mb-2 text-[13px] font-bold">활동 분야</p>
          <div className="flex flex-wrap gap-2">
            {CREATOR_CATEGORIES.map((c) => (
              <Chip key={c.value} selected={category === c.value} onClick={() => setCategory(c.value)}>
                {c.label}
              </Chip>
            ))}
          </div>
          {show("category") && <p className="mt-2 text-[12px] text-danger">{show("category")}</p>}
        </div>

        <Field label="소개" htmlFor="creator-intro" error={show("intro")} hint={`${trimEdges(intro).length}자 · ${INTRO_MIN}자 이상`}>
          <Textarea
            id="creator-intro"
            value={intro}
            maxLength={300}
            onChange={(e) => setIntro(e.target.value)}
            placeholder="어떤 장소를 얼마나 오래 다녔는지, 나만의 기준이 있다면 알려 주세요."
          />
        </Field>

        <Field label="만들고 싶은 유료 컬렉션" htmlFor="creator-plan" error={show("plan")}>
          <Input id="creator-plan" value={plan} maxLength={60} onChange={(e) => setPlan(e.target.value)} placeholder="예) 성수 숨은 작업 카페 15곳" />
        </Field>

        <Field label="활동 채널" htmlFor="creator-channel" optional error={show("channelUrl")} hint="블로그 · 인스타그램 등 참고할 수 있는 주소">
          <Input id="creator-channel" type="url" inputMode="url" value={channelUrl} onChange={(e) => setChannelUrl(e.target.value)} placeholder="https://" />
        </Field>

        <button type="button" role="checkbox" aria-checked={agreed} onClick={() => setAgreed((v) => !v)} className="flex w-full items-start gap-2.5 text-left">
          <CheckMark checked={agreed} />
          <span className="text-[12px] leading-relaxed text-ink-sub">
            판매 금액의 {CREATOR_FEE_PERCENT}%가 수수료로 빠지고, 다른 사람의 사진 · 글을 허락 없이 쓰면 판매가 중단될 수 있다는 크리에이터 운영 정책에 동의해요.
          </span>
        </button>
        {submitted && !agreed && <p className="-mt-4 text-[12px] text-danger">운영 정책에 동의해 주세요.</p>}

        {apply.isError && <Notice tone="danger">{errorMessage(apply.error)}</Notice>}
      </div>
      <BottomCta>
        <Button block loading={apply.isPending} disabled={apply.isPending || missingAccount} onClick={submit}>
          신청하기
        </Button>
      </BottomCta>
    </Screen>
  );
}
