"use client";

import { useRouter } from "next/navigation";
import { useRef, useState, type FormEvent } from "react";
import { ALL_CATEGORIES, CATEGORY_LABEL, useSavedPlaces, type Place, type SavedPlace } from "@/entities/place";
import { useSubmitPlace } from "@/entities/place-submission";
import { ApiError, errorMessage, SESSION_EXPIRED } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Field, Input, Textarea } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { submissionFieldErrors, validateSubmission, type SubmissionFields } from "./submitPlaceForm";

const REPORTED_TOAST = { message: "장소 제보가 접수되었습니다.", detail: "관리자 검토 후 승인되면 지도에 표시됩니다." };

/** fromPlace: 장소 상세에서 들어왔으면 뒤로가기 · 제보 완료 뒤 상세로 돌아갑니다 (#524). 아니면 내 지도로 */
export function PlaceSubmissionScreen({ placeId, fromPlace = false }: { placeId: string; fromPlace?: boolean }) {
  const saved = useSavedPlaces(true, "always");
  const submission = useSubmitPlace();
  const [draft, setDraft] = useState<SubmissionFields | null>(null);
  const error = submission.error;
  const target = saved.data?.find(({ place }) => place.id.toLowerCase() === placeId);

  const accessError = error instanceof ApiError &&
    (error.code === "PLACE_SUBMISSION_ALREADY_EXISTS" || error.code === "PLACE_NOT_FOUND") ? error : null;
  const needsLogin = (saved.error instanceof ApiError && saved.error.status === 401) ||
    (error instanceof ApiError && error.status === 401);

  return (
    <Screen>
      <TopBar title="장소 제보" backHref={fromPlace ? routes.place(placeId) : routes.map()} />
      {needsLogin ? (
        <EmptyState title="로그인이 필요해요" description="로그인한 뒤 내 지도에서 제보할 수 있어요.">
          <ButtonLink size="md" href={routes.login(SESSION_EXPIRED)}>로그인</ButtonLink>
        </EmptyState>
      ) : accessError ? (
        <EmptyState title={errorMessage(accessError)}
          description={accessError.code === "PLACE_SUBMISSION_ALREADY_EXISTS"
            ? "이미 접수된 제보가 있어요. 내 지도에서 장소를 다시 확인해 주세요."
            : "내 지도에서 제보할 수 있는 장소를 다시 선택해 주세요."}>
          <ButtonLink size="md" variant="secondary" href={routes.map()}>내 지도로 가기</ButtonLink>
        </EmptyState>
      ) : submission.isSuccess ? (
        <p role="status" className="px-5 py-5 text-ink-sub">내 지도로 이동하는 중이에요.</p>
      ) : saved.isPending || (!saved.isFetchedAfterMount && saved.isFetching) ? (
        <div role="status" aria-label="장소 정보를 불러오는 중" className="space-y-4 px-5 py-5">
          <Skeleton className="h-20" />
          <Skeleton className="h-48" />
        </div>
      ) : saved.isError ? (
        <ErrorState message={errorMessage(saved.error)} onRetry={() => void saved.refetch()} />
      ) : target?.canSubmitPlace === true ? (
        <SubmissionForm place={target.place} rejectReason={target.submissionRejectReason} draft={draft} onEdit={setDraft}
          submission={submission} fromPlace={fromPlace} />
      ) : (
        <EmptyState title={unavailableTitle(target)}
          description="내 지도에서 제보할 수 있는 장소를 다시 선택해 주세요.">
          <ButtonLink size="md" variant="secondary" href={routes.map()}>내 지도로 가기</ButtonLink>
        </EmptyState>
      )}
    </Screen>
  );
}

/** 제보 화면을 열 수 없을 때의 제목. 이미 제보한 장소면 그 상태를 알려 줍니다 (#519) */
function unavailableTitle(target: SavedPlace | undefined) {
  if (!target) return "장소를 찾을 수 없어요";
  if (target.submissionStatus === "PENDING") return "제보 검토 중인 장소예요";
  if (target.submissionStatus === "APPROVED") return "이미 공개 지도에 등록된 장소예요";
  return "제보할 수 없는 장소예요";
}

function SubmissionForm({ place, rejectReason, draft, onEdit, submission, fromPlace }: {
  place: Place;
  /** 지난 제보가 반려됐으면 그 사유. 고쳐서 다시 제보하도록 위에 보여 줍니다 (#519) */
  rejectReason: string | null;
  draft: SubmissionFields | null;
  onEdit: (fields: SubmissionFields) => void;
  submission: ReturnType<typeof useSubmitPlace>;
  fromPlace: boolean;
}) {
  const router = useRouter();
  const toast = useToast();
  const submitting = useRef(false);
  const fields = draft ?? { name: place.name, category: place.category, description: place.description };
  const [attempted, setAttempted] = useState(false);
  const validation = validateSubmission(place.id, fields);
  const serverErrors = submissionFieldErrors(submission.error);
  const errors = { ...(attempted ? validation.errors : {}), ...serverErrors };
  const notice = submission.isError && Object.keys(serverErrors).length === 0 ? errorMessage(submission.error) : null;

  function setField(field: keyof typeof fields, value: string) {
    if (submission.isError) submission.reset();
    onEdit({ ...fields, [field]: value });
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting.current || submission.isPending || submission.isSuccess) return;
    setAttempted(true);
    if (!validation.input) return;

    submitting.current = true;
    submission.mutate(validation.input, {
      onSuccess: () => {
        if (fromPlace) {
          // 토스트는 앱 전체에 걸려 있어 상세로 돌아가도 남습니다.
          // 상세 → 제보로 들어왔으니 뒤로 가서 상세가 두 번 쌓이지 않게 합니다(주소로 바로 열었으면 상세로 이동)
          toast(REPORTED_TOAST);
          if (window.history.length > 1) router.back();
          else router.replace(routes.place(place.id));
          return;
        }
        try {
          sessionStorage.setItem("pickong:place-reported", "1");
        } catch {
          toast(REPORTED_TOAST);
        }
        router.replace(routes.map());
      },
      onError: () => { submitting.current = false; },
    });
  }

  return (
    <form noValidate onSubmit={submit} className="flex flex-1 flex-col">
      <div className="space-y-6 px-5 pt-3 pb-6">
        <div className="space-y-2 rounded-card bg-soft px-4 py-3 text-[13px] leading-relaxed text-ink-sub">
          <p>직접 등록한 장소를 제보하면 관리자 검토를 거쳐 공개 지도에 등록할 수 있어요.</p>
          <p>내 지도에 저장한 장소와 기록은 그대로 유지돼요. 제보한 정보는 접수 시점을 기준으로 검토돼요.</p>
        </div>
        {rejectReason && (
          <Notice tone="warning" title="지난 제보가 반려됐어요">
            <span className="whitespace-pre-line break-words">{rejectReason}</span>
          </Notice>
        )}

        <Field label="장소 이름" htmlFor="submission-name" error={errors.name}>
          <Input id="submission-name" required value={fields.name} aria-invalid={!!errors.name}
            disabled={submission.isPending} onChange={(event) => setField("name", event.target.value)} />
        </Field>
        <Field label="카테고리" htmlFor="submission-category" error={errors.category}>
          <select id="submission-category" required value={fields.category} aria-invalid={!!errors.category}
            disabled={submission.isPending} onChange={(event) => setField("category", event.target.value)}
            className="h-12 w-full rounded-control border border-transparent bg-soft px-4 text-[15px] text-ink outline-none focus:border-primary-deep/50 disabled:text-ink-faint">
            <option value="">카테고리를 선택해 주세요</option>
            {ALL_CATEGORIES.map((category) => <option key={category} value={category}>{CATEGORY_LABEL[category]}</option>)}
          </select>
        </Field>
        <Field label="장소 설명" htmlFor="submission-description" optional error={errors.description}>
          <Textarea id="submission-description" value={fields.description} aria-invalid={!!errors.description}
            disabled={submission.isPending} onChange={(event) => setField("description", event.target.value)} />
        </Field>
        <dl className="grid gap-3 rounded-card bg-soft px-4 py-3 text-[13px]">
          <div>
            <dt className="font-bold text-ink">원본 주소</dt>
            <dd className="mt-1 text-ink-sub">{place.address || "등록된 주소가 없어요."}</dd>
          </div>
          <div>
            <dt className="font-bold text-ink">원본 위치</dt>
            <dd className="mt-1 text-ink-sub tabular-nums">{place.location.lat.toFixed(5)}, {place.location.lng.toFixed(5)}</dd>
          </div>
        </dl>
        {notice && <div role="alert"><Notice tone="danger">{notice}</Notice></div>}
      </div>
      <BottomCta>
        <Button type="submit" block loading={submission.isPending} disabled={submission.isSuccess}>제보하기</Button>
      </BottomCta>
    </form>
  );
}
