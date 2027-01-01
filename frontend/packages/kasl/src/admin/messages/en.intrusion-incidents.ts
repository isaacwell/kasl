/** 침해사고 기록 화면의 문구. 신고할 곳과 의무의 설명은 유출 사고 화면의 문구(`kasl.privacyIncidents.*`)를 함께 사용한다 */
export const enIntrusionIncidents = {
  'kasl.intrusionIncidents.title': 'Intrusion records',
  'kasl.intrusionIncidents.new': 'Record an intrusion',
  'kasl.intrusionIncidents.detail.title': 'Intrusion',
  'kasl.intrusionIncidents.description':
    'Record the report, the notice to users and the relief report for intrusions such as hacking, malware, defacement and denial of service, together with their deadlines. Super administrators only.',
  'kasl.intrusionIncidents.scope.subject': 'What an intrusion is',
  'kasl.intrusionIncidents.scope':
    'An intrusion is an incident caused by an attack on a network or information system. Do not record outages that were not caused by an attack, such as configuration mistakes or equipment failure.',
  'kasl.intrusionIncidents.scope.basis.article': 'Article 2 (1) 7',
  'kasl.intrusionIncidents.scope.basis.summary':
    'An intrusion is a situation caused by attacking a network or a related information system by means such as hacking, computer viruses, logic bombs, mail bombs, denial of service or high-power electromagnetic waves, or by installing a program or device that gives access by bypassing normal protection and authentication.',
  'kasl.intrusionIncidents.scope.privacy':
    'If personal data was or may have been lost, stolen, leaked, forged, altered or damaged, also record it in Breach incidents. Notifying data subjects and reporting to the Personal Information Protection Commission are separate duties.',
  'kasl.intrusionIncidents.scope.privacy.link': 'View breach incidents',
  'kasl.intrusionIncidents.noPersonalData':
    'Do not enter personal data such as the names or contact details of users here. Enter only how many people and what kinds of information.',
  'kasl.intrusionIncidents.retention':
    'Records of closed intrusions are deleted automatically after {years} years. They are kept as long as a linked breach incident is kept.',
  'kasl.intrusionIncidents.retention.more':
    'The law sets no retention period, so the period chosen when the site was built is used. Ask the site developer to change it.',
  'kasl.intrusionIncidents.list.caption': 'Intrusions',
  'kasl.intrusionIncidents.list.summary': '{total} in total, most recently discovered first.',
  'kasl.intrusionIncidents.list.empty': 'No intrusions recorded.',
  'kasl.intrusionIncidents.list.report.pending': '{hours} hours left',
  'kasl.intrusionIncidents.list.report.soon': 'Less than 1 hour left',
  'kasl.intrusionIncidents.list.report.overdue': 'Report overdue',
  'kasl.intrusionIncidents.list.notice.pending': 'Needed, not yet',
  'kasl.intrusionIncidents.list.relief.pending': 'Submit by {date}',
  'kasl.intrusionIncidents.list.relief.overdue': 'Submission overdue',
  'kasl.intrusionIncidents.list.relief.none': 'Not applicable',
  'kasl.intrusionIncidents.notFound.title': 'Intrusion not found',
  'kasl.intrusionIncidents.notFound.body': 'The address is wrong or the intrusion does not exist.',
  'kasl.intrusionIncidents.status.OPEN.description':
    'This intrusion is being handled. Close it after the report, the notice to users and the relief report are done and the prevention measures are entered.',
  'kasl.intrusionIncidents.status.CLOSED.description':
    'This intrusion is closed. Reopen it to make changes.',

  // Recording
  'kasl.intrusionIncidents.new.description':
    'Record an intrusion as soon as you learn of it. The 24-hour report deadline is counted from the time it became known.',
  'kasl.intrusionIncidents.new.guide.title': 'Start with what you know',
  'kasl.intrusionIncidents.new.guide.body':
    'You enter the cause, the damage and the response after recording. Recording does not report the intrusion to the Ministry of Science and ICT or the Korea Internet & Security Agency, and does not notify users.',
  'kasl.intrusionIncidents.new.fromPrivacy.title': 'Filled in from the breach incident',
  'kasl.intrusionIncidents.new.fromPrivacy.body':
    'The name, when and how it became known, and the intrusion report were filled in from the breach incident "{title}". Recording links the two, and the intrusion report of the breach incident moves to this record. The link cannot be undone.',
  'kasl.intrusionIncidents.new.fromPrivacy.unavailable.title':
    'An intrusion cannot be recorded from this breach incident',
  'kasl.intrusionIncidents.new.fromPrivacy.unavailable.body':
    'The breach incident is already linked to an intrusion record, is closed, or has "No" for unlawful external access.',
  'kasl.intrusionIncidents.new.fromPrivacy.back': 'Back to the breach incident',
  'kasl.intrusionIncidents.open.action': 'Record the intrusion',
  'kasl.intrusionIncidents.opened': 'The intrusion was recorded. Check the report deadline.',

  // Fields
  'kasl.intrusionIncidents.field.title': 'Name',
  'kasl.intrusionIncidents.field.title.help':
    'Tells intrusions apart in the list and in alerts. For example: Home page defaced',
  'kasl.intrusionIncidents.field.knownAt': 'Became known at',
  'kasl.intrusionIncidents.field.knownAt.help':
    'When you first learned of the intrusion. The report deadline is counted from this time.',
  'kasl.intrusionIncidents.field.knownAt.help.basis.article': 'Article 48-3 (1)',
  'kasl.intrusionIncidents.field.knownAt.help.basis.summary':
    'An information and communications service provider must report an intrusion to the Minister of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware of it.',
  'kasl.intrusionIncidents.field.knownHow': 'How it became known',
  'kasl.intrusionIncidents.field.knownHow.help':
    'Who noticed what. It is kept as the ground for the time it became known.',
  'kasl.intrusionIncidents.field.occurredNote': 'When it happened',
  'kasl.intrusionIncidents.field.occurredNote.help':
    'When the intrusion happened. If you do not know exactly, enter the estimated period and why. Required before closing.',
  'kasl.intrusionIncidents.field.cause': 'Cause',
  'kasl.intrusionIncidents.field.cause.help':
    'Which attack got in and how. Required before closing.',
  'kasl.intrusionIncidents.field.damage': 'Damage',
  'kasl.intrusionIncidents.field.damage.help':
    'Which pages, servers or information were harmed and how. Required before closing.',
  'kasl.intrusionIncidents.field.response': 'Response',
  'kasl.intrusionIncidents.field.response.help':
    'What has been done so far, such as blocking access, fixing the weakness and restoring. Required before closing.',
  'kasl.intrusionIncidents.field.facts.basis.article': 'Article 58-8 (1), Article 58-9 (2)',
  'kasl.intrusionIncidents.field.facts.basis.summary':
    'When and why the intrusion happened, the damage and the response are what you report to the Minister of Science and ICT or the Korea Internet & Security Agency, and also what you tell users.',
  'kasl.intrusionIncidents.field.prevention': 'Prevention measures',
  'kasl.intrusionIncidents.field.prevention.help':
    'The result of analysing the cause and what was done to prevent the same incident. Required before closing.',
  'kasl.intrusionIncidents.field.prevention.help.basis.article': 'Article 48-4 (1)',
  'kasl.intrusionIncidents.field.prevention.help.basis.summary':
    'Anyone who operates a network must, when an intrusion occurs, analyse its cause and take the measures needed to respond, recover and prevent recurrence so that the harm does not spread.',

  // Outage
  'kasl.intrusionIncidents.outage.legend': 'Service outage',
  'kasl.intrusionIncidents.field.outage': 'Did the service fail or stop?',
  'kasl.intrusionIncidents.field.outage.short': 'Service failure or stoppage',
  'kasl.intrusionIncidents.field.outage.help':
    'Whether the site or a feature could not be used because of the intrusion. If it lasted {hours} hours or more, users must be notified.',
  'kasl.intrusionIncidents.field.outage.help.basis.article': 'Article 58-9 (1) 1',
  'kasl.intrusionIncidents.field.outage.help.basis.summary':
    'An intrusion during which the service failed or stopped for two hours or more is one that users must be notified of.',
  'kasl.intrusionIncidents.outage.YES': 'Yes',
  'kasl.intrusionIncidents.outage.NO': 'No',
  'kasl.intrusionIncidents.field.outageFrom': 'Outage started at',
  'kasl.intrusionIncidents.field.outageFrom.help':
    'Used to work out how long it lasted. If you do not know exactly, enter your estimate.',
  'kasl.intrusionIncidents.field.outageUntil': 'Outage ended at',
  'kasl.intrusionIncidents.field.outageUntil.help':
    'Leave it empty while the outage goes on and enter it when it ends. Required before closing.',
  'kasl.intrusionIncidents.outage.duration':
    'The failure or stoppage lasted {hours} hours {minutes} minutes.',
  'kasl.intrusionIncidents.outage.ongoing':
    'The failure or stoppage has been going on for {hours} hours {minutes} minutes.',

  // User information
  'kasl.intrusionIncidents.impact.legend': 'Effect on user information',
  'kasl.intrusionIncidents.field.userInfoImpact': 'Was user information affected?',
  'kasl.intrusionIncidents.field.userInfoImpact.short': 'Effect on user information',
  'kasl.intrusionIncidents.field.userInfoImpact.help':
    'Whether user information was or may have been lost, stolen, leaked, altered, damaged or misused. Used to decide whether users must be notified.',
  'kasl.intrusionIncidents.field.userInfoImpact.help.basis.article': 'Article 58-9 (1) 2',
  'kasl.intrusionIncidents.field.userInfoImpact.help.basis.summary':
    'An intrusion in which user information was or may have been lost, stolen, leaked, altered, damaged or misused is one that users must be notified of.',
  'kasl.intrusionIncidents.impact.NONE': 'No',
  'kasl.intrusionIncidents.impact.NONE.help':
    'You confirmed that user information was not affected.',
  'kasl.intrusionIncidents.impact.PERSONAL': 'Personal data was or may have been affected',
  'kasl.intrusionIncidents.impact.PERSONAL.help':
    'Also record it in Breach incidents. You can continue there from the screen after recording.',
  'kasl.intrusionIncidents.impact.OTHER':
    'User information other than personal data was or may have been affected, or user information was or may have been misused',
  'kasl.intrusionIncidents.impact.OTHER.help':
    'You must enter which information was affected and how.',
  'kasl.intrusionIncidents.impact.UNKNOWN': 'Being checked',
  'kasl.intrusionIncidents.impact.UNKNOWN.help':
    'Users must be notified even of a possibility. Change this to what you found before closing.',
  'kasl.intrusionIncidents.field.userInfoNote': 'What was affected',
  'kasl.intrusionIncidents.field.userInfoNote.help.PERSONAL':
    'Required if you close this without recording a breach incident: enter why. You can leave it empty if a breach incident is linked.',
  'kasl.intrusionIncidents.field.userInfoNote.help.OTHER':
    'Which user information was affected and how. Do not enter information about individual users.',
  'kasl.intrusionIncidents.field.userInfoNote.help.UNKNOWN':
    'You can enter what you have found so far. Do not enter information about individual users.',

  // Report
  'kasl.intrusionIncidents.report.legend': 'Intrusion report',
  'kasl.intrusionIncidents.field.reportStatus': 'Intrusion report',
  'kasl.intrusionIncidents.field.reportStatus.help':
    'Whether you reported it to the Ministry of Science and ICT or the Korea Internet & Security Agency. While it is "Not yet", super administrators are told the deadline on the dashboard and by email.',
  'kasl.intrusionIncidents.reportStatus.COVERED.help':
    'A notice or report of the intrusion was already made under another law. You must say which one. A personal data breach report must be made separately from the intrusion report, so it does not count.',
  'kasl.intrusionIncidents.field.reportedAt': 'Reported at',
  'kasl.intrusionIncidents.field.reportedAt.help':
    'When the report was filed. It shows whether you reported in time and sets the deadline for the relief report.',
  'kasl.intrusionIncidents.field.reportNote.REPORTED': 'Receipt number or note',
  'kasl.intrusionIncidents.field.reportNote.PENDING': 'Report note',
  'kasl.intrusionIncidents.field.reportNote.COVERED': 'The report that covers it',
  'kasl.intrusionIncidents.field.reportNote.NOT_APPLICABLE': 'Why it is not reported',
  'kasl.intrusionIncidents.field.reportNote.help.REPORTED':
    'Enter where you reported and the receipt number so that you can check later.',
  'kasl.intrusionIncidents.field.reportNote.help.PENDING':
    'Anything to keep while you prepare the report.',
  'kasl.intrusionIncidents.field.reportNote.help.COVERED':
    'Under which law, when and to whom the notice or report was made.',
  'kasl.intrusionIncidents.field.reportNote.help.NOT_APPLICABLE':
    'Why you confirmed that it is not an intrusion, or why this organization is not an information and communications service provider.',
  'kasl.intrusionIncidents.field.followUpReportNote': 'Additional reports',
  'kasl.intrusionIncidents.field.followUpReportNote.help':
    'Report facts you confirm after the first report within 24 hours of confirming them. Enter when and what you reported in addition.',
  'kasl.intrusionIncidents.field.followUpReportNote.help.basis.article': 'Article 58-8 (2)',
  'kasl.intrusionIncidents.field.followUpReportNote.help.basis.summary':
    'If further facts about the intrusion are confirmed after the report, they must be reported within 24 hours of being confirmed.',
  'kasl.intrusionIncidents.field.lateReason': 'Why the report was late',
  'kasl.intrusionIncidents.field.lateReason.help':
    'The report was made more than 24 hours after the intrusion became known. Enter why. The law sets no reason that extends this deadline.',

  // Notice to users
  'kasl.intrusionIncidents.notice.legend': 'Notice to users',
  'kasl.intrusionIncidents.notice.duty':
    'Tell users without delay about an intrusion that they must be notified of. The law does not set a number of days.',
  'kasl.intrusionIncidents.notice.voluntary':
    'Notifying users may not be a legal duty for this organization, but tell them without delay in the same way to limit the harm.',
  'kasl.intrusionIncidents.notice.target.title': 'Users must be notified',
  'kasl.intrusionIncidents.notice.target.OUTAGE':
    'The service failed or stopped for {hours} hours or more (Enforcement Decree Article 58-9 (1) 1).',
  'kasl.intrusionIncidents.notice.target.USER_INFO':
    'User information was or may have been affected (Enforcement Decree Article 58-9 (1) 2).',
  'kasl.intrusionIncidents.notice.noTarget':
    'With what you entered, neither the outage nor user information makes a notice necessary. Users must still be notified of a comparable intrusion that may seriously affect the protection of user information. The law sets no standard for this, so the site operator decides.',
  'kasl.intrusionIncidents.notice.noTarget.subject': 'When users must be notified',
  'kasl.intrusionIncidents.notice.noTarget.basis.article': 'Article 58-9 (1) 3',
  'kasl.intrusionIncidents.notice.noTarget.basis.summary':
    'Users must also be notified of an intrusion comparable to subparagraph 1 or 2 that may seriously affect the protection of user information.',
  'kasl.intrusionIncidents.notice.items.title': 'What to tell users',
  'kasl.intrusionIncidents.notice.items.what':
    'When and why the intrusion happened, and the damage',
  'kasl.intrusionIncidents.notice.items.response': 'What the site operator has done',
  'kasl.intrusionIncidents.notice.items.users': 'What users can do to reduce the harm',
  'kasl.intrusionIncidents.notice.items.relief': 'The relief offered to users',
  'kasl.intrusionIncidents.notice.items.contact': 'The department and contact for relief requests',
  'kasl.intrusionIncidents.notice.how':
    'Use letter, phone, email, text message or similar. If you have not confirmed when and why it happened or the damage, first tell users that it happened and what you know so far, and tell them the rest as soon as you confirm it. If you do not know how to contact users, post it on the website for at least 30 days.',
  'kasl.intrusionIncidents.notice.how.subject': 'How to tell users',
  'kasl.intrusionIncidents.notice.how.basis.article': 'Article 58-9 (2) to (5)',
  'kasl.intrusionIncidents.notice.how.basis.summary':
    'Sets what to tell, how to tell what is known first when something is unconfirmed, the means of notice, and posting on the website for at least 30 days when contact details are unknown.',
  'kasl.intrusionIncidents.field.userNoticeStatus': 'Notice to users',
  'kasl.intrusionIncidents.field.userNoticeStatus.help':
    'Whether users were told of the intrusion. If they must be notified and this is "Not yet", the dashboard shows an alert.',
  'kasl.intrusionIncidents.noticeStatus.NOTIFIED': 'Notified',
  'kasl.intrusionIncidents.noticeStatus.NOTIFIED.help': 'Enter when users were first told.',
  'kasl.intrusionIncidents.noticeStatus.PENDING': 'Not yet',
  'kasl.intrusionIncidents.noticeStatus.PENDING.help':
    'After telling users, enter when they were first told.',
  'kasl.intrusionIncidents.noticeStatus.COVERED': 'Covered by another notice',
  'kasl.intrusionIncidents.noticeStatus.COVERED.help':
    'A notice of the intrusion was already given under another law. You must say which one.',
  'kasl.intrusionIncidents.noticeStatus.NOT_REQUIRED': 'Notice not required',
  'kasl.intrusionIncidents.noticeStatus.NOT_REQUIRED.help':
    'You must enter why you decided that a notice is not required.',
  'kasl.intrusionIncidents.notice.covered.title':
    'Check how this differs from a personal data breach notice',
  'kasl.intrusionIncidents.notice.covered.body':
    'A personal data breach notice goes to data subjects; this notice goes to users. This notice must include what users can do, the relief offered, and the department and contact for relief requests. Check that all of these were told. Whether the other notice takes its place is for the site operator to decide. The law does not clearly say whether a breach notice can take its place.',
  'kasl.intrusionIncidents.notice.notRequired.title':
    'You chose not to notify, but users must be notified',
  'kasl.intrusionIncidents.notice.notRequired.provider':
    'Not notifying users of an intrusion they must be notified of can lead to an administrative fine of up to KRW 10 million. Enter in detail why you consider a notice not required.',
  'kasl.intrusionIncidents.notice.notRequired.voluntary':
    'With what you entered, users would have to be notified. Enter in detail why you will not notify them.',
  'kasl.intrusionIncidents.notice.notRequired.basis.article': 'Article 76 (4) 11-4',
  'kasl.intrusionIncidents.notice.notRequired.basis.summary':
    'Anyone who does not notify users of an intrusion is subject to an administrative fine of up to KRW 10 million.',
  'kasl.intrusionIncidents.field.userNoticedAt': 'First notified at',
  'kasl.intrusionIncidents.field.userNoticedAt.help':
    'When users were first told. If you posted it on the website, enter when the posting started.',
  'kasl.intrusionIncidents.field.userNoticeNote.NOTIFIED': 'What was told',
  'kasl.intrusionIncidents.field.userNoticeNote.PENDING': 'Notice note',
  'kasl.intrusionIncidents.field.userNoticeNote.COVERED': 'The notice that covers it',
  'kasl.intrusionIncidents.field.userNoticeNote.NOT_REQUIRED': 'Why a notice is not required',
  'kasl.intrusionIncidents.field.userNoticeNote.help.NOTIFIED':
    'How users were told and the main points. If you notified them again, enter when and what; if you posted it on the website, enter the address and the period.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.PENDING':
    'Anything to keep while you prepare the notice.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.COVERED':
    'Under which law, when and to whom the notice was given.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.NOT_REQUIRED':
    'Enter it in detail so that the ground for the decision can be checked later.',

  // Relief report
  'kasl.intrusionIncidents.relief.legend': 'Submitting the user relief report',
  'kasl.intrusionIncidents.relief.deadline':
    'The deadline is {date}: day {days} counted from the day after the report.',
  'kasl.intrusionIncidents.relief.covered':
    'The law does not say from when the 14 days are counted when another report takes its place, so no deadline is shown. It is safest to count 14 days from the day of the report that covers it. Enter your decision and the dates in the note.',
  'kasl.intrusionIncidents.field.reliefStatus': 'Relief report',
  'kasl.intrusionIncidents.field.reliefStatus.help':
    'Whether you submitted what was done to relieve users, who and how much it covered, and the results to the Minister of Science and ICT. While it is "Not yet", the dashboard shows an alert.',
  'kasl.intrusionIncidents.reliefStatus.SUBMITTED': 'Submitted',
  'kasl.intrusionIncidents.reliefStatus.SUBMITTED.help': 'Enter the date you submitted it.',
  'kasl.intrusionIncidents.reliefStatus.PENDING': 'Not yet',
  'kasl.intrusionIncidents.reliefStatus.PENDING.help':
    'After submitting, enter the date you submitted it.',
  'kasl.intrusionIncidents.reliefStatus.NOT_SUBMITTED': 'Will not submit',
  'kasl.intrusionIncidents.reliefStatus.NOT_SUBMITTED.help':
    'You must enter why it is not submitted.',
  'kasl.intrusionIncidents.relief.notSubmitted.title': 'You chose not to submit it',
  'kasl.intrusionIncidents.relief.notSubmitted.provider':
    'The law sets no case in which an information and communications service provider does not have to submit it. Enter in detail why it is not submitted.',
  'kasl.intrusionIncidents.field.reliefSubmittedOn': 'Submitted on',
  'kasl.intrusionIncidents.field.reliefSubmittedOn.help':
    'Used to check that it was submitted in time.',
  'kasl.intrusionIncidents.field.reliefExtended': 'Deadline extension',
  'kasl.intrusionIncidents.field.reliefExtended.help':
    'Whether the Minister of Science and ICT extended the deadline on application for an unavoidable reason. Alerts use the extended deadline.',
  'kasl.intrusionIncidents.reliefExtended.none': 'Not extended',
  'kasl.intrusionIncidents.reliefExtended.date': 'Extended',
  'kasl.intrusionIncidents.field.reliefExtendedUntil': 'Extended deadline',
  'kasl.intrusionIncidents.field.reliefExtendedUntil.help':
    'It can be extended only once, by up to {days} days from the original deadline.',
  'kasl.intrusionIncidents.field.reliefNote': 'Submission note',
  'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED': 'Why it is not submitted',
  'kasl.intrusionIncidents.field.reliefNote.help':
    'What you may need to check later, such as how you submitted it, the receipt number, or the date of the report that covers it.',
  'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED.help':
    'Enter it in detail so that the ground for the decision can be checked later.',

  // Checks before saving
  'kasl.intrusionIncidents.error.title': 'Enter the name.',
  'kasl.intrusionIncidents.error.knownAt':
    'Enter when the intrusion became known. It cannot be in the future.',
  'kasl.intrusionIncidents.error.knownHow': 'Enter how the intrusion became known.',
  'kasl.intrusionIncidents.error.outage': 'Choose whether the service failed or stopped.',
  'kasl.intrusionIncidents.error.outageFrom':
    'Enter when the outage started. It cannot be in the future.',
  'kasl.intrusionIncidents.error.outageUntil': 'The outage must end between its start and now.',
  'kasl.intrusionIncidents.error.userInfoImpact': 'Choose whether user information was affected.',
  'kasl.intrusionIncidents.error.userInfoNote':
    'Enter which user information was affected and how.',
  'kasl.intrusionIncidents.error.reportStatus': 'Choose whether you reported the intrusion.',
  'kasl.intrusionIncidents.error.reportedAt':
    'Enter when you reported it, between the time it became known and now.',
  'kasl.intrusionIncidents.error.reportNote.COVERED': 'Enter which report covers it.',
  'kasl.intrusionIncidents.error.reportNote.NOT_APPLICABLE': 'Enter why it is not reported.',
  'kasl.intrusionIncidents.error.lateReason': 'Enter why the report was late.',
  'kasl.intrusionIncidents.error.userNoticeStatus': 'Choose whether you notified users.',
  'kasl.intrusionIncidents.error.userNoticedAt':
    'Enter when users were first told, between the time it became known and now.',
  'kasl.intrusionIncidents.error.userNoticeNote.COVERED': 'Enter which notice covers it.',
  'kasl.intrusionIncidents.error.userNoticeNote.NOT_REQUIRED':
    'Enter why you consider a notice not required.',
  'kasl.intrusionIncidents.error.reliefSubmittedOn':
    'Enter the date you submitted it, between the day of the report and today.',
  'kasl.intrusionIncidents.error.reliefExtendedUntil':
    'Enter the extended deadline, between {from} and {until}.',
  'kasl.intrusionIncidents.error.reliefNote': 'Enter why it is not submitted.',

  // Detail
  'kasl.intrusionIncidents.clock.title': 'What to do and by when',
  'kasl.intrusionIncidents.clock.report.remaining': '{hours} hours left.',
  'kasl.intrusionIncidents.clock.report.soon': 'Less than 1 hour left.',
  'kasl.intrusionIncidents.clock.report.pending': 'Not reported yet',
  'kasl.intrusionIncidents.clock.report.overdue': 'The deadline has passed. Report it now',
  'kasl.intrusionIncidents.clock.report.done': 'Reported at {at}',
  'kasl.intrusionIncidents.clock.report.late': 'Reported at {at}, after the deadline',
  'kasl.intrusionIncidents.clock.notice.pending':
    'Users must be notified but have not been told yet',
  'kasl.intrusionIncidents.clock.notice.none': 'Recorded as not notified yet',
  'kasl.intrusionIncidents.clock.notice.elapsed':
    '{hours} hours have passed since the intrusion became known.',
  'kasl.intrusionIncidents.clock.notice.done': 'Users were first told at {at}',
  'kasl.intrusionIncidents.clock.relief.before':
    'Submit it within {days} days of the day you report the intrusion',
  'kasl.intrusionIncidents.clock.relief.notApplicable':
    'The intrusion is not reported, so there is nothing to submit',
  'kasl.intrusionIncidents.clock.relief.deadline': 'Submit by {date}',
  'kasl.intrusionIncidents.clock.relief.extended': 'Extended: submit by {date}',
  'kasl.intrusionIncidents.clock.relief.pending': 'Not submitted yet',
  'kasl.intrusionIncidents.clock.relief.overdue': 'The deadline has passed. Submit it now',
  'kasl.intrusionIncidents.clock.relief.done': 'Submitted on {date}',
  'kasl.intrusionIncidents.clock.relief.late': 'Submitted on {date}, after the deadline',
  'kasl.intrusionIncidents.section.info': 'Incident details',
  'kasl.intrusionIncidents.section.records': 'Report, notice and submission',
  'kasl.intrusionIncidents.edit': 'Edit the record',
  'kasl.intrusionIncidents.edit.title': 'Edit the intrusion record',
  'kasl.intrusionIncidents.edit.save': 'Save',
  'kasl.intrusionIncidents.saved': 'The intrusion record was saved.',
  'kasl.intrusionIncidents.missing': 'Not entered yet',

  // Linked breach incidents
  'kasl.intrusionIncidents.section.privacy': 'Linked breach incidents',
  'kasl.intrusionIncidents.privacy.none': 'No breach incident is linked.',
  'kasl.intrusionIncidents.privacy.help':
    'If personal data was or may have been lost, stolen, leaked, forged, altered or damaged, continue in Breach incidents. There you enter when the breach became known and who is affected.',
  'kasl.intrusionIncidents.privacy.needed.title': 'Also record a breach incident',
  'kasl.intrusionIncidents.privacy.needed.body':
    'You entered that personal data was affected, but no breach incident is linked. Data subjects may have to be notified within 72 hours, so record it in Breach incidents now.',
  'kasl.intrusionIncidents.privacy.start': 'Continue in Breach incidents',

  // Closing
  'kasl.intrusionIncidents.close.title': 'Close the intrusion',
  'kasl.intrusionIncidents.close.help':
    'Close it when the report, the notice to users, the relief report and the prevention measures are done. A closed record cannot be changed unless it is reopened.',
  'kasl.intrusionIncidents.close.description':
    'Records that this intrusion has been handled. No more deadline alerts are shown, and the record is deleted automatically after {years} years.',
  'kasl.intrusionIncidents.close.action': 'Close',
  'kasl.intrusionIncidents.close.done': 'The intrusion was closed.',
  'kasl.intrusionIncidents.close.blocked.title': 'Things to do before closing',
  'kasl.intrusionIncidents.blocker.OCCURRED_NOTE': 'Enter when it happened.',
  'kasl.intrusionIncidents.blocker.CAUSE': 'Enter the cause.',
  'kasl.intrusionIncidents.blocker.DAMAGE': 'Enter the damage.',
  'kasl.intrusionIncidents.blocker.RESPONSE': 'Enter the response.',
  'kasl.intrusionIncidents.blocker.OUTAGE_UNTIL': 'Enter when the outage ended.',
  'kasl.intrusionIncidents.blocker.USER_INFO_IMPACT':
    'The effect on user information is "Being checked". Change it to what you found.',
  'kasl.intrusionIncidents.blocker.PRIVACY_INCIDENT_MISSING':
    'Record the incident that affected personal data as a breach incident, or enter in "What was affected" why it is not recorded as one.',
  'kasl.intrusionIncidents.blocker.REPORT':
    'The intrusion report is "Not yet". Report it and enter when.',
  'kasl.intrusionIncidents.blocker.LATE_REASON': 'Enter why the report was late.',
  'kasl.intrusionIncidents.blocker.USER_NOTICE':
    'The notice to users is "Not yet". Notify them and enter when, or enter why a notice is not required.',
  'kasl.intrusionIncidents.blocker.RELIEF':
    'The relief report is "Not yet". Submit it and enter the date.',
  'kasl.intrusionIncidents.blocker.PREVENTION': 'Enter the prevention measures.',
  'kasl.intrusionIncidents.blocker.PRIVACY_INCIDENT_OPEN':
    'Close the linked breach incidents first.',
  'kasl.intrusionIncidents.reopen.title': 'Reopen',
  'kasl.intrusionIncidents.reopen.help':
    'Reopen it if you confirm new facts or need to correct the record. The automatic deletion period starts again when it is closed.',
  'kasl.intrusionIncidents.reopen.done': 'The intrusion was reopened. You can edit the record.',

  // Link on the breach incident screens
  'kasl.intrusionIncidents.link.linked.title': 'Linked to an intrusion record',
  'kasl.intrusionIncidents.link.linked.body':
    'The intrusion report, the notice to users and the relief report are kept in the intrusion record. Keep recording the notices to data subjects and the report to the Personal Information Protection Commission here.',
  'kasl.intrusionIncidents.link.open': 'View the intrusion record',
  'kasl.intrusionIncidents.link.create.help':
    'To keep the notice to users and the relief report with their deadlines, create an intrusion record. If you do not, only the intrusion report is recorded here.',
  'kasl.intrusionIncidents.link.create': 'Create an intrusion record',
  'kasl.intrusionIncidents.link.choose': 'Link to an existing intrusion record',
  'kasl.intrusionIncidents.link.dialog.description':
    'Links this breach incident to an intrusion record that is being handled. The link cannot be undone.',
  'kasl.intrusionIncidents.link.dialog.empty':
    'No intrusion record is being handled. Create a new intrusion record.',
  'kasl.intrusionIncidents.link.dialog.field': 'Intrusion record to link',
  'kasl.intrusionIncidents.link.dialog.field.help':
    'Choose the intrusion that caused this breach. After linking, the report deadline is counted from the time the chosen intrusion became known.',
  'kasl.intrusionIncidents.link.dialog.option': 'Became known at {at}, intrusion report: {status}',
  'kasl.intrusionIncidents.link.dialog.error': 'Choose the intrusion record to link.',
  'kasl.intrusionIncidents.link.dialog.moved':
    'The intrusion report entered in this breach incident ("{status}") moves to the intrusion record.',
  'kasl.intrusionIncidents.link.dialog.discarded':
    'The intrusion record already has a report ("{kept}"), so it stays. The report entered in this breach incident ("{status}") disappears from the screen and stays only in the audit log.',
  'kasl.intrusionIncidents.link.dialog.nothing':
    'This breach incident has no intrusion report to move. The report is kept in the intrusion record.',
  'kasl.intrusionIncidents.link.dialog.action': 'Link',
  'kasl.intrusionIncidents.link.done': 'Linked to the intrusion record.',
  'kasl.intrusionIncidents.link.fromIntrusion.title': 'Continuing from an intrusion record',
  'kasl.intrusionIncidents.link.fromIntrusion.body':
    'The name and how it became known were filled in from the intrusion "{title}". Opening the incident links the two. Enter when the breach became known: it may differ from when the intrusion became known.',
  'kasl.intrusionIncidents.link.fromIntrusion.unavailable.title':
    'You cannot continue from this intrusion record',
  'kasl.intrusionIncidents.link.fromIntrusion.unavailable.body':
    'The intrusion record is closed. Reopen it and try again.',
  'kasl.intrusionIncidents.link.fromIntrusion.back': 'Back to the intrusion record',
} as const;
