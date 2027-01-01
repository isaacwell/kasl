import { createI18n } from '../../../i18n/dictionary.ts';
import { en } from '../../../i18n/messages/en.ts';
import { ko } from '../../../i18n/messages/ko.ts';
import { enSubscriptionShell } from './en.shell.ts';
import { koSubscriptionShell } from './ko.shell.ts';

/** 라우트의 제목 */
export const subscriptionShellI18n = createI18n(
  'ko',
  { ...ko, ...koSubscriptionShell },
  { en: { ...en, ...enSubscriptionShell } },
);
