import { createI18n } from '../../../i18n/dictionary.ts';
import { en } from '../../../i18n/messages/en.ts';
import { ko } from '../../../i18n/messages/ko.ts';
import { useT } from '../../../i18n/react.tsx';
import { enAdmin } from '../../../admin/messages/en.ts';
import { koAdmin } from '../../../admin/messages/ko.ts';
import { enBoard } from '../../messages/en.ts';
import { koBoard } from '../../messages/ko.ts';
import { enBoardAdmin } from './en.ts';
import { koBoardAdmin } from './ko.ts';

/** 기본 게시판(`kasl-board`) 관리자 화면의 기준 사전: 코어의 공개·관리자 사전과 이 모듈의 공개 사전에 관리자 화면 문구를 더한다 */
const koAll = { ...ko, ...koAdmin, ...koBoard, ...koBoardAdmin };

/**
 * 기본 게시판(`kasl-board`) 관리자 화면의 문구. 이 모듈의 관리자 화면만 가져오므로 관리자 번들에만, 그것도 이 모듈을 등록한
 * 사이트에만 들어간다. 사이트가 따로 등록하지 않는다.
 */
export const boardAdminI18n = createI18n('ko', koAll, {
  en: { ...en, ...enAdmin, ...enBoard, ...enBoardAdmin },
});

/** 기본 게시판(`kasl-board`) 관리자 화면이 읽을 수 있는 문구의 키 (코어 사전과 이 모듈 공개 사전의 키 포함) */
export type BoardAdminMessageKey = keyof typeof koAll;

/** 이 모듈의 관리자 화면이 문구를 지금 화면의 언어로 읽는 `t()` */
export function useBoardAdminT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(boardAdminI18n);
}
