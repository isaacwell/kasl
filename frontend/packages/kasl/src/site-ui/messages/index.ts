import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enSiteUi } from './en.ts';
import { koSiteUi } from './ko.ts';

const koAll = { ...ko, ...koSiteUi };

/** 기본 화면 레이아웃의 사전: 코어 공개 사전에 기본 배치·부품·기본 페이지의 문구를 더한다 */
export const siteUiI18n = createI18n('ko', koAll, { en: { ...en, ...enSiteUi } });

export type SiteUiMessageKey = keyof typeof koAll;

/** 기본 화면 레이아웃의 문구를 지금 화면의 언어로 읽는 `t()`. 사이트가 감싼(wrap) 배치에서도 쓸 수 있다 */
export function useSiteUiT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(siteUiI18n);
}
