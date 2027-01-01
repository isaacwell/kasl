import type { Dictionary } from '../dictionary.ts';
import type { koSite } from './ko.site.ts';

export const enSite: Dictionary<typeof koSite> = {
  'kasl.privacy.title': 'Privacy Policy',
  'kasl.privacy.titleOf': 'Privacy Policy of {name}',
  'kasl.privacy.versionTitle': 'Privacy Policy (version {version})',
  'kasl.privacy.upcomingTitle': 'Privacy Policy (version {version}, upcoming)',
  'kasl.privacy.versionName': 'version {version}',
  'kasl.privacy.comparisonTitle':
    'Privacy Policy: version {version} compared with version {previous}',
  'kasl.privacy.effective': 'Version {version} · Effective',
  'kasl.privacy.upcoming.notice': 'This policy will change soon.',
  'kasl.privacy.upcoming.major': 'Important parts will change.',
  'kasl.privacy.upcoming.reconsent':
    'People who already gave consent will be asked to consent to the change again.',
  'kasl.privacy.upcoming.link': 'Upcoming version {version} (effective {date})',
  'kasl.privacy.history': 'Previous policies',
  'kasl.privacy.previous.link': 'Previous version {version} ({from} to {to})',
  'kasl.privacy.version.scheduledOn': 'Effective from',
  'kasl.privacy.version.period': 'In effect',
  'kasl.privacy.version.scheduledNotice':
    'This version is not in effect yet. The current policy applies until the effective date.',
  'kasl.privacy.version.archivedNotice': 'This is a previous version and no longer applies.',
  'kasl.privacy.version.currentNotice': 'This is the version currently in effect.',
  'kasl.privacy.children.title': 'Privacy Notice for Children',
  'kasl.privacy.children.effective': 'Version {version} · effective',
  'kasl.privacy.preparing':
    'The privacy policy is being prepared. For questions about how your personal information is handled, please contact this site.',
  'kasl.privacy.children.preparing':
    'The privacy notice for children is being prepared. Please see the privacy policy for now.',
  'kasl.privacy.children.toPolicy': 'See the privacy policy',
  'kasl.privacy.version.toCurrent': 'See the privacy policy currently in effect',
  // Privacy request page (`/privacy-request`)
  'kasl.privacyRequest.title':
    'Request access, correction, deletion or suspension of personal data',
  'kasl.privacyRequest.leave':
    'You have not sent this request yet. If you leave this page, what you entered in the form is lost.',
  'kasl.privacyRequest.description':
    'Ask this site to show, correct or delete your personal data, or to stop processing it.',
  'kasl.privacyRequest.intro.what':
    'You can ask to see the personal data this site holds about you (access), to correct it (correction), to delete it (deletion), or to stop processing it (suspension).',
  'kasl.privacyRequest.intro.deadline':
    'We will tell you the result within {days} days of receiving your request.',
  'kasl.privacyRequest.intro.identity':
    'A staff member will contact you to confirm that you are the person concerned (or their lawful representative). We act on the request after that.',
  'kasl.privacyRequest.intro.other': 'You can also make a request by phone or in writing.',
  'kasl.privacyRequest.intro.noId':
    'Do not enter or send a copy of an ID card or a resident registration number. A staff member will tell you what is needed.',
  'kasl.privacyRequest.policyLink': 'Read the Privacy Policy',
  'kasl.privacyRequest.field.kinds': 'What you are asking for',
  'kasl.privacyRequest.field.kinds.help': 'You can choose more than one.',
  'kasl.privacyRequest.kind.ACCESS': 'See my personal data (access)',
  'kasl.privacyRequest.kind.CORRECTION': 'Correct wrong personal data (correction)',
  'kasl.privacyRequest.kind.DELETION': 'Delete my personal data (deletion)',
  'kasl.privacyRequest.kind.SUSPENSION': 'Stop processing my personal data (suspension)',
  'kasl.privacyRequest.kind.CONSENT_WITHDRAWAL': 'Withdraw my consent',
  'kasl.privacyRequest.kind.OTHER': 'Something else',
  'kasl.privacyRequest.field.relation': 'Who is making the request',
  'kasl.privacyRequest.relation.SELF': 'The person concerned',
  'kasl.privacyRequest.relation.LEGAL_REPRESENTATIVE':
    'Parent or guardian of a child under 14 (legal representative)',
  'kasl.privacyRequest.relation.OTHER_LEGAL_REPRESENTATIVE':
    'Other legal representative (such as an adult guardian)',
  'kasl.privacyRequest.relation.DELEGATE': 'A representative with a power of attorney',
  'kasl.privacyRequest.field.relation.representative':
    'If you are a representative, a staff member will contact you for the documents that show your authority. You do not need to send them now.',
  'kasl.privacyRequest.field.requestDetail': 'Your request',
  'kasl.privacyRequest.field.requestDetail.help':
    'Tell us which information and what you want done with it. Telling us how you used this site (membership, an inquiry, comments) helps us find it quickly. Do not write ID numbers such as a resident registration number.',
  'kasl.privacyRequest.field.requesterName': 'Name',
  'kasl.privacyRequest.field.requesterName.help': 'Used to confirm your identity.',
  'kasl.privacyRequest.field.requesterContact': 'Where to send the result',
  'kasl.privacyRequest.field.requesterContact.help':
    'An email address or phone number. Used to confirm your identity and to tell you the result.',
  'kasl.privacyRequest.privacy.title': 'How we handle what you enter',
  'kasl.privacyRequest.privacy.items': 'Items',
  'kasl.privacyRequest.privacy.itemsValue':
    'Name, contact (email address or phone number), your request',
  'kasl.privacyRequest.privacy.purpose': 'Purpose',
  'kasl.privacyRequest.privacy.purposeValue':
    'Confirming your identity, handling the request, telling you the result',
  'kasl.privacyRequest.privacy.basis': 'Legal basis',
  'kasl.privacyRequest.privacy.basisValue':
    'Handling your request is a legal duty, so we do not ask for separate consent (Personal Information Protection Act, Article 15(1)2 and Articles 35 to 38).',
  'kasl.privacyRequest.privacy.retention': 'Retention',
  'kasl.privacyRequest.privacy.retentionValue':
    'We erase your name and contact after telling you the result. The record of the request and its result is kept for {years} years and then destroyed.',
  'kasl.privacyRequest.error.kinds': 'Choose at least one thing you are asking for.',
  'kasl.privacyRequest.error.relation':
    'Choose whether you are the person concerned or a representative.',
  'kasl.privacyRequest.error.requestDetail':
    'Enter your request. Tell us which information and what you want done with it.',
  'kasl.privacyRequest.error.requesterName':
    'Enter your name. It is used to confirm your identity.',
  'kasl.privacyRequest.error.requesterContact':
    'Enter the email address or phone number where you want the result. Example: name@example.com, 010-1234-5678',
  'kasl.privacyRequest.error.tooLong': 'Keep it within {max} characters. It is {length} now.',
  'kasl.privacyRequest.failed.rateLimited': 'Too many requests in a short time. Try again shortly.',
  'kasl.privacyRequest.failed.rateLimitedFor':
    'Too many requests in a short time. Try again in {minutes} minutes.',
  'kasl.privacyRequest.failed.generic':
    'Could not send. Try again shortly. If it keeps failing, use the phone or written methods in the Privacy Policy.',
  'kasl.privacyRequest.submit': 'Send request',
  'kasl.privacyRequest.submitting': 'Sending…',
  'kasl.privacyRequest.done.title': 'We have received your request',
  'kasl.privacyRequest.done.number': 'Request number',
  'kasl.privacyRequest.done.receivedOn': 'Received on',
  'kasl.privacyRequest.done.dueOn': 'Result due by',
  'kasl.privacyRequest.done.dueOnValue': '{date}',
  'kasl.privacyRequest.done.contact': 'Your contact',
  'kasl.privacyRequest.done.next':
    'A staff member will contact you at this address or number to confirm your identity. If it is wrong, please send the request again.',
  'kasl.privacy.requestLink':
    'Request access, correction, deletion or suspension of your personal data',
  'kasl.publicWrite.failed.rateLimited':
    'There were too many requests. Please try again in a moment. Requests from others on the same internet connection also count.',
  'kasl.publicWrite.failed.rateLimitedFor':
    'There were too many requests. Please try again in about {minutes} min. Requests from others on the same internet connection also count.',
  'kasl.publicWrite.failed.rateLimitedForHours':
    'The daily limit has been reached. Please try again in about {hours} h. Requests from others on the same internet connection also count.',
  'kasl.publicWrite.failed.tooLarge':
    'What you entered is too long. Please shorten it and try again.',
  'kasl.publicWrite.failed.generic':
    'We could not confirm that this went through. Check your internet connection and try again in a moment.',
  'kasl.body.table': 'Table',
};
