import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enMemberShell } from './en.shell.ts';
import { koMemberShell } from './ko.shell.ts';

const koAll = { ...ko, ...koMemberShell };

/** 회원 모듈을 켠 사이트의 모든 화면이 처음에 받는 문구(코어 공개 사전 포함). 모듈의 화면은 `index.ts`의 사전을 쓴다 */
export const memberShellI18n = createI18n('ko', koAll, { en: { ...en, ...enMemberShell } });

export function useMemberShellT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(memberShellI18n);
}
