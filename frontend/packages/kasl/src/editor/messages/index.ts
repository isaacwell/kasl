import type { MessageArgs } from '../../i18n/dictionary.ts';
import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enEditorAll } from './en.ts';
import { koEditorAll } from './ko.ts';

/** 편집기의 기준 사전: 공개 화면과 함께 쓰는 문구에 편집기만 쓰는 문구를 더한다 */
const koAll = { ...ko, ...koEditorAll };

/**
 * 본문 편집기의 코어 문구. 관리자 화면과 회원의 글쓰기 화면이 함께 쓴다.
 * 공개 화면의 첫 묶음에는 들어가지 않는다: 편집기와 함께 늦게 받는다. 첫 묶음에 들어가면 빌드가 실패한다(`kasl()` 플러그인의 편집기 분리 검사).
 */
export const kaslEditorI18n = createI18n('ko', koAll, { en: { ...en, ...enEditorAll } });

/** 편집기가 읽을 수 있는 코어 문구의 키 (공개 사전의 키 포함) */
export type KaslEditorMessageKey = keyof typeof koAll;

/** 키에 맞는 자리 표시 값 */
export type KaslEditorMessageArgs<Key extends KaslEditorMessageKey> = MessageArgs<
  (typeof koAll)[Key]
>;

/** 편집기의 부품이 코어 문구를 지금 화면의 언어로 읽는 `t()` */
export function useKaslEditorT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(kaslEditorI18n);
}
