"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { Notice, SectionTitle } from "@/shared/ui/display";
import { useToast } from "@/shared/ui/Toast";
import { CollectionPicker } from "./CollectionPicker";
import { useAddToCollections } from "./useAddToCollections";

/**
 * 저장한 장소를 담을 컬렉션 고르기 (#548). 찜콩으로 내 지도에 저장한 뒤 이어서 보여 줍니다.
 * 고르지 않고 건너뛰면 내 지도에만 남습니다. 끝나면(담기 성공 · 건너뛰기) onDone을 부릅니다.
 */
export function CollectionAddStep({ placeIds, onDone }: { placeIds: string[]; onDone: () => void }) {
  const toast = useToast();
  const add = useAddToCollections();
  const [collectionIds, setCollectionIds] = useState<string[]>([]);

  const submit = () =>
    add.mutate(
      { placeIds, collectionIds },
      {
        onSuccess: () => {
          toast({ message: `컬렉션 ${collectionIds.length}곳에 담았어요` });
          onDone();
        },
      },
    );

  return (
    <div>
      <SectionTitle className="mb-1">담을 컬렉션</SectionTitle>
      <p className="mb-2 text-[12px] text-ink-faint">고르지 않으면 내 지도에만 남아요.</p>
      <CollectionPicker selected={collectionIds} onChange={setCollectionIds} />

      {add.isError && (
        <Notice tone="danger" className="mt-3">
          {errorMessage(add.error)}
        </Notice>
      )}

      <div className="mt-4 mb-3 grid grid-cols-[auto_1fr] gap-2">
        <Button variant="outline" onClick={onDone} disabled={add.isPending}>
          건너뛰기
        </Button>
        <Button onClick={submit} loading={add.isPending} disabled={collectionIds.length === 0}>
          컬렉션에 담기
        </Button>
      </div>
    </div>
  );
}
