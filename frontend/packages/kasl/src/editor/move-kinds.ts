/*
 * 구조 단위 이동(ATAG A.3.4.1)의 대상 종류. 이 파일은 Tiptap을 가져오지 않는다. 불러오는 동안의 자리
 * (`RichTextEditor`, 관리자 기본 번들)도 "이동 대상" 콤보박스의 폭을 잡으려고 쓰기 때문이다.
 */
import type { Translate } from './i18n.ts';

/** 옮겨 갈 대상의 종류. 도구 모음 "이동 대상"의 선택지와 차례가 같다 */
export const MOVE_KINDS = ['heading', 'table', 'image', 'issue'] as const;
export type MoveKind = (typeof MOVE_KINDS)[number];

export function isMoveKind(value: string): value is MoveKind {
  return (MOVE_KINDS as readonly string[]).includes(value);
}

/** 이동 대상의 보이는 이름 */
export function moveKindName(kind: MoveKind, t: Translate): string {
  return t(`kasl.editor.move.kind.${kind}`);
}

/** "이동 대상" 콤보박스에 보일 수 있는 모든 글(폭을 잡는다) */
export function moveKindTexts(t: Translate): string[] {
  return MOVE_KINDS.map((kind) => moveKindName(kind, t));
}
