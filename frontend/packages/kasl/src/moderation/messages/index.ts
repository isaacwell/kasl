import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enReport } from './en.ts';
import { koReport } from './ko.ts';

/** 신고 공개 부품의 기준 사전: 코어 공개 사전에 신고 문구를 더한다 */
const koAll = { ...ko, ...koReport };

/**
 * 신고 공개 부품(`ReportDialog`, `IllegalFilmingNotice`)의 문구. 신고 기능은 신고 모듈(kasl-moderation)에 있어 회원 모듈이 없는 사이트의
 * 비회원 댓글도 같은 부품으로 신고한다.
 */
export const reportI18n = createI18n('ko', koAll, { en: { ...en, ...enReport } });

/** 신고 공개 부품이 읽을 수 있는 문구의 키 (코어 공개 사전의 키 포함) */
export type ReportMessageKey = keyof typeof koAll;

/** 신고 공개 부품이 문구를 지금 화면의 언어로 읽는 `t()` */
export function useReportT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(reportI18n);
}
