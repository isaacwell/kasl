import { createI18n } from '../../i18n/dictionary.ts';
import { enReportShell } from './en.shell.ts';
import { koReportShell } from './ko.shell.ts';

/** 신고 모듈을 켠 사이트의 모든 화면이 처음에 받는 문구. 모듈의 화면은 `index.ts`의 사전을 쓴다 */
export const reportShellI18n = createI18n('ko', koReportShell, { en: enReportShell });
