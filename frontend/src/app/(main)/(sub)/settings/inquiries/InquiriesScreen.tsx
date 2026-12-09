"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Notice } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { inquiryLabels, useCreateInquiry, type InquiryType } from "./_api/inquiriesApi";

export function InquiriesScreen() {
  const [type, setType] = useState<InquiryType | "">("");
  const [content, setContent] = useState("");
  const [sent, setSent] = useState(false);
  const create = useCreateInquiry();

  return <div>
    <TopBar title="문의하기" backHref={routes.settings()} />
    <div className="space-y-6 px-5 pt-5 pb-8">
      <form className="space-y-4" onSubmit={(event) => {
        event.preventDefault();
        if (!type || !content.trim()) return;
        create.mutate({ type, content: content.trim() }, { onSuccess: () => { setType(""); setContent(""); setSent(true); } });
      }}>
        <div className="space-y-2">
          <label className="block text-[14px] font-bold" htmlFor="inquiry-type">문의 유형 <span className="text-danger">*</span></label>
          <select id="inquiry-type" required value={type} onChange={(event) => setType(event.target.value as InquiryType | "")}
            className="h-11 w-full rounded-control border border-line bg-bg px-3 text-[14px]">
            <option value="">선택해 주세요</option>
            {Object.entries(inquiryLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </div>
        <div className="space-y-2">
          <label className="block text-[14px] font-bold" htmlFor="inquiry-content">문의 내용 <span className="text-danger">*</span></label>
          <textarea id="inquiry-content" required maxLength={2000} value={content} onChange={(event) => setContent(event.target.value)}
            rows={7} className="w-full rounded-control border border-line bg-bg px-3 py-3 text-[14px]" placeholder="궁금한 내용을 적어 주세요" />
          <p className="text-right text-[12px] text-ink-faint">{content.length}/2,000</p>
        </div>
        <Button type="submit" block loading={create.isPending} disabled={!type || !content.trim()}>문의 보내기</Button>
        {create.isError && <Notice tone="danger">{errorMessage(create.error)}</Notice>}
        {sent && <Notice tone="info">문의가 접수됐어요. 내 문의에서 처리 상태를 확인할 수 있어요.</Notice>}
      </form>
      <ButtonLink href={routes.myInquiries()} variant="outline" block>내 문의 보기</ButtonLink>
    </div>
  </div>;
}
