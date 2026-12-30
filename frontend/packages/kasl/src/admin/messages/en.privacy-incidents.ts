/** 유출 사고 화면의 문구. 회원·댓글 모듈의 메일 통지 화면도 공용 부품(받는 사람 수, 확인 대화상자)의 문구를 여기서 읽는다 */
export const enPrivacyIncidents = {
  'kasl.privacyIncidents.title': 'Breach incidents',
  'kasl.privacyIncidents.new': 'Open an incident',
  'kasl.privacyIncidents.detail.title': 'Breach incident',
  'kasl.privacyIncidents.formNotice.title': 'Notify form submitters by email',
  'kasl.privacyIncidents.description':
    'Records of personal data breaches (or possible breaches) from the moment you became aware through notification, reporting and closing. Each incident keeps its reports and deadlines, and can hold several notices per channel. Super administrators only.',
  'kasl.privacyIncidents.scope':
    'Also record the loss, theft, forgery, alteration or damage of personal data here, the same way as a leak ("leak, etc." in Article 23 (2) of the Personal Information Protection Act).',
  'kasl.privacyIncidents.retention':
    'Records of closed incidents are destroyed automatically after {years} years. Your organization chose this period when the site was built, and it is stated in the privacy policy.',
  'kasl.privacyIncidents.retention.more':
    'The period is set in the system settings and cannot be changed on this screen. To change it, ask the site developer and update the privacy policy as well.',
  'kasl.privacyIncidents.list.caption': 'Breach incidents',
  'kasl.privacyIncidents.list.summary': '{total} in total. Most recently discovered first.',
  'kasl.privacyIncidents.list.empty': 'No breach incidents have been recorded.',
  'kasl.privacyIncidents.notFound.title': 'Incident not found',
  'kasl.privacyIncidents.notFound.body': 'The address is wrong or the incident does not exist.',
  'kasl.privacyIncidents.people': '{count} people',
  'kasl.privacyIncidents.people.range': 'at least {count}, at most {most} people',
  'kasl.privacyIncidents.count': '{count}',
  'kasl.privacyIncidents.unknown': 'Unknown',
  'kasl.privacyIncidents.by': '{name}, {at}',
  'kasl.privacyIncidents.incident': 'Incident',
  'kasl.privacyIncidents.status.OPEN': 'Open',
  'kasl.privacyIncidents.status.CLOSED': 'Closed',
  'kasl.privacyIncidents.status.OPEN.description':
    'This incident is open. Notify, report, record what you did to limit the harm, then close it.',
  'kasl.privacyIncidents.status.CLOSED.description':
    'This incident is closed. The records are evidence of the response and cannot be edited. If more needs to be told, reopen the incident and send the notice.',

  'kasl.privacyIncidents.new.description':
    'As soon as you learn of a breach or possible breach, first tell the privacy officer and the person in charge of operations, then start a record right away. The deadline for notifying the data subjects is counted from the "became aware" time on this record.',
  'kasl.privacyIncidents.new.guide.title': 'Write what you know first',
  'kasl.privacyIncidents.new.guide.body':
    'Leave what you do not know yet as "Unknown" and update it later. For a breach, "Unknown" is treated as "Yes", so the incident counts as reportable. Starting this record does not report the incident to any authority. Once the record has started, the next screen shows where and by when to report, and you record there whether you did. Every change is kept in the audit log.',
  'kasl.privacyIncidents.open.action': 'Open the incident',
  'kasl.privacyIncidents.opened':
    'The incident record has been opened. Notify and report within the deadlines.',

  'kasl.privacyIncidents.field.title': 'Incident name',
  'kasl.privacyIncidents.field.title.help':
    'Enter the date and what happened briefly, so you can recognize it later. Do not put personal data in it. Example: March group email address exposure',
  'kasl.privacyIncidents.field.title.help.more':
    'The name that identifies this incident in lists and dashboard alerts. It is shown as is on several screens.',
  'kasl.privacyIncidents.field.kind': 'Type of incident',
  'kasl.privacyIncidents.field.kind.help':
    'What you tell the data subjects depends on whether a breach is confirmed or only possible.',
  'kasl.privacyIncidents.field.kind.help.more':
    'Article 39-2 of the Enforcement Decree of the Personal Information Protection Act sets out when a possible breach must be notified.',
  'kasl.privacyIncidents.field.kind.help.basis.article': 'Article 34 (1) and (2)',
  'kasl.privacyIncidents.field.kind.help.basis.summary':
    'When a breach becomes known, the data subjects must be told without delay (1); they must also be told when a possible breach set out by Presidential Decree becomes known (2).',
  'kasl.privacyIncidents.kind.BREACH': 'Breach',
  'kasl.privacyIncidents.kind.BREACH.help': 'A personal data breach has been confirmed.',
  'kasl.privacyIncidents.kind.POSSIBILITY': 'Possible breach',
  'kasl.privacyIncidents.kind.POSSIBILITY.help':
    'A breach may have happened. Notify the data subjects early, even before it is confirmed.',
  'kasl.privacyIncidents.field.knownAt': 'Became aware at',
  'kasl.privacyIncidents.field.knownAt.help':
    'When you first learned of the breach (or the possibility), in Korean time. The 72 hours for notifying the data subjects are counted from here. If the incident was recorded as a breach from the start, the 72 hours for reporting to the Personal Information Protection Commission are also counted from here.',
  'kasl.privacyIncidents.field.knownAt.help.basis.article': 'Article 39 (1), Article 40 (1)',
  'kasl.privacyIncidents.field.knownAt.help.basis.summary':
    'Within 72 hours of becoming aware of a breach, the data subjects must be notified and, where reporting applies, the Personal Information Protection Commission or the Korea Internet & Security Agency must be notified within the same time.',
  'kasl.privacyIncidents.field.breachConfirmedAt': 'Leak confirmed at',
  'kasl.privacyIncidents.field.breachConfirmedAt.help':
    'Enter when you confirmed that the possible leak was an actual leak. If the incident is reportable, report it to the Personal Information Protection Commission within 72 hours from this time. People already told of the possibility must get a leak notice within 72 hours from this time.',
  'kasl.privacyIncidents.field.breachConfirmedAt.help.basis.article':
    'Article 39 (1), Article 39-3 (2), Article 40 (1)',
  'kasl.privacyIncidents.field.breachConfirmedAt.help.basis.summary':
    'Data subjects must be told within 72 hours of becoming aware of a breach (Article 39 (1)), and a reportable breach must be reported within 72 hours (Article 40 (1)). If the breach is confirmed within the deadline for a possible breach notice, a breach notice must be given instead (Article 39-3 (2)).',
  'kasl.privacyIncidents.field.knownHow': 'How you became aware',
  'kasl.privacyIncidents.field.knownHow.help': 'Who told you or what you saw.',
  'kasl.privacyIncidents.field.knownHow.help.more':
    'If you cannot notify the data subjects within 72 hours you may need to prove when you actually became aware (Standard Personal Information Protection Guidelines, Article 26 (4)).',
  'kasl.privacyIncidents.field.occurredNote': 'When and how it happened',
  'kasl.privacyIncidents.field.occurredNote.help':
    'Write as much as you know about when and how it happened.',
  'kasl.privacyIncidents.field.occurredNote.help.more':
    'Leave it empty if unknown and update it once confirmed. You may tell the data subjects what is confirmed first and the rest as it is confirmed (Enforcement Decree of the Personal Information Protection Act, Article 39 (2)).',
  'kasl.privacyIncidents.field.affectedGroups': 'Affected groups of people',
  'kasl.privacyIncidents.field.affectedGroups.help':
    'Choose at least one. Each group is reached through a different channel (member email, form submitter email and so on), so the incident page suggests the matching channels.',
  'kasl.privacyIncidents.group.MEMBERS': 'Members',
  'kasl.privacyIncidents.group.FORM_SUBMITTERS': 'Form submitters (inquiries, applications)',
  'kasl.privacyIncidents.group.GUEST_COMMENTERS': 'Guest commenters',
  'kasl.privacyIncidents.group.REPORTERS': 'People who filed reports',
  'kasl.privacyIncidents.group.ADMINS': 'Administrators',
  'kasl.privacyIncidents.group.OTHER': 'Others',
  'kasl.privacyIncidents.field.subjectEstimate': 'Number of people (estimate)',
  'kasl.privacyIncidents.field.subjectEstimate.help':
    'Enter a number if you know it. A leak of 1,000 or more people must be reported to the Personal Information Protection Commission. The website is given under "Report to the Personal Information Protection Commission".',
  'kasl.privacyIncidents.field.subjectEstimate.help.more':
    'Count each person once. If this is empty or smaller than the number already sent a breach notice, the highest count from the notices decides whether the incident is reportable. People told only of a possible leak or of no leak are not in that count. It can be too high when the same people were notified more than once or have no known contact, so enter the number you confirmed.',
  'kasl.privacyIncidents.field.subjectEstimate.help.basis.article': 'Article 40 (1) item 1',
  'kasl.privacyIncidents.field.subjectEstimate.help.basis.summary':
    'A breach of the personal information of 1,000 or more data subjects must be reported within 72 hours.',
  'kasl.privacyIncidents.subjectEstimate.low':
    'Smaller than the number of people sent a breach notice ({people}). Check the actual number and correct it. Until then, the highest count from the notices decides whether the incident is reportable.',
  'kasl.privacyIncidents.field.sensitiveOrUnique.short':
    'Sensitive and unique identifying information',
  'kasl.privacyIncidents.field.sensitiveOrUnique':
    'Does it include sensitive or unique identifying information?',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help':
    'Health, beliefs, resident registration numbers and the like must be reported to the Personal Information Protection Commission even for one person.',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.article': 'Article 40 (1) item 2',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.summary':
    'A breach of sensitive or unique identifying information must be reported regardless of the number of people.',
  'kasl.privacyIncidents.field.externalIntrusion.short': 'Illegal outside access',
  'kasl.privacyIncidents.field.externalIntrusion': 'Was it caused by unauthorized external access?',
  'kasl.privacyIncidents.field.externalIntrusion.help':
    'If it was hacking or other unauthorized external access, report to the Personal Information Protection Commission even for one person and also file an intrusion report within 24 hours.',
  'kasl.privacyIncidents.field.externalIntrusion.help.more':
    'The intrusion report is required by Article 48-3 (1) of the Act on Promotion of Information and Communications Network Utilization and Information Protection.',
  'kasl.privacyIncidents.field.externalIntrusion.help.basis.article': 'Article 40 (1) item 3',
  'kasl.privacyIncidents.field.externalIntrusion.help.basis.summary':
    'A breach caused by unauthorized external access must be reported regardless of the number of people.',
  'kasl.privacyIncidents.answer.YES': 'Yes',
  'kasl.privacyIncidents.answer.NO': 'No',
  'kasl.privacyIncidents.answer.UNKNOWN': 'Unknown',
  'kasl.privacyIncidents.answer.UNKNOWN.help': 'Treated as "Yes" until confirmed.',
  'kasl.privacyIncidents.field.status': 'Status',
  'kasl.privacyIncidents.field.notices': 'Notices',
  'kasl.privacyIncidents.field.createdBy': 'Opened by',
  'kasl.privacyIncidents.field.updatedBy': 'Last changed by',
  'kasl.privacyIncidents.field.closedAt': 'Closed at',

  'kasl.privacyIncidents.report.legend': 'Report to the Personal Information Protection Commission',
  'kasl.privacyIncidents.report.threshold.sensitive':
    'Being a user of this organization reveals sensitive information, so a breach of even one person must be reported to the Personal Information Protection Commission (or the Korea Internet & Security Agency) within 72 hours of becoming aware.',
  'kasl.privacyIncidents.report.threshold.sensitive.basis.article': 'Article 40 (1)',
  'kasl.privacyIncidents.report.threshold.sensitive.basis.summary':
    'A breach of 1,000 or more people, of sensitive or unique identifying information, or caused by unauthorized outside access must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency within 72 hours of becoming aware. No report is needed if recovery or deletion has made harm markedly unlikely.',
  'kasl.privacyIncidents.report.threshold.sensitive.more':
    'The duty to report is in Article 34 (4) of the Personal Information Protection Act; the cases and the deadline are in Article 40 (1) of its Enforcement Decree.',
  'kasl.privacyIncidents.report.threshold.general':
    'Report to the Personal Information Protection Commission (or the Korea Internet & Security Agency) within 72 hours of becoming aware if 1,000 or more people are affected, if sensitive or unique identifying information is included, or if the breach was caused by unauthorized outside access.',
  'kasl.privacyIncidents.report.threshold.general.basis.article': 'Article 40 (1)',
  'kasl.privacyIncidents.report.threshold.general.basis.summary':
    'A breach of 1,000 or more people, of sensitive or unique identifying information, or caused by unauthorized outside access must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency within 72 hours of becoming aware. No report is needed if recovery or deletion has made harm markedly unlikely.',
  'kasl.privacyIncidents.report.threshold.general.more':
    'The duty to report is in Article 34 (4) of the Personal Information Protection Act; the cases and the deadline are in Article 40 (1) of its Enforcement Decree.',
  'kasl.privacyIncidents.report.threshold.possibility':
    'While a leak is only possible, there is no duty to report to the Personal Information Protection Commission. If you confirm a leak, change the type of incident to "Breach" and, if it is reportable, report it within 72 hours of the confirmation. If you have already reported, choose "Reported" to record it.',
  'kasl.privacyIncidents.place.report.subject': 'Where to report a personal information breach',
  'kasl.privacyIncidents.place.report':
    'Report on the Personal Information Portal (in Korean) under "QUICK 사업자" > "기타 서비스" > "개인정보 유출신고". The person reporting must verify their identity.',
  'kasl.privacyIncidents.place.report.link': 'Personal Information Portal (privacy.go.kr)',
  'kasl.privacyIncidents.place.report.more':
    'The report form asks for the items and scale of the leaked personal information, when and how it leaked, what data subjects can do to reduce harm, your response and remedies, the department and contact for damage reports, and the name, department, position and contact of the privacy officer and the person reporting. You can copy these from this incident record and the notices sent to data subjects. If the items or the circumstances are not confirmed yet, report what you know first and report the rest as soon as it is confirmed. While online reporting is suspended, submit it as described on the breach report page of the portal. If personal credit information of 10,000 or more people leaks from a bank, an insurance company or another organization supervised by the Financial Services Commission, it must be reported without delay to the Financial Services Commission or the Financial Supervisory Service (call 1332) (Credit Information Use and Protection Act, Article 39-4 (3)).',
  'kasl.privacyIncidents.place.report.basis.article': 'Article 28 (2) to (4)',
  'kasl.privacyIncidents.place.report.basis.summary':
    'The report is made with the breach report form (Form No. 1) and may be made through the Personal Information Portal (www.privacy.go.kr). If the details are not confirmed, report what is known first and report further details as soon as they are confirmed.',
  'kasl.privacyIncidents.place.intrusion.subject': 'Where to report an intrusion',
  'kasl.privacyIncidents.place.intrusion':
    'Report on Boho Nara of the Korea Internet & Security Agency (in Korean) under "침해사고 신고" > "신고하기". This is separate from the personal information breach report.',
  'kasl.privacyIncidents.place.intrusion.link': 'Boho Nara (boho.or.kr)',
  'kasl.privacyIncidents.place.intrusion.more':
    'The form asks for the type of incident, the company and the person reporting, the state of the incident and your response. If you need urgent help with hacking, call the Korea Internet & Security Agency consultation line 118 (urgent hacking and virus consultation is available 24 hours).',
  'kasl.privacyIncidents.field.reportStatus':
    'Report to the Personal Information Protection Commission',
  'kasl.privacyIncidents.field.reportStatus.help':
    'Record whether you reported on the Personal Information Portal. If you do not record it here, nobody will know when the deadline passes.',
  'kasl.privacyIncidents.field.reportStatus.help.more':
    'While it is "Not yet", the dashboard shows an alert with the deadline. If recovery, deletion or similar measures have made the risk substantially low, you may choose not to report (Enforcement Decree of the Personal Information Protection Act, Article 40 (1) proviso).',
  'kasl.privacyIncidents.field.reportStatus.help.basis.article': 'Article 40 (1)',
  'kasl.privacyIncidents.field.reportStatus.help.basis.summary':
    'A breach involving 1,000 or more people, sensitive or unique identifying information, or unauthorized external access must be reported within 72 hours. It need not be reported if the risk to the data subjects has become substantially low.',
  'kasl.privacyIncidents.reportStatus.REPORTED': 'Reported',
  'kasl.privacyIncidents.reportStatus.REPORTED.help': 'Already reported. Enter when.',
  'kasl.privacyIncidents.reportStatus.PENDING': 'Not yet',
  'kasl.privacyIncidents.reportStatus.PENDING.help':
    'Report within 72 hours, then use [Edit reports] to enter when you reported.',
  'kasl.privacyIncidents.reportStatus.PENDING.possibility': 'Not reported',
  'kasl.privacyIncidents.reportStatus.PENDING.possibility.help':
    'There is no duty to report before a leak is confirmed. If you confirm that nothing was leaked, you can close the incident without a report.',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED': 'Not reportable',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.help':
    'None of 1,000 or more people, sensitive or unique identifying information, or unauthorized external access applies. You must give the reason.',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked':
    'With the current answers this incident is reportable, so this cannot be chosen. It is reportable if it includes sensitive or unique identifying information, was caused by unauthorized external access, or affects 1,000 or more people. "Unknown" is treated as "Yes".',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked.sensitive':
    'Being a user of this organization reveals sensitive information, so a breach of even one person is reportable. This is why it cannot be chosen.',
  'kasl.privacyIncidents.reportStatus.MITIGATED': 'Not reported: risk substantially reduced',
  'kasl.privacyIncidents.reportStatus.MITIGATED.help':
    'The risk of harm has become substantially low, for example because the leaked data was recovered. The law gives no test for this, so you must describe what you did and why you judged so.',
  'kasl.privacyIncidents.field.reportedAt': 'Reported at',
  'kasl.privacyIncidents.field.reportedAt.help':
    'In Korean time, between the "became aware" time and now. If it was past the deadline, also give the reason for the delay.',
  'kasl.privacyIncidents.field.reportNote.REPORTED': 'Receipt number or note',
  'kasl.privacyIncidents.field.reportNote.REPORTED.help':
    'A receipt number or anything to check later. You can leave this empty.',
  'kasl.privacyIncidents.field.reportNote.PENDING': 'Note',
  'kasl.privacyIncidents.field.reportNote.PENDING.help':
    'How the report is progressing. You can leave this empty.',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED': 'Why it is not reportable',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED.help': 'The grounds of the judgment.',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED.help.more':
    'For example: fewer than 1,000 people, no sensitive or unique identifying information, and an internal mistake. This record shows the judgment in an audit.',
  'kasl.privacyIncidents.field.reportNote.MITIGATED': 'What you did and why',
  'kasl.privacyIncidents.field.reportNote.MITIGATED.help':
    'The measures (recovery, confirmed deletion and so on) and why you judged the risk substantially reduced.',
  'kasl.privacyIncidents.intrusion.legend': 'Intrusion report',
  'kasl.privacyIncidents.intrusion.duty':
    'Report intrusions such as hacking to the Ministry of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware.',
  'kasl.privacyIncidents.intrusion.duty.basis.article': 'Article 48-3 (1)',
  'kasl.privacyIncidents.intrusion.duty.basis.summary':
    'An information and communications service provider reports an intrusion to the Minister of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware of it.',
  'kasl.privacyIncidents.intrusion.voluntary':
    'Reporting an intrusion may not be a legal duty for this organization, but it follows the same procedure (report within 24 hours) to limit the harm.',
  'kasl.privacyIncidents.intrusion.voluntary.basis.article': 'Article 48-3 (1)',
  'kasl.privacyIncidents.intrusion.voluntary.basis.summary':
    'An information and communications service provider reports an intrusion to the Minister of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware of it.',
  'kasl.privacyIncidents.intrusion.voluntary.short':
    'May not be a legal duty for this organization, but follow the same procedure.',
  // User notice of intrusions (Network Act Article 48-3 (4), Enforcement Decree Article 58-9)
  'kasl.privacyIncidents.intrusion.userNotice.subject': 'Notifying users of an intrusion',
  'kasl.privacyIncidents.intrusion.userNotice':
    'For intrusions where user information was or may have been lost, stolen, leaked, altered, damaged or misused, or where the service failed or stopped for two hours or more, also notify the users without delay. If you cannot reach them, post it on the website for at least 30 days.',
  'kasl.privacyIncidents.intrusion.userNotice.voluntary':
    'This may not be a legal duty for this organization, but for intrusions where user information was or may have been lost, stolen, leaked, altered, damaged or misused, also notify the users without delay in the same way. If you cannot reach them, post it on the website for at least 30 days.',
  'kasl.privacyIncidents.intrusion.userNotice.more':
    'Tell users when and why it happened and what was affected, what you have done, what they can do to reduce harm, the remedies offered, and the department and contact for remedy requests. If you have not confirmed when it happened yet, tell them what you know first and the rest as soon as you confirm it. Use letter, phone, email, fax, text message, or similar (Article 58-9 of the Enforcement Decree of the Act on Promotion of Information and Communications Network Utilization and Information Protection). A notice already given under another law counts as this notice (latter part of Article 48-3(4) of the same Act). Check whether the personal data breach notice you gave also covered this notice (what users can do, the remedies, and the department for requests); whether that notice takes its place is for the site operator to judge.',
  'kasl.privacyIncidents.intrusion.userNotice.basis.article': 'Article 48-3 (4)',
  'kasl.privacyIncidents.intrusion.userNotice.basis.summary':
    'An information and communications service provider must notify the affected users without delay when an intrusion prescribed by Presidential Decree occurs. A notice already given under another law counts as this notice.',
  // Relief report after reporting an intrusion (Network Act Article 48-10 (2), Enforcement Decree Article 60-16)
  'kasl.privacyIncidents.intrusion.relief.subject': 'Submitting the user relief report',
  'kasl.privacyIncidents.intrusion.relief':
    'Within 14 days of the day you reported the intrusion, submit what you did to relieve users, who and how much it covered, and the results to the Minister of Science and ICT. If unavoidable, you can apply for one extension of up to 14 days.',
  'kasl.privacyIncidents.intrusion.relief.voluntary':
    'This may not be a legal duty for this organization. An information and communications service provider must submit what it did to relieve users, who and how much it covered, and the results to the Minister of Science and ICT within 14 days of the day it reported the intrusion.',
  'kasl.privacyIncidents.intrusion.relief.basis.article': 'Article 60-16',
  'kasl.privacyIncidents.intrusion.relief.basis.summary':
    'An information and communications service provider must submit the content, scope and results of its user relief measures to the Minister of Science and ICT within 14 days of the day it reported the intrusion (Article 48-10 (2) of the Act). If the Minister accepts an unavoidable reason, the period is extended once, by up to 14 days, on application.',
  'kasl.privacyIncidents.intrusion.conflict.COMMERCIAL':
    'The legal profile says "Not an information and communications service provider" for the chief information security officer, but the organization is for-profit, so this screen treats intrusion reports and user notices as legal duties. If you have confirmed that it is not a provider, choose "Not applicable" and enter the reason.',
  'kasl.privacyIncidents.intrusion.conflict.TELECOM':
    'An operator that has reported a value-added telecommunications business, or is exempt from reporting it, is an information and communications service provider (Article 2 (1) 3 of the Act on Promotion of Information and Communications Network Utilization and Information Protection). This does not match the answer for the chief information security officer ("Not an information and communications service provider"), so ask the site developer to check the settings.',
  'kasl.privacyIncidents.intrusion.conflict.link': 'View the legal profile',
  'kasl.privacyIncidents.intrusion.none': 'Not chosen yet',
  'kasl.privacyIncidents.field.intrusionReportStatus': 'Intrusion report',
  'kasl.privacyIncidents.field.intrusionReportStatus.help':
    'Required when external access is "Yes" or "Unknown".',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.more':
    'While it is "Not yet", the dashboard shows an alert with the 24-hour deadline. A notice or report already made under another law counts as this report (Article 48-3(1) of the Act on Promotion of Information and Communications Network Utilization and Information Protection, second sentence).',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.basis.article': 'Article 48-3 (1)',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.basis.summary':
    'An information and communications service provider must report an intrusion to the Minister of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware of it.',
  'kasl.privacyIncidents.intrusionStatus.REPORTED': 'Reported',
  'kasl.privacyIncidents.intrusionStatus.REPORTED.help': 'Enter when you reported.',
  'kasl.privacyIncidents.intrusionStatus.PENDING': 'Not yet',
  'kasl.privacyIncidents.intrusionStatus.PENDING.help':
    'Report within 24 hours and enter when you reported.',
  'kasl.privacyIncidents.intrusionStatus.COVERED': 'Covered by another report',
  'kasl.privacyIncidents.intrusionStatus.COVERED.help':
    'A report under another law takes its place. You must say which report.',
  'kasl.privacyIncidents.intrusionStatus.NOT_APPLICABLE': 'Not applicable',
  'kasl.privacyIncidents.intrusionStatus.NOT_APPLICABLE.help':
    'You confirmed that it is not an intrusion, or decided not to report because the operator is not an information and communications service provider. You must give the reason.',
  'kasl.privacyIncidents.field.intrusionReportedAt': 'Intrusion reported at',
  'kasl.privacyIncidents.field.intrusionReportNote.REPORTED': 'Receipt number or note',
  'kasl.privacyIncidents.field.intrusionReportNote.PENDING': 'Note',
  'kasl.privacyIncidents.field.intrusionReportNote.COVERED': 'The report that covers it',
  'kasl.privacyIncidents.field.intrusionReportNote.NOT_APPLICABLE': 'Why it does not apply',
  'kasl.privacyIncidents.field.intrusionReportNote.help':
    'Required for the covering report or the reason it does not apply. If reported, you can also enter a receipt number.',
  'kasl.privacyIncidents.field.lateReason': 'Reason for missing the deadline',
  'kasl.privacyIncidents.field.lateReason.help':
    'If a notice or report was late, give the justifiable reason.',
  'kasl.privacyIncidents.field.lateReason.help.breach':
    'If a breach notice to the data subjects was late, enter the urgent measures that were needed to stop the spread (blocking access, fixing a weakness, recovering or deleting the leaked data) or another unavoidable reason such as a natural disaster.',
  'kasl.privacyIncidents.field.lateReason.help.possibility':
    'If a possible breach notice to the data subjects was late, enter an unavoidable reason such as a natural disaster. The need for urgent measures is not accepted as a reason.',
  'kasl.privacyIncidents.field.lateReason.help.report':
    'If the report to the Personal Information Protection Commission was late, enter an unavoidable reason such as a natural disaster. The need for urgent measures is not accepted as a reason.',
  'kasl.privacyIncidents.field.lateReason.help.intrusion':
    'If the intrusion report was late, enter the reason. The law gives no reason that extends this deadline.',
  'kasl.privacyIncidents.field.lateReason.help.report.basis.article': 'Article 40 (1) proviso',
  'kasl.privacyIncidents.field.lateReason.help.report.basis.summary':
    'If reporting within 72 hours is impossible for unavoidable reasons such as a natural disaster, it may be done right after the reason is resolved.',
  'kasl.privacyIncidents.field.lateReason.help.more':
    'This record shows later that there was a reason.',
  'kasl.privacyIncidents.field.lateReason.help.basis.article':
    'Article 39 (1) proviso, Article 39-3 (1) proviso, Article 40 (1) proviso',
  'kasl.privacyIncidents.field.lateReason.help.basis.summary':
    'A breach notice may be delayed if urgent measures to stop the spread are needed or for unavoidable reasons such as a natural disaster. A possible breach notice and a report may be delayed only for unavoidable reasons such as a natural disaster. Either must be done right after the reason is resolved.',

  'kasl.privacyIncidents.clock.title': 'Deadlines',
  'kasl.privacyIncidents.clock.deadline': 'Deadline: {deadline}',
  'kasl.privacyIncidents.clock.notice': 'Notifying people',
  'kasl.privacyIncidents.clock.notice.basis':
    'Notify within 72 hours of becoming aware. If contacts are unknown, post on the homepage for at least 30 days.',
  'kasl.privacyIncidents.clock.notice.basis.basis.article': 'Article 39 (1) and (3)',
  'kasl.privacyIncidents.clock.notice.basis.basis.summary':
    'Data subjects must be told within 72 hours of becoming aware of a breach. If their contact details are unknown, posting on the website for at least 30 days can replace the notice.',
  'kasl.privacyIncidents.clock.notice.basis.more':
    'The duty to notify is in Article 34 (1) of the Personal Information Protection Act.',
  'kasl.privacyIncidents.clock.notice.done': 'First notice: {at}',
  'kasl.privacyIncidents.clock.notice.partial': 'No notice on record for: {groups}',
  'kasl.privacyIncidents.clock.notice.undelivered': 'None of the emails were sent to: {groups}',
  'kasl.privacyIncidents.clock.notice.pending': 'Not notified yet',
  'kasl.privacyIncidents.clock.notice.overdue': 'The deadline has passed. Notify now',
  'kasl.privacyIncidents.clock.breach': 'Leak notice after confirmation',
  'kasl.privacyIncidents.clock.breach.basis':
    'People told of the possible leak must get a leak notice within 72 hours of confirming it.',
  'kasl.privacyIncidents.clock.breach.basis.basis.article': 'Article 39 (1)',
  'kasl.privacyIncidents.clock.breach.basis.basis.summary':
    'Data subjects must be told within 72 hours of becoming aware of a breach.',
  'kasl.privacyIncidents.clock.breach.basis.more':
    "That the 72 hours run from the confirmation after a possible breach notice is explained in the Personal Information Protection Commission's breach response guide.",
  'kasl.privacyIncidents.clock.breach.done': 'Leak notice: {at}',
  'kasl.privacyIncidents.clock.breach.partial':
    'First leak notice: {at}. {count} of the people told of the possible leak have not been told the result yet',
  'kasl.privacyIncidents.clock.breach.partial.outside':
    'First leak notice: {at}. There is no email record of telling the result to {count} of the people told of the possible leak. You confirm at closing that a direct notice or website posting reached them',
  'kasl.privacyIncidents.clock.breach.pending': 'No leak notice yet',
  'kasl.privacyIncidents.possibility.next.title':
    'Tell people again once you know whether there was a leak',
  'kasl.privacyIncidents.possibility.next.body':
    'If you confirm a leak, change the type of incident to "Breach" in the incident details and enter when you confirmed it. If it is reportable, report it to the Personal Information Protection Commission within 72 hours of the confirmation. People already told of the possibility get a leak notice within 72 hours of the confirmation; if no one has been told yet, send a leak notice instead of a possible-leak notice by the deadline above.',
  'kasl.privacyIncidents.possibility.next.notLeaked':
    'If you confirm that nothing was leaked, tell the people who got the possible-leak notice right away.',
  'kasl.privacyIncidents.possibility.next.basis.article':
    'Article 39-3 (2) and (3), Article 40 (1)',
  'kasl.privacyIncidents.possibility.next.basis.summary':
    'If a breach is confirmed within the deadline, a breach notice must be given instead of a possible breach notice (Article 39-3 (2)). If it is confirmed after a possible breach notice that there was no breach, the data subjects must be told immediately (Article 39-3 (3)). A reportable breach must be reported within 72 hours of becoming aware of it (Article 40 (1)).',
  'kasl.privacyIncidents.clock.report': 'Report to the Personal Information Protection Commission',
  'kasl.privacyIncidents.clock.report.basis':
    'Report to the Personal Information Protection Commission or the Korea Internet & Security Agency within 72 hours of learning of the leak. If the incident was first recorded as a possible breach, the hours run from the confirmation.',
  'kasl.privacyIncidents.clock.report.basis.basis.article': 'Article 40 (1)',
  'kasl.privacyIncidents.clock.report.basis.basis.summary':
    'A breach of 1,000 or more people, of sensitive or unique identifying information, or caused by unauthorized outside access must be reported to the Personal Information Protection Commission or the Korea Internet & Security Agency within 72 hours of becoming aware. No report is needed if recovery or deletion has made harm markedly unlikely.',
  'kasl.privacyIncidents.clock.report.basis.more':
    'The duty to report is in Article 34 (4) of the Personal Information Protection Act; the cases and the deadline are in Article 40 (1) of its Enforcement Decree.',
  'kasl.privacyIncidents.clock.report.done': 'Reported: {at}',
  'kasl.privacyIncidents.clock.report.pending': 'Not reported yet',
  'kasl.privacyIncidents.clock.report.basis.possibility':
    'While a leak is only possible, there is no duty to report. If you confirm a leak, change the type of incident to "Breach". If it is reportable, report it within 72 hours of the confirmation.',
  'kasl.privacyIncidents.clock.report.notYetDue': 'No deadline before a leak is confirmed',
  'kasl.privacyIncidents.clock.report.overdue': 'The deadline has passed. Report now',
  'kasl.privacyIncidents.clock.intrusion': 'Intrusion report',
  'kasl.privacyIncidents.clock.intrusion.basis':
    'Report to the Ministry of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware.',
  'kasl.privacyIncidents.clock.intrusion.basis.basis.article': 'Article 48-3 (1)',
  'kasl.privacyIncidents.clock.intrusion.basis.basis.summary':
    'An information and communications service provider reports an intrusion to the Minister of Science and ICT or the Korea Internet & Security Agency within 24 hours of becoming aware of it.',
  'kasl.privacyIncidents.clock.intrusion.pending': 'Not reported yet',
  'kasl.privacyIncidents.clock.intrusion.overdue': 'The deadline has passed. Report now',
  'kasl.privacyIncidents.section.info': 'Incident',
  'kasl.privacyIncidents.section.report': 'Reports',
  'kasl.privacyIncidents.section.notices': 'Notices',
  'kasl.privacyIncidents.section.close': 'Closing',
  'kasl.privacyIncidents.unnotified.title.short': 'People without a notice record',
  'kasl.privacyIncidents.unnotified.title': 'Some affected groups have no notice on record',
  'kasl.privacyIncidents.unnotified.body':
    'There is no email notice on record for {groups}. Everyone whose information leaked must be told. Send a notice by email below, record a direct notice if you told them another way, or record a website posting if you do not know their contact details. If their information did not leak, edit the affected groups in the incident details.',
  'kasl.privacyIncidents.unnotified.body.basis.article': 'Article 34 (1)',
  'kasl.privacyIncidents.unnotified.body.basis.summary':
    'The people concerned must be told without delay once a leak is discovered. A website posting may replace the notice only with good reason, such as unknown contact details.',
  'kasl.privacyIncidents.undelivered.title.short': 'Groups whose emails were not sent',
  'kasl.privacyIncidents.undelivered.title':
    'For some affected groups, none of the emails could be sent',
  'kasl.privacyIncidents.undelivered.body':
    'Emails to {groups} were attempted, but not a single one could be sent, so these people have not been notified yet. Everyone whose information leaked must be told. Send the email to them again, record a direct notice if you told them another way, or record a website posting if you do not know their contact details.',
  'kasl.privacyIncidents.undelivered.outside':
    'Emails to {groups} were attempted, but not a single one could be sent. Check that the direct notice or website posting reached all of them.',
  'kasl.privacyIncidents.unknownContacts.title': 'Some people could not be notified by email',
  'kasl.privacyIncidents.unknownContacts.body':
    '{count} people could not be notified because there is no email address. Record a direct notice if you told them another way, or post on the website for at least 30 days and record the posting.',
  'kasl.privacyIncidents.awaiting.title':
    'Some people were told only of a possible leak and not of the result',
  'kasl.privacyIncidents.awaiting.body':
    '{count} of the people told of the possible leak by email have not been told the result yet. Send a breach notice to people whose data leaked, and a no-leak notice to people whose data you confirmed did not leak. If you told them another way, record the direct notice or the website posting. People who can no longer be told because their data was deleted are not counted.',
  'kasl.privacyIncidents.awaiting.body.possibility':
    '{count} of the people told of the possible leak by email have not been told the result yet. If you confirmed that nothing was leaked, send a no-leak notice. If you confirmed a leak, change the type of incident to "Breach" and then send a breach notice. People who can no longer be told because their data was deleted are not counted.',
  'kasl.privacyIncidents.awaiting.body.outside':
    'There is no email record of telling the result to {count} of the people told of the possible leak by email. A direct notice or website posting of the result is on record, but who received it cannot be counted. If all of them were told, there is nothing more to do; you confirm it at closing. If anyone was not told, send a breach notice or a no-leak notice.',
  'kasl.privacyIncidents.info.edit': 'Edit the incident',
  'kasl.privacyIncidents.info.save': 'Save the incident',
  'kasl.privacyIncidents.info.saved': 'The incident has been updated. It is in the audit log.',
  'kasl.privacyIncidents.report.edit': 'Edit reports',
  'kasl.privacyIncidents.report.save': 'Save reports',
  'kasl.privacyIncidents.report.saved': 'The reports have been updated. It is in the audit log.',
  'kasl.privacyIncidents.report.nowRequired.badge': 'Now reportable',
  'kasl.privacyIncidents.report.nowRequired.title': 'This incident is now reportable',
  'kasl.privacyIncidents.report.nowRequired':
    'It was recorded as "Not reportable", but the records have changed since then, for example because a breach notice was sent to more people, and it is now reportable. Report it to the Personal Information Protection Commission or the Korea Internet & Security Agency, then update the report record. If the same people were counted more than once, correct the number of people in the incident details to the number you confirmed.',

  'kasl.privacyIncidents.notices.caption': 'Notices for this incident',
  'kasl.privacyIncidents.channel.already':
    '{total} notices already recorded, the last at {at}. Check that you are not sending the same notice again.',
  'kasl.privacyIncidents.notices.summary':
    '{total} in all. People to notify: {people}. In the order sent.',
  'kasl.privacyIncidents.notices.summary.failed':
    '{total} in all. People to notify: {people}, of whom {failed} emails could not be sent. In the order sent.',
  'kasl.privacyIncidents.notices.summary.undelivered':
    '{total} in all. Not a single email was sent, so nobody has been notified. In the order sent.',
  'kasl.privacyIncidents.notices.counting.title': 'How the people to notify are counted',
  'kasl.privacyIncidents.notices.counting':
    'A person is counted once even if several emails were sent the same way. Across different ways and direct notices, it is not known whether the same people were notified, so the lowest count (all overlap) and the highest count (none overlap) are both shown.',
  'kasl.privacyIncidents.notices.counting.more':
    'Direct notices count the number the administrator entered. Direct notices without a number and website postings are not counted, because it is not known how many people saw them. The people to notify by email include those whose email is still being sent or failed. Notices of which not a single email was sent are not counted. "Sent" means that the email service accepted the email. This screen cannot tell whether it reached the inbox. Whether the incident is reportable is decided by the number of people in the incident details. If it is empty or smaller than the number of people sent a breach notice, the highest count of people sent a breach notice is used, plus those a breach notice could not be sent to because their contact was unknown. People whose email failed are included, because their information was leaked too.',
  'kasl.privacyIncidents.notices.empty':
    'No notices yet. Add one with an email channel below or by recording a direct notice or homepage posting.',
  'kasl.privacyIncidents.notices.sentAt': 'Notified at',
  'kasl.privacyIncidents.notices.channel': 'Channel',
  'kasl.privacyIncidents.notices.recipients': 'People to notify',
  'kasl.privacyIncidents.notices.recipients.none': 'Not countable (posting)',
  'kasl.privacyIncidents.notices.detail': 'Method and audience',
  'kasl.privacyIncidents.notices.createdBy': 'Recorded by',
  'kasl.privacyIncidents.notices.items.header': 'Text used',
  'kasl.privacyIncidents.notices.items': 'View the text used',
  'kasl.privacyIncidents.notices.posting': '{location} ({from} to {until})',
  'kasl.privacyIncidents.notices.unknown': '{count} without contact',
  'kasl.privacyIncidents.notices.mail.pending': '{count} being sent',
  'kasl.privacyIncidents.notices.mail.sent': '{count} sent',
  'kasl.privacyIncidents.notices.mail.failed': '{count} failed',
  'kasl.privacyIncidents.mailPending.body':
    '{count} emails to the people affected are still being sent. Emails that cannot be sent are retried for up to 5 days. If the email service has a daily sending limit, this can take several days. If the emails may not go out before the notice deadline, tell the people who have not got them directly by text message, phone or letter and record it.',
  'kasl.privacyIncidents.mailPending.body.closed':
    '{count} emails to the people affected are still being sent. Emails that cannot be sent are retried for up to 5 days, and if they still fail, the to-do list on the dashboard tells the administrators. If they may not go out before the notice deadline, reopen the incident, tell the people who have not got them directly by text message, phone or letter and record it. Then close the incident again.',
  'kasl.privacyIncidents.mailPending.refresh': 'Refresh the results',
  'kasl.privacyIncidents.mailPending.refreshing': 'Loading the results.',
  'kasl.privacyIncidents.mailPending.refreshed':
    'Checked at {time}. {count} emails to the people affected are still being sent.',
  'kasl.privacyIncidents.mailPending.finished':
    'Checked at {time}. No emails to the people affected are waiting to be sent any more.',
  'kasl.privacyIncidents.mailPending.finished.failed':
    'Checked at {time}. Sending has finished, but {count} emails could not be sent to the people affected.',
  'kasl.privacyIncidents.mailFailed.title': 'Some emails to the people affected could not be sent',
  'kasl.privacyIncidents.mailFailed.body':
    '{count} emails could not be sent. There is no record yet that everyone who should have got them was told in another way. Those who were not told in another way have not been notified. Use [Show who was not reached] in the notices above to see who they are. Then check the mail settings and send the email again, or tell them directly by text message, phone or letter and record it.',
  'kasl.privacyIncidents.mailFailed.closed':
    '{count} emails that were still being sent when this incident was closed could not be sent. Those who were not told in another way have not been notified. Use [Show who was not reached] in the notices above to see who they are. Reopen the incident, tell those people directly by text message, phone or letter and record it, or send the email again. Then close the incident again.',
  'kasl.privacyIncidents.mailFailed.resend':
    'If you send to the same group again, people whose email was already sent will be sent it once more.',
  'kasl.privacyIncidents.mailFailed.resend.notLeaked':
    'If you send the no-leak notice again, people whose email was already sent are left out. Once 30 days have passed since it was first sent, it is no longer known who did not get it and the email cannot be sent to them again, so tell them by text message, phone or letter.',
  'kasl.privacyIncidents.list.mailFailed': '{count} emails failed',
  'kasl.privacyIncidents.list.mailPending': '{count} emails being sent',
  'kasl.privacyIncidents.failedPeople.open': 'Show who was not reached',
  'kasl.privacyIncidents.failedPeople.title': 'People the notice email could not be sent to',
  'kasl.privacyIncidents.failedPeople.description':
    'The notice email sent on {at} could not be sent to these people. Those who were not told in another way have not been notified, so tell them directly by text message, phone or letter and enter it under "Record a direct notice" on the incident screen. The people shown here are recorded in the personal data access log.',
  'kasl.privacyIncidents.failedPeople.reauth':
    'You need to verify your identity to see who was not reached. Press Try again and verify with your passkey.',
  'kasl.privacyIncidents.failedPeople.closed':
    'You cannot add records to a closed incident. If you still need to record that you told these people directly, reopen it first, record the notice and close it again.',
  'kasl.privacyIncidents.failedPeople.contact':
    'Open a record to see whether it has another contact, such as a phone number. Guest comments have no contact other than the email. For people whose contact is unknown, posting on the website for at least {days} days can replace the notice.',
  'kasl.privacyIncidents.failedPeople.contact.basis.article': 'Article 39 (3), Article 39-3 (4)',
  'kasl.privacyIncidents.failedPeople.contact.basis.summary':
    'If there is a legitimate reason, such as not knowing how to contact the person, posting on the website for 30 days or more can replace the notice.',
  'kasl.privacyIncidents.failedPeople.caption': 'People the email could not be sent to',
  'kasl.privacyIncidents.failedPeople.summary': '{total} in all',
  'kasl.privacyIncidents.failedPeople.empty': 'Nobody could be found.',
  'kasl.privacyIncidents.failedPeople.email': 'Email',
  'kasl.privacyIncidents.failedPeople.records': 'Records the notice was based on',
  'kasl.privacyIncidents.failedPeople.addressChanged': 'Email changed after the notice',
  'kasl.privacyIncidents.failedPeople.record.member': 'Member {name} (member number {id})',
  'kasl.privacyIncidents.failedPeople.record.form-submission': '{name}, submission {id} ({date})',
  'kasl.privacyIncidents.failedPeople.record.comment': 'Guest comment {id} by {name} ({date})',
  'kasl.privacyIncidents.failedPeople.record.other': 'Record {id}',
  'kasl.privacyIncidents.failedPeople.record.more': '{count} more',
  'kasl.privacyIncidents.failedPeople.unmatched':
    'For {count} of the emails that could not be sent, the person cannot be determined, because after the notice the member withdrew, the form submission or comment was deleted, or the member changed the email. For people whose contact was deleted, post the notice on the website for at least {days} days.',
  'kasl.privacyIncidents.failedPeople.unmatched.changed':
    'People who changed their email after the notice are marked "Email changed after the notice". It is not known whether the email was sent to them, so tell them as well.',
  'kasl.privacyIncidents.failedPeople.forgotten':
    'More than 30 days have passed since the emails were sent, so it is no longer known who was not reached. Tell everyone this notice was for directly by text message, phone or letter. For people whose contact is unknown, post the notice on the website for at least {days} days.',
  'kasl.privacyIncidents.failedPeople.forgotten.resend':
    'You can also send the email to the same people again. People whose email was already sent will be sent it once more.',
  'kasl.privacyIncidents.channel.MANUAL': 'Direct notice',
  'kasl.privacyIncidents.channel.POSTING': 'Website posting',
  'kasl.privacyIncidents.noticeKind': 'Type of notice',
  'kasl.privacyIncidents.noticeKind.recording.help':
    'Choose whether this is the first notice or a follow-up.',
  'kasl.privacyIncidents.noticeKind.help.more':
    'Follow-up notices are required by Article 39 (2) and notices that no breach occurred by Article 39-3 (3) of the Enforcement Decree of the Personal Information Protection Act.',
  'kasl.privacyIncidents.noticeKind.help.basis.article': 'Article 34 (1) and (2)',
  'kasl.privacyIncidents.noticeKind.help.basis.summary':
    'When a breach becomes known, the data subjects must be told without delay (1); they must also be told when a possible breach set out by Presidential Decree becomes known (2).',
  'kasl.privacyIncidents.noticeKind.BREACH': 'Breach notice',
  'kasl.privacyIncidents.noticeKind.POSSIBILITY': 'Possible breach notice',
  'kasl.privacyIncidents.noticeKind.FOLLOW_UP': 'Follow-up notice',
  'kasl.privacyIncidents.noticeKind.NOT_LEAKED': 'Not-leaked notice',

  'kasl.privacyIncidents.mail.help':
    'For each channel, choose the recipients, check their number and the email, and then send. Channels marked "Affected group" reach the groups affected by this incident.',
  'kasl.privacyIncidents.mail.none':
    'This site has no email channel for notices. Notify directly or post on the website and record it.',
  'kasl.privacyIncidents.mail.affected': 'Affected group',
  'kasl.privacyIncidents.manual.title': 'Record a direct notice',
  'kasl.privacyIncidents.manual.description':
    'Record that you told the people affected by email, text message, phone or letter outside this screen. The text used is kept with the record.',
  'kasl.privacyIncidents.manual.save': 'Record the direct notice',
  'kasl.privacyIncidents.manual.saved': 'The direct notice has been recorded.',
  'kasl.privacyIncidents.posting.title': 'Record a homepage posting',
  'kasl.privacyIncidents.posting.description':
    'Record a posting on the website (popup zone, notice board and so on) for people whose contact details are unknown. The posted text is kept with the record.',
  'kasl.privacyIncidents.posting.save': 'Record the posting',
  'kasl.privacyIncidents.posting.saved': 'The homepage posting has been recorded.',
  'kasl.privacyIncidents.field.noticedAt': 'When you notified them',
  'kasl.privacyIncidents.field.noticedAt.help':
    'Enter the date and time you actually notified them. The deadline (72 hours from learning of the breach) is counted to this time.',
  'kasl.privacyIncidents.field.noticedAt.posting': 'When posting started',
  'kasl.privacyIncidents.field.noticedAt.posting.help':
    'Enter the date and time the posting actually started. The deadline (72 hours from learning of the breach) is counted to this time.',
  'kasl.privacyIncidents.field.noticedAt.help.basis.article': 'Article 39 (1)',
  'kasl.privacyIncidents.field.noticedAt.help.basis.summary':
    'Data subjects must be notified within 72 hours of learning of a breach unless there is a justifiable reason.',
  'kasl.privacyIncidents.field.manualMethod': 'How you notified',
  'kasl.privacyIncidents.field.manualMethod.help': 'Phone, text, post, letter and so on.',
  'kasl.privacyIncidents.field.manualMethod.help.more': 'This record shows that you notified.',
  'kasl.privacyIncidents.field.recipientCount': 'Number of people notified',
  'kasl.privacyIncidents.field.recipientCount.help':
    'Enter a number if you know it. Count people even if they were already notified by email.',
  'kasl.privacyIncidents.field.audience': 'Who was notified',
  'kasl.privacyIncidents.field.audience.help':
    'Which group you notified. You can leave this empty. Do not enter names or contacts of individuals.',
  'kasl.privacyIncidents.field.audience.help.more': 'This stays in the incident record.',
  'kasl.privacyIncidents.field.postingLocation': 'Where it was posted',
  'kasl.privacyIncidents.field.postingLocation.help':
    'The website address or place where you posted it.',
  'kasl.privacyIncidents.field.postingLocation.help.more': 'This record shows that you posted it.',
  'kasl.privacyIncidents.field.postingUntil': 'Posting end date',
  'kasl.privacyIncidents.field.postingUntil.help':
    'A notice posted because contacts are unknown stays up for at least {days} days.',
  'kasl.privacyIncidents.field.postingUntil.help.basis.article': 'Article 39 (3)',
  'kasl.privacyIncidents.field.postingUntil.help.basis.summary':
    'If there is a justifiable reason, such as unknown contact details, posting on the website for at least 30 days may replace the notice.',

  'kasl.privacyIncidents.channel.deadline': 'By {deadline}',
  'kasl.privacyIncidents.channel.closed.title': 'This incident is closed',
  'kasl.privacyIncidents.channel.closed.body':
    'No notices can be added to a closed incident. To send more, reopen the incident on its page.',
  'kasl.privacyIncidents.irreversible.title': 'Sent notices cannot be undone',
  'kasl.privacyIncidents.irreversible.body':
    "Pressing [Send notice] opens a window where you check the number of recipients and the email again. The email is sent only after you confirm there. Once sent, it is recorded in this incident's notice list.",
  'kasl.privacyIncidents.preview.action': 'Check the recipients and the email',
  'kasl.privacyIncidents.preview.title': 'Number of recipients',
  'kasl.privacyIncidents.preview.unknown':
    '{count} people left no email address and cannot be notified by email.',
  'kasl.privacyIncidents.preview.posting':
    "If some people will not get the email: some people may have left no email address or fall outside these criteria, so there is no way to reach them by email. For them, post the same text on the site's homepage (notice board or popup zone) for at least {days} days, and record it with [Record a homepage posting] on the incident page.",
  'kasl.privacyIncidents.preview.posting.basis.article': 'Article 39 (3)',
  'kasl.privacyIncidents.preview.posting.basis.summary':
    'If there is a good reason, such as unknown contact details, posting the notice items on the website for at least 30 days can replace the notice.',
  'kasl.privacyIncidents.send.action': 'Send notice',
  'kasl.privacyIncidents.confirm.title': 'Send: {kind}',
  'kasl.privacyIncidents.confirm.irreversible': 'Sent emails cannot be undone.',
  'kasl.privacyIncidents.confirm.agree':
    'I confirm that emails will be sent to {people} and that sent emails cannot be undone.',
  'kasl.privacyIncidents.confirm.agree.required': 'To send, check the box above to confirm.',
  'kasl.privacyIncidents.confirm.action': 'Send to {people}',
  'kasl.privacyIncidents.channel.sent':
    'Emails to {people} are being sent. See the notices on this incident for how many were sent and how many failed.',

  'kasl.privacyIncidents.formNotice.description':
    'Email the people who submitted a form (inquiry, application) at the address they gave. Addresses are not shown, only counts.',
  'kasl.privacyIncidents.form.forms': 'Forms to notify',
  'kasl.privacyIncidents.form.forms.help':
    'Choose at least one form with breached submissions. Each form has the email field the notice is sent to.',
  'kasl.privacyIncidents.form.forms.none': 'This site has no forms to choose.',
  'kasl.privacyIncidents.form.noEmail':
    'This form has no email field, so its submitters count as without contact. Notify them by homepage posting.',
  'kasl.privacyIncidents.form.replyField':
    'This form receives replies, so the notice goes to the reply email field ({field}).',
  'kasl.privacyIncidents.form.onlyField': 'The notice goes to the email field {field}.',
  'kasl.privacyIncidents.form.emailField': "{form}: which field is the submitter's own address?",
  'kasl.privacyIncidents.form.emailField.help':
    'This form has several email fields. Sending to someone else (a referee, for example) is not a notice.',
  'kasl.privacyIncidents.form.period': 'Submission period',
  'kasl.privacyIncidents.form.period.help':
    'The dates (Korean time) when the breached submissions came in. Submissions on the end date are included.',
  'kasl.privacyIncidents.form.from': 'Start date',
  'kasl.privacyIncidents.form.until': 'End date',
  'kasl.privacyIncidents.form.statuses': 'Handling status',
  'kasl.privacyIncidents.form.statuses.help':
    'If none is chosen, submissions in any status are notified.',
  'kasl.privacyIncidents.form.preview.count':
    'There are {mails} recipients. Even if someone submitted several times with the same email address, only one email is sent.',
  'kasl.privacyIncidents.form.confirm.body':
    '{mails} who submitted a form will be sent this email: {kind}.',
  'kasl.privacyIncidents.form.error.forms': 'Choose at least one form to notify.',
  'kasl.privacyIncidents.form.error.emailField': 'Choose the email field to send to for this form.',
  'kasl.privacyIncidents.form.error.from': 'Enter the start date of the submission period.',
  'kasl.privacyIncidents.form.error.until': 'Enter the end date of the submission period.',
  'kasl.privacyIncidents.form.error.range':
    'The start date is after the end date. Change the dates.',
  'kasl.privacyIncidents.form.error.noRecipients':
    'There is no address to email with these criteria. Change them or notify by homepage posting.',

  'kasl.privacyIncidents.close.title': 'Close the incident',
  'kasl.privacyIncidents.close.description':
    'Once closed, the incident details and report records cannot be edited and no notices can be added. If more needs to be told later, reopen the incident and send the notice. Enter the mitigation measures.',
  'kasl.privacyIncidents.close.help':
    'Once notices (including homepage postings) and reports are done, describe what you did to limit the harm and close the incident.',
  'kasl.privacyIncidents.close.help.basis.article': 'Article 34 (3)',
  'kasl.privacyIncidents.close.help.basis.summary':
    'After a breach, measures to minimize harm, including recovering or deleting the data to stop it spreading, must be prepared and taken.',
  'kasl.privacyIncidents.close.blocked.title': 'This incident cannot be closed yet',
  'kasl.privacyIncidents.close.blocked.notice':
    'There is no notice. If you notified people or told them that nothing was leaked, record that notice first.',
  'kasl.privacyIncidents.close.blocked.undelivered':
    'None of the emails to the people affected were sent. Send the email again, or record a direct notice or website posting.',
  'kasl.privacyIncidents.close.blocked.breach':
    'You confirmed a leak after the possible-leak notice, so the people affected must get a leak notice.',
  'kasl.privacyIncidents.close.blocked.groups':
    'There is no record of notifying {groups}. Send an email notice or record a direct notice or website posting. If they are not affected, edit the incident details.',
  'kasl.privacyIncidents.close.blocked.unknown':
    'Some people could not be emailed, and there is no direct notice or website posting on record.',
  'kasl.privacyIncidents.close.blocked.report':
    'The leak is confirmed but the report to the Personal Information Protection Commission is "Not yet". Report it, then update the report record.',
  'kasl.privacyIncidents.close.blocked.report.nowRequired':
    'This incident must be reported to the Personal Information Protection Commission but is recorded as "Not reportable". Report it, then update the report record.',
  'kasl.privacyIncidents.close.blocked.intrusion':
    'The intrusion report is "Not yet". Report, then edit the reports.',
  'kasl.privacyIncidents.close.action': 'Close',
  'kasl.privacyIncidents.close.done': 'The incident has been closed.',
  'kasl.privacyIncidents.close.relief':
    'An information and communications service provider that reported an intrusion must submit the content, scope and results of its user relief measures to the Minister of Science and ICT within 14 days of the day it reported. Closing this incident does not change that deadline, so check that you have submitted it.',
  'kasl.privacyIncidents.close.mailPending':
    '{count} emails to the people affected are still being sent. They keep being sent after you close the incident. If they are late or fail, the to-do list on the dashboard tells the administrators.',
  'kasl.privacyIncidents.close.coverage.notice':
    'There is no email notice on record for {groups}. Check that the direct notice or website posting reached all of them.',
  'kasl.privacyIncidents.close.coverage.confirm':
    'The affected groups without an email notice were told by direct notice or website posting',
  'kasl.privacyIncidents.close.coverage.confirm.failed':
    'People whose email could not be sent were told in another way',
  'kasl.privacyIncidents.close.coverage.confirm.both':
    'The affected groups without an email notice, and people whose email could not be sent, were told by direct notice or website posting',
  'kasl.privacyIncidents.close.coverage.failed':
    '{count} emails to the people affected could not be sent. Check that they were sent again or that those people were told in another way.',
  'kasl.privacyIncidents.close.result.awaiting':
    'There is no email record of telling the result to {count} of the people told of the possible leak. People who can no longer be told because their data was deleted are already left out. Check that all of them got a breach notice or a no-leak notice.',
  'kasl.privacyIncidents.close.result.outsideMail':
    'The possible leak was told by direct notice or website posting. This screen cannot count who received it, so check that all of those people were told the result.',
  'kasl.privacyIncidents.close.result.confirm':
    'Everyone told of the possible leak, except people whose data was deleted and who can no longer be told, was told the result (a breach notice or a no-leak notice)',
  'kasl.privacyIncidents.close.result.confirm.possibility':
    'Everyone told of the possible leak, except people whose data was deleted and who can no longer be told, was told the result, or it could not be confirmed whether there was a leak and there is no result to tell',
  'kasl.privacyIncidents.reopen.title': 'Reopen the incident',
  'kasl.privacyIncidents.reopen.action': 'Reopen',
  'kasl.privacyIncidents.reopen.description':
    'Reopens the closed incident so you can add notices or edit the details and report records. Close it again when you are done. The retention period for this record is counted from when it is closed again.',
  'kasl.privacyIncidents.reopen.description.basis.article': 'Article 39 (2)',
  'kasl.privacyIncidents.reopen.description.basis.summary':
    'After a first notice, anything confirmed later must be notified as soon as it is confirmed.',
  'kasl.privacyIncidents.reopen.done': 'The incident was reopened.',
  'kasl.privacyIncidents.field.mitigation': 'What you did to limit the harm',
  'kasl.privacyIncidents.field.mitigation.help':
    'Requests to recover or delete the leaked data, blocking access, measures against recurrence and so on.',
  'kasl.privacyIncidents.field.mitigation.help.more':
    'This records that the measures the controller must take were carried out.',
  'kasl.privacyIncidents.field.mitigation.help.basis.article': 'Article 34 (3)',
  'kasl.privacyIncidents.field.mitigation.help.basis.summary':
    'After a breach, the controller must prepare measures to minimize harm, including recovery and deletion to stop it spreading, and take the necessary steps.',

  'kasl.privacyIncidents.error.title': 'Enter the incident name.',
  'kasl.privacyIncidents.error.kind': 'Choose the type of incident.',
  'kasl.privacyIncidents.error.knownAt': 'Enter when you became aware. It must be now or earlier.',
  'kasl.privacyIncidents.error.breachConfirmedAt':
    'Enter when the leak was confirmed. It must be between when you became aware and now.',
  'kasl.privacyIncidents.error.knownHow': 'Enter how you became aware.',
  'kasl.privacyIncidents.error.affectedGroups': 'Choose at least one affected group.',
  'kasl.privacyIncidents.error.subjectEstimate':
    'Enter the number of people as a number of 0 or more.',
  'kasl.privacyIncidents.error.sensitiveOrUnique':
    'Choose whether sensitive or unique identifying information is included. Choose "Unknown" if you do not know.',
  'kasl.privacyIncidents.error.externalIntrusion':
    'Choose whether it was caused by unauthorized external access. Choose "Unknown" if you do not know.',
  'kasl.privacyIncidents.error.reportStatus':
    'Choose whether you reported to the Personal Information Protection Commission.',
  'kasl.privacyIncidents.error.reportRequired':
    'This incident is reportable. Choose "Reported" or "Not yet".',
  'kasl.privacyIncidents.error.reportedAt':
    'Enter when you reported. It must be between the "became aware" time and now.',
  'kasl.privacyIncidents.error.reportNote': 'Enter why it is not reportable.',
  'kasl.privacyIncidents.error.reportMitigatedNote':
    'Enter what you did and why you judged the risk substantially reduced.',
  'kasl.privacyIncidents.error.intrusionReportStatus':
    'Choose whether you filed an intrusion report.',
  'kasl.privacyIncidents.error.intrusionReportedAt':
    'Enter when you filed the intrusion report. It must be between the "became aware" time and now.',
  'kasl.privacyIncidents.error.intrusionReportNote':
    'Enter the covering report or why it does not apply.',
  'kasl.privacyIncidents.error.lateReason': 'Enter the reason for missing the deadline.',
  'kasl.privacyIncidents.error.noticeKind': 'Choose the type of notice.',
  'kasl.privacyIncidents.error.noticedAt':
    'Enter a time between when you learned of the breach and now.',
  'kasl.privacyIncidents.error.noticedAt.posting':
    'Enter a posting start time between when you learned of the breach and now.',
  'kasl.privacyIncidents.error.manualMethod': 'Enter how you notified.',
  'kasl.privacyIncidents.error.recipientCount':
    'Enter the number of people notified as a number of 0 or more.',
  'kasl.privacyIncidents.error.postingLocation': 'Enter where it was posted.',
  'kasl.privacyIncidents.error.postingUntil': 'Enter the posting end date.',
  'kasl.privacyIncidents.error.postingMin':
    'A notice posted because contacts are unknown must stay up for at least {days} days (Article 39(3) of the Enforcement Decree of the Personal Information Protection Act). Change the end date.',
  'kasl.privacyIncidents.error.mitigation': 'Enter what you did to limit the harm.',
  'kasl.privacyIncidents.error.coverage':
    'Confirm that the affected groups without an email notice were told.',
  'kasl.privacyIncidents.error.coverage.failed':
    'Confirm that the people whose email could not be sent were told.',
  'kasl.privacyIncidents.error.coverage.both':
    'Confirm that the affected groups without an email notice and the people whose email could not be sent were told.',
  'kasl.privacyIncidents.error.result':
    'Confirm whether the people told of the possible leak were told the result.',
} as const;
