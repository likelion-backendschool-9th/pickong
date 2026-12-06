/** 포커스를 받으면 화면 키보드(또는 날짜 선택기 같은 입력 UI)가 올라오는 요소인지 */
type FocusTarget = {
  tagName: string;
  type?: string;
  readOnly?: boolean;
  isContentEditable?: boolean;
};

/** 키보드를 띄우지 않는 input 종류 */
const NO_KEYBOARD_INPUT_TYPES = new Set([
  "button",
  "checkbox",
  "color",
  "file",
  "hidden",
  "image",
  "radio",
  "range",
  "reset",
  "submit",
]);

export function opensKeyboard(target: FocusTarget | null | undefined): boolean {
  if (!target) return false;
  if (target.isContentEditable) return true;
  const tag = target.tagName.toUpperCase();
  if (tag === "TEXTAREA") return !target.readOnly;
  if (tag === "INPUT") return !target.readOnly && !NO_KEYBOARD_INPUT_TYPES.has((target.type ?? "text").toLowerCase());
  return false;
}
