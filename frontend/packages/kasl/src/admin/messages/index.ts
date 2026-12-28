import type { MessageArgs } from '../../i18n/dictionary.ts';
import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enAdmin } from './en.ts';
import { koAdmin } from './ko.ts';

/** 관리자 화면의 기준 사전: 공개 화면과 함께 쓰는 문구(`kaslI18n`)에 관리자 화면만 쓰는 문구를 더한다. */
const koAll = { ...ko, ...koAdmin };

/**
 * 관리자 화면(에디터, AI 관리 화면, 선택 모듈의 관리자 화면 포함)의 코어 문구.
 * 이 사전은 관리자 코드(`admin/**`)만 가져온다: 공개 번들에는 들어가지 않고 관리자 화면을 열 때 받는다.
 * 공개 번들에 관리자 문구가 들어가면 빌드가 실패한다(`kasl()` 플러그인의 관리자 코드 분리 검사).
 * 키 이름은 공개 사전과 같은 규칙(`kasl.<영역>.<이름>`)이고, 공개 사전의 키도 그대로 읽는다.
 */
export const kaslAdminI18n = createI18n('ko', koAll, { en: { ...en, ...enAdmin } });

/** 관리자 화면이 읽을 수 있는 코어 문구의 키 (공개 사전의 키 포함) */
export type KaslAdminMessageKey = keyof typeof koAll;

/** 키에 맞는 자리 표시 값 */
export type KaslAdminMessageArgs<Key extends KaslAdminMessageKey> = MessageArgs<
  (typeof koAll)[Key]
>;

/** 자리 표시 값이 없는 키(키를 표에서 골라 `t(key)`로 부를 때) */
export type KaslAdminPlainKey = {
  [Key in KaslAdminMessageKey]: KaslAdminMessageArgs<Key> extends [] ? Key : never;
}[KaslAdminMessageKey];

/** 관리자 부품이 코어 문구를 지금 화면의 언어로 읽는 `t()`. 공개 화면의 `useKaslT()`에 해당한다. */
export function useKaslAdminT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(kaslAdminI18n);
}
