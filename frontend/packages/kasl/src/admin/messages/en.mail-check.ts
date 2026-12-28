import type { koMailCheck } from './ko.mail-check.ts';

/** 관리자가 여러 사람에게 보내는 이메일의 미리보기, 테스트 발송, 확인 대화상자의 문구(영어) */
export const enMailCheck = {
  'kasl.mailPreview.title': 'The email as recipients see it',
  'kasl.mailPreview.title.language': 'The email as recipients see it ({language})',
  'kasl.mailPreview.help':
    'This is the subject and body of the email that will be sent, exactly as shown.',
  'kasl.mailPreview.from': 'From',
  'kasl.mailPreview.subject': 'Subject',
  'kasl.mailPreview.body': 'Body',
  'kasl.mailPreview.loading': 'Updating the preview.',
  'kasl.mailPreview.failed': 'The preview could not be made. Check what you entered and try again.',
  'kasl.mailPreview.retry': 'Make the preview again',
  'kasl.mailPreview.confirm': 'The email that will be sent',
  'kasl.mailTest.action': 'Send a test to me',
  'kasl.mailTest.action.language': 'Send a test to me ({language})',
  'kasl.mailTest.help':
    'Sent only to your own email ({address}). The subject starts with a "Test" mark. It is not counted as a notice and does not affect the deadline.',
  'kasl.mailTest.noEmail':
    'A test cannot be sent because your account has no verified email address. Add and verify one under My account.',
  'kasl.mailTest.account': 'Go to My account',
  'kasl.mailTest.unsaved': 'Save your changes before sending a test.',
  'kasl.mailTest.sent':
    'A test email was sent to {address}. If it does not arrive within a few minutes, check your spam folder and the mail settings. Nothing was sent to the people affected.',
  'kasl.mailTest.sending': 'Sending the test email.',
} satisfies Record<keyof typeof koMailCheck, string>;
