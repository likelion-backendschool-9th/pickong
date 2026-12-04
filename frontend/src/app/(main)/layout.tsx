import { PushDeviceSync } from "@/features/push-device";

/**
 * 회원 화면 공통: 탭 화면과 하위 화면(대화방 · 게시물 등 푸시로 바로 여는 곳) 모두에서 푸시 기기 등록을 맞춥니다 (#383).
 * 이미 알림을 허용한 브라우저면 앱을 열 때와 하루에 한 번 다시 등록해 서버의 마지막 사용을 갱신합니다.
 */
export default function MainLayout({ children }: { children: React.ReactNode }) {
  return (
    <>
      {children}
      <PushDeviceSync />
    </>
  );
}
