"use client";

import { useState } from "react";
import { useSavePlaces, type Place, type SaveResult } from "@/entities/place";
import { useAddToCollections } from "@/features/save-place";
import { useSavedPlaces } from "@/entities/place";
import { importApi } from "../_api/importApi";
import type { ImportCandidate, ImportJob } from "../_api/mapper";
import { useImportPolling, useStartImport } from "../_api/queries";
import { applyFix, excludeCandidate, initialSelection, saveTargets } from "../_lib/candidateSelection";
import { afterFailure, afterPollingError, saveSource, saveThenAddToCollections, type SavedBatch } from "../_lib/importJob";
import { CollectionStep } from "./CollectionStep";
import { DoneStep } from "./DoneStep";
import { FixLocationStep } from "./FixLocationStep";
import { InputStep } from "./InputStep";
import { ProgressStep } from "./ProgressStep";
import { ReviewStep } from "./ReviewStep";

type Step =
  | { name: "input"; failed?: string; mode: "url" | "text" }
  | { name: "progress" }
  | { name: "review" }
  | { name: "fix"; tempId: string }
  | { name: "collection" }
  | { name: "done"; result: SaveResult; collectionIds: string[] };

/** 단계형 수집: 링크 입력 → 분석 중 → 추출 장소 검토 → 위치 확인·수정 → 컬렉션 선택 → 일괄 저장 */
export function ImportFlow() {
  const [step, setStep] = useState<Step>({ name: "input", mode: "url" });
  const [jobId, setJobId] = useState<string | null>(null);
  const [candidates, setCandidates] = useState<ImportCandidate[]>([]);
  const [selected, setSelected] = useState<string[]>([]);
  const start = useStartImport();
  const [job, setJob] = useState<ImportJob | null>(null);
  const { data: saved = [] } = useSavedPlaces();
  const save = useSavePlaces();
  const addToCollections = useAddToCollections();
  // 저장은 됐는데 컬렉션 담기만 실패했을 때 다시 눌러도 저장 결과(새로 저장 · 기존)를 그대로 보여 주려고 남겨 둡니다.
  // 저장한 장소와 함께 두어, 이전 단계에서 선택을 바꿨으면 다시 쓰지 않고 새로 저장합니다
  const [savedBatch, setSavedBatch] = useState<SavedBatch<SaveResult> | null>(null);

  useImportPolling(step.name === "progress" ? jobId : null, {
    onProgress: setJob,
    onFinish: (j) => {
      setJob(j);
      if (j.status === "DONE") {
        setCandidates(j.candidates);
        setSelected(initialSelection(j.candidates));
        setStep({ name: "review" });
      } else if (j.status === "FAILED") {
        const { mode, message } = afterFailure(j);
        setStep({ name: "input", mode, failed: message });
      } else {
        // 다른 탭 등에서 그만둔 작업
        setStep({ name: "input", mode: "url" });
      }
    },
    onError: () => {
      // 30일 정리로 지워진 작업(404)이나 연결 문제: 말없이 돌아가지 않고 안내합니다.
      const { mode, message } = afterPollingError(job);
      setStep({ name: "input", mode, failed: message });
    },
  });

  const begin = (input: { url: string } | { text: string }) =>
    start.mutate(input, {
      onSuccess: (j) => {
        setJob(j);
        setJobId(j.id);
        setStep({ name: "progress" });
      },
    });

  switch (step.name) {
    case "input":
      return (
        <InputStep
          mode={step.mode}
          failed={step.failed}
          onMode={(mode) => setStep({ name: "input", mode })}
          onSubmit={begin}
          submitting={start.isPending}
          error={start.error}
        />
      );
    case "progress":
      return (
        <ProgressStep
          step={job?.step ?? 0}
          total={job?.totalSteps ?? 4}
          onCancel={() => {
            if (jobId) importApi.cancel(jobId).catch(() => {});
            setStep({ name: "input", mode: "url" });
          }}
        />
      );
    case "review":
      return (
        <ReviewStep
          candidates={candidates}
          selected={selected}
          onToggle={(id) => setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]))}
          onFix={(tempId) => setStep({ name: "fix", tempId })}
          sourceUrl={job?.source.type === "URL" ? job!.source.value : null}
          onNext={() => setStep({ name: "collection" })}
          onBack={() => setStep({ name: "input", mode: "url" })}
        />
      );
    case "fix": {
      const cand = candidates.find((c) => c.tempId === step.tempId)!;
      return (
        <FixLocationStep
          candidate={cand}
          onBack={() => setStep({ name: "review" })}
          onApply={(place: Place) => {
            setCandidates(applyFix(candidates, cand.tempId, place, new Set(saved.map((s) => s.place.id))));
            setSelected((s) => [...new Set([...s, cand.tempId])]);
            setStep({ name: "review" });
          }}
          onExclude={() => {
            setCandidates(excludeCandidate(candidates, cand.tempId));
            setSelected((s) => s.filter((x) => x !== cand.tempId));
            setStep({ name: "review" });
          }}
        />
      );
    }
    case "collection": {
      const targets = saveTargets(candidates, selected);
      return (
        <CollectionStep
          targets={targets}
          saving={save.isPending || addToCollections.isPending}
          error={save.error ?? addToCollections.error}
          onBack={() => setStep({ name: "review" })}
          onSave={async (collectionIds) => {
            // 내 지도에 저장한 뒤 고른 컬렉션에 담습니다 (#548). 저장 API는 컬렉션을 받지 않습니다.
            try {
              const result = await saveThenAddToCollections({
                savedBatch,
                placeIds: targets.placeIds,
                collectionIds,
                save: () => save.mutateAsync({ placeIds: targets.placeIds, collectionIds: [], source: saveSource(job) }),
                addToCollections: () => addToCollections.mutateAsync({ placeIds: targets.placeIds, collectionIds }),
                onSaved: setSavedBatch,
              });
              setStep({ name: "done", result, collectionIds });
            } catch {
              // 오류는 각 mutation의 error로 화면에 보여 줍니다
            }
          }}
        />
      );
    }
    case "done":
      return (
        <DoneStep
          result={step.result}
          candidates={saveTargets(candidates, selected).candidates}
          skipped={candidates.filter((c) => !c.duplicateOf && (c.needsReview || !c.matchedPlace)).length}
          collectionIds={step.collectionIds}
        />
      );
  }
}
