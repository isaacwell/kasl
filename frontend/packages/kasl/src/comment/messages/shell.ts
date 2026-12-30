import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enCommentShell } from './en.shell.ts';
import { koCommentShell } from './ko.shell.ts';

const koAll = { ...ko, ...koCommentShell };

/** 댓글 모듈을 켠 사이트의 모든 화면이 처음에 받는 문구(코어 공개 사전 포함). 모듈의 화면은 `index.ts`의 사전을 쓴다 */
export const commentShellI18n = createI18n('ko', koAll, { en: { ...en, ...enCommentShell } });

export function useCommentShellT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(commentShellI18n);
}
