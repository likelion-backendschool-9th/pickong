"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { useCreateCollection } from "@/entities/collection";
import { FALLBACK_DEFAULT_VISIBILITY, useCreatorQualification, useDefaultVisibility } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { CollectionForm, priceError, type CollectionFormValue } from "../_components/CollectionForm";

export default function NewCollectionPage() {
  const router = useRouter();
  const create = useCreateCollection();
  const qualification = useCreatorQualification();
  const defaults = useDefaultVisibility();
  const [value, setValue] = useState<CollectionFormValue>({
    title: "", description: "", visibility: defaults.data?.collection ?? FALLBACK_DEFAULT_VISIBILITY.collection, pinColor: "LIME", price: null,
  });
  // 기본 공개 범위(#482)가 늦게 오면, 아직 공개 범위를 고르지 않았을 때만 그 값으로 바꿈 (렌더 중 상태 보정)
  const [visibilityTouched, setVisibilityTouched] = useState(defaults.isSuccess);
  if (!visibilityTouched && defaults.isSuccess) {
    setVisibilityTouched(true);
    if (value.price === null) setValue({ ...value, visibility: defaults.data.collection });
  }
  const change = (next: CollectionFormValue) => {
    if (next.visibility !== value.visibility) setVisibilityTouched(true);
    setValue(next);
  };

  return (
    <Screen>
      <TopBar title="새 컬렉션" backHref={routes.collections()} />
      <div className="px-5 pt-2 pb-6">
        <CollectionForm value={value} onChange={change} qualification={qualification} busy={create.isPending} />
        {create.isError && <Notice tone="danger" className="mt-4">{errorMessage(create.error)}</Notice>}
      </div>
      <BottomCta>
        <Button
          block
          disabled={create.isPending || defaults.isPending || !value.title.trim() || !!priceError(value.price) ||
            (value.price !== null && (!qualification.isSuccess || qualification.data.status !== "APPROVED"))}
          loading={create.isPending}
          onClick={() => create.mutate(value, { onSuccess: (c) => router.replace(routes.collection(c.id)) })}
        >
          컬렉션 만들기
        </Button>
      </BottomCta>
    </Screen>
  );
}
