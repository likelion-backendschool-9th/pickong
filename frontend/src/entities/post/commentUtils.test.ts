import { describe, expect, it } from "vitest";
import type { User } from "@/entities/user";
import {
  appendComment,
  changeReplyCount,
  deleteFromPages,
  flattenComments,
  mapComments,
  prependComment,
  withRecentReplies,
  type CommentPage,
} from "./commentUtils";
import type { PostComment } from "./model";

const BASE_AUTHOR: User = {
  id: "u1",
  username: "user1",
  nickname: "user1",
  name: null,
  profileImageUrl: null,
  bio: "",
  region: "",
  postCount: 0,
  followerCount: 0,
  followingCount: 0,
  isFollowing: false,
  isBlocked: false,
  isMe: false,
  isCreator: false,
  usernameChangeableAt: null,
};

function comment(id: string, overrides: Partial<PostComment> = {}): PostComment {
  return {
    id,
    postId: "p1",
    parentId: null,
    author: BASE_AUTHOR,
    content: `내용 ${id}`,
    deleted: false,
    hidden: false,
    replyCount: 0,
    createdAt: "2026-12-01T00:00:00Z",
    ...overrides,
  };
}

const ids = (pages: CommentPage[]) => flattenComments(pages).map((c) => c.id);

describe("flattenComments", () => {
  it("페이지 순서대로 한 줄로 펼침", () => {
    expect(ids([{ items: [comment("a"), comment("b")], nextCursor: "2" }, { items: [comment("c")], nextCursor: null }])).toEqual([
      "a",
      "b",
      "c",
    ]);
  });

  it("같은 id가 다시 오면 처음 것만 남김 (맨 위에 먼저 넣은 새 댓글이 원래 페이지에서 또 와도 한 번)", () => {
    const pages = [{ items: [comment("new"), comment("a")], nextCursor: "2" }, { items: [comment("b"), comment("new")], nextCursor: null }];
    expect(ids(pages)).toEqual(["new", "a", "b"]);
  });

  it("아직 불러오지 않았으면 빈 배열", () => {
    expect(flattenComments(undefined)).toEqual([]);
  });
});

describe("prependComment · appendComment", () => {
  const pages: CommentPage[] = [{ items: [comment("a")], nextCursor: "1" }, { items: [comment("b")], nextCursor: null }];

  it("새 최상위 댓글은 첫 페이지 맨 앞, 페이지 cursor는 그대로", () => {
    const next = prependComment(pages, comment("new"));
    expect(ids(next)).toEqual(["new", "a", "b"]);
    expect(next.map((p) => p.nextCursor)).toEqual(["1", null]);
  });

  it("새 답글은 마지막으로 불러온 페이지 끝", () => {
    expect(ids(appendComment(pages, comment("r")))).toEqual(["a", "b", "r"]);
  });

  it("페이지가 하나도 없으면 한 페이지를 만듦", () => {
    expect(prependComment([], comment("x"))).toEqual([{ items: [comment("x")], nextCursor: null }]);
    expect(appendComment([], comment("x"))).toEqual([{ items: [comment("x")], nextCursor: null }]);
  });

  it("원래 페이지 배열은 바꾸지 않음", () => {
    prependComment(pages, comment("new"));
    appendComment(pages, comment("r"));
    expect(ids(pages)).toEqual(["a", "b"]);
  });
});

describe("mapComments · changeReplyCount", () => {
  const pages: CommentPage[] = [{ items: [comment("a", { replyCount: 1 }), comment("b")], nextCursor: null }];

  it("수정된 댓글만 바꿔 끼움", () => {
    const next = mapComments(pages, (c) => (c.id === "b" ? { ...c, content: "수정" } : c));
    expect(flattenComments(next).map((c) => c.content)).toEqual(["내용 a", "수정"]);
  });

  it("답글 수를 늘리고 줄이되 0 아래로는 안 내려감", () => {
    expect(flattenComments(changeReplyCount(pages, "a", 1))[0].replyCount).toBe(2);
    expect(flattenComments(changeReplyCount(pages, "a", -5))[0].replyCount).toBe(0);
  });
});

describe("deleteFromPages", () => {
  it("살아 있는 답글이 있는 댓글은 '삭제된 댓글'로 자리를 남김", () => {
    const pages = [{ items: [comment("a", { replyCount: 2 })], nextCursor: null }];
    expect(flattenComments(deleteFromPages(pages, "a"))[0]).toMatchObject({ id: "a", deleted: true, content: null });
  });

  it("답글이 없는 댓글 · 답글은 목록에서 뺌", () => {
    const pages = [{ items: [comment("a"), comment("r", { parentId: "x" })], nextCursor: null }];
    expect(ids(deleteFromPages(deleteFromPages(pages, "a"), "r"))).toEqual([]);
  });

  it("다른 페이지에 있어도 찾아서 반영하고, 없는 id면 그대로", () => {
    const pages = [{ items: [comment("a")], nextCursor: "1" }, { items: [comment("b")], nextCursor: null }];
    expect(ids(deleteFromPages(pages, "b"))).toEqual(["a"]);
    expect(ids(deleteFromPages(pages, "zzz"))).toEqual(["a", "b"]);
  });
});

describe("withRecentReplies", () => {
  it("방금 쓴 답글은 불러온 답글 뒤에 (앞 페이지만 불러왔어도 바로 보임)", () => {
    expect(withRecentReplies([comment("r1"), comment("r2")], [comment("new")]).map((c) => c.id)).toEqual(["r1", "r2", "new"]);
  });

  it("'답글 더 보기'로 더 불러와도 새로 불러온 답글은 방금 쓴 답글 위에 들어감", () => {
    const loaded = [comment("r1"), comment("r2"), comment("r3")];
    expect(withRecentReplies(loaded, [comment("new")]).map((c) => c.id)).toEqual(["r1", "r2", "r3", "new"]);
  });

  it("서버 목록에 나온 답글은 그 자리에서 한 번만", () => {
    expect(withRecentReplies([comment("r1"), comment("new")], [comment("new")]).map((c) => c.id)).toEqual(["r1", "new"]);
  });

  it("아직 아무것도 안 불러왔으면 방금 쓴 답글만", () => {
    expect(withRecentReplies([], [comment("new")]).map((c) => c.id)).toEqual(["new"]);
  });
});
