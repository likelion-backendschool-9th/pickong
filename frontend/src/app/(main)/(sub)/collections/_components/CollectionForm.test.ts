import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it } from "vitest";
import { CollectionForm, PRICE_RANGE_HINT, priceError, type CollectionFormValue } from "./CollectionForm";

const paid: CollectionFormValue = {
  title: "", description: "", visibility: "PUBLIC", pinColor: "GREEN", price: 1900,
};
const qualification = { isSuccess: true, isError: false, data: { status: "APPROVED" } };

describe("collection price hint", () => {
  it("shows the range before an error and keeps the step validation", () => {
    const html = renderToStaticMarkup(createElement(CollectionForm, {
      value: paid,
      onChange: () => {},
      qualification: qualification as never,
      busy: false,
    }));
    expect(html).toContain(PRICE_RANGE_HINT);
    expect(html).not.toContain("100원 단위로 정해 주세요");
    expect(priceError(1900)).toBeNull();
    expect(priceError(550)).toBe("100원 단위로 정해 주세요");
    expect(priceError(null)).toBeNull();
  });
});
