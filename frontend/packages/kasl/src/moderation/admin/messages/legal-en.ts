import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koLegalRequests } from './legal-ko.ts';

export const enLegalRequests: Dictionary<typeof koLegalRequests> = {
  'kasl.legalRequests.title': 'Authority requests',
  'kasl.legalRequests.menuHint':
    'Handle legal requests from authorities to act on posts, and copyright takedown requests. Used only when a request arrives.',
  'kasl.legalRequests.description':
    'Requests based on law to act on posts (election commissions, the Korea Media and Communications Commission, the Minister of Culture, Sports and Tourism and others) and copyright takedown requests. The date next to the status is the deadline for that stage. Open a request to see both the statutory deadline (moved to the next day when the last day is a Saturday or holiday) and the recommended date.',
  'kasl.legalRequests.retention':
    'Contacts and documents of closed requests are destroyed automatically after {months} months, and the handling history after {years} years. The organization chose these periods when the site was set up, and they are stated in the privacy policy.',
  'kasl.legalRequests.retention.recordsOnly':
    'The handling history of closed requests is destroyed automatically after {years} years. The organization chose this period when the site was set up, and it is stated in the privacy policy.',
  'kasl.legalRequests.retention.more':
    'The periods are set in the system settings and cannot be changed on this screen. To change them, ask the site developer and update the privacy policy as well. A request under dispute or in litigation can be kept past the period from its own screen. The periods were chosen with the following in mind.',
  'kasl.legalRequests.filter.form': 'Authority request filter',
  'kasl.legalRequests.filter.all': 'All requests',
  'kasl.legalRequests.list.caption': 'Authority requests',
  'kasl.legalRequests.list.summary': '{total} in total',
  'kasl.legalRequests.empty': 'There are no requests.',
  'kasl.legalRequests.notFound': 'Request not found',
  'kasl.legalRequests.detail.title': 'Authority request',
  'kasl.legalRequests.detail.summary': 'Request',
  'kasl.legalRequests.detail.deadlines': 'Deadlines',
  'kasl.legalRequests.detail.targets': 'Posts',
  'kasl.legalRequests.detail.events': 'History',
  'kasl.legalRequests.detail.contacts':
    'Contacts of the claimant and the person requesting resumption',
  'kasl.legalRequests.detail.candidate': 'Name of the candidate who made the request',
  'kasl.legalRequests.detail.authorInfo': 'Information about the poster',
  'kasl.legalRequests.status.OPEN': 'In progress',
  'kasl.legalRequests.status.CLOSED': 'Closed',
  'kasl.legalRequests.stage.WAITING_OBJECTION': 'Objection period (hidden)',
  'kasl.legalRequests.stage.OBJECTED': 'Waiting for the objection result',
  'kasl.legalRequests.stage.RESTRICTED': 'Hidden until withdrawn',
  'kasl.legalRequests.stage.NOTICE_PENDING': 'Takedown notice not yet confirmed',
  'kasl.legalRequests.stage.RESUME_WINDOW': 'Resumption request period',
  'kasl.legalRequests.stage.RESUME_DECISION': 'Deciding on resumption',
  'kasl.legalRequests.stage.RESUME_SCHEDULED': 'Resumption scheduled',
  'kasl.legalRequests.stage.SUIT': 'Lawsuit filed (not resumed)',
  'kasl.legalRequests.stage.AWAITING_DISPOSITION': 'Choose to delete or keep',
  'kasl.legalRequests.stage.KEPT': 'Kept during a dispute',
  'kasl.legalRequests.stage.SUSPENSION_PENDING': 'Account suspension not yet notified',
  'kasl.legalRequests.stageOn': '({date})',
  'kasl.legalRequests.stageOn.NOTICE_PENDING': '(recommended by {date})',
  'kasl.legalRequests.stageOn.RESUME_WINDOW': '(resumption requests until {date})',
  'kasl.legalRequests.stageOn.RESUME_DECISION': '(recommended by {date})',
  'kasl.legalRequests.stageOn.RESUME_SCHEDULED': '(resumes on {date})',
  'kasl.legalRequests.stageOn.WAITING_OBJECTION': '(objections until {date})',
  'kasl.legalRequests.stageOn.KEPT': '(review on {date})',
  'kasl.legalRequests.claimant': 'Rights claimant',
  'kasl.legalRequests.candidate': 'Candidate',
  'kasl.legalRequests.claimant.help':
    'Enter the details as written on the takedown request (Copyright Act Enforcement Rule, Form 40). Contacts are stored encrypted and every view is recorded in the audit log.',
  'kasl.legalRequests.none': 'None',
  'kasl.legalRequests.yes': 'Yes',
  'kasl.legalRequests.no': 'No',
  'kasl.legalRequests.field.basis': 'Legal basis',
  'kasl.legalRequests.field.measure': 'Requested measure',
  'kasl.legalRequests.field.requester': 'Requested by',
  'kasl.legalRequests.field.requester.help':
    'Enter the name of the requester as written on the request or order. Choosing a legal basis fills in its requester or shows an example.',
  'kasl.legalRequests.field.requester.more':
    'The law names the requester for each basis. Election commission requests come from election commissions at each level, not from eup, myeon or dong commissions (Public Official Election Act, Article 82-4 (4)). Requests to delete or block exposed personal information come from the Personal Information Protection Commission or the Korea Internet & Security Agency (Personal Information Protection Act, Article 34-2 (2); Enforcement Decree, Article 40-2). Copyright orders, emergency blocking orders and orders to provide information come from the Minister of Culture, Sports and Tourism (Copyright Act, Articles 133-2, 133-4 and 103-3 (2)); correction recommendations from the Korea Copyright Protection Agency (Article 133-3); network orders from the Korea Media and Communications Commission (Information and Communications Network Act, Article 44-7 (3) and (4)); and correction requests from the Korea Communications Standards Commission (Act on the Establishment and Operation of the Korea Media and Communications Commission, Article 22 item 4).',
  'kasl.legalRequests.requester.ELECTION': '',
  'kasl.legalRequests.requester.ELECTION.help':
    'Enter the name of the election commission that made the request (for example, the ○○ City Election Commission). Eup, myeon and dong commissions do not make these requests.',
  'kasl.legalRequests.requester.CANDIDATE': '',
  'kasl.legalRequests.requester.CANDIDATE.help':
    'Enter the name of the candidate (including a prospective candidate) who made the request (for example, Hong Gil-dong, mayoral candidate for ○○). Do not enter an address or phone number. The name is stored encrypted and every view is recorded in the audit log.',
  'kasl.legalRequests.requester.KCC_ORDER': 'Korea Media and Communications Commission',
  'kasl.legalRequests.requester.KCC_ORDER.help':
    'These orders are issued by the Korea Media and Communications Commission. Change it if the order says otherwise.',
  'kasl.legalRequests.requester.KCSC_CORRECTION': 'Korea Communications Standards Commission',
  'kasl.legalRequests.requester.KCSC_CORRECTION.help':
    'Correction requests are made by the Korea Communications Standards Commission. Change it if the request says otherwise.',
  'kasl.legalRequests.requester.EXPOSED_DATA': '',
  'kasl.legalRequests.requester.EXPOSED_DATA.help':
    'Enter the body named on the request (the Personal Information Protection Commission or the Korea Internet & Security Agency).',
  'kasl.legalRequests.requester.COPYRIGHT_ORDER': 'Minister of Culture, Sports and Tourism',
  'kasl.legalRequests.requester.COPYRIGHT_ORDER.help':
    'These orders are issued by the Minister of Culture, Sports and Tourism. Change it if the order says otherwise.',
  'kasl.legalRequests.requester.COPYRIGHT_RECOMMENDATION': 'Korea Copyright Protection Agency',
  'kasl.legalRequests.requester.COPYRIGHT_RECOMMENDATION.help':
    'Correction recommendations are made by the Korea Copyright Protection Agency. Change it if the recommendation says otherwise.',
  'kasl.legalRequests.requester.COPYRIGHT_EMERGENCY': 'Minister of Culture, Sports and Tourism',
  'kasl.legalRequests.requester.COPYRIGHT_EMERGENCY.help':
    'Emergency blocking orders are issued by the Minister of Culture, Sports and Tourism. Change it if the order says otherwise.',
  'kasl.legalRequests.requester.COPYRIGHT_INFO_ORDER': 'Minister of Culture, Sports and Tourism',
  'kasl.legalRequests.requester.COPYRIGHT_INFO_ORDER.help':
    'Orders to provide information are issued by the Minister of Culture, Sports and Tourism. Change it if the order says otherwise.',
  'kasl.legalRequests.field.receivedOn': 'Received on',
  'kasl.legalRequests.field.dueOn': 'Deadline on the request',
  'kasl.legalRequests.field.dueOn.help':
    'Enter the date written on the request or order. Leave empty if none.',
  'kasl.legalRequests.field.dueOn.help.required': 'Enter the date written on the request or order.',
  'kasl.legalRequests.field.documentNo': 'Document number',
  'kasl.legalRequests.field.detail': 'Notes on the request',
  'kasl.legalRequests.field.detail.help':
    'Enter what you may need to check later from the request. It is not sent by email. Do not enter ID numbers such as a resident registration number. Example: the sentence to be deleted and the reason for the request',
  'kasl.legalRequests.field.detail.suspension': 'Contents of the order or recommendation',
  'kasl.legalRequests.field.detail.suspension.help':
    'Copy the reason and period of suspension from the order or recommendation. It goes as is into the suspension notice emailed to the member. Do not enter ID numbers such as a resident registration number. Example: transmitted again on (date) after 3 warnings, suspended for 14 days',
  'kasl.legalRequests.field.work': 'Work (title)',
  'kasl.legalRequests.field.work.help':
    'Enter the title and type of the work as written in the request. It goes as is into the notice emails to the claimant and the author. Example: photo "Spring in ○○"',
  'kasl.legalRequests.field.targets': 'Target posts',
  'kasl.legalRequests.field.targets.help':
    'Find posts of the chosen kind and choose them: posts by title or author name, comments by their text or author nickname. You can choose several.',
  'kasl.legalRequests.field.comply': 'Comply',
  'kasl.legalRequests.field.comply.help':
    'The site is not required to follow this request. The person in charge decides and records why.',
  'kasl.legalRequests.field.complyReason': 'Reason for complying or not',
  'kasl.legalRequests.field.complyReason.help':
    'Enter the grounds for your decision after checking the post. It is not sent to the requester automatically. Do not enter ID numbers such as a resident registration number. Example: checked the post named in the request, but there is no clear ground to see it as unlawful',
  'kasl.legalRequests.field.opinion': 'Opportunity to submit an opinion',
  'kasl.legalRequests.field.opinion.help':
    'Check the request to see whether the site was given a chance to submit an opinion before the order.',
  'kasl.legalRequests.field.notifyAuthor': 'Notify the poster',
  'kasl.legalRequests.field.notifyReason': 'Reason for this choice',
  'kasl.legalRequests.field.notifyReason.help':
    'Enter why you chose to notify or not to notify the author. It is not sent to the author. Do not enter ID numbers such as a resident registration number. Example: asked not to notify because of an ongoing investigation',
  'kasl.legalRequests.field.createdBy': 'Registered by',
  'kasl.legalRequests.field.status': 'Status',
  'kasl.legalRequests.field.action': 'Action',
  'kasl.legalRequests.field.on': 'Date',
  'kasl.legalRequests.field.channel': 'Method',
  'kasl.legalRequests.field.channel.help': 'For example phone, post, email or a board notice',
  'kasl.legalRequests.field.court': 'Court',
  'kasl.legalRequests.field.caseNo': 'Case number',
  'kasl.legalRequests.field.note': 'Note',
  'kasl.legalRequests.field.note.help':
    'Enter facts you may need to check later. It is kept in the handling record. Do not enter ID numbers such as a resident registration number. Example: spoke with the department in charge and will receive the result in writing',
  'kasl.legalRequests.field.note.RESTORE.help':
    'Enter why the post is restored. It is kept in the handling record. Do not enter ID numbers such as a resident registration number. Example: a final judgment found that the author holds the right',
  'kasl.legalRequests.field.note.WITHDRAWN.help.takedown':
    'Enter who told the site on the claimant’s side, when and how. Before recording the withdrawal, upload the email or document you received with [Add documents]. Documents cannot be added after the request is closed. Do not enter ID numbers such as a resident registration number.',
  'kasl.legalRequests.field.note.NOT_SUSPENDED.help':
    'Enter why there is no account to suspend. You also report this as the result. Do not enter ID numbers such as a resident registration number. Example: written by a non-member, so there is no account',
  'kasl.legalRequests.field.objectionResult': 'Objection result',
  'kasl.legalRequests.field.accept': 'Accept resumption',
  'kasl.legalRequests.field.resumeOn': 'Planned resumption date',
  'kasl.legalRequests.field.resumeOn.help':
    'Choose a date from 7 to 14 days after the resumption request was received, no earlier than tomorrow.',
  'kasl.legalRequests.field.resumeOn.help.late':
    'Choose tomorrow or a later date. Today cannot be chosen because the site must first notify the claimant of the resumption date.',
  'kasl.legalRequests.field.resumeOn.help.basis.article': 'Article 43 (2)',
  'kasl.legalRequests.field.resumeOn.help.basis.summary':
    'The scheduled resumption date must fall between 7 and 14 days after the resumption request was received.',
  'kasl.legalRequests.field.notifyRejection': 'Tell the requester the result',
  'kasl.legalRequests.field.rejectReason': 'Reason for not accepting',
  'kasl.legalRequests.field.rejectReason.help':
    'Enter why resumption is not accepted. If you choose to notify, it is emailed as is to the person who asked. Do not enter ID numbers such as a resident registration number. Example: the documents submitted do not show a right to use the work',
  'kasl.legalRequests.field.keepReason': 'Reason for keeping (ongoing dispute or lawsuit)',
  'kasl.legalRequests.field.keepReason.help':
    'Enter the ongoing dispute or lawsuit. It is kept in the handling record. Do not enter ID numbers such as a resident registration number. Example: a lawsuit between the claimant and the author is in progress (case no. ○○)',
  'kasl.legalRequests.field.recheckOn': 'Check again on',
  'kasl.legalRequests.basis.choose': 'Select',
  'kasl.legalRequests.basis.ELECTION': 'Election commission request to delete or restrict',
  'kasl.legalRequests.basis.ELECTION.help':
    'Comply without delay. Notify the poster; for a deletion request the post stays hidden during the poster’s objection period (3 days from hiding) and is deleted afterwards. Not complying can lead to a fine or criminal penalty.',
  'kasl.legalRequests.basis.ELECTION.help.basis.article': 'Article 82-4 (5) and (7)',
  'kasl.legalRequests.basis.ELECTION.help.basis.summary':
    'A website operator that receives a deletion or handling restriction request from an election commission must comply without delay and tell the poster that the request was made and that an objection can be filed.',
  'kasl.legalRequests.basis.ELECTION.help.more':
    'The request is based on Article 82-4 (4) of the Public Official Election Act and the poster’s objection (within 3 days of hiding) on paragraph (6). Not complying is subject to a fine of up to 3 million won (Article 261 (6) item 4); not complying after two or more requests to up to 2 years in prison or a fine of up to 4 million won (Article 256 (3) item 1 (e)).',
  'kasl.legalRequests.basis.CANDIDATE': 'Candidate request to delete',
  'kasl.legalRequests.basis.CANDIDATE.help':
    'The site is not required to comply. Record the decision and the reason; if you comply, the poster is notified.',
  'kasl.legalRequests.basis.CANDIDATE.help.basis.article': 'Article 82-4 (4)',
  'kasl.legalRequests.basis.CANDIDATE.help.basis.summary':
    'A candidate may ask a website operator to delete, or restrict handling of, information that violates this Act. If the operator does not comply, the candidate may report it to the constituency election commission, which may then make the request itself.',
  'kasl.legalRequests.basis.KCC_ORDER': 'Korea Media and Communications Commission order',
  'kasl.legalRequests.basis.KCC_ORDER.help':
    'The post stays hidden until the order is lifted. The law does not require notifying the poster, so the person in charge decides.',
  'kasl.legalRequests.basis.KCC_ORDER.help.basis.article': 'Article 44-7 (3) and (4)',
  'kasl.legalRequests.basis.KCC_ORDER.help.basis.summary':
    'The Korea Media and Communications Commission may order a service provider or board operator to refuse, suspend or restrict handling of illegal information, and must do so for some information when a related agency asks.',
  'kasl.legalRequests.basis.KCSC_CORRECTION':
    'Correction request of the Korea Communications Standards Commission',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help':
    'Report the result without delay. An objection can be filed within 30 days of receiving the request; posters are told the date counted from the day the site received it. Send the result to the reply address given in the correction request. If it gives none, ask the department that sent it.',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.basis.article': 'Article 7 (3)',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.basis.summary':
    'A service provider or board operator that receives a correction request (deletion or blocking, suspension or termination of use, and so on) must report the result to the Korea Communications Standards Commission without delay.',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.more':
    'The correction request is based on Article 22 item 4 of the Act on the Establishment and Operation of the Korea Media and Communications Commission, Article 7 (2) of its Enforcement Decree and Article 16 of the Regulation on the Deliberation of Information and Communications. The 30-day objection period is set by Article 17 (1) of the Regulation.',
  'kasl.legalRequests.basis.EXPOSED_DATA':
    'Request to delete or block exposed personal information',
  'kasl.legalRequests.basis.EXPOSED_DATA.help':
    'Follow the request of the Personal Information Protection Commission or the Korea Internet & Security Agency. The law does not require notifying the poster, so the person in charge decides.',
  'kasl.legalRequests.basis.EXPOSED_DATA.help.basis.article': 'Article 34-2 (2)',
  'kasl.legalRequests.basis.EXPOSED_DATA.help.basis.summary':
    'A personal information controller must delete or block personal information exposed to the public when the Personal Information Protection Commission or the specialized agency designated by Presidential Decree (the Korea Internet & Security Agency) asks.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER':
    'Order of the Minister of Culture, Sports and Tourism (copyright)',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help':
    'Report the result within 5 days of receiving the order (10 days for account suspension, 15 days for board suspension). Warnings and account suspensions are always notified. Write the result on the result report form (Enforcement Rule of the Copyright Act, Form 57-2) and send it to the reply address given in the order. If it gives none, ask the department that sent it.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.basis.article': 'Article 133-2 (6)',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.basis.summary':
    'The result must be reported to the Minister within 5 days for a warning, deletion or blocking order, 10 days for an account suspension order and 15 days for a board suspension order.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.more':
    'The orders are based on Article 133-2 (1) (warning, deletion or stopping transmission, blocking), (2) (account suspension) and (4) (board suspension) of the Copyright Act. The poster is notified 7 days before the account is suspended (paragraph (3)).',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION':
    'Correction recommendation of the Korea Copyright Protection Agency',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help':
    'The site is not required to comply, but either way it reports the result to the agency in writing within 5 days of receiving the recommendation (10 days for account suspension). If it does not comply, it states the reason. Send the result to the reply address given in the recommendation. If it gives none, ask the department that sent it.',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.more':
    'Article 72-6 (3) of the Enforcement Decree of the Copyright Act sets what the written report contains: the action taken, the date it was carried out and, if the recommendation is declined, the reason.',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.basis.article': 'Article 133-3 (2)',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.basis.summary':
    'A service provider that receives a correction recommendation from the Korea Copyright Protection Agency reports the result to the agency within 5 days (10 days for account suspension). If it does not follow the recommendation, the agency may ask the Minister for an order.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY': 'Emergency blocking order',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help':
    'Block access without delay. Lift the block immediately on a release order; close the request on a confirmation notice.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.basis.article': 'Article 133-4',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.basis.summary':
    'The Minister of Culture, Sports and Tourism may order an emergency block when an infringement is clear and urgent. If the poster objects within 5 days of the block, the Minister lifts it, and after deliberation the block is confirmed or lifted.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.more':
    'Lifting the block immediately on a release order is required by Article 72-7 (3) of the Enforcement Decree of the Copyright Act.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER': 'Order to provide information about the poster',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help':
    'Submit the information you hold (name, address, contact) within 7 days and then notify the poster without delay. The post is not hidden. Write the information on the information form (Enforcement Rule of the Copyright Act, Form 44-4) and send it to the reply address given in the order. If it gives none, ask the department that sent it.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.basis.article': 'Article 103-3 (3)',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.basis.summary':
    'A service provider ordered to provide information submits the poster’s information to the Minister within 7 days of receiving the order.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.more':
    'Notifying the poster without delay after submitting is required by Article 44-4 (4) of the Enforcement Decree of the Copyright Act.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN': 'Rights claimant’s takedown request',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help':
    'Stop at once and notify the rights holder and the poster within 3 days. If no resumption request arrives within 30 days of the notice, nothing is deleted automatically. An alert appears and you choose [Delete] (selected by default) or keeping it during a dispute.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.basis.article': 'Article 103 (2)',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.basis.summary':
    'A service provider that receives a takedown request stops the reproduction and transmission immediately and notifies the rights holder and the poster.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.more':
    'The 3-day deadline and the notice form are set by Article 41 (1) of the Enforcement Decree of the Copyright Act.',
  'kasl.legalRequests.measure.DELETE': 'Delete',
  'kasl.legalRequests.measure.RESTRICT': 'Refuse, suspend or restrict handling',
  'kasl.legalRequests.measure.DELETE_OR_BLOCK': 'Delete or block access',
  'kasl.legalRequests.measure.SUSPEND_USER': 'Suspend use',
  'kasl.legalRequests.measure.TERMINATE_USER': 'Terminate use',
  'kasl.legalRequests.measure.YOUTH_LABEL': 'Label as harmful to minors',
  'kasl.legalRequests.measure.WARNING': 'Warn the poster',
  'kasl.legalRequests.measure.DELETE_OR_STOP': 'Delete or stop transmission',
  'kasl.legalRequests.measure.BLOCK_ACCESS': 'Block access',
  'kasl.legalRequests.measure.SUSPEND_ACCOUNT': 'Suspend account',
  'kasl.legalRequests.measure.SUSPEND_BOARD': 'Suspend board service',
  'kasl.legalRequests.measure.PROVIDE_INFO': 'Provide information about the poster',
  'kasl.legalRequests.measure.STOP': 'Stop reproduction and transmission',
  'kasl.legalRequests.notice.ALWAYS':
    'The law requires notifying the poster. Posters with a contact address are emailed on registration; otherwise notify them another way and record it in the history.',
  'kasl.legalRequests.notice.CHOOSE':
    'The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.legalRequests.notice.CHOOSE.more':
    'The law does not say whether to notify the poster. Choose and record why (for example, a request not to notify during an investigation). If you choose “Do not notify”, the poster is not told when the post is made visible again either.',
  'kasl.legalRequests.notify.true': 'Notify',
  'kasl.legalRequests.notify.false': 'Do not notify',
  'kasl.legalRequests.comply.true': 'Comply',
  'kasl.legalRequests.comply.false': 'Do not comply',
  'kasl.legalRequests.accept.true': 'Accept (schedule resumption)',
  'kasl.legalRequests.accept.false': 'Do not accept',
  'kasl.legalRequests.opinion.choose': 'Select',
  'kasl.legalRequests.opinion.GIVEN': 'Given',
  'kasl.legalRequests.opinion.NOT_GIVEN_URGENT': 'Not given: urgent for public safety or welfare',
  'kasl.legalRequests.opinion.NOT_GIVEN_UNKNOWN': 'Not given: party or contact unknown',
  'kasl.legalRequests.opinion.NOT_GIVEN_PROVEN': 'Not given: facts proven by a final judgment',
  'kasl.legalRequests.opinion.WAIVED': 'Not given: waived',
  'kasl.legalRequests.opinion.NOT_GIVEN_OTHER': 'Not given: other reason',
  'kasl.legalRequests.objectionResult.WITHDRAWN': 'Request withdrawn (restore)',
  'kasl.legalRequests.objectionResult.DISMISSED': 'Dismissed',
  'kasl.legalRequests.objectionResult.REJECTED': 'Rejected',
  'kasl.legalRequests.objectionResult.ACCEPTED': 'Accepted (restore)',
  'kasl.legalRequests.deadlines.help':
    'The recommended date does not move; the statutory deadline moves to the next day when the last day is a Saturday, Sunday or holiday.',
  'kasl.legalRequests.deadlines.help.basis.article': 'Article 161',
  'kasl.legalRequests.deadlines.help.basis.summary':
    'When the last day of a period falls on a Saturday or a public holiday (including Sunday), the period ends on the following day.',
  'kasl.legalRequests.deadline.dates': 'Recommended {recommended} · statutory {statutory}',
  'kasl.legalRequests.deadline.range': '{from} to {to}',
  'kasl.legalRequests.deadline.from': 'From {from} (no end date)',
  'kasl.legalRequests.deadline.immediate': 'Without delay',
  'kasl.legalRequests.deadline.done': 'Done',
  'kasl.legalRequests.deadline.REQUEST_DUE': 'Deadline on the request',
  'kasl.legalRequests.deadline.SITE_OBJECTION': 'Site objection',
  'kasl.legalRequests.deadline.AUTHOR_OBJECTION': 'Poster objection',
  'kasl.legalRequests.deadline.RESULT_REPORT': 'Result report',
  'kasl.legalRequests.deadline.INFO_SUBMIT': 'Information submission',
  'kasl.legalRequests.deadline.TAKEDOWN_NOTICE': 'Takedown notice',
  'kasl.legalRequests.deadline.RESUME_REQUEST': 'Resumption request',
  'kasl.legalRequests.deadline.RESUME_DECISION': 'Resumption decision',
  'kasl.legalRequests.deadline.RESUME_DATE_RANGE': 'Possible resumption dates',
  'kasl.legalRequests.deadline.RESUME_DATE_PASSED': 'Statutory period for the resumption date',
  'kasl.legalRequests.deadline.RESUME_DATE_FROM': 'Possible resumption dates',
  'kasl.legalRequests.deadline.SUSPENSION_NOTICE': 'Account suspension notice',
  'kasl.legalRequests.target.blocked': 'Hidden',
  'kasl.legalRequests.target.report': 'Report record',
  'kasl.legalRequests.events.empty': 'Nothing recorded yet.',
  'kasl.legalRequests.event.AUTHOR_NOTIFIED': 'Poster notified',
  'kasl.legalRequests.event.AUTHOR_NOT_REACHED': 'No poster contact',
  'kasl.legalRequests.event.AUTHOR_REOPEN_NOTIFIED': 'Poster told that the post is visible again',
  'kasl.legalRequests.event.AUTHOR_REOPEN_NOT_REACHED':
    'Could not tell the poster that the post is visible again (no contact)',
  'kasl.legalRequests.event.WARNING_DELIVERED': 'Warning delivered',
  'kasl.legalRequests.event.SITE_OBJECTION': 'Site objection',
  'kasl.legalRequests.event.AUTHOR_OBJECTION': 'Poster objection',
  'kasl.legalRequests.event.OBJECTION_RESULT': 'Objection result',
  'kasl.legalRequests.event.WITHDRAWN': 'Request withdrawn',
  'kasl.legalRequests.event.RELEASE_ORDER': 'Release order',
  'kasl.legalRequests.event.CONFIRMED': 'Confirmation notice',
  'kasl.legalRequests.event.REMOVED': 'Deleted',
  'kasl.legalRequests.event.RESTORED': 'Restored',
  'kasl.legalRequests.event.RESULT_REPORTED': 'Result reported',
  'kasl.legalRequests.event.BOARD_NOTICE_POSTED': 'Board notice posted',
  'kasl.legalRequests.event.CLAIMANT_NOTIFIED': 'Claimant notified',
  'kasl.legalRequests.event.COPY_SENT': 'Copy of the request sent',
  'kasl.legalRequests.event.NOTICE_DONE': 'Takedown notice completed',
  'kasl.legalRequests.event.RESUME_REQUESTED': 'Resumption requested',
  'kasl.legalRequests.event.RESUME_ACCEPTED': 'Resumption accepted',
  'kasl.legalRequests.event.RESUME_REJECTED': 'Resumption not accepted',
  'kasl.legalRequests.event.SUIT_FILED': 'Lawsuit notice',
  'kasl.legalRequests.event.RESUMED': 'Resumed',
  'kasl.legalRequests.event.WINDOW_ENDED': 'Resumption period ended',
  'kasl.legalRequests.event.KEPT': 'Kept',
  'kasl.legalRequests.event.AUTO_REMOVED': 'Deleted after the objection period',
  'kasl.legalRequests.event.WAIT_RESTARTED':
    'Objection period restarted after restoring from a backup',
  'kasl.legalRequests.event.SUSPENSION_SCHEDULED': 'Account suspension notified and scheduled',
  'kasl.legalRequests.event.CLOSED': 'Closed',
  'kasl.legalRequests.event.NOTE': 'Note',
  'kasl.legalRequests.action.title': 'Record an action',
  'kasl.legalRequests.action.choose': 'Select',
  'kasl.legalRequests.action.submit': 'Record',
  'kasl.legalRequests.action.done': 'Recorded.',
  'kasl.legalRequests.action.NOTE': 'Note',
  'kasl.legalRequests.action.NOTE.help': 'Record something that happened during handling.',
  'kasl.legalRequests.action.AUTHOR_NOTIFIED': 'Poster notified',
  'kasl.legalRequests.action.AUTHOR_NOTIFIED.help':
    'Record notices sent by other means than email (phone, post, board notice).',
  'kasl.legalRequests.action.SITE_OBJECTION': 'Site objection',
  'kasl.legalRequests.action.SITE_OBJECTION.help':
    'Record an objection the site filed with the requester.',
  'kasl.legalRequests.action.AUTHOR_OBJECTION': 'Poster objection',
  'kasl.legalRequests.action.AUTHOR_OBJECTION.help':
    'Record when the poster tells you they objected. The post stays hidden until the result is recorded.',
  'kasl.legalRequests.action.OBJECTION_RESULT': 'Objection result',
  'kasl.legalRequests.action.OBJECTION_RESULT.help':
    'Withdrawn or accepted restores all posts of this request; dismissed or rejected applies the request to all of them. If the result differs by post, use [Split posts] first, then record the result on each request. Posters who were emailed when their posts were hidden are also emailed that they are visible again.',
  'kasl.legalRequests.action.WITHDRAWN': 'Request withdrawn',
  'kasl.legalRequests.action.WITHDRAWN.help':
    'When the request is withdrawn, restore all posts of this request (and cancel any scheduled suspension) and close. You can record this even after closing if posts are still hidden. If it was withdrawn for only some posts, first use [Split posts] to move those posts to a new request, then record the withdrawal on the new request. The posts left in this request stay hidden. Posters who were emailed when their posts were hidden are also emailed that they are visible again. If “Do not notify” was chosen for the request, they are not.',
  'kasl.legalRequests.action.WITHDRAWN.help.takedown':
    'Record this when the claimant, or the claimant’s agent, tells the site that they withdraw the takedown request. This restores all posts of this request at once, without waiting for the resumption date, and closes the request. Posters who were emailed about the takedown are also emailed that their posts are visible again. A resumption request from the poster is not a withdrawal; record it as “Resumption requested”.',
  'kasl.legalRequests.action.RELEASE_ORDER': 'Release order',
  'kasl.legalRequests.action.RELEASE_ORDER.help':
    'On a release order, lift the emergency block on all posts of this request immediately. If the order covers only some posts, first use [Split posts] to move those posts to a new request, then record the order there. Posters who were emailed when their posts were hidden are also emailed that they are visible again. If “Do not notify” was chosen for the request, they are not.',
  'kasl.legalRequests.action.RELEASE_ORDER.help.basis.article': 'Article 72-7 (3)',
  'kasl.legalRequests.action.RELEASE_ORDER.help.basis.summary':
    'When the Minister orders an emergency block lifted after an objection, the service provider lifts it immediately.',
  'kasl.legalRequests.action.CONFIRMED': 'Confirmation notice',
  'kasl.legalRequests.action.CONFIRMED.help':
    'When the emergency block is confirmed, keep it as an access block and close.',
  'kasl.legalRequests.action.REMOVE': 'Delete',
  'kasl.legalRequests.action.REMOVE.help': 'Delete the posts and close.',
  'kasl.legalRequests.action.RESTORE': 'Restore',
  'kasl.legalRequests.action.RESTORE.help':
    'Restore the posts and close. Write the reason in the note. Posters who were emailed when their posts were hidden are also emailed that they are visible again.',
  'kasl.legalRequests.action.RESULT_REPORTED': 'Result reported',
  'kasl.legalRequests.action.RESULT_REPORTED.help':
    'Record the day you reported the result (or submitted the information) to the requester.',
  'kasl.legalRequests.action.WARNING_DELIVERED': 'Warning delivered',
  'kasl.legalRequests.action.WARNING_DELIVERED.help':
    'Record warnings delivered by other means than email.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED': 'Board notice posted',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help':
    'Record the day the board suspension was announced on the website and the board. Announce it from 10 days before the suspension.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.basis.article': 'Article 133-2 (5)',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.basis.summary':
    'A service provider ordered to suspend a board posts on its website and the board, from 10 days before, that the board service will be suspended.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.more':
    'The announcement states the items in the order (the board, that the order was received three or more times, the violation and the period) so that users can easily see them (Enforcement Decree of the Copyright Act, Article 72-4 (4)).',
  'kasl.legalRequests.action.CLAIMANT_NOTIFIED': 'Claimant notified',
  'kasl.legalRequests.action.CLAIMANT_NOTIFIED.help':
    'Record notices sent by other means than email.',
  'kasl.legalRequests.action.COPY_SENT': 'Copy of the request sent',
  'kasl.legalRequests.action.COPY_SENT.help':
    'Record when and how you sent a copy of the takedown request to the poster, or of the resumption request to the claimant.',
  'kasl.legalRequests.action.NOTICE_DONE': 'Takedown notice completed',
  'kasl.legalRequests.action.NOTICE_DONE.help':
    'Record this after both the claimant and the poster of this request were notified. Enter the day the poster received the notice; it cannot be earlier than the day the poster was notified. The 30-day resumption period starts then.',
  'kasl.legalRequests.action.RESUME_REQUESTED': 'Resumption requested',
  'kasl.legalRequests.action.RESUME_REQUESTED.help':
    'Record the day the resumption request (Enforcement Rule of the Copyright Act, Form 43) arrived and who sent it.',
  'kasl.legalRequests.action.RESUME_DECISION': 'Resumption decision',
  'kasl.legalRequests.action.RESUME_DECISION.help':
    'Decide whether it is based on a legitimate right. If accepted, set the planned date and the claimant is notified. When the posts become visible again on that date, posters who were emailed about the takedown are emailed. If rejected while the resumption period is still open, the poster may ask again, so the posts are not deleted until it ends. To accept only some posts, use [Split posts] first and decide each request.',
  'kasl.legalRequests.action.SUIT_FILED': 'Lawsuit notice',
  'kasl.legalRequests.action.SUIT_FILED.help':
    'If the claimant reports a lawsuit before the planned date, do not resume.',
  'kasl.legalRequests.action.SUIT_FILED.help.basis.article': 'Article 103 (3) proviso',
  'kasl.legalRequests.action.SUIT_FILED.help.basis.summary':
    'When the poster asks to resume, transmission resumes on the planned date unless the rights holder reports before that date that a lawsuit was filed.',
  'kasl.legalRequests.action.KEEP': 'Keep during a dispute',
  'kasl.legalRequests.action.KEEP.help': 'Keep the post stopped instead of deleting it.',
  'kasl.legalRequests.action.CLOSE': 'Close',
  'kasl.legalRequests.action.CLOSE.help':
    'Close when nothing is left to do. A request that still hides posts cannot be closed; record a withdrawal or deletion.',
  'kasl.legalRequests.keep.help':
    'Deletion is the default when no resumption is requested. Keep only during an ongoing dispute or lawsuit and set a date (within a year) to check again.',
  'kasl.legalRequests.contact.CLAIMANT': 'Rights claimant',
  'kasl.legalRequests.contact.RESUME_REQUESTER': 'Person requesting resumption',
  'kasl.legalRequests.contact.CANDIDATE': 'Candidate',
  'kasl.legalRequests.candidate.show': 'Show name (re-authentication)',
  'kasl.legalRequests.contacts.show': 'Show contacts (re-authentication)',
  'kasl.legalRequests.authorInfo.help':
    'Name, address and contact of the poster. View only when writing the information submission; every view is recorded in the audit log with the reason.',
  'kasl.legalRequests.authorInfo.show': 'Show information (re-authentication)',
  'kasl.legalRequests.authorInfo.reason': 'Reason for viewing',
  'kasl.legalRequests.authorInfo.reason.example':
    'Example: preparing the information form under order no. ○○',
  'kasl.legalRequests.suspension.title': 'Notify and schedule account suspension',
  'kasl.legalRequests.suspension.help':
    'Email the account and period and schedule the suspension. It starts at midnight after 7 days counted from the day after the notice and ends automatically.',
  'kasl.legalRequests.suspension.help.basis.article': 'Article 133-2 (3)',
  'kasl.legalRequests.suspension.help.basis.summary':
    'A service provider ordered to suspend an account notifies the poster 7 days before the suspension that the account will be suspended.',
  'kasl.legalRequests.suspension.help.more':
    'The notice states the items in the order (the account, the three or more warnings and the transmission after them, the period) in writing (Enforcement Decree of the Copyright Act, Article 72-3 (4)).',
  'kasl.legalRequests.suspension.target': 'Post by the account to suspend',
  'kasl.legalRequests.suspension.days': 'Suspension period',
  'kasl.legalRequests.suspension.days.help':
    'Use the period in the order or recommendation. It cannot exceed 6 months.',
  'kasl.legalRequests.suspension.submit': 'Notify and schedule suspension',
  'kasl.legalRequests.suspension.done': 'The suspension was notified and scheduled.',
  'kasl.legalRequests.new.title': 'Register an authority request',
  'kasl.legalRequests.new.description':
    'Register the request or order as received. Choosing a legal basis shows the fields it requires. Removal requests for illegally filmed material from organizations such as sexual violence counseling centers or from individuals are recorded with Register an organization or personal request under Reports instead.',
  'kasl.legalRequests.new.blockNotice': 'Registering hides the posts immediately.',
  'kasl.legalRequests.new.submit': 'Register',
  'kasl.legalRequests.new.done': 'The request was registered.',
  'kasl.legalRequests.party.name': 'Name (or trade name)',
  'kasl.legalRequests.party.phone': 'Phone',
  'kasl.legalRequests.party.email': 'Email',
  'kasl.legalRequests.party.address': 'Address',
  'kasl.legalRequests.error.basis': 'Choose a legal basis.',
  'kasl.legalRequests.error.measure': 'Choose the requested measure.',
  'kasl.legalRequests.error.requester': 'Enter who made the request.',
  'kasl.legalRequests.error.receivedOn': 'Enter the date it was received.',
  'kasl.legalRequests.error.dueOn': 'Enter the deadline written on the request.',
  'kasl.legalRequests.error.work': 'Enter the work named in the request.',
  'kasl.legalRequests.error.claimant': 'Enter the name of the rights claimant.',
  'kasl.legalRequests.error.comply': 'Choose whether to comply.',
  'kasl.legalRequests.error.complyReason': 'Enter why you comply or not.',
  'kasl.legalRequests.error.opinion': 'Choose whether you had a chance to give an opinion.',
  'kasl.legalRequests.error.notify': 'Choose whether to notify.',
  'kasl.legalRequests.error.notifyReason': 'Enter the reason for that choice.',
  'kasl.legalRequests.error.targets': 'Find and choose at least one post.',
  'kasl.legalRequests.error.action': 'Choose an action.',
  'kasl.legalRequests.error.method': 'Enter the method.',
  'kasl.legalRequests.error.court': 'Enter the court.',
  'kasl.legalRequests.error.caseNo': 'Enter the case number.',
  'kasl.legalRequests.error.objectionResult': 'Choose the result of the objection.',
  'kasl.legalRequests.error.party': 'Enter the name of the person who asked to resume.',
  'kasl.legalRequests.error.accept': 'Choose whether to accept the resumption.',
  'kasl.legalRequests.error.resumeOn': 'Enter the resumption date.',
  'kasl.legalRequests.error.rejectReason': 'Enter why you do not accept it.',
  'kasl.legalRequests.error.keepReason':
    'Enter why the posts are kept (ongoing dispute or lawsuit).',
  'kasl.legalRequests.error.note': 'Enter a note.',
  'kasl.legalRequests.error.suspensionTarget': 'Choose the post by the account to suspend.',
  'kasl.legalRequests.error.days': 'Enter a suspension period of 1 day or more.',
  'kasl.legalRequests.event.RETENTION_HELD': 'Held past the retention period',
  'kasl.legalRequests.event.RETENTION_RELEASED': 'Hold released',
  'kasl.legalRequests.notice.recommended':
    'Notifying is recommended. The poster may object within 5 days of the block and can only do so in time if told.',
  'kasl.legalRequests.notice.recommended.basis.article': 'Article 133-4 (3)',
  'kasl.legalRequests.notice.recommended.basis.summary':
    'The poster or person responsible for blocked material may object within 5 days of the block.',
  'kasl.legalRequests.files.title': 'Received documents',
  'kasl.legalRequests.files.help':
    'Only PDF, JPEG and PNG, up to {count} per request. Documents sent by email (requests and resume requests) may total {size} per kind.',
  'kasl.legalRequests.files.help.agency':
    'Before you upload a request, order or supporting document from an agency, cover any personal information you do not need to handle the request, such as the name and contact details of the officer in charge.',
  'kasl.legalRequests.files.help.more':
    'Requests, orders and supporting documents are stored encrypted. Each view needs re-authentication and is audited.',
  'kasl.legalRequests.files.empty': 'No documents kept.',
  'kasl.legalRequests.files.requestDocuments': 'Request or order received',
  'kasl.legalRequests.files.requestDocuments.takedown':
    'A copy of the takedown request is attached to the takedown notice emailed to the poster.',
  'kasl.legalRequests.files.requestDocuments.takedown.more':
    'If email is not possible, send it another way and record "Request copy sent".',
  'kasl.legalRequests.files.requestDocuments.takedown.basis.article': 'Article 41 (1)',
  'kasl.legalRequests.files.requestDocuments.takedown.basis.summary':
    "An online service provider that stopped a reproduction or transmission must notify the claimant and the poster within 3 days, attaching the claimant's takedown request to the notice to the poster.",
  'kasl.legalRequests.files.attachments': 'Supporting documents (proof of rights, identity, etc.)',
  'kasl.legalRequests.files.attachments.help':
    'Supporting documents are kept only and not emailed.',
  'kasl.legalRequests.files.pick': 'Choose files',
  'kasl.legalRequests.files.remove': 'Remove {name}',
  'kasl.legalRequests.files.kind': 'Document kind',
  'kasl.legalRequests.files.kind.REQUEST': 'Request or order',
  'kasl.legalRequests.files.kind.RESUME_REQUEST': 'Resume request',
  'kasl.legalRequests.files.kind.ATTACHMENT': 'Supporting document',
  'kasl.legalRequests.files.add': 'Add documents',
  'kasl.legalRequests.files.add.help.REQUEST':
    'The request is attached as a copy to the takedown notice emailed to the poster. If you upload it after the notice, send the copy under "Email a copy" in the request details.',
  'kasl.legalRequests.files.add.help.RESUME_REQUEST':
    'The resumption request is attached as a copy to the notice emailed to the rights holder when you accept. If you upload it after accepting, send the copy under "Email a copy" in the request details.',
  'kasl.legalRequests.files.upload': 'Upload',
  'kasl.legalRequests.files.added': 'The documents were kept.',
  'kasl.legalRequests.files.open': 'Open {name} (re-authentication)',
  'kasl.legalRequests.files.meta': '{kind} · {size} · {name} ({at})',
  'kasl.legalRequests.files.noneChosen': 'Choose files to upload.',
  'kasl.legalRequests.copy.title': 'Email a copy',
  'kasl.legalRequests.copy.REQUEST': 'Email the request copy to the poster',
  'kasl.legalRequests.copy.RESUME_REQUEST': 'Email the resume request copy to the claimant',
  'kasl.legalRequests.copy.help':
    'Attaches the kept documents to an email and records "Request copy sent".',
  'kasl.legalRequests.copy.help.more':
    'Without an email address, send it another way and choose "Request copy sent" as the action.',
  'kasl.legalRequests.copy.done': 'The copy was emailed.',
  'kasl.legalRequests.hold.title': 'Hold the records',
  'kasl.legalRequests.hold.help':
    "While a dispute or lawsuit is ongoing, keep this request's records, contacts and documents past the retention period. Set a review date within a year; a review alert appears on that day.",
  'kasl.legalRequests.hold.current': 'Held: {reason} (review on {date})',
  'kasl.legalRequests.hold.reason': 'Reason to hold (ongoing dispute or lawsuit)',
  'kasl.legalRequests.hold.reason.help':
    'Enter the dispute or lawsuit that requires keeping the records longer. It is kept in the handling record. Do not enter ID numbers such as a resident registration number. Example: a lawsuit between the claimant and the author is in progress (case no. ○○)',
  'kasl.legalRequests.hold.reviewOn': 'Review on',
  'kasl.legalRequests.hold.submit': 'Hold',
  'kasl.legalRequests.hold.update': 'Change the review date',
  'kasl.legalRequests.hold.release': 'Release',
  'kasl.legalRequests.hold.done': 'The records are held.',
  'kasl.legalRequests.hold.released': 'The hold was released.',
  'kasl.legalRequests.hold.releaseConfirm.title': 'Release the hold on the records?',
  'kasl.legalRequests.hold.releaseConfirm.body':
    'Once released, records, contacts and documents past the retention period are deleted at the next automatic deletion and cannot be restored. Release only after the dispute or lawsuit has ended.',
  'kasl.legalRequests.export.description':
    'Downloads the requests received in the period as CSV with basis, measure and history. Contacts of claimants and others are not included. Needs re-authentication and a reason, and is audited.',
  'kasl.legalRequests.export.period.help':
    'Choose by the day the request was received. The fields start with the 1st of this month to today. You can download up to one year at a time; download longer periods in parts.',
  'kasl.legalRequests.export.download': 'Download records',
  'kasl.legalRequests.export.reason': 'Enter why you download. It is recorded in the audit log.',
  'kasl.legalRequests.error.holdReason': 'Enter why you hold the records.',
  'kasl.legalRequests.error.reviewOn': 'Enter the review date.',
  'kasl.legalRequests.claimant.disclosure':
    'Once registered, the rights holder’s name, phone, email and address appear in the takedown notice sent to the poster, with a copy of the uploaded request. Let the rights holder know when you receive the request.',
  'kasl.legalRequests.claimant.disclosure.basis.article': 'Article 41 (1)',
  'kasl.legalRequests.claimant.disclosure.basis.summary':
    'A service provider that stopped a transmission notifies the rights holder and the poster within 3 days and attaches the takedown request to the notice to the poster.',
  'kasl.legalRequests.claimant.disclosure.more':
    'The notice to the poster uses Form 41 of the Enforcement Rule of the Copyright Act.',
  'kasl.legalRequests.resume.late.title': 'The statutory period for the resumption date has passed',
  'kasl.legalRequests.resume.late.title.today':
    'The statutory period for the resumption date ends today',
  'kasl.legalRequests.resume.late':
    'The statutory period runs from 7 to 14 days after the resumption request was received: {from} to {to}. The poster’s content is still hidden from visitors, so choose the earliest date you can. On the chosen date, the site automatically makes the poster’s content visible to visitors again.',
  'kasl.legalRequests.resume.later.title':
    'Days between the earliest possible date and the chosen date: {days}',
  'kasl.legalRequests.resume.later':
    'The poster’s content stays hidden from visitors until it is restored on {date}. Check that the date, including the year, is correct.',
  'kasl.legalRequests.resume.disclosure':
    'If you accept, the name and phone number of the person who asked to resume appear in the resumption notice sent to the rights holder, with a copy of the uploaded resumption request.',
  'kasl.legalRequests.resume.disclosure.basis.article': 'Article 43 (1)',
  'kasl.legalRequests.resume.disclosure.basis.summary':
    'A service provider that receives a resumption request decides within 3 days whether it is based on a legitimate right and, if so, sends the rights holder a notice with the planned date.',
  'kasl.legalRequests.resume.disclosure.more':
    'The resumption notice uses Form 44 of the Enforcement Rule of the Copyright Act.',
  'kasl.legalRequests.resume.noRequestFile':
    'No resumption request has been uploaded. The resumption notice must have the resumption request attached. Upload it under "Add documents" above first and a copy is attached to the notice email. If you accept without uploading, the email says the copy will be sent separately, so you must upload the request and send the copy afterwards.',
  'kasl.legalRequests.resume.noRequestFile.basis.article': 'Article 16',
  'kasl.legalRequests.resume.noRequestFile.basis.summary':
    'A resumption notice must be sent with the resumption request attached.',
  'kasl.legalRequests.error.filesCount': 'You can attach up to {max} documents to a request.',
  'kasl.legalRequests.error.filesSize':
    'Requests and orders cannot exceed {max} per file or in total (mail attachment limit). Scan at a lower resolution.',
  'kasl.legalRequests.error.fileSize': 'A file cannot exceed {max}.',
  'kasl.legalRequests.error.channel': 'Enter how you notified the member.',
  'kasl.legalRequests.error.noticedOn': 'Enter the date of the notice.',
  'kasl.legalRequests.suspension.noMember':
    'None of the posts was written by a member (guest post, deleted member), so there is no account to suspend. Choose "Could not suspend" under "Record what was done", give the reason, and report it as the result.',
  'kasl.legalRequests.suspension.manual': 'Notice given without email',
  'kasl.legalRequests.suspension.manual.help':
    'The member has no email address. Notify them another way, such as in writing, and record how and when. The suspension starts from that date.',
  'kasl.legalRequests.suspension.noticedOn': 'Date of notice',
  'kasl.legalRequests.suspension.preview': 'Preview the notice',
  'kasl.legalRequests.suspension.preview.from': 'Suspension starts (midnight)',
  'kasl.legalRequests.suspension.preview.until': 'Suspension ends (released at midnight)',
  'kasl.legalRequests.suspension.preview.channel': 'How',
  'kasl.legalRequests.suspension.preview.mail': "The member's account email",
  'kasl.legalRequests.suspension.text.COPYRIGHT_ORDER':
    'The account is suspended by order of the Minister of Culture, Sports and Tourism (Copyright Act Art. 133-2(2)). The user received three or more warnings and transmitted illegal copies afterwards.',
  'kasl.legalRequests.suspension.text.COPYRIGHT_RECOMMENDATION':
    'The account is suspended following a correction recommendation of the Korea Copyright Protection Agency (Copyright Act Art. 133-3(1)3). The Agency found that the user repeatedly transmitted illegal copies. The law does not require notice here, but we notify 7 days ahead as for an order.',
  'kasl.legalRequests.suspension.detail.COPYRIGHT_ORDER': 'The order reads as follows.',
  'kasl.legalRequests.suspension.detail.COPYRIGHT_RECOMMENDATION':
    'The recommendation reads as follows.',
  'kasl.legalRequests.action.NOT_SUSPENDED': 'Could not suspend',
  'kasl.legalRequests.action.NOT_SUSPENDED.help':
    'Choose this when there is no account to suspend (guest post, deleted member, no member feature). Write the reason in the note and report it as the result.',
  'kasl.legalRequests.event.NOT_SUSPENDED': 'Could not suspend',

  // Warning on takedown requests while no copyright agent is announced
  'kasl.legalRequests.agentMissing':
    'You have not yet announced the agent who receives takedown and reinstatement requests (Copyright Act, Article 103(4)). Because a takedown must be carried out as soon as it is requested, you can still register this request. However, the poster you notify will not find where to ask for reinstatement on the "Copyright protection" page, and without the announcement you may lose the exemption from liability under paragraph 5 of the same article. Please designate the agent before sending the notice.',
  'kasl.legalRequests.agentMissing.link': 'Designate the agent',
  'kasl.legalRequests.agentMissing.superAdminOnly':
    'A super administrator designates the agent in the site settings. Ask a super administrator.',
  'kasl.copyrightAgent.title': 'Copyright agent',
  'kasl.copyrightAgent.description':
    'The person who receives requests to stop or resume infringing posts. Shown on the public page; the liability limits of the Copyright Act apply only when every item is posted.',
  'kasl.copyrightAgent.description.basis.article': 'Article 103 (4)',
  'kasl.copyrightAgent.description.basis.summary':
    'An online service provider must designate a person to receive requests to stop and resume reproduction and transmission (the agent) and post this so users can easily see it.',
  'kasl.copyrightAgent.description.more':
    'All of the following must be posted: the agent’s name, department, phone number, fax number, email address and postal address (Article 44 of the Enforcement Decree of the Copyright Act). Liability is exempted when the agent is posted and the stop or resumption is carried out as required (Article 103 (5) of the Act).',
  'kasl.copyrightAgent.noDepartment.filled':
    'Filled in as the representative because "No department" is chosen',
  'kasl.copyrightAgent.complete': 'All filled in',
  'kasl.copyrightAgent.remaining': '{count} left',
  'kasl.copyrightAgent.public': 'View the public "Copyright protection" page',
  'kasl.copyrightAgent.save': 'Save copyright agent',
  'kasl.copyrightAgent.saved': 'Saved the copyright agent at {time}. The public page shows it now.',
  'kasl.copyrightAgent.savedIncomplete':
    'Saved at {time}. Some items are still blank, so the public page still says it is being prepared.',
  'kasl.copyrightAgent.error.fax': 'You chose "Has a fax number". Enter the fax number.',
  'kasl.copyrightAgent.error.faxNoneReason': 'You chose "No fax". Enter why there is no fax.',

  // 처리 기록의 방법·결과 (서버가 적은 값을 푼 글)
  'kasl.legalRequests.eventDetail.mail': 'Email',
  'kasl.legalRequests.eventDetail.sent': 'Sent to {count}',
  'kasl.legalRequests.eventDetail.missing': 'No contact for {count}',
  'kasl.legalRequests.eventDetail.claimant.stopped': 'Notice of the takedown',
  'kasl.legalRequests.eventDetail.claimant.resume': 'Notice of the planned resumption',
  'kasl.legalRequests.eventDetail.copy.request': 'Copy of the takedown request',
  'kasl.legalRequests.eventDetail.copy.resume': 'Copy of the resumption request',
  'kasl.legalRequests.eventDetail.resumeOn': 'Resumes on {date}',
  'kasl.legalRequests.eventDetail.reviewOn': 'Check again on {date}',
  'kasl.legalRequests.eventDetail.rejection.notify':
    'Decided to tell the person requesting resumption',
  'kasl.legalRequests.eventDetail.rejection.no-notify':
    'Decided not to tell the person requesting resumption',
  'kasl.legalRequests.eventDetail.court': 'Court: {court}',
  'kasl.legalRequests.eventDetail.caseNo': 'Case number: {caseNo}',
  'kasl.legalRequests.eventDetail.suspension': 'Suspended from {from} until 00:00 on {until}',

  // 중단 통보를 마치기 전의 안내
  'kasl.legalRequests.noticePending.title': 'Check that the takedown notice is complete',
  'kasl.legalRequests.noticePending.claimant.mail':
    'The notice was emailed to the rights claimant.',
  'kasl.legalRequests.noticePending.claimant.other':
    'It is recorded that the rights claimant was told by a means other than email.',
  'kasl.legalRequests.noticePending.claimant.none':
    'The rights claimant has no email address, so no notice was sent. Tell them another way, then record it under "Record an action" below.',
  'kasl.legalRequests.noticePending.author.mail':
    'The notice was emailed to {count} poster(s). The copy of the request has not been sent yet. It must be sent too.',
  'kasl.legalRequests.noticePending.author.mailCopy':
    'The notice and a copy of the request were emailed to {count} poster(s).',
  'kasl.legalRequests.noticePending.resumeCopy':
    'The copy of the resumption request has not been sent to the rights holder yet. Upload the request and send the copy.',
  'kasl.legalRequests.noticePending.author.other':
    'It is recorded that the poster was told by a means other than email.',
  'kasl.legalRequests.noticePending.author.missing':
    'There is no contact address for {count} poster(s). Tell them another way.',
  'kasl.legalRequests.noticePending.todo':
    'The notice must be completed within 3 days of the takedown (by {date}). When it is complete, press [Record notice completed] and enter the day the poster received it. The poster can request resumption for 30 days from that day.',
  'kasl.legalRequests.noticePending.todo.basis.article': 'Articles 41 and 42(1)',
  'kasl.legalRequests.noticePending.todo.basis.summary':
    'After a takedown, the rights claimant and the person who posted the work must be notified within 3 days of the takedown, and that person can request resumption within 30 days of being notified.',
  'kasl.legalRequests.noticePending.record': 'Record notice completed',
  'kasl.legalRequests.field.on.NOTICE_DONE': 'Day the poster received the notice',
  'kasl.legalRequests.error.on': 'Enter the date.',

  // Copyright takedown: requests per poster and splitting posts
  'kasl.legalRequests.field.intakeNo': 'Intake no.',
  'kasl.legalRequests.intakeNo.withId': '{intakeNo} (request no. {id})',
  'kasl.legalRequests.rowName': '{basis}, intake {intakeNo}, request {id}',
  'kasl.legalRequests.targets.more': '{first} and {count} more',
  'kasl.legalRequests.new.perAuthor':
    'If the selected posts have several posters, a separate request is registered for each poster. The day the notice was received, the 30-day resumption period and the planned resumption date are set per poster. Posts by guests are registered one request per post. Enter the claimant and the documents once; the separate requests share them.',
  'kasl.legalRequests.new.perAuthor.basis.article':
    'Article 103 (3); Enforcement Decree Article 42 (1)',
  'kasl.legalRequests.new.perAuthor.basis.summary':
    'A poster who was notified may ask for resumption within 30 days of receiving the notice. The service provider notifies the claimant of the request and the planned date, and resumes on that date.',
  'kasl.legalRequests.new.doneSplit':
    'Registered as {count} separate requests and hid all posts. See the others under "Requests received together".',
  'kasl.legalRequests.siblings.title': 'Requests received together',
  'kasl.legalRequests.siblings.help':
    'These requests came from the same takedown request and were separated. Notices and resumption are handled per request, and if the claimant withdraws, record the withdrawal on each request. They share the received documents, which are destroyed after the retention period of every request has passed.',
  'kasl.legalRequests.siblings.help.agency':
    'These requests were made by splitting the posts of one document. Record withdrawals, objections, releases and confirmations on each request; they apply only to that request’s posts. They share the received documents, which are destroyed after the retention period of every request has passed.',
  'kasl.legalRequests.siblings.help.reported':
    'These requests were made by splitting the posts of one document. Record withdrawals, objections, releases and confirmations on each request; they apply only to that request’s posts. The result is reported once per document, so recording it on one request records it on the others too. They share the received documents, which are destroyed after the retention period of every request has passed.',
  'kasl.legalRequests.siblings.help.infoOrder':
    'These requests were made by splitting the posts of one document. If you submitted the information for all of them at once, you can record it on the other requests too. They share the received documents, which are destroyed after the retention period of every request has passed.',
  'kasl.legalRequests.siblings.id': 'Request no.',
  'kasl.legalRequests.siblings.request': 'Request {id}',
  'kasl.legalRequests.siblings.targets': 'Posts',
  'kasl.legalRequests.rejectedWithinWindow':
    'Resumption was rejected, but the resumption period runs until {date}. The poster may ask again until then, so the posts stay hidden and are not deleted. After the period you can delete or keep them.',
  'kasl.legalRequests.field.resumeTargets': 'Posts to resume',
  'kasl.legalRequests.field.resumeTargets.help':
    'Select the posts listed under location in the resumption request (Enforcement Rule of the Copyright Act, Form 43). If you select only some, the others move to a new request, stay stopped and keep the same resumption period.',
  'kasl.legalRequests.error.resumeTargets': 'Select the posts to resume.',
  'kasl.legalRequests.field.alsoSiblings':
    'Also record on {count} other requests received together',
  'kasl.legalRequests.field.alsoSiblings.help':
    'Select this if you notified the claimant once for all. It is recorded only on requests waiting for the takedown notice.',
  'kasl.legalRequests.split.title': 'Split posts',
  'kasl.legalRequests.split.help':
    'Move posts that must be handled separately to a new request, for example when the claimant withdraws the request for only some posts or a resumption request is accepted for only some posts. Recording a withdrawal on the new request restores only the moved posts. The records so far, the claimant and the received documents are also available in the new request. Split requests cannot be merged again.',
  'kasl.legalRequests.split.help.blocked':
    'When the agency withdraws only some posts, or an objection or release order applies to only some posts, move those posts to a new request. Splitting alone does not publish or delete any post, and the posters are not notified again. After splitting, record the withdrawal or result on the new request: only the moved posts are restored, and the posts left in this request stay hidden. The document number, the records so far and the received documents are also available in the new request. Split requests cannot be merged again.',
  'kasl.legalRequests.split.help.unblocked':
    'Move some posts to a new request when they must be handled separately. The document number, the records so far and the received documents are also available in the new request. Split requests cannot be merged again.',
  'kasl.legalRequests.split.help.suspension':
    'An account suspension applies to the member, so posts by the same member cannot be split. A scheduled suspension moves to the request that has that member’s posts. If several members must be suspended, split the posts by member before scheduling.',
  'kasl.legalRequests.split.moves': 'Posts moving to the new request',
  'kasl.legalRequests.split.stays': 'Posts staying in this request',
  'kasl.legalRequests.split.unchanged':
    'The posts of both requests all stay hidden. The posts of a request are restored only when you record a withdrawal or result on it.',
  'kasl.legalRequests.split.done.blocked':
    'The posts were split. The moved posts are in new request {id}, and all posts are still hidden. To restore only the moved posts, record the withdrawal or result on request {id}.',
  'kasl.legalRequests.split.targets': 'Posts to move to a new request',
  'kasl.legalRequests.split.targets.help': 'Leave at least one post in this request.',
  'kasl.legalRequests.split.confirm':
    'Move {count} selected posts to a new request and leave {rest} in this one. Split requests cannot be merged again.',
  'kasl.legalRequests.split.done': 'The posts were split. The moved posts are in new request {id}.',
  'kasl.legalRequests.split.open': 'View request {id}',
  'kasl.legalRequests.error.splitTargets':
    'Select at least one post to move and leave at least one in this request.',
  'kasl.legalRequests.event.SPLIT': 'Posts split',
  'kasl.legalRequests.event.SUSPENSION_ELSEWHERE':
    'Posts split; the suspension is under another request',
  'kasl.legalRequests.eventDetail.splitWith': 'request {id}',

  // 기록하기 전에 어느 글이 다시 공개되고 어느 글이 계속 가려지는지 알린다
  'kasl.legalRequests.outcome.restore': 'Posts restored when you record this',
  'kasl.legalRequests.outcome.remove': 'Posts deleted when you record this',
  'kasl.legalRequests.outcome.keep': 'Posts that stay hidden',
  'kasl.legalRequests.outcome.keep.request':
    'Posts that stay hidden (request {id} received together)',
  'kasl.legalRequests.outcome.restore.other':
    'Posts also hidden by another report or request are not restored by this record.',
  'kasl.legalRequests.outcome.partial':
    'If this applies to only some posts, split the posts before recording. When you go to Split posts, what you entered here is not saved.',
  'kasl.legalRequests.field.reportedTogether':
    'The result is reported once per document, so the same day is recorded on the other requests received together.',
  'kasl.legalRequests.field.submittedTogether':
    'The posts of the other requests received together were in the same submission',
  'kasl.legalRequests.field.submittedTogether.help':
    'If selected, the day is recorded on the other open requests, and the authors of those posts are also told by email that their information was provided.',

  // 되돌릴 수 없는 일의 확인
  'kasl.legalRequests.action.REMOVE.confirm.title': 'Delete posts',
  'kasl.legalRequests.action.REMOVE.confirm.body':
    'The posts this request targets are deleted and the request is closed. Deleted posts cannot be restored.',
  'kasl.legalRequests.copy.confirm.REQUEST.title': 'Send a copy of the request',
  'kasl.legalRequests.copy.confirm.REQUEST.body':
    'The stored request is attached to an email and sent to the poster. A sent email cannot be recalled.',
  'kasl.legalRequests.copy.confirm.RESUME_REQUEST.title': 'Send a copy of the resumption request',
  'kasl.legalRequests.copy.confirm.RESUME_REQUEST.body':
    'The stored resumption request is attached to an email and sent to the rights claimant. A sent email cannot be recalled.',
  'kasl.legalRequests.copy.confirm.submit': 'Send the copy',
  'kasl.legalRequests.suspension.confirm.mail':
    "The notice below is emailed to the member's account address and the suspension is scheduled. After that, the notice cannot be recalled and the suspension period cannot be changed. The scheduled suspension is cancelled only when you record that the agency withdrew its request.",
  'kasl.legalRequests.suspension.confirm.manual':
    'The notice is recorded as given by the method below and the suspension is scheduled. After saving, the suspension period cannot be changed. The scheduled suspension is cancelled only when you record that the agency withdrew its request.',
  'kasl.legalRequests.suspension.preview.noticedOn': 'Notified on',
};
