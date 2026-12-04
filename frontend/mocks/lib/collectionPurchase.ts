import { HttpError } from "../router.ts";

export function rejectCollectionPurchase(): never {
  throw new HttpError(409, "COLLECTION_PURCHASE_UNAVAILABLE", "구매 기능을 준비하고 있어요.");
}
