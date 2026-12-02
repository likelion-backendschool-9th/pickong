import { Suspense } from "react";
import { Skeleton } from "@/shared/ui/display";
import { SharedScreen } from "./SharedScreen";

export default function ConversationSharedPage({ params }: PageProps<"/messages/[conversationId]/shared">) {
  return (
    <Suspense fallback={<Skeleton className="h-dvh rounded-none" />}>
      {params.then(({ conversationId }) => (
        <SharedScreen id={conversationId} />
      ))}
    </Suspense>
  );
}
