"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { normalizeName, suggestedName } from "@/entities/user";
import { useChangeProfileImage } from "@/features/change-profile-image";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { ErrorState, Spinner } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { useCancelSignup, useCompleteSignup, useSignupSession, type SignupSession } from "../_api/signupApi";
import {
  NO_AGREEMENTS,
  agreedTermsTypes,
  previousStep,
  stepForSignupError,
  suggestedNickname,
  type Agreements,
  type SignupStep,
} from "../_lib/signup";
import { InterestStep } from "./InterestStep";
import { NicknameStep } from "./NicknameStep";
import { ProfileStep } from "./ProfileStep";
import { TermsSheet } from "./TermsSheet";
import type { StepFrame } from "./SignupUi";

const TITLE = "회원가입";

/** 가입 세션 응답에 따라 보낼 곳. 이동할 필요가 없으면 null */
function redirectFor(error: unknown): string | null {
  if (!(error instanceof ApiError)) return null;
  if (error.code === "ALREADY_REGISTERED") return routes.feed();
  if (error.status === 401) return routes.login("SIGNUP_SESSION_EXPIRED");
  return null;
}

/**
 * 최초 가입 온보딩. 소셜 인증을 마친 신규 회원만 서버가 이 화면으로 보냅니다.
 * 가입 상태의 원본은 서버의 임시 가입 세션이라, 새로고침 · 뒤로 가기 · 재접속에도 다음처럼 일관되게 동작합니다.
 * - 세션이 살아 있으면 소셜 계정 정보로 첫 단계부터 다시 채웁니다.
 * - 세션이 없거나 만료되면 로그인 화면으로, 이미 가입을 마쳤으면 피드로 보냅니다.
 */
export function SignupFlow() {
  const router = useRouter();
  const session = useSignupSession();
  const redirectTo = redirectFor(session.error);

  useEffect(() => {
    if (redirectTo) router.replace(redirectTo);
  }, [redirectTo, router]);

  if (session.isPending || redirectTo) {
    return (
      <div className="flex min-h-dvh items-center justify-center">
        <Spinner />
      </div>
    );
  }
  if (session.isError) {
    return (
      <div className="flex min-h-dvh flex-col">
        <TopBar title={TITLE} backHref={routes.login()} />
        <ErrorState message={errorMessage(session.error)} onRetry={() => session.refetch()} />
      </div>
    );
  }
  return <OnboardingSteps session={session.data} />;
}

interface OnboardingValue {
  /** 아이디 (영문, 중복 불가) */
  nickname: string;
  /** 이름 (중복 가능, 비우면 null로 보냄) */
  name: string;
  useSocialImage: boolean;
  /**
   * 앨범에서 고른 사진(#459). 가입 전에는 로그인 상태가 아니라 업로드 API를 부를 수 없어서,
   * 여기서는 미리보기만 하고 가입을 마친 직후 올립니다. 고르면 소셜 사진 대신 이 사진을 씁니다.
   */
  photo: { file: File; url: string } | null;
  agreements: Agreements;
  /** 고른 관심사 코드(#595) */
  interests: readonly string[];
}

/** 아이디 → 프로필 사진 · 이름(선택, 건너뛰기 가능) → 관심사(장소 취향 필수) → 약관 동의 시트 */
function OnboardingSteps({ session }: { session: SignupSession }) {
  const router = useRouter();
  const toast = useToast();
  const complete = useCompleteSignup();
  const changeImage = useChangeProfileImage();
  const cancel = useCancelSignup();
  const [step, setStep] = useState<SignupStep>("nickname");
  const [leaving, setLeaving] = useState(false);
  const [value, setValue] = useState<OnboardingValue>(() => ({
    nickname: suggestedNickname(session.email),
    name: suggestedName(session.name),
    useSocialImage: session.profileImageUrl !== null,
    photo: null,
    agreements: NO_AGREEMENTS,
    interests: [],
  }));
  const patch = (next: Partial<OnboardingValue>) => setValue((v) => ({ ...v, ...next }));
  /** 고른 사진 바꾸기 · 빼기. 앞의 미리보기 주소는 더 쓰지 않으므로 풀어 줍니다. */
  const setPhoto = (file: File | null) =>
    setValue((v) => {
      if (v.photo) URL.revokeObjectURL(v.photo.url);
      return { ...v, photo: file ? { file, url: URL.createObjectURL(file) } : null };
    });
  // 가입 요청 뒤 사진을 올리는 동안에도 다시 누르지 못하게 합니다.
  const finishing = complete.isPending || changeImage.isPending;

  const go = (next: SignupStep) => {
    complete.reset();
    setStep(next);
    window.scrollTo(0, 0);
  };
  const back = () => {
    const prev = previousStep(step);
    if (prev) go(prev);
    else setLeaving(true);
  };
  const frame: StepFrame = { title: TITLE, step, onBack: back };

  const finish = () => {
    if (finishing) return;
    const nickname = value.nickname;
    const name = normalizeName(value.name);
    const photo = value.photo;
    complete.mutate(
      {
        username: nickname,
        name,
        // 앨범에서 고른 사진이 있으면 소셜 사진은 쓰지 않고, 가입 뒤 고른 사진으로 바꿉니다.
        useSocialProfileImage: !photo && value.useSocialImage && session.profileImageUrl !== null,
        agreedTerms: agreedTermsTypes(value.agreements),
        interests: [...value.interests],
      },
      {
        onSuccess: async () => {
          // 가입은 끝났으니 사진이 실패해도 가입을 되돌리지 않고, 프로필 편집에서 다시 올리도록 안내합니다.
          if (photo) {
            try {
              await changeImage.mutateAsync(photo.file);
            } catch {
              toast({ message: "사진을 올리지 못했어요. 프로필 편집에서 다시 올려 주세요." });
            }
          }
          toast({ message: `${nickname}님, 찜콩에 오신 걸 환영해요` });
          // replace: 가입을 마친 뒤 뒤로 가기로 온보딩에 돌아오지 않게 합니다.
          router.replace(routes.feed());
        },
        onError: (error) => {
          const redirectTo = redirectFor(error);
          if (redirectTo) return router.replace(redirectTo);
          const target = error instanceof ApiError ? stepForSignupError(error.code) : null;
          // 고칠 단계가 따로 있으면 그 단계로 돌려보내고, 약관 문제는 시트 안에 그대로 보여 줍니다.
          if (target && target !== "terms") {
            toast({ message: errorMessage(error) });
            setStep(target);
          }
        },
      },
    );
  };

  const leave = () => cancel.mutate(undefined, { onSettled: () => router.replace(routes.login()) });

  return (
    <>
      {step === "nickname" ? (
        <NicknameStep frame={frame} nickname={value.nickname} onChange={(nickname) => patch({ nickname })} onNext={() => go("profile")} />
      ) : step === "interests" || step === "terms" ? (
        // 약관 시트는 관심사 화면 위에 올라옴
        <InterestStep frame={frame} selected={value.interests} onChange={(interests) => patch({ interests })} onNext={() => go("terms")} />
      ) : (
        <ProfileStep
          frame={frame}
          provider={session.provider}
          nickname={value.nickname}
          socialImageUrl={session.profileImageUrl}
          useSocialImage={value.useSocialImage}
          photoUrl={value.photo?.url ?? null}
          onPickPhoto={setPhoto}
          name={value.name}
          onChange={patch}
          onNext={() => go("interests")}
          // 건너뛰기: 사진 · 이름 없이 시작합니다. (기본 이미지, 이름 없음)
          onSkip={() => {
            patch({ name: "", useSocialImage: false });
            setPhoto(null);
            go("interests");
          }}
        />
      )}

      <TermsSheet
        open={step === "terms"}
        agreements={value.agreements}
        onChange={(agreements) => patch({ agreements })}
        onClose={() => {
          if (!finishing) go("interests");
        }}
        onConfirm={finish}
        pending={finishing}
        error={step === "terms" && complete.isError ? errorMessage(complete.error) : null}
      />

      <BottomSheet
        open={leaving}
        onClose={() => setLeaving(false)}
        title="가입을 그만둘까요?"
        description="입력한 내용은 저장되지 않아요. 다음에 같은 계정으로 로그인하면 처음부터 다시 진행해요."
      >
        <div className="grid grid-cols-2 gap-2 pt-2 pb-[calc(12px+env(safe-area-inset-bottom))]">
          <Button variant="outline" block onClick={() => setLeaving(false)}>
            계속 가입하기
          </Button>
          <Button variant="danger" block loading={cancel.isPending} onClick={leave}>
            그만두기
          </Button>
        </div>
      </BottomSheet>
    </>
  );
}
