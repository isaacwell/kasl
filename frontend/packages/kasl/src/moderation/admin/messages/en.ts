import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koReportsAdmin } from './ko.ts';

export const enReportsAdmin: Dictionary<typeof koReportsAdmin> = {
  'kasl.reports.title': 'Reports',
  'kasl.reports.description':
    'Reports about content written by members and guests. Requests to remove rights-infringing content must be handled without delay.',
  'kasl.reports.retention':
    'Handled report records are destroyed automatically after {years} years. The organization chose this period when the site was set up, and it is stated in the privacy policy.',
  'kasl.reports.retention.illegalFilming':
    'Handled report records are destroyed automatically after {years} years ({illegalYears} years for reports of illegal filming, as required by law). The organization chose this period when the site was set up, and it is stated in the privacy policy.',
  'kasl.reports.retention.more':
    'The period is set in the system settings and cannot be changed on this screen. To change it, ask the site developer and update the privacy policy as well.',
  'kasl.reports.target': '{typeName} no. {id}',
  'kasl.reports.titleHidden.ILLEGAL_FILMING':
    'Title hidden (has been reported as illegal filming: the title itself may cause harm)',
  'kasl.reports.titleHidden.BLOCKED':
    'Title hidden (blocked post: a super administrator can show titles on the "Report handling" tab in Settings > Site settings)',
  'kasl.reports.measure.auto': 'Blocked with no end date',
  'kasl.reports.measure.until': 'Temporarily blocked until {until}',
  'kasl.reports.measure.expired': 'Temporary block ended ({until}): remove it or lift the block',
  'kasl.reports.filter.form': 'Filter reports',
  'kasl.reports.filter.all': 'All statuses',
  'kasl.reports.filter.held': 'Only reports whose content is kept after a deletion request',
  'kasl.reports.filter.overdue': 'Only reports past the result notice deadline',
  'kasl.reports.held.badge': 'Content kept',
  'kasl.reports.field.status': 'Status',
  'kasl.reports.field.target': 'Reported content',
  'kasl.reports.field.reason': 'Reason',
  'kasl.reports.field.detail': 'Details',
  'kasl.reports.field.reporter': 'Reported by',
  'kasl.reports.field.createdAt': 'Received',
  'kasl.reports.field.createdAtKst': 'Received (KST)',
  'kasl.reports.field.handledAt': 'Handled',
  'kasl.reports.field.handledBy': 'Handled by',
  'kasl.reports.field.handleNote': 'Handling note',
  'kasl.reports.status.OPEN': 'Received',
  'kasl.reports.status.BLOCKED': 'Temporarily blocked or blocked',
  'kasl.reports.status.BLOCKED.temporary': 'Temporarily blocked',
  'kasl.reports.status.BLOCKED.illegal': 'Blocked',
  'kasl.reports.status.REMOVED': 'Removed',
  'kasl.reports.status.DISMISSED': 'No action',
  'kasl.reports.status.RESTORED': 'Temporary block or block lifted',
  'kasl.reports.status.RESTORED.temporary': 'Temporary block lifted',
  'kasl.reports.status.RESTORED.illegal': 'Block lifted',
  'kasl.reports.list.caption': 'Reports',
  'kasl.reports.list.summary': '{total} in total, most recent first.',
  'kasl.reports.empty': 'There are no reports.',
  'kasl.reports.emptyFiltered': 'There are no reports with this status.',
  'kasl.reports.emptyHeld': 'There are no reports whose content is kept after a deletion request.',
  'kasl.reports.emptyOverdue': 'There are no reports past the result notice deadline.',
  'kasl.reports.autoBlocked': 'Blocked on receipt',
  'kasl.reports.autoBlocked.body':
    'This report is about illegally filmed material, so the content was hidden as soon as it was received. Review it, then remove it or lift the block.',
  'kasl.reports.autoBlockSkipped.GUEST_LIMIT':
    'Non-member reports of illegally filmed material went over the number of posts hidden on receipt (per person per day, or for the whole site per hour), so this post was not hidden when the report was received.',
  'kasl.reports.autoBlockSkipped.MEMBER_LIMIT':
    'One member’s reports of illegally filmed material went over the number of posts hidden on receipt per day, so this post was not hidden when the report was received.',
  'kasl.reports.autoBlockSkipped.REVIEWED_BEFORE':
    'An administrator has already checked this post and took no action or lifted the block, so it was not hidden when it was reported again as illegally filmed material. The content may have changed since then.',
  'kasl.reports.autoBlockSkipped.TARGET_POLICY':
    'This kind is not hidden automatically when a report is received, so it was not hidden.',
  'kasl.reports.autoBlockSkipped.visible':
    'Other people can see the post now. Check it and act without delay. If checking takes time, hide the post first with “Hide until decided”.',
  'kasl.reports.alertOnReceipt.body':
    'Content of this kind is not hidden automatically when a report is received. Illegally filmed material must be acted on without delay once you become aware of it (Telecommunications Business Act, Article 22-5).',
  'kasl.reports.alertOnReceipt.reason': 'Why it is not hidden automatically: {reason}',
  // 조치에 대한 게시자의 의견과 회신
  'kasl.reports.filter.objection': 'Only reports with an unanswered opinion from the author',
  'kasl.reports.emptyObjection': 'No reports have an unanswered opinion from the author.',
  'kasl.reports.objection.badge': 'Opinion received',
  'kasl.reports.section.objection': 'Opinion from the author',
  'kasl.reports.objection.submittedAt': 'Opinion received at',
  'kasl.reports.objection.body': 'Opinion',
  'kasl.reports.objection.answer': 'Answer',
  'kasl.reports.objection.waiting': 'Not answered yet.',
  'kasl.reports.objection.result': 'Result',
  'kasl.reports.objection.result.KEPT': 'Action kept',
  'kasl.reports.objection.result.RELEASED': 'No longer hidden',
  'kasl.reports.objection.result.REMOVED': 'Deleted',
  'kasl.reports.objection.answeredAt': 'Answered at',
  'kasl.reports.objection.answeredBy': 'Answered by',
  'kasl.reports.objection.guide':
    'After reviewing the opinion, to lift the action, delete the post or set a new temporary period, save it together with your answer in the action below. To keep the current action, send only an answer.',
  'kasl.reports.objection.guide.removed':
    'This post has already been deleted and cannot be restored. Answer the author with the result of your review.',
  'kasl.reports.objection.answer.open': 'Keep the action and answer',
  'kasl.reports.objection.answer.title': 'Answer the author’s opinion',
  'kasl.reports.objection.answer.description':
    'The author is emailed that the current action is kept, together with your answer. You can answer only once.',
  'kasl.reports.objection.answer.description.removed':
    'The author is emailed that the deletion is kept, together with your answer. You can answer only once.',
  'kasl.reports.objection.answer.field': 'Answer to the author',
  'kasl.reports.objection.answer.help':
    'The answer is sent to the author exactly as written. Do not write who reported the post or what the report said.',
  'kasl.reports.objection.answer.required': 'Enter the answer to send to the author.',
  'kasl.reports.objection.answer.submit': 'Send answer',
  'kasl.reports.objection.answered': 'The answer was sent to the author.',
  'kasl.reports.objection.otherReport':
    'This opinion belongs to another report about the same post.',
  'kasl.reports.objection.otherReport.link': 'Open report {id}',
  'kasl.reports.objection.settings.title': 'Opinions from authors about actions',
  'kasl.reports.objection.settings.body':
    'When the author of a post that was hidden, temporarily blocked or deleted is notified by email, this decides where the author is told to send an opinion.',
  'kasl.reports.objection.settings.form.help':
    'The author submits an opinion from the link in the email or on the site, and administrators read and answer it in the report details. One opinion is accepted for each action.',
  'kasl.reports.objection.settings.contact.help':
    'The author is pointed to the site’s contact details. Administrators check and answer inquiries themselves.',
  'kasl.reports.objection.settings.noPage':
    'This site has no page for submitting opinions, so this cannot be chosen. Ask the site’s developer to add it.',
  'kasl.reports.objection.settings.days.help':
    'The law does not set how long opinions must be accepted. On large services with many users, authors can object within 6 months of being notified. The period cannot be longer than the retention period of report records ({months} months). The maximum is {max} days. State the period in the terms of use as well.',
  'kasl.reports.objection.settings.days.basis.article': 'Article 44-12 (4)',
  'kasl.reports.objection.settings.days.basis.summary':
    'When a large information and communications service provider designated by Presidential Decree gives notice of a measure such as deletion, the author and others can object within 6 months of receiving the notice.',
  'kasl.reports.objection.settings.days.error': 'Enter a number of days from 1 to {max}.',
  'kasl.reports.objection.settings.saved': 'Saved the settings for opinions from authors ({time}).',
  'kasl.reports.alertOnReceipt.settings.title': 'Kinds that are not hidden automatically',
  'kasl.reports.alertOnReceipt.settings.body':
    'When a report of illegally filmed material is received for the kinds below, the content is not hidden automatically. The operations contacts are emailed at once, and again every hour until the report is handled. Illegally filmed material must be acted on without delay once you become aware of it (Telecommunications Business Act, Article 22-5). This list was set when the site was built and cannot be changed here.',
  'kasl.reports.alertOnReceipt.settings.noRecipients':
    'No one receives operations emails, so for now the kinds below are also hidden as soon as a report is received.',
  'kasl.reports.reporter.MEMBER': 'Member',
  'kasl.reports.reporter.GUEST': 'Non-member',
  'kasl.reports.notFound.title': 'Report not found',
  'kasl.reports.notFound.body': 'The address is wrong, or the report does not exist.',
  'kasl.reports.detail.title': 'Report detail',
  'kasl.reports.detail.heading': 'Report: {target}',
  'kasl.reports.detail.none': 'No details given',
  'kasl.reports.section.report': 'Report',
  'kasl.reports.section.handled': 'Handling record',
  'kasl.reports.history.title': 'Handling history',
  'kasl.reports.history.summary': 'Shows the time, action, person and reason in the order handled.',
  'kasl.reports.history.action': 'Action',
  'kasl.reports.history.automatic': 'Automatic',
  'kasl.reports.reporter.copyrightClaimant': 'Rights claimant (copyright takedown)',
  'kasl.reports.reporter.electionCandidate': 'Candidate (election-related removal request)',
  'kasl.reports.handle.remove.title': 'Delete post',
  'kasl.reports.handle.remove.body':
    'The reported post is deleted. A deleted post cannot be restored.',
  'kasl.reports.handledBy.unknown': 'Unknown',
  'kasl.reports.legalRequest.body':
    'This record belongs to a post hidden at an authority request (or a copyright takedown request). It cannot be released or deleted here; record the withdrawal or deletion on that request.',
  'kasl.reports.legalRequest.link': 'Open authority request {id}',
  'kasl.reports.blockedByOther.blocked':
    'Another report or authority request also blocks this post. Releasing this report leaves the post hidden until that one is released.',
  'kasl.reports.blockedByOther.restored':
    'This report was released, but another report or authority request still blocks the post, so it stays hidden.',
  'kasl.reports.handle.closed': 'This report is closed. There is nothing more to do.',
  'kasl.reports.handle.closedWhileEditing':
    'Another administrator has finished handling this report. What you were writing is below and cannot be saved. Copy what you need, then press [Reload the latest version] above.',
  'kasl.reports.handle.open': 'Enter the action',
  'kasl.reports.handle.title': 'Action',
  'kasl.reports.handle.action': 'Choose an action',
  'kasl.reports.handle.action.help':
    'Who is told by email differs by action and is written under each action. People without an email address cannot be told. Every action is recorded in the audit log.',
  'kasl.reports.handle.action.help.authorOnly':
    'The person who reported it left no contact details, so they cannot be told by email. Whether the author is told by email differs by action and is written under each action. An author without an email address cannot be told. Every action is recorded in the audit log.',
  'kasl.reports.handle.action.help.registered':
    'An administrator registered this, so no email is sent to anyone who reported or requested it. Whether the author is told by email differs by action and is written under each action. An author without an email address cannot be told. Every action is recorded in the audit log.',
  'kasl.reports.handle.action.more':
    'Choosing delete removes the post even if it is under a legal hold. A hold for a warrant, court order or statutory retention duty kept a separate copy of the post and its files when it was placed, and a super administrator can view that copy on the hold screen. Even after you hide or delete a post, images can remain for up to 1 day in the browsers of people who already saw them, and previews of links already shared and search results can remain for some time. If they must be removed urgently, ask that service, such as KakaoTalk or the search engine, to delete them.',
  'kasl.reports.handle.action.required': 'Choose an action.',
  'kasl.reports.handle.days': 'Temporary block period',
  'kasl.reports.handle.days.help': 'Enter 1 to {max} days.',
  'kasl.reports.handle.days.help.more':
    'It is not lifted automatically when the period ends; an alert asks you to delete the post or lift the block.',
  'kasl.reports.handle.days.invalid': 'Enter the number of days as a number from 1 to {max}.',
  'kasl.reports.handle.note': 'Handling note',
  'kasl.reports.handle.note.help':
    'Enter why you decided so after looking at the post. It is recorded in the audit log and the report record download. Do not enter ID numbers such as a resident registration number. Example: confirmed that the post shows a real name and contact details without consent',
  'kasl.reports.handle.note.required': 'Enter a handling note.',
  'kasl.reports.handle.submit': 'Apply action',
  'kasl.reports.handle.done.TEMPORARY_BLOCK': 'Temporarily blocked. The content is hidden.',
  'kasl.reports.handle.done.BLOCK':
    'The post is hidden. Check it, then decide whether to remove it or lift the block.',
  'kasl.reports.handle.done.REMOVE': 'Removed the content.',
  'kasl.reports.handle.done.DISMISS': 'Closed the report with no action.',
  'kasl.reports.handle.done.RESTORE': 'Lifted. The content is visible again.',
  'kasl.reports.handle.done.RESTORE.blockedByOther':
    'Lifted. The content stays hidden because another report or agency request still blocks it.',
  'kasl.reports.handle.done.RESTORE.stillHidden':
    'Lifted. The content stays hidden from others for a reason other than reports. Check its status in the menu that manages it.',
  'kasl.reports.handle.done.RESTORE.deleted':
    'Lifted the block. Deletion was requested for this content, so it does not become public again.',
  'kasl.reports.action.TEMPORARY_BLOCK': 'Temporary block',
  'kasl.reports.action.TEMPORARY_BLOCK.help':
    'Hides the content. Choose this to set the period (days) in the field that appears below; the content is not shown again automatically when the period ends. Use it when infringement is hard to judge or a dispute is expected.',
  'kasl.reports.action.BLOCK': 'Hide until decided',
  'kasl.reports.action.BLOCK.help':
    'If you cannot decide right away, hide the post first, then check it and decide whether to remove it or make it public again.',
  'kasl.reports.action.REMOVE': 'Remove',
  'kasl.reports.action.REMOVE.help': 'Deletes the post. A deleted post cannot be restored.',
  'kasl.reports.action.REMOVE.help.clear':
    'Deletes the post. A deleted post cannot be restored. Use it when the post is clearly illegal or clearly infringes someone’s rights.',
  'kasl.reports.action.DISMISS': 'No action',
  'kasl.reports.action.DISMISS.help': 'Leaves the content as it is.',
  'kasl.reports.action.RESTORE': 'Lift block',
  'kasl.reports.action.RESTORE.temporary': 'Lift temporary block',
  'kasl.reports.action.RESTORE.help': 'Makes the hidden content visible again.',
  'kasl.reports.action.TEMPORARY_BLOCK.notice':
    'The author and the person who reported it are told by email.',
  'kasl.reports.action.TEMPORARY_BLOCK.notice.authorOnly': 'The author is told by email.',
  'kasl.reports.action.BLOCK.notice':
    'The author is emailed right away, but only told that the post was hidden: not why, and not that it was reported. The person who reported it is emailed when you remove the post or make it public again.',
  'kasl.reports.action.BLOCK.notice.authorOnly':
    'The author is emailed right away, but only told that the post was hidden: not why, and not that it was reported.',
  'kasl.reports.action.REMOVE.notice':
    'The author and the person who reported it are told by email.',
  'kasl.reports.action.REMOVE.notice.authorOnly': 'The author is told by email.',
  'kasl.reports.action.DISMISS.notice':
    'Only the person who reported it is told by email. The author is not told that the post was reported.',
  'kasl.reports.action.DISMISS.notice.authorOnly':
    'The author is not told that the post was reported.',
  'kasl.reports.action.RESTORE.notice':
    'The person who reported it is told by email. The author is emailed that the post is public again only if the author was emailed when it was hidden.',
  'kasl.reports.action.RESTORE.notice.authorOnly':
    'The author is emailed that the post is public again only if the author was emailed when it was hidden.',
  'kasl.reports.action.REVIEW_REQUEST.notice':
    'The person who reported it is told by email that a review was requested. The author is emailed that the post was hidden only if this action hides it now.',
  'kasl.reports.action.REVIEW_REQUEST.notice.authorOnly':
    'The author is emailed that the post was hidden only if this action hides it now.',
  'kasl.reports.action.REVIEW_RESULT.notice':
    'If it applies, the author and the person who reported it are told by email that the post was removed. For any other result, neither of them is emailed.',
  'kasl.reports.action.REVIEW_RESULT.notice.authorOnly':
    'If it applies, the author is told by email that the post was removed. For any other result, the author is not emailed.',
  'kasl.reports.reporter.AGENCY': 'Organization',
  'kasl.reports.reporter.PERSONAL': 'Personal request (registered by an administrator)',
  'kasl.reports.reporter.OPERATOR': 'Site operator (no report or request)',
  'kasl.reports.action.REVIEW_REQUEST': 'Review requested',
  'kasl.reports.action.REVIEW_REQUEST.help':
    'It is hard to judge whether this is illegally filmed material, so a review was requested from the Korea Communications Standards Commission. The block stays during the review.',
  'kasl.reports.action.REVIEW_RESULT': 'Record the review result',
  'kasl.reports.action.REVIEW_RESULT.help':
    'Records the Korea Communications Standards Commission’s reply. If it applies, the post is removed (it cannot be restored).',
  'kasl.reports.handle.done.REVIEW_REQUEST':
    'The review request is recorded. The block stays until the result arrives.',
  'kasl.reports.handle.done.REVIEW_RESULT': 'The review result is recorded.',
  'kasl.reports.handle.done.REVIEW_RESULT.APPLICABLE':
    'The "applies" notice is recorded and the post was removed.',
  'kasl.reports.handle.done.REVIEW_RESULT.NOT_APPLICABLE':
    'The "does not apply" notice is recorded. The block stays; decide whether to restore or remove.',
  'kasl.reports.handle.done.REVIEW_RESULT.NOT_REVIEWED':
    'The notice that no review was done and its reason are recorded. The block stays; decide whether to restore or remove.',
  'kasl.reports.handle.illegalBasis':
    'Illegally filmed material must be deleted or blocked as soon as it is reported. If unsure, keep it blocked and request a review.',
  'kasl.reports.handle.illegalBasis.noReview':
    'Check the post yourself and remove it right away if it is illegally filmed material. A hidden post stays hidden until you decide to remove it or show it again.',
  'kasl.reports.handle.illegalBasis.basis.article': 'Article 22-5 (1)',
  'kasl.reports.handle.illegalBasis.basis.summary':
    'An operator with this duty takes measures such as deletion or blocking without delay when it learns, through a report or request, that illegally filmed material is being distributed.',
  'kasl.reports.investigator.legend': 'Report to investigators',
  'kasl.reports.investigator.help':
    'This organization must report sex offenses against children and youth that it learns of in its work. Child sexual exploitation material must be reported to investigators (such as 112) in addition to being deleted. You can delete only after entering the date and agency.',
  'kasl.reports.investigator.help.basis.article': 'Article 34 (2)',
  'kasl.reports.investigator.help.basis.summary':
    'The heads and staff of institutions listed in the Act (kindergartens, schools, medical institutions, child welfare facilities and others) report a sex offense against a child or youth to investigators immediately when they learn of it in their work.',
  'kasl.reports.investigator.help.more':
    'The report is kept in the report record and the audit log.',
  'kasl.reports.investigator.date': 'Reported to investigators on',
  'kasl.reports.investigator.date.required': 'Enter the report date: today or earlier.',
  'kasl.reports.investigator.agency': 'Investigative agency',
  'kasl.reports.investigator.agency.help':
    'For example: a police station’s women and youth division. No need to enter an officer’s name.',
  'kasl.reports.investigator.agency.required': 'Enter the investigative agency.',
  'kasl.reports.investigator.receipt': 'Receipt number',
  'kasl.reports.investigator.receipt.help':
    'Enter it if you received one. Otherwise leave it empty.',
  'kasl.reports.investigator.recorded': 'Reported to {agency} on {on}',
  'kasl.reports.investigator.recorded.receipt': 'Reported to {agency} on {on} (receipt {receipt})',
  'kasl.reports.handle.illegalGuide':
    'Missing reporter details are not a reason to lift the block. If it is hard to judge, request a review from the Korea Communications Standards Commission and keep the block meanwhile.',
  'kasl.reports.handle.illegalGuide.noReview':
    'Missing reporter details are not a reason to lift the block. If it is hard to judge, do not rush to lift the block; keep the post hidden and check further.',
  'kasl.reports.handle.illegalGuide.pendingNoReview':
    'This site no longer requests reviews, but you can still record the result of the review already requested and finish handling this report. The post stays hidden meanwhile.',
  'kasl.reports.handle.reviewPrepare':
    'To request a review, prepare the address of the post and a screenshot of it. If the screenshot shows names, photos or contact details of people unrelated to the post, remove them before sending. Make the request on the Korea Communications Standards Commission’s website below, where the person making the request must verify their identity (mobile phone or i-PIN). Here you record that you requested it.',
  'kasl.reports.handle.reviewPrepare.withoutReporter':
    'The person who made this report was told that the information in the form is not sent to the Korea Communications Standards Commission. When you request the review, do not send the reporter’s name, contact details or date of birth from the form.',
  'kasl.reports.handle.reviewPrepare.basis.article': 'Article 30-5 (3)',
  'kasl.reports.handle.reviewPrepare.basis.summary':
    'An operator with this duty may ask the Korea Communications Standards Commission for a review when it is hard to judge whether reported information is illegally filmed material.',
  'kasl.reports.handle.reviewPrepare.link':
    'Request a review of digital sex crime material (for obligated operators, in Korean)',
  'kasl.reports.handle.confirm':
    'I checked the post myself and judged that it is not illegally filmed material',
  'kasl.reports.handle.confirm.notice':
    'This post was reported as illegally filmed material. Check it yourself and write the grounds in the note. This judgment is recorded in the audit log.',
  'kasl.reports.handle.confirm.required':
    'Check that you looked at the post yourself and judged it is not illegally filmed material.',
  'kasl.reports.handle.reviewResult.required': 'Choose the review result.',
  'kasl.reports.handle.reviewReason.help':
    'Enter the reason the Korea Communications Standards Commission gave. Do not include names or contact details of the reporter or the author.',
  'kasl.reports.handle.reviewReason.basis.article': 'Article 11 (5)',
  'kasl.reports.handle.reviewReason.basis.summary':
    'If something required for a review is missing and is not supplied after the Korea Communications Standards Commission asks for it, it may give the reason and not carry out the review.',
  'kasl.reports.handle.reviewReason.required':
    'Enter the reason the Korea Communications Standards Commission gave.',
  'kasl.reports.action.REVIEW_REQUEST.mark':
    'Review requested as suspected illegally filmed material',
  'kasl.reports.action.REVIEW_REQUEST.mark.help':
    'It was hard to judge whether the post is illegally filmed material, so you asked the Korea Communications Standards Commission to review it. This report is marked as a report of illegally filmed material, and the post stays hidden during the review.',
  'kasl.reports.mark.check': 'This post is illegally filmed material',
  'kasl.reports.mark.check.help':
    'Check this if you looked at the post yourself and judged it to be illegally filmed material, whatever reason the reporter chose.',
  'kasl.reports.mark.legend': 'Mark as illegally filmed material',
  'kasl.reports.mark.meaning':
    'Illegally filmed material means the five kinds below. Other illegal information, such as abuse or defamation, is not included.',
  'kasl.reports.mark.changes':
    'Once marked, this report is handled as a report of illegally filmed material. It goes into the report record list, the post title is hidden in the report list, and it follows the same steps as reports of illegally filmed material on the same post. The reason the reporter chose stays as it was.',
  'kasl.reports.mark.retention':
    'This site is a preventive measure operator, so the record of this report is kept for at least 3 years from when processing is completed.',
  'kasl.reports.mark.irreversible': 'The mark cannot be undone. Check again before you submit.',
  'kasl.reports.mark.kinds': 'Kind of illegally filmed material',
  'kasl.reports.mark.kinds.required': 'Choose at least one kind of illegally filmed material.',
  'kasl.reports.field.receivedReason': 'Reason given',
  'kasl.reports.field.illegalMark': 'Illegally filmed material',
  'kasl.reports.mark.marked': 'Found to be illegally filmed material during processing',
  'kasl.reports.mark.markedAt': 'Found to be illegally filmed material during processing ({at})',
  'kasl.reports.handle.reviewDate.help':
    "Today's date is filled in. Change it if it was another day. You cannot choose a day after today.",
  'kasl.reports.handle.reviewDate.required': 'Enter today or an earlier date.',
  'kasl.reports.handle.days.limit':
    'A temporary measure cannot last more than {max} days from when it was first applied. It can be extended only until {limit}.',
  'kasl.reports.measure.noExtension':
    'The temporary measure has ended. It cannot be extended beyond 30 days, so remove the post or lift the block, and write the grounds in the note.',
  'kasl.reports.review.pending': 'Under review',
  'kasl.reports.review.waiting': 'Waiting for the reply',
  'kasl.reports.review.requestedOn': 'Review requested on',
  'kasl.reports.review.repliedOn': 'Reply received on',
  'kasl.reports.review.result': 'Review result',
  'kasl.reports.review.result.APPLICABLE': 'Applies',
  'kasl.reports.review.result.APPLICABLE.help':
    'Notice that it is illegally filmed material. The post is removed right away.',
  'kasl.reports.review.result.NOT_APPLICABLE': 'Does not apply',
  'kasl.reports.review.result.NOT_APPLICABLE.help':
    'Notice that it does not apply. The block stays; decide separately whether to restore or remove.',
  'kasl.reports.review.result.NOT_REVIEWED': 'Not reviewed',
  'kasl.reports.review.result.NOT_REVIEWED.help':
    'The Korea Communications Standards Commission did not review it and told you why. The block stays; decide separately whether to restore or remove.',
  'kasl.reports.review.reason': 'Reason it was not reviewed',
  'kasl.reports.section.review': 'Review',
  'kasl.reports.section.sameImages': 'Other posts using the same image',
  'kasl.reports.sameImages.count': {
    one: 'The same image as in the reported post is used in {count} other place.',
    other: 'The same image as in the reported post is used in {count} other places.',
  },
  'kasl.reports.sameImages.separateCopies':
    'Images copied from another post are separate copies, so removing this report leaves the images in the posts above as they are. If they have the same problem, open each post and handle it separately.',
  'kasl.reports.sameImages.quarantinedTogether':
    'This is a report of illegal filming, so removing it also quarantines the same image in the posts above and it is no longer shown. The quarantine is kept in the audit log.',
  'kasl.reports.sameImages.loadFailed': 'Could not load the posts using the same image.',
  'kasl.reports.field.authorNotice': 'Notices to the author',
  'kasl.reports.authorNotice.hide.SENT': 'The author was emailed that the content was hidden.',
  'kasl.reports.authorNotice.hide.NO_ADDRESS':
    'The author has no email address, so they could not be told that the content was hidden.',
  'kasl.reports.authorNotice.hide.NOT_SENT':
    'The author was not told that the content was hidden. It was already hidden, or “Do not notify” was chosen when the agency request was registered.',
  'kasl.reports.authorNotice.release.SENT':
    'The author was emailed that the restriction was lifted.',
  'kasl.reports.authorNotice.release.NO_ADDRESS':
    'The author has no email address, so they could not be told that the restriction was lifted.',
  'kasl.reports.authorNotice.release.NOT_SENT':
    'The author was not told that the restriction was lifted. They were never told that the content was hidden, “Do not notify” was chosen, or the content did not become public again.',
  'kasl.reports.section.formal': 'Formal report and removal request',
  'kasl.reports.section.notice': 'Result notice',
  'kasl.reports.section.deletion': 'Deletion request',
  'kasl.reports.deletion.notice.AUTHOR':
    'The author asked to delete this content. It already appears deleted on the public site and to the author; the content is kept only on this screen so that you can review it. When you finish handling the report (remove, restore or dismiss), the content is erased and cannot be brought back. Lifting the temporary block or the block does not make it public again, and the author is not told.',
  'kasl.reports.deletion.notice.OWNER_PURGED':
    'The post this comment belonged to was permanently deleted. The comment is gone from the public site; the content is kept only on this screen so that you can review it. When you finish handling the report (remove, restore or dismiss), the content is erased and cannot be brought back. Lifting the temporary block or the block does not make it public again, and the author is not told.',
  'kasl.reports.deletion.notice.CONTENT_PURGE':
    'Someone tried to delete this content permanently from the trash. It already appears deleted on the public site; the content is kept only on this screen so that you can review it. When you finish handling the report (remove, restore or dismiss), the content is erased and cannot be brought back. Lifting the temporary block or the block does not make it public again, and the author is not told.',
  'kasl.reports.deletion.finished': 'The report is closed and the kept content was erased.',
  'kasl.reports.deletion.requestedAt': 'Deletion requested at',
  'kasl.reports.deletion.author': 'Author',
  'kasl.reports.deletion.author.none': '(No name: withdrawn member, etc.)',
  'kasl.reports.deletion.title': 'Title',
  'kasl.reports.deletion.body': 'Content',
  'kasl.reports.deletion.files': 'Attachments',
  'kasl.reports.deletion.file': 'Attachment {number}',
  'kasl.reports.deletion.context.title': 'Title of the original post',
  'kasl.reports.deletion.context.body': 'Content of the original post',
  'kasl.reports.deletion.unavailable':
    'Could not load the content. It may already have been erased.',
  'kasl.reports.field.location': 'Location',
  'kasl.reports.location.hidden':
    'This post was removed or hidden, so it cannot be opened on the public site.',
  'kasl.reports.location.open': 'Open on the public site',
  'kasl.reports.location.openOther': 'Open on the public site ({host})',
  'kasl.reports.section.preview': 'Content of the reported post',
  'kasl.reports.preview.about':
    'The text is shown as plain text to help you decide. Images and attachments are not opened; only their names are shown, and they open in a new window when selected.',
  'kasl.reports.preview.folded.ILLEGAL_FILMING':
    'The content is folded because this is an illegal filming report. The content itself may cause harm, so open it only when you need it to decide. Opening it records who opened it and when.',
  'kasl.reports.preview.folded.BLOCKED':
    'The content is folded because the post is blocked (site settings hide the titles of blocked posts). Opening it records who opened it and when.',
  'kasl.reports.preview.open': 'Show content',
  'kasl.reports.preview.body': 'Text',
  'kasl.reports.preview.body.empty': '(No text)',
  'kasl.reports.preview.links': 'Images and attachments',
  'kasl.reports.preview.link.IMAGE': 'Image: {name}',
  'kasl.reports.preview.link.ATTACHMENT': 'Attachment: {name}',
  'kasl.reports.preview.link.unnamed': 'Unnamed',
  'kasl.reports.preview.unavailable':
    'Could not load the content. The post may have been erased or hidden in the meantime.',
  'kasl.reports.field.illegalKinds': 'Reasons for the request',
  'kasl.reports.field.contact': 'Reporter contact',
  'kasl.reports.contact.formal': 'Formal report form (you can view it below)',
  'kasl.reports.contact.email': 'Email for the result (sent automatically)',
  'kasl.reports.contact.none': 'None',
  'kasl.reports.formal.badge': 'Formal report',
  'kasl.reports.formal.description':
    'Name and contact details left by the reporter. Viewing requires re-authentication and is recorded in the audit log. They are destroyed 3 years after the report is closed.',
  'kasl.reports.formal.show': 'View the formal report',
  'kasl.reports.formal.purged': 'The reporter details were destroyed after the retention period.',
  'kasl.reports.formal.name': 'Name (organization)',
  'kasl.reports.formal.birthDate': 'Date of birth',
  'kasl.reports.formal.phone': 'Mobile phone number',
  'kasl.reports.formal.email': 'Email',
  'kasl.reports.formal.consent': 'Consent to collection and use',
  'kasl.reports.formal.consent.value': 'Agreed on {at} (text version {version})',
  'kasl.reports.notice.dueOn': 'Result due by',
  'kasl.reports.notice.extendedUntil': 'Extended completion date',
  'kasl.reports.notice.notifiedAt': 'Result sent at',
  'kasl.reports.notice.notYet': 'Not sent yet',
  'kasl.reports.notice.overdue.legal': {
    one: 'Past the legal deadline for the result notice: {count} day late (deadline {due})',
    other: 'Past the legal deadline for the result notice: {count} days late (deadline {due})',
  },
  'kasl.reports.notice.overdue': {
    one: 'Past the result notice deadline: {count} day late (deadline {due})',
    other: 'Past the result notice deadline: {count} days late (deadline {due})',
  },
  'kasl.reports.notice.extend.title': 'Extend the result notice deadline',
  'kasl.reports.notice.extend.help':
    'When you finish handling, the result is sent to the reporter automatically. If you cannot finish in time, extend the deadline; the reason and the expected date are then emailed to the reporter.',
  'kasl.reports.notice.extend.repeated':
    'You have already extended once. The notice allows one extension, and preventive measure operators must not extend again. This site did not answer that it is a preventive measure operator in the legal profile, so you can extend again, but another extension is recorded in the audit log.',
  'kasl.reports.notice.extend.limited':
    'The deadline was already extended once and cannot be extended again. When you finish handling, the result is sent to the reporter automatically. Review alerts and operations alert emails tell you when the extended date is near or has passed.',
  'kasl.reports.notice.extend.limited.basis.article': 'Article 5 (3)',
  'kasl.reports.notice.extend.limited.basis.summary':
    'A preventive measure operator tells the reporter the result within 14 days of the report. If that is not possible, it may extend the period once and must tell the reporter the reason and the expected date without delay.',
  'kasl.reports.notice.until': 'New expected completion date',
  'kasl.reports.notice.until.invalid': 'Choose a day later than the current deadline.',
  'kasl.reports.notice.reason': 'Reason for the extension',
  'kasl.reports.notice.reason.help':
    'Enter why handling is delayed, in words the reporter can understand. The reason is emailed to the reporter as is, so do not include personal information of the reporter or the author. Example: we need more time to check the reported post',
  'kasl.reports.notice.reason.required': 'Enter the reason for the extension.',
  'kasl.reports.notice.extend': 'Extend and notify',
  'kasl.reports.notice.extended': 'The deadline was extended and the reporter was notified.',
  'kasl.reports.export.description':
    'Downloads the reports of illegally filmed material and their results as CSV. Formal reports, simple reports, organization requests, personal requests and reports found to be illegally filmed material during processing are marked, and formal reports include the reporter details.',
  'kasl.reports.export.period.help':
    'Choose by the day the report was received. The fields start with the 1st of this month to today. You can download up to one year at a time; download longer periods in parts.',
  'kasl.reports.export.download': 'Download report records',
  'kasl.reports.export.reason':
    'The file can contain reporters’ personal information. Enter the reason for downloading. The reason and the included reports are recorded in the audit log.',
  'kasl.reports.agency.title': 'Register a request or act directly',
  'kasl.reports.agency.wholeType.title': 'Confirm hiding everything',
  'kasl.reports.agency.wholeType.body':
    'Hiding this kind takes the whole selected {type} away from visitors. Do you want to continue?',
  'kasl.reports.agency.description':
    'Registers a removal request that an organization or a person sent by inquiry, email or phone as a report, or applies a measure the site operator decided on without a report or request. Requests that public authorities send under a law and copyright takedown requests are registered in the Authority requests menu instead.',
  'kasl.reports.agency.kind': 'Kind',
  'kasl.reports.agency.kind.AGENCY': 'Organization request',
  'kasl.reports.agency.kind.PERSONAL': 'Personal request (a victim, for example)',
  'kasl.reports.agency.kind.OPERATOR': 'Direct measure (no report or request)',
  'kasl.reports.agency.personalNotice':
    'Use this for posts the person cannot report themselves, such as members-only posts and their comments. There is no record of consent from the person here, so do not enter the name or contact details of the person. Keep the contact details needed for a reply where the request came in (the inquiry, the email) and answer there.',
  'kasl.reports.agency.targetType': 'Kind of post',
  'kasl.reports.agency.targetType.choose': 'Select',
  'kasl.reports.agency.targetType.required': 'Choose the kind of post.',
  'kasl.reports.agency.targetId': 'Post',
  'kasl.reports.agency.targetId.help':
    'Find the post of the chosen kind and choose it: posts by title or author name, comments by their text or author nickname.',
  'kasl.reports.agency.targetId.help.more':
    'Members-only posts and their comments can be found and registered too. Digits alone also match the post number.',
  'kasl.reports.agency.targetId.required': 'Find and choose the post.',
  'kasl.reports.agency.name': 'Requesting organization',
  'kasl.reports.agency.name.help':
    'Enter only the organization name. This record is also included in the report record download, so do not enter personal details of the staff member.',
  'kasl.reports.agency.name.required': 'Enter the name of the requesting organization.',
  'kasl.reports.agency.channel': 'How the request came in',
  'kasl.reports.agency.channel.required': 'Choose how the request came in.',
  'kasl.reports.agency.channel.EMAIL': 'Email',
  'kasl.reports.agency.channel.DOCUMENT': 'Official letter (including mail and fax)',
  'kasl.reports.agency.channel.PHONE': 'Phone',
  'kasl.reports.agency.channel.OTHER': 'Other',
  'kasl.reports.agency.channel.INQUIRY': 'Inquiry form',
  'kasl.reports.agency.channel.POST': 'Mail',
  'kasl.reports.agency.kinds.required': 'Choose at least one reason.',
  'kasl.reports.agency.reason': 'Reason',
  'kasl.reports.agency.reason.required': 'Choose a reason.',
  'kasl.reports.agency.detail': 'Request details',
  'kasl.reports.agency.detail.help':
    'Enter what is requested and the document number. It is also included in the report record download, so do not enter the name or contact details of the person in charge, or ID numbers such as a resident registration number. Example: request to delete the post, letter no. ○○',
  'kasl.reports.agency.detail.help.PERSONAL':
    'Enter what is requested and the inquiry number. This record is also included in the report record download, so do not enter the name or contact details of the person, or ID numbers such as a resident registration number. Example: request to delete the post, inquiry no. ○○',
  'kasl.reports.agency.blockNotice':
    'When you register, the post is hidden right away and it is recorded in the audit log.',
  'kasl.reports.agency.openNotice':
    'Registering does not hide the post. After registering, check the post on the report page and handle it with a temporary measure, deletion or another action.',
  'kasl.reports.agency.openNotice.RIGHTS_INFRINGEMENT':
    'Act on a rights infringement request without delay, and tell the person who made the request the result yourself through the channel it came in. When you handle it, you record the date and channel.',
  'kasl.reports.agency.submit': 'Register and block',
  'kasl.reports.agency.submit.OPEN': 'Register',
  'kasl.reports.agency.submit.OPERATOR': 'Apply the measure',
  'kasl.reports.agency.done': 'The organization request is registered and the post is hidden.',
  'kasl.reports.agency.done.PERSONAL': 'The personal request is registered and the post is hidden.',
  'kasl.reports.agency.done.OPEN':
    'The personal request was registered. Check the post and handle it.',
  'kasl.reports.agency.done.OPERATOR': 'The direct measure was applied.',
  'kasl.reports.operator.terms':
    'No terms of service are in force. The content and procedure of temporary measures must be stated in the terms of service in advance. Put the terms of service in force first. If it is urgent, you can act first.',
  'kasl.reports.operator.terms.basis.article': 'Articles 44-2(5) and 44-3(2)',
  'kasl.reports.operator.terms.basis.summary':
    'A provider must state the content and procedure of necessary measures in its terms in advance, and the rule also applies to temporary measures taken at its own discretion.',
  'kasl.reports.operator.rights':
    'Even without a report or request, you can apply a temporary measure of up to {max} days when you find that a post infringes the rights of others.',
  'kasl.reports.operator.rights.basis.article': 'Article 44-3',
  'kasl.reports.operator.rights.basis.summary':
    'A provider may take a temporary measure at its own discretion when it finds that information infringing the rights of others, such as privacy or reputation, circulates on the network it operates.',
  'kasl.reports.operator.other':
    'A measure for this reason is based on the terms of service. Check that the terms of service have a clause on restricting posts.',
  'kasl.reports.operator.action.TEMPORARY_BLOCK.help':
    'Hides the post from others for the period you set. The author is emailed the measure, the kind of reason and the end date. It is not lifted automatically, so delete the post or lift the measure after that date.',
  'kasl.reports.operator.action.REMOVE.help':
    'A deleted post cannot be restored. The author is emailed the deletion and the kind of reason.',
  'kasl.reports.operator.action.BLOCK.help':
    'Hides the post from others until you decide. The author is emailed only that the post was hidden, not the reason.',
  'kasl.reports.operator.action.REMOVE.illegal.help':
    'A deleted post cannot be restored. The same images used in other posts are also quarantined. The author is emailed only that the post was deleted, not the reason.',
  'kasl.reports.operator.days.legal':
    'Enter 1 to {max} days. {max} days is the legal limit for a temporary measure on a rights infringement.',
  'kasl.reports.operator.days.policy':
    'Enter 1 to {max} days. For this reason, {max} days is not a legal limit but the same operating standard used for handling reports.',
  'kasl.reports.operator.note': 'Reason for the decision',
  'kasl.reports.operator.note.help':
    'It stays only in the handling record and the audit log and is not sent to the author. Do not enter personal information of other people.',
  'kasl.reports.operator.remove.body':
    'The chosen post is deleted. A deleted post cannot be restored.',
  'kasl.reports.applicant.legend': 'Telling the requester the result',
  'kasl.reports.applicant.help':
    'No email is sent because the contact details of the person who made the request are not stored. Tell that person the result yourself through the channel the request came in, and record it.',
  'kasl.reports.applicant.basis.article': 'Article 44-2(2)',
  'kasl.reports.applicant.basis.summary':
    'A provider asked to remove information that infringes rights must take necessary measures such as deletion or a temporary measure without delay and immediately notify the applicant and the publisher.',
  'kasl.reports.applicant.told': 'Did you tell the person who made the request the result?',
  'kasl.reports.applicant.told.required':
    'Choose whether you told the person who made the request the result.',
  'kasl.reports.applicant.told.YES': 'Yes',
  'kasl.reports.applicant.told.NO': 'There is no way to tell them',
  'kasl.reports.applicant.date': 'Date told',
  'kasl.reports.applicant.date.required':
    'Enter a date between the day the request was registered and today.',
  'kasl.reports.applicant.channel': 'How you told them',
  'kasl.reports.applicant.channel.required': 'Choose how you told them the result.',
  'kasl.reports.applicant.reason': 'Why you could not tell them',
  'kasl.reports.applicant.reason.help':
    'Do not enter the name or contact details of the person. Example: the call came from a withheld number',
  'kasl.reports.applicant.reason.required': 'Enter why you could not tell them.',
  'kasl.reports.applicant.notified': 'Told on {on} ({channel})',
  'kasl.reports.applicant.skipped': 'Not told: {reason}',
  'kasl.reports.legal.childProtection':
    'This organization must report sex offenses against children and youth that it learns of in its work. Report to investigative agencies (e.g. 112) in addition to deleting.',
  'kasl.reports.legal.childProtection.subject': 'Duty to report to investigators',
  'kasl.reports.legal.childProtection.basis.article': 'Article 34 (2)',
  'kasl.reports.legal.childProtection.basis.summary':
    'The heads and staff of institutions listed in the Act (kindergartens, schools, medical institutions, child welfare facilities and others) report a sex offense against a child or youth to investigators immediately when they learn of it in their work.',
  'kasl.reports.legal.temporaryMeasure.duty':
    'Temporary measures are a legal duty for this organization.',
  'kasl.reports.legal.temporaryMeasure': 'Temporary measure',
  'kasl.reports.legal.temporaryMeasure.duty.basis.article': 'Article 44-2 (2)',
  'kasl.reports.legal.temporaryMeasure.duty.basis.summary':
    'An information and communications service provider that receives a deletion request from a person whose rights, such as privacy or reputation, are infringed must take the necessary measures, such as deletion or a temporary measure, without delay and tell the requester and the poster.',
  'kasl.reports.legal.temporaryMeasure.voluntary':
    'Temporary measures may not be a legal duty for this organization, but the same procedure is followed to prevent harm.',
  'kasl.reports.legal.temporaryMeasure.voluntary.basis.article': 'Article 44-2 (2)',
  'kasl.reports.legal.temporaryMeasure.voluntary.basis.summary':
    'An information and communications service provider that receives a deletion request from a person whose rights, such as privacy or reputation, are infringed must take the necessary measures, such as deletion or a temporary measure, without delay and tell the requester and the poster.',
  'kasl.reports.menuHint':
    'Handle reports on posts and comments by members, such as requests to remove infringing content.',
};
