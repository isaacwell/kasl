import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enReport } from '../../moderation/messages/en.ts';
import { koReport } from '../../moderation/messages/ko.ts';
import { enComment } from './en.ts';
import { koComment } from './ko.ts';

/** 댓글(`kasl-comment`) 공개 화면의 기준 사전: 코어 공개 사전과 신고 부품 문구에 이 모듈의 문구를 더한다 */
const koAll = { ...ko, ...koReport, ...koComment };

/** 댓글(`kasl-comment`) 공개 화면의 문구. 이 모듈을 쓰는 사이트의 번들에만 들어간다 */
export const commentI18n = createI18n('ko', koAll, { en: { ...en, ...enReport, ...enComment } });

/** 댓글 공개 화면이 읽을 수 있는 문구의 키 */
export type CommentMessageKey = keyof typeof koAll;

/** 댓글 공개 화면의 `t()` */
export function useCommentT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(commentI18n);
}
