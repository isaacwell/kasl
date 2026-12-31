import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koReport } from './ko.ts';
import { enReportShell } from './en.shell.ts';

/** Public text of reports */
export const enReport: Dictionary<typeof koReport> = {
  ...enReportShell,
  'kasl.report.error.emailRequired': 'Enter your email.',
  'kasl.report.error.emailFormat':
    'That does not look like an email address. Enter it like name@example.com.',
  'kasl.report.error.rateLimited': 'Too many requests. Try again in a little while.',
  'kasl.report.error.rateLimitedFor': 'Too many requests. Try again in {minutes} minutes.',
  'kasl.report.error.network': 'Could not reach the server. Check your connection and try again.',
  'kasl.report.error.unknown': 'Something went wrong. Try again in a little while.',
  'kasl.report.reason': 'Reason',
  'kasl.report.choose': 'Select',
  'kasl.report.reason.RIGHTS_INFRINGEMENT': 'Rights infringement (defamation, privacy, copyright)',
  'kasl.report.reason.ILLEGAL_FILMING': 'Illegally filmed content',
  'kasl.report.reason.ILLEGAL_CONTENT': 'Other illegal content',
  'kasl.report.reason.SPAM': 'Spam',
  'kasl.report.reason.ABUSE': 'Abuse or harassment',
  'kasl.report.reason.OTHER': 'Other',
  'kasl.report.reasonHelp':
    'Content reported as illegally filmed may be hidden until it is reviewed. For photos that are not sexual (for example, a photo of someone’s face taken without permission), choose “Rights infringement” (portrait rights, privacy).',
  'kasl.report.detail': 'Details',
  'kasl.report.detailHelp':
    'The report is kept as a handling record that administrators read, so do not include personal information such as contact details.',
  'kasl.report.submit': 'Report',
  'kasl.report.cancel': 'Cancel',
  'kasl.report.close': 'Close',
  'kasl.report.leave.report':
    'You have not sent the report yet. If you close this window or go to another page, what you entered is lost.',
  'kasl.report.leave.formal':
    'You have not submitted the formal report and removal request yet. If you close this window or go to another page, you cannot submit it again. Your earlier report stays received.',
  'kasl.report.error.reason': 'Choose a reason.',
  'kasl.report.received':
    'Your report is received. An administrator will review it. We will not send you the result separately.',
  'kasl.report.received.member':
    'Your report is received. An administrator will review it and email the result to your account email.',
  'kasl.report.received.email':
    'Your report is received. An administrator will review it and email the progress and result to the address you entered.',
  'kasl.report.illegalKinds': 'Kind of illegally filmed material (choose all that apply)',
  'kasl.report.illegalKinds.help':
    'Choose all that apply. When the report is received, the post may be hidden until it is reviewed.',
  'kasl.report.illegalKind.NONCONSENSUAL_FILMING':
    'Illegally filmed: a recording of someone’s body that can arouse sexual desire or shame, made against their will, or a copy of it',
  'kasl.report.illegalKind.NONCONSENSUAL_DISTRIBUTION':
    'Illegally filmed: a recording of someone’s body that can arouse sexual desire or shame, spread against the will of the person filmed, even if filming was agreed or done by themselves',
  'kasl.report.illegalKind.SYNTHETIC_MEDIA':
    'Fake media: someone’s face, body or voice edited or synthesized into sexual content against their will',
  'kasl.report.illegalKind.SYNTHETIC_MEDIA_DISTRIBUTION':
    'Fake media: content edited or synthesized into sexual content, spread against the will of the person even if they agreed to its making',
  'kasl.report.illegalKind.CHILD_SEXUAL_EXPLOITATION': 'Child sexual exploitation material',
  'kasl.report.error.illegalKinds': 'Choose at least one kind.',
  'kasl.report.email': 'Email for the result',
  'kasl.report.email.help':
    'If you enter it, we will send the progress and result there. Your report is received even if you leave it empty.',
  'kasl.report.email.consent':
    'I agree to the collection and use of my email (only if you enter one)',
  'kasl.report.email.consentHelp':
    'Item: email. Purpose: notifying the progress and result of the report. Kept for: 5 days after the report is closed. You can report without agreeing, but then we cannot tell you the result.',
  'kasl.report.email.consentRequired':
    'If you enter an email, agree to its collection and use. To decline, leave the email field empty.',
  'kasl.report.received.illegalFilming':
    'Your report is received. An administrator will review it. The post may be hidden until the review is finished.',
  'kasl.report.overseas.lead':
    'To handle your report under the procedure in our Terms of Service and to tell you the result, this site sends the information you enter to the overseas companies below.',
  'kasl.report.overseas.failed':
    'We could not load the notice on whether this site sends the information you enter to companies overseas. You can find this in our Privacy Policy.',
  'kasl.report.overseas.policy': 'View the Privacy Policy (in Korean)',
  'kasl.report.formal.title': 'Formal report and removal request',
  'kasl.report.formal.lead':
    'If you leave your contact details, we register this as a formal report and removal request under the Telecommunications Business Act and email you the result within 14 days. Even without them, an administrator will review your report. You can submit this form only in this window, within 30 minutes of filing the report. If you close the window or go to another page, you cannot submit it again.',
  'kasl.report.formal.name': 'Name (or organization name)',
  'kasl.report.formal.phone': 'Mobile phone number',
  'kasl.report.formal.phone.help': 'For example: 010-1234-5678',
  'kasl.report.formal.email': 'Email',
  'kasl.report.formal.email.help': 'We will send the result to this address.',
  'kasl.report.formal.birthDate': 'Date of birth',
  'kasl.report.formal.birthDate.help': 'You can leave this empty.',
  'kasl.report.formal.location':
    'The address of the reported post is filled in as the location of the material.',
  'kasl.report.formal.consent.title': 'Consent to the collection and use of personal information',
  'kasl.report.formal.consent.itemsLabel': 'Items',
  'kasl.report.formal.consent.items': 'Name, mobile phone number, email, date of birth (if given)',
  'kasl.report.formal.consent.purposeLabel': 'Purpose',
  'kasl.report.formal.consent.purpose':
    'Identifying the reporter, receiving and handling the report of illegally filmed material',
  'kasl.report.formal.consent.retentionLabel': 'Kept for',
  'kasl.report.formal.consent.retention': '3 years from the day the report is closed',
  'kasl.report.formal.consent.review':
    'If it is hard to judge whether the post is illegally filmed material, we may request a review by the Korea Communications Standards Commission, and the information in this form may be passed to the Korea Communications Standards Commission.',
  'kasl.report.formal.consent.noReview':
    'The information in this form is not sent to the Korea Communications Standards Commission. The administrator checks the post and handles the report.',
  'kasl.report.formal.direct':
    'If you are the victim, you can also apply directly to the Korea Communications Standards Commission for a review of digital sex crime material.',
  'kasl.report.formal.direct.link': 'How to apply for a review (in Korean, opens in a new window)',
  'kasl.report.formal.consent.refuse':
    'You can refuse. If you do, this form is not registered, but your earlier report stays received.',
  'kasl.report.formal.consent.agree':
    'I agree to the collection and use of the personal information above',
  'kasl.report.formal.error.name': 'Enter your name.',
  'kasl.report.formal.error.phone': 'Enter a mobile number like 010-1234-5678.',
  'kasl.report.formal.error.consent':
    'To submit the formal report, agree to the collection and use of personal information. If you do not want to, choose [Close without leaving details].',
  'kasl.report.formal.submit': 'Submit the formal report',
  'kasl.report.formal.skip': 'Close without leaving details',
  'kasl.report.formal.received':
    'We received your formal report. We will email you the result by {dueOn}.',
  'kasl.report.illegalFilmingNotice':
    'Posting illegally filmed material, fake sexual media (deepfakes) or child sexual exploitation material leads to immediate removal and blocking, and can be punished by law.',
  // 게시자 본인에게 표시하는 조치 안내(`AuthorMeasureNotice`). 사유와 신고가 있었다는 것은 적지 않는다
  'kasl.report.measure.temporary':
    'The site operator has temporarily hidden this post from other people until {until}. After that, the operator will review it and either show it again or delete it.',
  'kasl.report.measure.hidden': 'This post is hidden and other people cannot see it.',
  'kasl.report.measure.hiddenOn': 'This post was hidden on {on} and other people cannot see it.',
  'kasl.report.measure.removed':
    'The site operator deleted this post. A deleted post cannot be restored.',
  'kasl.report.measure.removedOn':
    'The site operator deleted this post on {on}. A deleted post cannot be restored.',
  'kasl.report.measure.released': 'This post is no longer hidden.',
  'kasl.report.measure.releasedOn': 'This post has no longer been hidden since {on}.',
  // 조치에 대한 게시자의 의견 제출. 신고가 있었다는 것과 사유는 적지 않는다
  'kasl.report.objection.title': 'Submit an opinion about an action',
  'kasl.report.objection.lead':
    'Send the site operator your opinion about the action taken on your post. You can submit one opinion for each action.',
  'kasl.report.objection.noLink':
    'To submit an opinion, open this page with the link in the email about the action. Choose the opinion link in the email from the site operator.',
  'kasl.report.objection.login':
    'You must be signed in as the member who received the email. If you are not signed in, sign in to this site in a new window, then submit your opinion on this page.',
  'kasl.report.objection.body': 'Your opinion',
  'kasl.report.objection.bodyHelp':
    'Explain truthfully why the action should be reviewed again. The site operator will read it. Do not enter resident registration numbers or other ID numbers.',
  'kasl.report.objection.error.body': 'Enter your opinion for the site operator.',
  'kasl.report.objection.submit': 'Submit opinion',
  'kasl.report.objection.done':
    'Your opinion has been submitted. The site operator will review it and email you the result.',
  'kasl.report.objection.leave':
    'You have not submitted your opinion yet. If you leave, what you wrote will be lost.',
  'kasl.report.objection.received':
    'You submitted an opinion about this action. The site operator will review it and email you the result.',
  'kasl.report.objection.answered':
    'The site operator reviewed your opinion and emailed you the result.',
  'kasl.report.copyright.intro':
    'If you believe a post on this website infringes your copyright or other rights, you can ask the agent below to stop its reproduction and transmission (Copyright Act Art. 103(1)).',
  'kasl.report.copyright.agent': 'Agent who receives takedown and resume requests',
  'kasl.report.copyright.agent.name': 'Name and department',
  'kasl.report.copyright.agent.phone': 'Phone',
  'kasl.report.copyright.agent.fax': 'Fax',
  'kasl.report.copyright.agent.faxNone': 'None ({reason})',
  'kasl.report.copyright.agent.email': 'Email',
  'kasl.report.copyright.agent.address': 'Postal address',
  'kasl.report.copyright.agent.preparing': 'The agent information is being prepared.',
  'kasl.report.copyright.takedown.title': 'Requesting a takedown',
  'kasl.report.copyright.takedown':
    'Send the takedown request form (Copyright Act Enforcement Rule Form 40) to the agent with materials showing your rights and your identity (Enforcement Decree Art. 40). We stop it at once and notify you and the poster (Copyright Act Art. 103(2)). The request form is attached to the notice sent to the poster, so the name and contact details on it reach them (Enforcement Decree Art. 41(1)).',
  'kasl.report.copyright.resume.title': 'Requesting resumption',
  'kasl.report.copyright.resume':
    'The poster may ask the agent to resume within {days} days of the notice with the resume request form (Form 43) and materials showing a legitimate right (Copyright Act Art. 103(3), Enforcement Decree Art. 42).',
  'kasl.report.copyright.warning':
    'Anyone who requests a takedown or resumption without a legitimate right must compensate for the resulting damage (Copyright Act Art. 103(6)).',
  'kasl.report.copyright.other.title': 'Other rights violations',
  // 기관 요청으로 가린 회원 글의 자리 문구. 댓글의 `kasl.comment.placeholder.legal.*`와 같은 근거, 게시물 기준
  'kasl.report.placeholder.legal.ELECTION':
    'Hidden at the request of an election commission (Public Official Election Act Art. 82-4(4)). The author may object to that commission within 3 days of the hiding (same Article (6)).',
  'kasl.report.placeholder.legal.CANDIDATE':
    'Hidden at the request of a candidate (Public Official Election Act Art. 82-4(4)).',
  'kasl.report.placeholder.legal.KCC_ORDER':
    'Hidden by order of the Korea Media and Communications Commission (Network Act Art. 44-7).',
  'kasl.report.placeholder.legal.KCSC_CORRECTION':
    'Hidden after a correction request of the Korea Communications Standards Commission. The author may object to the Korea Communications Standards Commission (Regulation on Deliberation of Information and Communications Art. 17).',
  'kasl.report.placeholder.legal.EXPOSED_DATA':
    'Hidden at the request of the Personal Information Protection Commission or the Korea Internet & Security Agency because personal data was exposed (Personal Information Protection Act Art. 34-2).',
  'kasl.report.placeholder.legal.COPYRIGHT_ORDER':
    'Hidden by order of the Minister of Culture, Sports and Tourism (Copyright Act Art. 133-2).',
  'kasl.report.placeholder.legal.COPYRIGHT_RECOMMENDATION':
    'Hidden following a correction recommendation of the Korea Copyright Protection Agency (Copyright Act Art. 133-3).',
  'kasl.report.placeholder.legal.COPYRIGHT_EMERGENCY':
    'Blocked by an emergency order of the Minister of Culture, Sports and Tourism (Copyright Act Art. 133-4). The author may object to the Minister within 5 days of the block (same Article (3)).',
  'kasl.report.placeholder.legal.COPYRIGHT_TAKEDOWN':
    'Reproduction and transmission stopped at the request of a rights holder (Copyright Act Art. 103). The author may ask to resume it as described in "Copyright protection".',
  'kasl.report.copyright.other':
    'For violations other than copyright, such as defamation or invasion of privacy, use "Report this post" on that post. If the post is for members only and you cannot open it, tell the agent above or use the site’s inquiry form. Staff will check it and file the report for you.',
};
