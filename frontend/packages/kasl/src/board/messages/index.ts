import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enBoard } from './en.ts';
import { koBoard } from './ko.ts';

/** 기본 게시판(`kasl-board`) 공개 화면의 기준 사전: 코어 공개 사전에 이 모듈의 문구를 더한다 */
const koAll = { ...ko, ...koBoard };

/**
 * 기본 게시판(`kasl-board`) 공개 화면의 문구. 이 모듈의 화면만 가져오므로, 모듈을 쓰지 않는 사이트의 번들에는 들어가지 않는다.
 * 사이트가 따로 등록하지 않는다. 코어 공개 사전(`kaslI18n`)의 키도 그대로 읽는다.
 */
export const boardI18n = createI18n('ko', koAll, { en: { ...en, ...enBoard } });

/** 기본 게시판(`kasl-board`) 공개 화면이 읽을 수 있는 문구의 키 (코어 공개 사전의 키 포함) */
export type BoardMessageKey = keyof typeof koAll;

/** 이 모듈의 공개 화면이 문구를 지금 화면의 언어로 읽는 `t()`. 사이트의 배치가 이 모듈의 문구를 쓸 때도 이것을 쓴다 */
export function useBoardT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(boardI18n);
}
