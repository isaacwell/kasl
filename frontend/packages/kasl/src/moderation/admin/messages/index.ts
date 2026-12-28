import { createI18n } from '../../../i18n/dictionary.ts';
import { en } from '../../../i18n/messages/en.ts';
import { ko } from '../../../i18n/messages/ko.ts';
import { useT } from '../../../i18n/react.tsx';
import { enReport } from '../../messages/en.ts';
import { koReport } from '../../messages/ko.ts';
import { enAdmin } from '../../../admin/messages/en.ts';
import { koAdmin } from '../../../admin/messages/ko.ts';
import { enReportsAdmin } from './en.ts';
import { koReportsAdmin } from './ko.ts';
import { enLegalRequests } from './legal-en.ts';
import { koLegalRequests } from './legal-ko.ts';

/** 신고 처리 관리자 화면의 기준 사전: 코어의 공개·관리자 사전과 신고 공개 문구에 이 화면과 기관 요청 화면의 문구를 더한다 */
const koAll = { ...ko, ...koAdmin, ...koReport, ...koReportsAdmin, ...koLegalRequests };

/** 신고 처리 관리자 화면의 문구. 신고를 받는 콘텐츠가 있는 사이트의 관리자 화면에서만 쓰인다 */
export const reportsAdminI18n = createI18n('ko', koAll, {
  en: { ...en, ...enAdmin, ...enReport, ...enReportsAdmin, ...enLegalRequests },
});

/** 신고 처리 관리자 화면의 `t()` */
export function useReportsAdminT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(reportsAdminI18n);
}
