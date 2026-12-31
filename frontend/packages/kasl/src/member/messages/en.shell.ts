import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koMemberShell } from './ko.shell.ts';

export const enMemberShell: Dictionary<typeof koMemberShell> = {
  'kasl.member.login.title': 'Sign in',
  'kasl.member.login.description': 'Member sign-in.',
  'kasl.member.signup.title': 'Sign up',
  'kasl.member.signup.description': 'Member sign-up.',
  'kasl.member.reset.title': 'Reset password',
  'kasl.member.reset.description': 'Reset your password.',
  'kasl.member.invite.title': 'Accept invitation',
  'kasl.member.invite.description': 'Sign up with an invitation.',
  'kasl.member.session.warningBody':
    'You will be signed out in {minutes} minute(s) because of inactivity. Press the button to stay signed in.',
  'kasl.member.session.continue': 'Stay signed in',
  'kasl.member.session.expiredBody': 'You were signed out because of inactivity. Sign in again.',
  'kasl.member.session.maxWarningBody':
    'You signed in a long time ago and will be signed out in {minutes} minute(s). This cannot be extended, so save your work.',
  'kasl.member.session.maxOk': 'OK',
  'kasl.member.session.maxExpiredBody':
    'You were signed out because the maximum sign-in time has passed. Sign in again.',
  'kasl.member.me.title': 'My account',
  'kasl.member.me.description': 'View and change your account.',
  'kasl.member.me.logout.done': 'You are signed out.',
  'kasl.member.terms.reagree.region': 'Changed terms of use',
  'kasl.member.terms.reagree.banner':
    'The terms of use have changed. You cannot use member features until you agree to the new terms.',
  'kasl.member.terms.reagree.bannerLink': 'Review and agree to the new terms',
  'kasl.member.usageNoticeLink.title': 'Notice of use and provision of personal information',
  'kasl.member.usageNoticeLink.description':
    'Choose from the link in the notice email whether to receive the notice of use and provision of personal information.',
  'kasl.member.socialCallback.title': 'Social sign-in',
};
