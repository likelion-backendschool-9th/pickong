"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { GROUP_MAX_MEMBERS, GROUP_MIN_MEMBERS, GROUP_TITLE_MAX, useCreateGroup } from "@/entities/conversation";
import { useMe } from "@/entities/user";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Notice, SectionTitle } from "@/shared/ui/display";
import { Field, Input } from "@/shared/ui/form";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { useToast } from "@/shared/ui/Toast";
import { GroupImagePicker } from "../_components/GroupImagePicker";
import { UsernamePicker } from "../../_components/UsernamePicker";
import { createButton, type PickedUser } from "../../_lib/group";
import { uploadGroupImage } from "../_lib/uploadGroupImage";

/**
 * 그룹 채팅 만들기: 대표 사진(선택) + 이름 1~20자 + 아이디로 2~9명 초대 (나 포함 3~10명). 만들면 바로 대화방으로.
 * 사진은 '만들기'를 누를 때 먼저 올리고, 그 사진 id로 만듭니다(고르기만 하고 그만두면 올리지 않음).
 */
export function NewGroupChatScreen() {
  const router = useRouter();
  const toast = useToast();
  const create = useCreateGroup();
  const { data: me } = useMe();
  const [title, setTitle] = useState("");
  const [picked, setPicked] = useState<PickedUser[]>([]);
  // 고른 사진과 미리보기 주소(blob:). 사진이 바뀌거나 화면을 떠나면 이전 주소를 풀어 줍니다
  const [photo, setPhoto] = useState<{ file: File; url: string } | null>(null);
  useEffect(() => {
    if (!photo) return;
    return () => URL.revokeObjectURL(photo.url);
  }, [photo]);
  // 이미 올린 사진 (만들기가 실패해 다시 누를 때 같은 사진을 또 올리지 않게)
  const [uploaded, setUploaded] = useState<{ file: File; mediaId: string } | null>(null);
  const [uploading, setUploading] = useState(false);
  const [uploadError, setUploadError] = useState<unknown>(null);
  const button = createButton(title, picked.length);

  const submit = async () => {
    setUploadError(null);
    let imageMediaId = photo && uploaded?.file === photo.file ? uploaded.mediaId : undefined;
    if (photo && !imageMediaId) {
      setUploading(true);
      try {
        imageMediaId = await uploadGroupImage(photo.file);
        setUploaded({ file: photo.file, mediaId: imageMediaId });
      } catch (e) {
        setUploadError(e);
        return;
      } finally {
        setUploading(false);
      }
    }
    create.mutate(
      { title: title.trim(), usernames: picked.map((p) => p.username), imageMediaId },
      {
        onSuccess: (g) => {
          toast({ message: `‘${g.title}’ 채팅방을 만들었어요` });
          router.replace(routes.conversation(g.id));
        },
      },
    );
  };

  return (
    <Screen>
      <TopBar title="그룹 채팅 만들기" backHref={routes.messages()} />
      <div className="px-5 pt-2 pb-6">
        <div className="flex flex-col items-center pt-2 pb-5">
          <GroupImagePicker
            src={photo?.url ?? null}
            onPick={(file) => setPhoto({ file, url: URL.createObjectURL(file) })}
            onRemove={() => setPhoto(null)}
            busy={uploading || create.isPending}
          />
          <p className="mt-2 text-[12px] text-ink-faint">채팅방 사진 (선택)</p>
        </div>
        <Field label="채팅방 이름" htmlFor="group-name" hint={`${[...title.trim()].length}/${GROUP_TITLE_MAX}`}>
          <Input id="group-name" value={title} maxLength={GROUP_TITLE_MAX * 2} onChange={(e) => setTitle(e.target.value)} placeholder="예) 주말 성수 투어" />
        </Field>
        <SectionTitle
          className="mt-6 mb-2"
          action={<span className="text-[12px] text-ink-faint">{picked.length}명 · 나 포함 {GROUP_MIN_MEMBERS}~{GROUP_MAX_MEMBERS}명</span>}
        >
          초대할 사람
        </SectionTitle>
        <UsernamePicker picked={picked} onChange={setPicked} me={me?.username} seats={GROUP_MAX_MEMBERS - 1} />
        {(uploadError || create.isError) && (
          <Notice tone="danger" className="mt-3">
            {errorMessage(uploadError ?? create.error)}
          </Notice>
        )}
      </div>
      <BottomCta>
        <Button
          block
          disabled={!button.ready}
          loading={uploading || create.isPending}
          onClick={submit}
        >
          {button.label}
        </Button>
      </BottomCta>
    </Screen>
  );
}

