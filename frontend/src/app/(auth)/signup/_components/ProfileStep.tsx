"use client";

import type { FormEvent } from "react";
import { NAME_MAX, nameError } from "@/entities/user";
import { ProfileImagePicker } from "@/features/change-profile-image";
import { SOCIAL_PROVIDER_LABEL, type SocialProvider } from "@/shared/auth/socialProviders";
import { AuthField, AuthInput, pillButtonClass } from "../../_components/AuthUi";
import { SignupScreen, type StepFrame } from "./SignupUi";

/**
 * 2단계: 프로필 사진 · 이름. 둘 다 선택이라 건너뛸 수 있습니다.
 * 사진은 소셜 계정 사진 · 기본 이미지 · 앨범에서 고른 사진(#459) 중 하나입니다. 고른 사진은 가입을 마친 직후 올립니다(SignupFlow).
 * 이름은 다른 사람과 같아도 되고 비워 둘 수 있습니다. 프로필의 소개 위에만 보이고, 피드 · 댓글 등에는 아이디만 보입니다. 가입 후 프로필 편집에서 바꿀 수 있습니다.
 */
export function ProfileStep({
  frame,
  provider,
  nickname,
  socialImageUrl,
  useSocialImage,
  photoUrl,
  onPickPhoto,
  name,
  onChange,
  onNext,
  onSkip,
}: {
  frame: StepFrame;
  provider: SocialProvider;
  /** 1단계에서 정한 아이디: 사진이 없을 때 기본 프로필 글자로 씁니다. */
  nickname: string;
  /** 소셜 계정의 프로필 사진. 제공자가 주지 않으면 null */
  socialImageUrl: string | null;
  useSocialImage: boolean;
  /** 앨범에서 고른 사진의 미리보기 주소. 고르지 않았으면 null */
  photoUrl: string | null;
  /** 앨범에서 사진을 고르거나(File) 고른 사진을 뺌(null) */
  onPickPhoto: (file: File | null) => void;
  name: string;
  onChange: (next: { name?: string; useSocialImage?: boolean }) => void;
  onNext: () => void;
  /** 사진 · 이름 없이(기본 이미지, 이름 없음) 다음으로 */
  onSkip: () => void;
}) {
  const label = SOCIAL_PROVIDER_LABEL[provider];
  const error = nameError(name);
  // 보여 줄 사진: 고른 사진 → 소셜 사진(쓰기로 했을 때) → 없음(이름 첫 글자)
  const shownImage = photoUrl ?? (useSocialImage ? socialImageUrl : null);
  const showingSocial = !photoUrl && useSocialImage && socialImageUrl !== null;

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!error) onNext();
  };

  return (
    <SignupScreen
      frame={frame}
      heading={
        <>
          프로필을
          <br />
          꾸며 볼까요?
        </>
      }
      description="사진과 이름은 나중에 정해도 괜찮아요."
      onSubmit={submit}
      footer={
        <>
          <button type="submit" disabled={!!error} className={pillButtonClass}>
            다음
          </button>
          <button type="button" onClick={onSkip} className="mt-2 h-12 w-full text-[15px] font-bold text-ink-sub">
            건너뛰기
          </button>
        </>
      }
    >
      <div className="flex flex-col items-center gap-2.5">
        <ProfileImagePicker
          src={shownImage}
          name={name.trim() || nickname}
          size={96}
          onPick={(file) => onPickPhoto(file)}
          onRemove={() => {
            onPickPhoto(null);
            onChange({ useSocialImage: false });
          }}
        />
        {socialImageUrl && !showingSocial && (
          <button
            type="button"
            onClick={() => {
              onPickPhoto(null);
              onChange({ useSocialImage: true });
            }}
            className="rounded-full border border-line px-3.5 py-1.5 text-[13px] font-bold text-ink active:bg-fill"
          >
            {label} 프로필 사진 쓰기
          </button>
        )}
        <span className="text-[12px] text-ink-faint">
          {shownImage ? "사진을 눌러 바꾸거나 기본 이미지로 할 수 있어요" : "사진을 눌러 앨범에서 고를 수 있어요"}
        </span>
      </div>

      <AuthField
        label={
          <>
            이름 <span className="font-normal text-ink-faint">(선택)</span>
          </>
        }
        htmlFor="signup-name"
        error={error}
        hint="다른 사람과 같아도 돼요. 프로필에만 보여요."
      >
        <AuthInput
          id="signup-name"
          autoComplete="name"
          placeholder="이름을 입력해 주세요"
          maxLength={NAME_MAX}
          value={name}
          onChange={(e) => onChange({ name: e.target.value })}
          invalid={!!error}
          aria-describedby={error ? "signup-name-error" : undefined}
        />
      </AuthField>
    </SignupScreen>
  );
}
