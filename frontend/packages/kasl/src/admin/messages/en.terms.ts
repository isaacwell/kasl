import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koTermsAdmin } from './ko.terms.ts';

export const enTermsAdmin: Dictionary<typeof koTermsAdmin> = {
  'kasl.admin.menuHint.terms':
    'Write and put into effect the terms of use that set the conditions for membership and for using the site.',
  'kasl.admin.menuHint.terms.guest':
    'Write and put into effect the terms of use that set the rules for visitors’ posts and how reports and measures work.',
  'kasl.admin.menuHint.terms.buyers':
    'Write and put into effect the terms of use that set the conditions for buying on the site, withdrawal and refunds.',
  'kasl.law.termsAct': 'Act on the Regulation of Terms and Conditions',
  'kasl.terms.description':
    'Manage the terms of use that people agree to when they sign up, version by version. A version in effect cannot be edited; to change it, create a new version and put it into effect. The site accepts sign-ups only after the terms are in effect.',
  'kasl.terms.description.guest':
    'Manage the terms of use for visitors’ posts, version by version. A version in effect cannot be edited; to change it, create a new version and put it into effect. The terms must state in advance how posts are handled, so the site accepts comments from visitors only after the terms are in effect.',
  'kasl.terms.description.both':
    'Manage the terms of use that people agree to when they sign up and that also apply to comments from visitors, version by version. A version in effect cannot be edited; to change it, create a new version and put it into effect. The site accepts sign-ups and comments from visitors only after the terms are in effect.',
  'kasl.terms.guestCommentsBlocked':
    'Comments from guests are turned on, but no terms of use that cover them are in effect, so they are not accepted for now. They are accepted once a version that covers comments written by guests is in effect.',
  'kasl.terms.guestCommentsBlocked.guestsOnly':
    'Comments from guests are turned on, but no terms of use are in effect, so they are not accepted for now. They are accepted once the terms of use are in effect.',
  'kasl.terms.versions': 'Versions',
  'kasl.policy.kind.terms': 'Terms of Use',
  'kasl.policy.kind.terms.help':
    'This document is published to visitors, and people agree to it when they sign up. When you change it, choose an effective date a few days ahead so that visitors are told in advance. Until then the terms page shows the notice. We recommend 7 days. A change unfavorable to members must be announced at least 30 days in advance, and an earlier date cannot be chosen. After an unfavorable change takes effect, members who sign in are asked to agree again.',
  'kasl.policy.kind.terms.help.guest':
    'This document is published to visitors. When you change it, choose an effective date a few days ahead so that visitors are told in advance. Until then the terms page shows the notice. We recommend 7 days. A change unfavorable to people who post (authors) must be announced at least 30 days in advance, and an earlier date cannot be chosen.',
  'kasl.terms.backToList': 'Back to the terms of use',
  'kasl.terms.enforce.firstDone':
    'Version {version} of the terms of use is now in effect and published on the website. If sign-up is open and the privacy policy is also in effect, the site now accepts sign-ups.',
  'kasl.terms.enforce.firstDone.guest':
    'Version {version} of the terms of use is now in effect and published on the website. If the site uses comments from visitors and the privacy policy is also in effect, it now accepts them.',
  'kasl.terms.enforce.firstDone.both':
    'Version {version} of the terms of use is now in effect and published on the website. If the privacy policy is also in effect, the site now accepts comments from visitors, and sign-ups if sign-up is open.',
  'kasl.terms.flags.adverse.short': 'Unfavorable change',
  'kasl.terms.flags.adverse': 'Does this include a change unfavorable to members?',
  'kasl.terms.flags.adverse.help':
    'A change that reduces members’ rights or adds to their duties or liability. If you choose "Yes", the effective date can only be 30 days from now or later, and members who sign in after it are asked to agree again. If you are not sure, choose "Yes".',
  'kasl.terms.flags.adverse.help.more':
    'For example: new reasons for restricting use, wider use of their posts, limits on features they were using. Members who do not agree can delete their account, or cannot use member features until they agree. The 30 days cannot be shortened, even when a law changes at short notice. What the law sets applies before the terms are changed, so post urgent information on the site first and put the terms into effect 30 days later.',
  'kasl.terms.flags.adverse.help.basis.article': 'Article 12, subparagraph 1',
  'kasl.terms.flags.adverse.help.basis.summary':
    'A clause that only gives notice and treats members who do not refuse as having agreed may be void. That is why members are asked to agree again to an unfavorable change.',
  'kasl.terms.flags.adverse.yes': 'Yes, there is an unfavorable change',
  'kasl.terms.flags.adverse.no':
    'No (typos, contact details, changes in members’ favor, wording updated to match the law)',
  'kasl.terms.flags.adverse.required': 'Choose whether there is a change unfavorable to members.',
  'kasl.terms.flags.adverse.guest': 'Does this include a change unfavorable to authors?',
  'kasl.terms.flags.adverse.help.guest':
    'A change that reduces the rights of people who post (authors) or adds to their duties or liability. If you choose "Yes", the effective date can only be 30 days from now or later. If you are not sure, choose "Yes".',
  'kasl.terms.flags.adverse.help.more.guest':
    'For example: new prohibited acts, wider use of their posts, stricter limits on posting. The clause on changing the terms in the draft promises 30 days’ notice of changes unfavorable to authors, so the 30 days cannot be shortened, even when a law changes at short notice. What the law sets applies before the terms are changed, so post urgent information on the site first and put the terms into effect 30 days later.',
  'kasl.terms.flags.adverse.no.guest':
    'No (typos, contact details, changes in authors’ favor, wording updated to match the law)',
  'kasl.terms.flags.adverse.required.guest':
    'Choose whether there is a change unfavorable to authors.',
  'kasl.terms.enforce.date.help.guest':
    'Answer whether there is a change unfavorable to authors first, and the recommended date is filled in.',
  'kasl.terms.enforce.date.helpAdverse.guest':
    'A change unfavorable to authors must be announced at least 30 days in advance. You can choose {date} or later.',
  'kasl.terms.enforce.adverseNotice.guest':
    'A change unfavorable to authors must be announced at least 30 days before it takes effect. Choose {date} or later.',
  'kasl.terms.badge.adverse.guest': 'Change unfavorable to authors',
  'kasl.policy.kind.terms.help.both':
    'This document is published to visitors, people agree to it when they sign up, and it also applies to comments from visitors. When you change it, choose an effective date a few days ahead so that visitors are told in advance. Until then the terms page shows the notice. We recommend 7 days. A change unfavorable to members or visitors must be announced at least 30 days in advance, and an earlier date cannot be chosen. After an unfavorable change takes effect, members who sign in are asked to agree again.',
  'kasl.terms.flags.adverse.both':
    'Does this include a change unfavorable to members or visitors who comment?',
  'kasl.terms.flags.adverse.help.both':
    'A change that reduces the rights of members or of visitors who comment, or adds to their duties or liability. Choose "Yes" even if it is unfavorable to only one of them. If you choose "Yes", the effective date can only be 30 days from now or later, and members who sign in after it are asked to agree again. If you are not sure, choose "Yes".',
  'kasl.terms.flags.adverse.help.more.both':
    'For example: new reasons for restricting use, wider use of their posts, stricter limits on comments from visitors, limits on features they were using. Members who do not agree can delete their account, or cannot use member features until they agree. Visitors are not asked to agree; the changed terms apply to them from the effective date. The 30 days cannot be shortened, even when a law changes at short notice. What the law sets applies before the terms are changed, so post urgent information on the site first and put the terms into effect 30 days later.',
  'kasl.terms.flags.adverse.no.both':
    'No (typos, contact details, changes in favor of members and visitors, wording updated to match the law)',
  'kasl.terms.flags.adverse.required.both':
    'Choose whether there is a change unfavorable to members or visitors.',
  'kasl.terms.enforce.date.help.both':
    'Answer whether there is a change unfavorable to members or visitors first, and the recommended date is filled in.',
  'kasl.terms.enforce.date.helpAdverse.both':
    'A change unfavorable to members or visitors must be announced at least 30 days in advance. You can choose {date} or later.',
  'kasl.terms.enforce.adverseNotice.both':
    'A change unfavorable to members or visitors must be announced at least 30 days before it takes effect. Choose {date} or later.',
  'kasl.terms.badge.adverse.both': 'Change unfavorable to members or visitors',
  'kasl.terms.description.buyers':
    'Manage the terms of use that set the conditions for buying on the site, version by version. A version in effect cannot be edited; to change it, create a new version and put it into effect. A site that sells goods or paid services must let buyers see its terms of use from the first screen.',
  'kasl.policy.kind.terms.help.buyers':
    'This document is published to visitors. When you change it, choose an effective date a few days ahead so that visitors are told in advance. Until then the terms page shows the notice. We recommend 7 days. A change unfavorable to buyers must be announced at least 30 days in advance, and an earlier date cannot be chosen.',
  'kasl.terms.enforce.firstDone.buyers':
    'Version {version} of the terms of use is now in effect and published on the website.',
  'kasl.terms.flags.adverse.buyers': 'Does this include a change unfavorable to buyers?',
  'kasl.terms.flags.adverse.help.buyers':
    'A change that reduces buyers’ rights or adds to their duties or liability. If you choose "Yes", the effective date can only be 30 days from now or later. If you are not sure, choose "Yes".',
  'kasl.terms.flags.adverse.help.more.buyers':
    'For example: shortening a withdrawal period you had promised beyond 7 days, or adding costs that buyers pay. The clause on changing the terms in the draft promises 30 days’ notice of changes unfavorable to buyers, so the 30 days cannot be shortened, even when a law changes at short notice. The terms in effect at the time of an order keep applying to that order. What the law sets applies before the terms are changed, so post urgent information on the site first and put the terms into effect 30 days later.',
  'kasl.terms.flags.adverse.no.buyers':
    'No (typos, contact details, changes in buyers’ favor, wording updated to match the law)',
  'kasl.terms.flags.adverse.required.buyers':
    'Choose whether there is a change unfavorable to buyers.',
  'kasl.terms.enforce.date.help.buyers':
    'Answer whether there is a change unfavorable to buyers first, and the recommended date is filled in.',
  'kasl.terms.enforce.date.helpAdverse.buyers':
    'A change unfavorable to buyers must be announced at least 30 days in advance. You can choose {date} or later.',
  'kasl.terms.enforce.adverseNotice.buyers':
    'A change unfavorable to buyers must be announced at least 30 days before it takes effect. Choose {date} or later.',
  'kasl.terms.badge.adverse.buyers': 'Change unfavorable to buyers',
  'kasl.terms.enforce.date.help':
    'Answer whether there is a change unfavorable to members first, and the recommended date is filled in.',
  'kasl.terms.enforce.early':
    'It is recommended to announce a change to the terms {recommended} days in advance. The chosen date is {days} days away. Enter a reason to proceed.',
  'kasl.terms.enforce.date.helpAdverse':
    'A change unfavorable to members must be announced at least 30 days in advance. You can choose {date} or later.',
  'kasl.terms.enforce.adverseNotice':
    'A change unfavorable to members must be announced at least 30 days before it takes effect. Choose {date} or later.',
  'kasl.terms.enforce.scheduled':
    'Version {version} is scheduled to take effect on {date}. Until then the terms page shows a notice of the change. If you have a place for announcements, post it there too.',
  'kasl.terms.enforce.read.help':
    'Compare the procedures in the terms, such as reports, restrictions and withdrawal, with what the site operator actually does. For posts under a temporary measure or hidden from view, the operator must decide within 30 days whether to delete them or show them again; they are not released automatically when the period ends. Also check that the site has a place, such as announcements, to tell members in advance about maintenance and the end of the service.',
  'kasl.terms.enforce.read.help.guest':
    'Compare the procedures in the terms, such as reports, measures on posts and the contact for questions and objections, with what the site operator actually does. For posts under a temporary measure or hidden from view, the operator must decide within 30 days whether to delete them or show them again; they are not released automatically when the period ends.',
  'kasl.terms.enforce.result.first':
    '[Put into effect] publishes these terms to visitors right away, and from then people who sign up are asked to agree to them. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.first.guest':
    '[Put into effect] publishes these terms to visitors right away, and from then they apply to visitors who write posts. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.first.both':
    '[Put into effect] publishes these terms to visitors right away. From then people who sign up are asked to agree to them, and they also apply to guests who write comments. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.now':
    '[Put into effect] publishes these terms to visitors right away, and they apply to members and people who sign up. The version now in effect becomes a previous version. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.now.guest':
    '[Put into effect] publishes these terms to visitors right away, and they apply to visitors who write posts. The version now in effect becomes a previous version. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.now.both':
    '[Put into effect] publishes these terms to visitors right away, and they apply to members, people who sign up and guests who write comments. The version now in effect becomes a previous version. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.later':
    '[Schedule] tells visitors in advance that these terms take effect on {date}. From 00:00 KST that day they apply to members and people who sign up. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.terms.enforce.result.later.guest':
    '[Schedule] tells visitors in advance that these terms take effect on {date}. From 00:00 KST that day they apply to visitors who write posts. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.terms.enforce.result.later.both':
    '[Schedule] tells visitors in advance that these terms take effect on {date}. From 00:00 KST that day they apply to members, people who sign up and guests who write comments. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.terms.enforce.read.help.buyers':
    'Compare the procedures in the terms, such as how you confirm orders, supply, withdrawal and refunds, and the contact for questions, with what the site operator actually does. Withdrawal and refunds cannot be made less favorable to buyers than the law. A clause that does so has no effect.',
  'kasl.terms.enforce.result.first.buyers':
    '[Put into effect] publishes these terms to visitors right away, and from then they apply to buyers who place orders. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.now.buyers':
    '[Put into effect] publishes these terms to visitors right away, and from then they apply to buyers who place orders. The version now in effect becomes a previous version. A version that took effect cannot be edited or deleted.',
  'kasl.terms.enforce.result.later.buyers':
    '[Schedule] tells visitors in advance that these terms take effect on {date}. From 00:00 KST that day they apply to buyers who place orders. Before then an administrator can cancel the schedule and return it to a draft.',
  'kasl.terms.contactsFirst':
    'Before you make a draft, enter these in the site settings: {items}. The drafting assistant needs them to make a draft of the terms.',
  'kasl.terms.badge.adverse': 'Change unfavorable to members',
  'kasl.policy.checklist.item.terms-measures': 'Measures on posts and their procedures',
  'kasl.policy.checklist.item.terms-measures.article': 'Article 44-2 (5), Article 44-3 (2)',
  'kasl.policy.checklist.item.terms-measures.summary':
    'The terms must state in advance, and in detail, how posts that invade privacy, defame or otherwise infringe rights are deleted or temporarily blocked, and the procedure.',
  'kasl.policy.checklist.item.terms-restriction': 'Grounds and procedures for restricting use',
  'kasl.policy.checklist.item.terms-restriction.article': 'Article 9',
  'kasl.policy.checklist.item.terms-restriction.summary':
    'A clause is void if it gives the operator a right to terminate that the law does not, or loosens the conditions for terminating, in a way that may unfairly harm members. So the reasons and the procedure are written out.',
  'kasl.policy.checklist.item.terms-important': 'Marking what matters to members',
  'kasl.policy.checklist.item.terms-important.article': 'Article 3 (1) and (3)',
  'kasl.policy.checklist.item.terms-important.summary':
    'Important content must be marked clearly, for example with symbols, color or bold and large letters, and explained so that members can understand it.',
  'kasl.policy.checklist.item.terms-guest-important':
    'Marking what matters to people who write posts',
  'kasl.policy.checklist.item.terms-guest-important.article': 'Article 3 (1) and (3)',
  'kasl.policy.checklist.item.terms-guest-important.summary':
    'Important content must be marked clearly, for example with symbols, color or bold and large letters, and explained so that it can be understood.',
  'kasl.policy.checklist.item.terms-buyer-important': 'Marking what matters to buyers',
  'kasl.policy.checklist.item.terms-buyer-important.article': 'Article 3 (1) and (3)',
  'kasl.policy.checklist.item.terms-buyer-important.summary':
    'Important content must be marked clearly, for example with symbols, color or bold and large letters, and explained so that buyers can understand it.',
  'kasl.policy.checklist.item.terms-no-deemed-consent':
    'Articles that deem members to consent if they do not object',
  'kasl.policy.checklist.item.terms-no-deemed-consent.article': 'Article 12, subparagraph 1',
  'kasl.policy.checklist.item.terms-no-deemed-consent.summary':
    'A clause that treats an act or silence of a member as an expression of intent is void. There are exceptions, for example when the member was told separately and clearly and was given enough time. The draft does not rely on them and asks for consent.',
};
