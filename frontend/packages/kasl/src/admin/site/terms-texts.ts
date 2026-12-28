import type { PolicyDocumentDetail } from '../../api/types.ts';

/** 이용약관이 누구에게 적용되는 문서인지(서버 `TermsAudience`): 회원, 가입하지 않고 게시물을 올리는 방문자, 둘 다, 물건이나 유료 서비스의 구매자 */
export type TermsAudience = NonNullable<PolicyDocumentDetail['termsAudience']>;

const MEMBERS = {
  description: 'kasl.terms.description',
  kindHelp: 'kasl.policy.kind.terms.help',
  badge: 'kasl.terms.badge.adverse',
  firstDone: 'kasl.terms.enforce.firstDone',
  adverse: 'kasl.terms.flags.adverse',
  adverseHelp: 'kasl.terms.flags.adverse.help',
  adverseMore: 'kasl.terms.flags.adverse.help.more',
  adverseNo: 'kasl.terms.flags.adverse.no',
  adverseRequired: 'kasl.terms.flags.adverse.required',
  dateHelp: 'kasl.terms.enforce.date.help',
  dateHelpAdverse: 'kasl.terms.enforce.date.helpAdverse',
  adverseNotice: 'kasl.terms.enforce.adverseNotice',
  readHelp: 'kasl.terms.enforce.read.help',
  resultFirst: 'kasl.terms.enforce.result.first',
  resultNow: 'kasl.terms.enforce.result.now',
  resultLater: 'kasl.terms.enforce.result.later',
  draftScope: 'kasl.policy.questions.terms.notice.scope',
} as const;

const GUESTS = {
  description: 'kasl.terms.description.guest',
  kindHelp: 'kasl.policy.kind.terms.help.guest',
  badge: 'kasl.terms.badge.adverse.guest',
  firstDone: 'kasl.terms.enforce.firstDone.guest',
  adverse: 'kasl.terms.flags.adverse.guest',
  adverseHelp: 'kasl.terms.flags.adverse.help.guest',
  adverseMore: 'kasl.terms.flags.adverse.help.more.guest',
  adverseNo: 'kasl.terms.flags.adverse.no.guest',
  adverseRequired: 'kasl.terms.flags.adverse.required.guest',
  dateHelp: 'kasl.terms.enforce.date.help.guest',
  dateHelpAdverse: 'kasl.terms.enforce.date.helpAdverse.guest',
  adverseNotice: 'kasl.terms.enforce.adverseNotice.guest',
  readHelp: 'kasl.terms.enforce.read.help.guest',
  resultFirst: 'kasl.terms.enforce.result.first.guest',
  resultNow: 'kasl.terms.enforce.result.now.guest',
  resultLater: 'kasl.terms.enforce.result.later.guest',
  draftScope: 'kasl.policy.questions.terms.notice.scope.guest',
} as const satisfies Record<keyof typeof MEMBERS, string>;

/** 회원도 게시물도 없이 물건이나 유료 서비스를 파는 사이트: 약관은 구매자에게 적용된다. 초안의 안내는 판매의 것만 둔다 */
const BUYERS = {
  description: 'kasl.terms.description.buyers',
  kindHelp: 'kasl.policy.kind.terms.help.buyers',
  badge: 'kasl.terms.badge.adverse.buyers',
  firstDone: 'kasl.terms.enforce.firstDone.buyers',
  adverse: 'kasl.terms.flags.adverse.buyers',
  adverseHelp: 'kasl.terms.flags.adverse.help.buyers',
  adverseMore: 'kasl.terms.flags.adverse.help.more.buyers',
  adverseNo: 'kasl.terms.flags.adverse.no.buyers',
  adverseRequired: 'kasl.terms.flags.adverse.required.buyers',
  dateHelp: 'kasl.terms.enforce.date.help.buyers',
  dateHelpAdverse: 'kasl.terms.enforce.date.helpAdverse.buyers',
  adverseNotice: 'kasl.terms.enforce.adverseNotice.buyers',
  readHelp: 'kasl.terms.enforce.read.help.buyers',
  resultFirst: 'kasl.terms.enforce.result.first.buyers',
  resultNow: 'kasl.terms.enforce.result.now.buyers',
  resultLater: 'kasl.terms.enforce.result.later.buyers',
  draftScope: 'kasl.policy.questions.terms.notice.scope',
} as const satisfies Record<keyof typeof MEMBERS, string>;

/** 비회원 댓글도 받는 회원 사이트: 비회원에게만 불리한 변경도 미리 알려야 하므로 둘을 함께 묻는다 */
const BOTH = {
  description: 'kasl.terms.description.both',
  kindHelp: 'kasl.policy.kind.terms.help.both',
  badge: 'kasl.terms.badge.adverse.both',
  firstDone: 'kasl.terms.enforce.firstDone.both',
  adverse: 'kasl.terms.flags.adverse.both',
  adverseHelp: 'kasl.terms.flags.adverse.help.both',
  adverseMore: 'kasl.terms.flags.adverse.help.more.both',
  adverseNo: 'kasl.terms.flags.adverse.no.both',
  adverseRequired: 'kasl.terms.flags.adverse.required.both',
  dateHelp: 'kasl.terms.enforce.date.help.both',
  dateHelpAdverse: 'kasl.terms.enforce.date.helpAdverse.both',
  adverseNotice: 'kasl.terms.enforce.adverseNotice.both',
  readHelp: 'kasl.terms.enforce.read.help',
  resultFirst: 'kasl.terms.enforce.result.first.both',
  resultNow: 'kasl.terms.enforce.result.now.both',
  resultLater: 'kasl.terms.enforce.result.later.both',
  draftScope: 'kasl.policy.questions.terms.notice.scope',
} as const satisfies Record<keyof typeof MEMBERS, string>;

const TEXTS = { MEMBERS, GUESTS, BUYERS, BOTH } as const satisfies Record<TermsAudience, unknown>;

/** 이용약관의 화면 문구. 이용약관이 아니면(`null`) 쓰지 않으므로 어느 것이든 같다 */
export const termsText = (audience: TermsAudience | null) => TEXTS[audience ?? 'MEMBERS'];
