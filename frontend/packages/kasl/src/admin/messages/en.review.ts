/** 폼 접수 관리, 감사 로그, 정기 점검, IP 접근 제어 화면의 문구 */
export const enReview = {
  'kasl.forms.title': 'Form submissions',
  'kasl.forms.description':
    'Review what visitors sent through public forms and record how each was handled. Only the forms you can view are listed.',
  'kasl.forms.caption': 'Public forms',
  'kasl.forms.summary':
    'Choose a form name to open its submissions. Shows the number of submissions by status and the retention period.',
  'kasl.forms.empty': 'There are no forms you can view',
  'kasl.forms.empty.body':
    'The site has no public forms, or you do not have permission to view them. A super admin grants permissions in the role editor.',
  'kasl.forms.column.form': 'Form',
  'kasl.forms.column.retention': 'Retention',
  'kasl.forms.column.submission': 'Submission',
  'kasl.forms.column.status': 'Status',
  'kasl.forms.column.receivedAt': 'Received',
  'kasl.forms.column.handledAt': 'Handled',
  'kasl.forms.column.purgeAt': 'Deletion date',
  'kasl.forms.count': '{count}',
  'kasl.forms.personalData': 'Personal data',
  'kasl.forms.personalItem': 'Personal data',
  'kasl.forms.preContract': 'Pre-contract',
  'kasl.forms.status.received': 'Received',
  'kasl.forms.status.inProgress': 'In progress',
  'kasl.forms.status.closed': 'Closed',
  'kasl.forms.status.answered': 'Answered',
  'kasl.forms.answered.none': 'Not applicable',
  'kasl.forms.section.reply': 'Answer',
  'kasl.forms.reply.toMember':
    'A signed-in member sent this inquiry. The notice goes to the member account address, and the member reads the answer under "My inquiries".',
  'kasl.forms.reply.toVisitor':
    'The notice goes to the email address in the inquiry. The mail has no answer text, only a link that works for 7 days.',
  'kasl.forms.reply.repliedAt': 'Answered at',
  'kasl.forms.reply.updatedAt': 'Last edited at',
  'kasl.forms.reply.body': 'Answer',
  'kasl.forms.reply.body.help': 'Plain text only (up to {max} characters).',
  'kasl.forms.reply.body.help.more':
    'The answer is deleted with the inquiry when the retention period ends. Who answered and edited it, and when, is kept in the audit log.',
  'kasl.forms.reply.notifyAgain': 'Notify the sender again',
  'kasl.forms.reply.notifyAgain.help':
    'Choose this only for a significant change. Otherwise the edited answer is shown without a notice.',
  'kasl.forms.reply.save': 'Post answer',
  'kasl.forms.reply.update': 'Edit answer',
  'kasl.forms.reply.none': 'There is no answer yet.',
  'kasl.forms.reply.required': 'Enter the answer.',
  'kasl.forms.reply.tooLong': 'The answer can be up to {max} characters.',
  'kasl.forms.reply.saved': 'Posted the answer to {name} and notified the sender.',
  'kasl.forms.reply.updated': 'Edited the answer to {name} without notifying the sender.',
  'kasl.forms.reply.updatedNotified': 'Edited the answer to {name} and notified the sender again.',
  'kasl.forms.status.change': 'Change status',
  'kasl.forms.status.changed': 'Changed the status of {name} to "{status}".',
  'kasl.forms.notFound.title': 'Form not found',
  'kasl.forms.notFound.body':
    'This form does not exist or was removed from the site. Find it again from the list of forms.',
  'kasl.forms.submissions.heading': '{form} submissions',
  'kasl.forms.submissions.caption': 'Submissions',
  'kasl.forms.submissions.summary':
    '{total} in total, newest first. Choose a submission number to read it.',
  'kasl.forms.submissions.empty': 'Nothing has been submitted yet',
  'kasl.forms.submissions.empty.body': 'Submissions appear here when visitors send this form.',
  'kasl.forms.submissions.emptyStatus': 'No submissions with this status',
  'kasl.forms.retention':
    'Retention: {retention}. Submissions are deleted automatically after this period whatever their status. Unanswered submissions are deleted too, so handle them within the period.',
  'kasl.forms.filter.label': 'Status',
  'kasl.forms.filter.all': 'All',
  'kasl.forms.filter.showAll': 'Show all statuses',
  'kasl.forms.notHandled': 'Not handled yet',
  'kasl.forms.submission.title': 'Submission details',
  'kasl.forms.submission.name': 'Submission {id}',
  'kasl.forms.submission.heading': '{form} submission {id}',
  'kasl.forms.submission.notFound.title': 'Submission not found',
  'kasl.forms.submission.notFound.body':
    'This submission was deleted or does not exist. Find it again from the list of submissions.',
  'kasl.forms.section.values': 'Submitted content',
  'kasl.forms.section.record': 'Record',
  'kasl.forms.section.status': 'Change status',
  'kasl.forms.section.purge': 'Delete',
  'kasl.forms.value.yes': 'Yes',
  'kasl.forms.value.no': 'No',
  'kasl.forms.value.empty': '(not entered)',
  'kasl.forms.list.hidden.ADMIN': 'Hidden {label} (hidden by an administrator)',
  'kasl.forms.list.hidden.PERSONAL_DATA': 'Hidden {label} (looks like personal data)',
  'kasl.forms.list.note':
    'The list only shows the fields needed to tell submissions apart. Values that look like personal data (phone numbers, email addresses and so on) or that an administrator hid are hidden; open the submission to see the original.',
  'kasl.forms.section.list': 'Hide in the list',
  'kasl.forms.list.state.shown': 'The list currently shows {columns}.',
  'kasl.forms.list.state.hidden': '{columns} is currently hidden in the list.',
  'kasl.forms.list.state.auto':
    '{columns} looks like it contains personal data, so the list hides it automatically.',
  'kasl.forms.list.hint':
    'This only hides it in the list. The content is kept until the retention period ends and still shows on this page. If it contains something that must not be kept, such as a resident registration number, delete the submission instead.',
  'kasl.forms.list.hide': 'Hide {columns} in the list',
  'kasl.forms.list.show': 'Show {columns} in the list again',
  'kasl.forms.list.hidden.done': 'Hid {columns} of {name} in the list.',
  'kasl.forms.list.shown.done': 'Showing {columns} of {name} in the list again.',
  'kasl.forms.field.locale': 'Language of the form',
  'kasl.forms.field.consentedAt': 'Consent given',
  'kasl.forms.field.policyVersion': 'Privacy policy version',
  'kasl.forms.consentText.show': 'Show the consent text',
  'kasl.forms.field.consentText': 'Consent text shown',
  'kasl.forms.field.status': 'Status',
  'kasl.forms.field.status.help':
    'Choose a status, then select Change status. The change is recorded in the audit log.',
  'kasl.forms.consent.none': 'This form does not ask for consent',
  'kasl.forms.policyVersion.unknown': 'Unknown (no privacy policy was in force at the time)',
  'kasl.forms.purge.retention.REASON_REQUIRED':
    'A hold based on "Other" applies. It may be needed for an ongoing dispute or inquiry. To destroy it anyway you must give a reason, which is kept in the audit log.',
  'kasl.forms.purge.hint':
    'Use this when a consultation ended without a contract or the person asked for deletion. It is deleted immediately and cannot be undone.',
  'kasl.forms.retention.new': 'Put a legal hold on this submission',
  'kasl.forms.purge.cause': 'Reason for destroying',
  'kasl.forms.purge.cause.more':
    'Destruction follows Article 36 (1) and (2) of the Personal Information Protection Act for a deletion request and Article 21 (1) for an achieved purpose.',
  'kasl.forms.purge.cause.required': 'Choose why you are destroying it.',
  'kasl.forms.purge.cause.DATA_SUBJECT_REQUEST': 'Data subject’s deletion request',
  'kasl.forms.purge.cause.DATA_SUBJECT_REQUEST.help':
    'The submitter asked for deletion. Destroy it without delay and tell them the result yourself.',
  'kasl.forms.purge.cause.PURPOSE_ACHIEVED': 'Purpose achieved',
  'kasl.forms.purge.cause.PURPOSE_ACHIEVED.help':
    'The answer or consultation is finished (for example, ended without a contract) and there is no reason to keep it.',
  'kasl.forms.purge.cause.OTHER': 'Other',
  'kasl.forms.purge.cause.OTHER.help': 'Enter the reason below.',
  'kasl.forms.purge.reason': 'Reason',
  'kasl.forms.purge.reason.help':
    'Enter why it is destroyed before its retention period ends. Kept in the audit log and the destruction records. Do not enter the submitter’s personal data. Example: a test submission with no reason to keep it',
  'kasl.forms.purge.reason.required': 'Enter the reason.',
  'kasl.forms.purge.recorded':
    'The destruction is kept in the audit log and enters the destruction records (download in periodic reviews) as "destroyed by an administrator" with the reason you chose.',
  'kasl.forms.purge.action': 'Delete',
  'kasl.forms.purge.body':
    '{name} will be deleted. The submitted content is removed immediately and cannot be recovered.',
  'kasl.forms.purge.done': 'Deleted {name}.',
  'kasl.audit.title': 'Audit log',
  'kasl.audit.description':
    'A record of actions and sign-ins in the admin area, newest first. To prevent tampering, records cannot be changed or deleted. Viewing this page is recorded too.',
  'kasl.audit.caption': 'Audit log records',
  'kasl.audit.summary':
    '{total} in total. Records of the same person paging through the same list within 5 minutes are shown as one row.',
  'kasl.audit.summary.grouped': 'The {count} records on this page are grouped into {rows} rows.',
  'kasl.audit.empty': 'There are no records',
  'kasl.audit.emptyFiltered': 'No records match these conditions',
  'kasl.audit.emptyFiltered.body': 'Widen the period or remove some conditions and search again.',
  'kasl.audit.emptyFiltered.q':
    'Search by name cannot find member nicknames or titles of posts written by members. To find records about a member, clear Search by name, choose the member under Data subject in More conditions, and search again.',
  'kasl.audit.none': 'None',
  'kasl.audit.column.at': 'Time (KST)',
  'kasl.audit.column.action': 'Action',
  'kasl.audit.column.actor': 'Actor',
  'kasl.audit.column.target': 'Target',
  'kasl.audit.column.subjects': 'Data subjects',
  'kasl.audit.column.reason': 'Reason',
  'kasl.audit.column.ip': 'IP address',
  'kasl.audit.checkResult': 'Check result: {verdict}',
  'kasl.audit.actor.admin': 'Admin',
  'kasl.audit.actor.member': 'Member',
  'kasl.audit.actor.system': 'Automatic',
  'kasl.audit.actor.admin.named': '{name} · Admin',
  'kasl.audit.actor.member.named': 'Member · {name}',
  'kasl.audit.actor.member.numbered': 'Member no. {id}',
  'kasl.audit.actor.system.named': 'Automatic ({name})',
  'kasl.audit.actor.unknown': 'Unknown',
  'kasl.audit.target.self': 'Themselves',
  'kasl.audit.target.named': '{typeName} · {name}',
  'kasl.audit.target.numbered': '{typeName} no. {id}',
  'kasl.audit.grouped.count': '({count} times)',
  'kasl.audit.grouped.items': '{count} entries',
  // Seal check results: each daily check or [Verify all seals] run is one record
  'kasl.audit.sealRun.range': '{typeName} no. {from} to {to}',
  'kasl.audit.sealRun.result': 'Check result',
  'kasl.audit.sealRun.allOk': 'All {count} intact',
  'kasl.audit.sealRun.mismatch': 'Records changed in {count} seals (no. {seqs})',
  'kasl.audit.sealRun.none': 'No seals checked',
  'kasl.audit.subjects.count': '{typeName}: {count} people',
  'kasl.audit.subjects.named': '{typeName}: {count} people ({names})',
  'kasl.audit.subjects.namedMore': '{typeName}: {count} people ({names} and others)',
  'kasl.audit.subjects.records': '{typeName}: {count} records',
  'kasl.audit.subjects.records.named': '{typeName}: {count} records ({names})',
  'kasl.audit.subjects.records.namedMore': '{typeName}: {count} records ({names} and others)',
  'kasl.audit.filter.title': 'Search conditions',
  'kasl.audit.filter.from': 'From date',
  'kasl.audit.filter.to': 'To date',
  'kasl.audit.filter.period.help':
    'Dates are in Korea Standard Time. Records on the end date are included.',
  'kasl.audit.filter.period.order':
    'The end date must be the same as or after the start date. Check the dates.',
  'kasl.audit.filter.actorType': 'Actor type',
  'kasl.audit.filter.any': 'Any',
  'kasl.audit.filter.ip': 'IP address',
  'kasl.audit.filter.ip.help':
    'Only finds records of what administrators did, attempts to sign in to or recover an administrator account, access blocked by IP access control, and suspicious requests. Records of what members and visitors did do not keep an IP address.',
  'kasl.audit.filter.options.failed':
    'The list of types could not be loaded, so only "All" is available. Reload the page to try again.',
  'kasl.audit.filter.targetType': 'Target type',
  'kasl.audit.filter.actionKind': 'Action',
  'kasl.audit.filter.subjectPicker': 'Data subject',
  'kasl.audit.filter.subjectPicker.help':
    'Shows only records that processed this person. Search and choose one person.',
  'kasl.audit.filter.q': 'Search by name',
  'kasl.audit.filter.q.help':
    'Searches the administrator usernames, automated process names, and target names or titles stored in the records (such as titles of posts written by administrators and file names). Member nicknames and titles of posts written by members are not stored in the records, so they cannot be found here. To find records about a member, choose the member under Data subject in More conditions.',
  'kasl.audit.filter.more': 'More conditions',
  'kasl.audit.filter.actor': 'Actor name',
  'kasl.audit.filter.actor.help':
    'Searches admin names, member nicknames and emails, and names of automatic processes.',
  'kasl.audit.filter.actor.help.system': 'Searches the names of automated processes.',
  'kasl.audit.filter.actorAdmin': 'Administrator',
  'kasl.audit.filter.actorAdmin.unknown': 'Administrator No. {id}',
  'kasl.audit.filter.actorAdmin.failed':
    'Could not load the administrator list. Reload the screen to try again.',
  'kasl.audit.filter.actorMember': 'Member',
  'kasl.audit.filter.actorMember.help':
    'Find one person by part of a nickname or a full email address and choose them.',
  'kasl.audit.filter.targetPicker': 'Target ({typeName})',
  'kasl.audit.filter.targetPicker.help': 'Find one by name or title and choose it.',
  'kasl.audit.filter.targetFixed': 'Chosen target: {name}',
  'kasl.audit.filter.targetFixed.remove': 'Remove target condition',
  'kasl.audit.filter.target': 'Target name or title',
  'kasl.audit.filter.target.help':
    'If a target type is chosen, only that type is searched. A number alone also finds the target with that number.',
  'kasl.audit.filter.subject': 'Data subject name or email',
  'kasl.audit.filter.subject.help': 'Search by part of a member nickname or a full email address.',
  'kasl.audit.filter.clear': 'Clear conditions',
  'kasl.audit.detail.action': 'Details',
  'kasl.audit.detail.title': 'Record details',
  'kasl.audit.detail.channel': 'Channel',
  'kasl.audit.detail.userAgent': 'User agent',
  'kasl.audit.detail.ip.notKept':
    'Not kept (records of what members and visitors did, and of automatic tasks, do not keep an IP address or user agent)',
  'kasl.audit.detail.userAgent.notKept': 'Not kept',
  'kasl.audit.detail.values': 'Detail values',
  'kasl.audit.detail.number': 'no. {id}',
  'kasl.audit.seals.title': 'Audit log seals',
  'kasl.audit.seals.description':
    'Records are sealed in a batch every day. After sealing, the server recalculates every seal that has not been deleted to confirm its records have not changed. The Result column shows the result and date of the last verification of each seal.',
  'kasl.audit.seals.retention':
    'Records are kept for {years} years and then deleted batch by batch.',
  'kasl.audit.seals.caption': 'Seals',
  'kasl.audit.seals.summary':
    'Newest first. The Result column shows the result and date of the last verification as text.',
  'kasl.audit.seals.empty': 'There are no seals yet',
  'kasl.audit.seals.empty.body': 'The first seal is created at 00:10 (KST) the next day.',
  'kasl.audit.seals.mismatch.title.short': 'Seal mismatch',
  'kasl.audit.seals.mismatch.title': 'The audit log differs from when it was sealed',
  'kasl.audit.seals.mismatch.body':
    'The records of seal {seqs} differ from when they were sealed. Someone may have changed or deleted them. Do not change or delete anything further; tell the operator and the privacy officer right away to find the cause.',
  'kasl.audit.seals.mismatch.body.basis.article': 'Article 8 (3)',
  'kasl.audit.seals.mismatch.body.basis.summary':
    'Access records must be kept safely so that they are not forged, altered, stolen or lost.',
  'kasl.audit.seals.column.seq': 'Seal',
  'kasl.audit.seals.column.range': 'Record range',
  'kasl.audit.seals.column.sealedAt': 'Sealed',
  'kasl.audit.seals.column.purgedAt': 'Deleted',
  'kasl.audit.seals.column.verify': 'Verify',
  'kasl.audit.seals.column.result': 'Result',
  'kasl.audit.seals.result.notYet': 'Not verified yet',
  'kasl.audit.seals.verifyAll': 'Verify all seals',
  'kasl.audit.seals.verifyAll.help':
    'Recalculates every seal that has not been deleted, oldest first, to confirm no records have changed. The server does the work, so it continues if you leave this screen, and each run is recorded as one entry in the audit log. The server also runs the same check every day after sealing at 00:10 (KST).',
  'kasl.audit.seals.verifyAll.progress': 'Verified {done} of {total} seals.',
  'kasl.audit.seals.verifyAll.started':
    'Started verifying all seals. {total} seals will be verified in order.',
  'kasl.audit.seals.verifyAll.running':
    'Seal verification is in progress. The results appear in the table when it finishes.',
  'kasl.audit.seals.verifyAll.busy':
    'You can start again when the current verification finishes, so the same seals are not verified twice at once.',
  'kasl.audit.seals.verifyAll.done':
    'Finished verifying all seals. See the Result column for the results.',
  'kasl.audit.seals.verifyAll.progressLabel': 'Verify all seals progress',
  'kasl.audit.seals.checkedAt': 'Verified {at}',
  'kasl.audit.sealBox.lastCheck': 'Last verification: {at}',
  'kasl.audit.sealBox.neverChecked': 'No verification has been recorded yet.',
  'kasl.audit.seals.mismatch.checkedAt': 'Seal {seq}: verified {at}',
  'kasl.audit.sealBox.title': 'Audit log seals',
  'kasl.audit.sealBox.body':
    'Each day’s records are sealed every day at 00:10 (KST) so you can check that the audit log was not changed or deleted later.',
  'kasl.audit.sealBox.last': 'Last seal: {at} · {count} seals',
  'kasl.audit.sealBox.none':
    'There are no seals yet. The first seal is created at 00:10 (KST) the next day.',
  'kasl.audit.sealBox.open': 'Check seals',
  'kasl.audit.seals.name': 'Seal {seq}',
  'kasl.audit.seals.range': '#{from} to #{to} ({count} records)',
  'kasl.audit.seals.verify': 'Verify',
  'kasl.audit.seals.verifyOf': 'Verify seal {seq}',
  'kasl.audit.seals.verified': 'Verified seal {seq}. Result: {result}',
  'kasl.audit.seals.result.ok': 'Intact',
  'kasl.audit.seals.result.mismatch': 'Records changed',
  'kasl.audit.seals.result.purged': 'Deleted',
  'kasl.audit.seals.result.notFound': 'Seal not found',
  'kasl.review.title': 'Periodic reviews',
  'kasl.review.description': 'Periodic reviews required for personal data protection.',
  'kasl.review.retention.title': 'Review record retention',
  'kasl.review.retention.change':
    'This period is set in the system settings. To change it, ask the site developer.',
  'kasl.review.retention.change.more':
    'This keeps anyone who gets hold of an administrator account from shortening the period to delete records. Setting names: kasl.legal.review-records-retention-years (years), kasl.legal.review-records-retention-reason (reason).',
  'kasl.review.retention.records.label': 'Review records',
  'kasl.review.retention.records': '{years} years',
  'kasl.review.retention.records.floored':
    'Chosen {years} years; periodic access rights reviews {floor} years as required by law',
  'kasl.review.retention.reason': 'Reason: {reason}',
  'kasl.review.retention.floor':
    'Records of access rights must be kept for at least {floor} years.',
  'kasl.review.retention.floor.basis.article': 'Article 5 (3)',
  'kasl.review.retention.floor.basis.summary':
    'Records of granting, changing or revoking access rights must be kept for at least 3 years.',
  'kasl.review.retention.shortest':
    'The previous record is deleted on the day the next review is due. If you do not review by the deadline, you can no longer follow on from the previous answers, shortcomings and action deadlines. Alerts for due reviews keep appearing.',
  'kasl.review.retention.auditFollow.label':
    'Audit record check results and explanations, reasons for keeping inactive accounts',
  'kasl.review.retention.auditFollow':
    '{years} years. Their content is also in the audit log, so they are deleted together with it.',
  'kasl.review.retention.auditLog.label': 'Audit log',
  'kasl.review.retention.auditLog': '{years} years',
  'kasl.review.retention.auditLog.note':
    'The audit log and audit record check results are deleted after {years} years. Even if review records are kept longer, the audit log is deleted after {years} years.',
  'kasl.review.retention.lastChange':
    'Last change: {time}. Previous value {before}, new value {after}',
  'kasl.review.retention.lastChange.empty': 'none',
  'kasl.review.retention.lastChange.none': 'Not changed since it was first set.',
  'kasl.review.retention.basis.subject': 'Basis for the review record retention',
  'kasl.review.retention.basis':
    'No law sets this period, so it was chosen when the site was set up. Review records are evidence that security measures were taken.',
  'kasl.review.retention.basis.article':
    'Article 39 (1), Article 39-2 (1), Article 64-2 (1) 9, proviso',
  'kasl.review.retention.basis.summary':
    'In damage claims, the controller is liable unless it proves there was no intent or negligence. No penalty surcharge is imposed for a breach if all security measures (Article 29) were taken.',
  'kasl.review.retention.basis.more':
    'Most of these records contain the names of the administrators who reviewed, so they are deleted once no longer needed. If the period is too short, however, you cannot show later that you complied. Periods considered: 3 years (minimum for access rights records, Standards for Personal Information Security Measures Article 5 (3); damage claims lapse 3 years after learning of the damage and the person liable, Civil Act Article 766 (1)), 5 years (limit for imposing fines, Act on the Regulation of Violations of Public Order Article 19 (1)), 10 years (from the wrongful act, Civil Act Article 766 (2)).',
  'kasl.review.retention.note': 'Review records are deleted automatically after {years} years.',
  'kasl.review.retention.note.floored':
    'Review records are deleted automatically after {years} years (periodic access rights reviews after {floor} years, as required by law).',
  'kasl.review.retention.note.link': 'See the retention period',
  'kasl.review.home.access':
    'Check anomalies (off-hours sign-ins, repeated failures, new IPs and more) and record your opinion. Do this once a month.',
  'kasl.review.home.accounts':
    'Check the role of every account and decide to keep it, change its role, or suspend it. Review dates are set here too.',
  'kasl.review.home.dormant':
    'Suspend accounts that have not been used for a long time or never finished setup, or record why they are kept.',
  'kasl.review.home.plan':
    'Review once a year whether the internal management plan is being followed, and record the result.',
  'kasl.review.home.training':
    'Decide when and how to train the administrators who handle personal data, and record the training date and who was trained.',
  'kasl.review.home.records': 'Download review result records as spreadsheet files (zip).',
  'kasl.review.home.last': 'Last review: {date}',
  'kasl.review.home.last.never': 'Last review: none yet',
  'kasl.review.home.todo': '{count} to do',
  'kasl.review.home.todo.due': '{count} to do · due {date}',
  'kasl.review.home.todo.none': 'Nothing to do now',
  'kasl.review.home.plan.omitted':
    'The internal management plan is omitted, so the compliance review is not done.',
  'kasl.review.home.plan.noPlan': 'No internal management plan is in force',
  'kasl.review.alerts.title': 'To do',
  'kasl.review.alerts.failed': 'Could not load the to-do list',
  'kasl.review.alerts.labelCount': '{label} ({count})',
  'kasl.review.alerts.dueOn': 'Due: {date}',
  'kasl.review.alerts.go': 'Handle now',
  'kasl.review.alerts.goOf': 'Handle now: {label}',
  'kasl.review.alerts.later': 'Later',
  'kasl.review.alerts.laterOf': 'Later: {label}',
  'kasl.review.alerts.postponed': 'The {label} alert is hidden until you sign in again.',
  'kasl.review.alerts.hidden':
    '{count} alerts were set aside for later. They appear again the next time you sign in.',
  'kasl.review.alerts.showAgain': 'Show them now',
  'kasl.review.alerts.restored': 'Hidden alerts are shown again.',
  'kasl.review.alerts.dueSoon': 'Due soon',
  'kasl.review.alerts.progress':
    'Of the {total} kinds of to-do seen this sign-in, {done} are done.',
  'kasl.review.alerts.progressLabel': 'To-do progress',
  'kasl.review.alerts.allDone': 'Everything seen this sign-in is done.',
  'kasl.review.alerts.showAll': 'Show all ({count})',
  'kasl.review.alerts.showLess': 'Show only the first {count}',
  'kasl.dashboard.summary.title': 'Summary',
  'kasl.imageRequests.title': 'Images waiting for a description',
  'kasl.imageRequests.description':
    'Visitors who cannot see an image rely on its description. Another administrator asked for the images in these posts to be described. Once an administrator who can see the images opens the post, enters the descriptions and saves, it leaves this list.',
  'kasl.imageRequests.summary': '{total} in total.',
  'kasl.imageRequests.empty': 'No images are waiting for a description.',
  'kasl.imageRequests.untitled': '{typeName} no. {id}',
  'kasl.imageRequests.column.type': 'Type',
  'kasl.imageRequests.column.title': 'Title',
  'kasl.imageRequests.column.images': 'Images waiting',
  'kasl.imageRequests.images': '{count}',
  'kasl.dashboard.summary.todo': 'To do',
  'kasl.dashboard.summary.todo.help': 'Items in the to-do list below',
  'kasl.dashboard.summary.todo.none': 'Nothing to do',
  'kasl.dashboard.summary.todo.split': '{alerts} to-dos + {steps} launch steps',
  'kasl.dashboard.summary.dueSoon': 'Due soon',
  'kasl.dashboard.summary.dueSoon.help': 'Due within 7 days or overdue',
  'kasl.dashboard.summary.week': 'This week',
  'kasl.dashboard.summary.week.help':
    'Received since {since}. Select a number to open the full list on that screen.',
  'kasl.dashboard.summary.week.none': 'Nothing new that you can view',
  'kasl.dashboard.summary.count': '{count}',
  'kasl.dashboard.summary.failed': 'Could not load',
  'kasl.dashboard.summary.toTodo': 'Go to the to-do list',
  'kasl.dashboard.recent.title': 'Recent activity',
  'kasl.dashboard.recent.help':
    'The latest audit log records. Open the audit log for who changed what in detail.',
  'kasl.dashboard.recent.empty': 'No records yet.',
  'kasl.dashboard.recent.all': 'View the full audit log',
  'kasl.dashboard.recent.system': 'System',
  'kasl.dashboard.recent.item': '{actor} · {action}',
  'kasl.dashboard.recent.target': 'Target: {target}',
  'kasl.dashboard.account.title': 'Account safety',
  'kasl.dashboard.account.passkeys': 'Registered passkeys: {count}',
  'kasl.dashboard.account.email': 'Recovery email: {state}',
  'kasl.dashboard.account.email.verified': 'verified',
  'kasl.dashboard.account.email.unverified': 'not verified',
  'kasl.dashboard.account.email.none': 'none',
  'kasl.dashboard.account.email.pending': '{email} (not verified yet)',
  'kasl.dashboard.account.ok': 'You have two or more passkeys and a verified recovery email.',
  'kasl.dashboard.account.manage': 'Manage in My account',
  'kasl.review.operatorTasks.status.ok': 'All tasks are within their due dates.',
  'kasl.review.operatorTasks.status.problem': '{count} need checking with the server operator.',
  'kasl.review.operatorTasks.details': 'Last run and next due date of each task',
  'kasl.review.blocked.title': 'Scheduled publishing failed',
  'kasl.review.blocked.body':
    'These items reached their scheduled time but were not published because some images have no description. Add the descriptions, then publish again from the edit screen.',
  'kasl.review.blocked.item': '{typeName} {id}: failed at {at}, {images} images need a description',
  'kasl.review.blocked.itemTitled':
    '{typeName} "{title}" ({id}): failed at {at}, {images} images need a description',
  'kasl.review.slots.title': 'Image slots changed',
  'kasl.review.slots.body':
    'These image slot definitions changed. The operator needs to regenerate image copies on the server before the new sizes are used.',
  'kasl.review.slots.item': '{slot}: changed at {at}',
  'kasl.review.anomaly.offHoursLogin': 'Off-hours sign-ins',
  'kasl.review.anomaly.repeatedFailure': 'Repeated failures',
  'kasl.review.anomaly.bulkView': 'Bulk viewing',
  'kasl.review.anomaly.newIp': 'New IPs',
  'kasl.review.anomaly.foreignIp': 'Foreign IPs',
  'kasl.review.anomaly.personalDataExport': 'Personal data downloads',
  'kasl.review.anomaly.passkeyAnomaly': 'Passkey anomalies',
  'kasl.review.column.admin': 'Admin',
  'kasl.review.column.account': 'Account',
  'kasl.review.column.date': 'Date',
  'kasl.review.column.failures': 'Failures',
  'kasl.review.column.logins': 'Sign-ins',
  'kasl.review.column.accounts': 'Accounts',
  'kasl.review.column.subjects': 'Data subjects',
  'kasl.review.column.requests': 'Requests',
  'kasl.review.column.firstSeenAt': 'First seen',
  'kasl.review.column.lastSeenAt': 'Last seen',
  'kasl.review.column.menu': 'Menu',
  'kasl.review.column.domestic': 'Domestic',
  'kasl.review.column.area': 'Blocked area',
  'kasl.review.column.reviewedAt': 'Reviewed',
  'kasl.review.column.reviewer': 'Reviewer',
  'kasl.review.column.period': 'Period',
  'kasl.review.column.serverChecked': 'Server access records checked',
  'kasl.review.column.decision': 'Decision',
  'kasl.review.domestic.yes': 'Domestic',
  'kasl.review.domestic.no': 'Foreign',
  'kasl.review.domestic.unknown': 'Cannot tell if domestic',
  'kasl.review.access.emptyLists': 'Lists with no matching records',
  'kasl.review.access.tabs': 'Access record review sections',
  'kasl.review.access.tab.summary': 'Summary and save',
  'kasl.review.access.tab.logins': 'Login anomalies',
  'kasl.review.access.tab.personalData': 'Personal data anomalies',
  'kasl.review.access.tab.ips': 'Logins by IP and blocked access',
  'kasl.review.access.tab.records': 'Past reviews',
  'kasl.review.access.tab.count': '{tab}, {count}',
  'kasl.review.access.title': 'Access record review',
  'kasl.review.access.description':
    'Check the anomalies in the review period, then record your opinion on the [Summary and save] tab and save. Viewing this page is recorded in the audit log.',
  'kasl.review.access.description.basis.article': 'Article 8 (2)',
  'kasl.review.access.description.basis.summary':
    'The frequency, method and follow-up procedure for checking the access logs and personal information downloads of personal information handlers must be set in the internal management plan and carried out.',
  'kasl.review.access.period': 'Review period: {from} to {to}',
  'kasl.review.access.previous': 'Previous review: {at}',
  'kasl.review.access.previous.none': 'Previous review: none yet.',
  'kasl.review.access.upToDate.title': 'No access logs to review now',
  'kasl.review.access.upToDate.next':
    'Access logs up to last month are all reviewed. Review this month’s logs from {date}.',
  'kasl.review.access.upToDate.period':
    'To review before this month ends, choose a period and select [Apply]. The anomalies of that period and the form to save the review appear.',
  'kasl.review.access.count.people': '{count}',
  'kasl.review.access.count.accounts': '{count}',
  'kasl.review.access.unreviewed': 'Months whose access logs are not reviewed yet: {months}',
  'kasl.review.access.unreviewed.show': 'Show from the first month not reviewed',
  'kasl.review.access.period.title': 'Change the review period',
  'kasl.review.access.period.help':
    'Access logs of a finished month are reviewed in the following month. The fields start filled with the months not reviewed yet, up to the end of last month. Change the dates and select [Apply] to review that period instead. Dates are in Korea Standard Time.',
  'kasl.review.access.period.reset': 'Use the default period',
  'kasl.review.access.anomalies': 'Anomalies by type',
  'kasl.review.access.thresholds':
    'Other thresholds: {failures} or more failed sign-ins a day from one IP, {subjects} or more records viewed a day by one admin.',
  'kasl.review.access.column.kind': 'Type',
  'kasl.review.access.column.count': 'Count',
  'kasl.review.access.foreignUnchecked':
    'Foreign IPs could not be determined because the domestic IP list is not available. Ask the operator to check.',
  'kasl.review.access.limited': 'Only the latest {limit} are listed. Counts cover everything.',
  'kasl.review.access.blocked.help':
    'Blocks from the same IP are recorded once an hour. The actual number of blocked attempts may be higher.',
  'kasl.review.access.bulkView.subjects':
    'Records viewed (repeat views of the same person included)',
  'kasl.review.access.loginsByIp': 'Sign-ins by IP',
  'kasl.review.access.blocked': 'Records of access blocked by IP rules ({count})',
  'kasl.review.access.actions':
    'Actions in this period: {ipBlocks} IP blocks, {roleChanges} role changes, {suspensions} account suspensions',
  'kasl.review.access.block.column': 'Block',
  'kasl.review.access.block.action': 'Block this IP',
  'kasl.review.access.block.of': 'Block this IP: {ip}',
  'kasl.review.access.block.title': 'Block IP',
  'kasl.review.access.block.body':
    '{ip} will be added to the block list. You may need to verify with your passkey again.',
  'kasl.review.access.block.done': 'Blocked {ip}.',
  'kasl.review.access.save.title': 'Save review',
  'kasl.review.access.opinion': 'Opinion',
  'kasl.review.access.opinion.help':
    'Describe what you checked and what you did. If nothing was wrong, say so.',
  'kasl.review.access.opinion.help.more':
    'Include what you confirmed about the operator server access records.',
  'kasl.review.access.opinion.required':
    'Enter your opinion. If nothing was wrong, write "No issues".',
  'kasl.review.access.serverChecked':
    'I checked the server access records in the operations report',
  'kasl.review.access.serverChecked.help':
    'Operator server access records (SSH and so on) are not shown here. Tick this when you checked them in the operations report.',
  'kasl.review.access.save.action': 'Save review',
  'kasl.review.access.saved': 'Saved the access record review.',
  'kasl.review.access.records': 'Recent access record reviews',
  'kasl.review.records.none': 'no records kept.',
  'kasl.review.records.failed': 'Could not load the {name}',
  'kasl.review.records.recent':
    'Shows the latest {count}. Download everything from the review record export.',
  'kasl.review.accounts.title': 'Account permission review',
  'kasl.review.accounts.description':
    'For every account that is not suspended, choose keep, change role or suspend and give a reason, then save. Role changes and suspensions take effect when you save.',
  'kasl.review.accounts.description.basis.article': 'Article 5 (1), (2)',
  'kasl.review.accounts.description.basis.summary':
    'Grant access only to the minimum extent the job needs, and change or revoke it without delay when a personal information handler or their duties change.',
  'kasl.review.accounts.due.datePassed':
    'The scheduled review date ({date}) has arrived. Review the permissions of every account.',
  'kasl.review.accounts.due.maxInterval':
    'The maximum interval since the last review has passed (it was due by {date}). Review the permissions of every account.',
  'kasl.review.accounts.notDue': 'No review is due right now. You can still review at any time.',
  'kasl.review.accounts.last': 'Last review: {at}',
  'kasl.review.accounts.last.none': 'Last review: none yet.',
  'kasl.review.accounts.form.title': 'Decision for each account',
  'kasl.review.accounts.form.help': 'There are {count} accounts to decide on.',
  'kasl.review.accounts.form.suspended':
    '{count} accounts that are already suspended are not included.',
  'kasl.review.accounts.roles.title': 'Permissions by role',
  'kasl.review.accounts.roles.help':
    'Permissions of the roles held by the accounts under review. Open a role to check them.',
  'kasl.review.accounts.roles.summary': '{role} ({count} accounts)',
  'kasl.review.accounts.roles.caption': 'Permissions of the {role} role by menu and action',
  'kasl.review.accounts.rolesLink': 'Edit in Roles and permissions',
  'kasl.review.accounts.group': 'Decision for {name}',
  'kasl.review.accounts.pending': 'Setup pending',
  'kasl.review.accounts.facts':
    'Last sign-in: {lastLogin} · Created: {created} · Valid until: {expires} · {passkeys} passkeys',
  'kasl.review.accounts.self':
    'To stop anyone from changing their own permissions, you cannot change your own role or suspend your own account.',
  'kasl.review.accounts.decision.keep': 'Keep',
  'kasl.review.accounts.decision.changeRole': 'Change role',
  'kasl.review.accounts.decision.suspend': 'Suspend',
  'kasl.review.accounts.decision.changedTo': 'Role changed to {role}',
  'kasl.review.accounts.decision.required': 'Choose keep, change role or suspend.',
  'kasl.review.accounts.role': 'New role',
  'kasl.review.accounts.role.choose': 'Select',
  'kasl.review.accounts.role.required': 'Choose the new role.',
  'kasl.review.accounts.opinion': 'Review opinion',
  'kasl.review.accounts.reason.help':
    'Enter why you decided so. It is kept in the review record. Example: still answers inquiries, left the organization',
  'kasl.review.accounts.opinion.help':
    'Add an overall opinion if you have one. You can leave it empty.',
  'kasl.review.accounts.save': 'Save review',
  'kasl.review.accounts.saved':
    'Saved the account permission review: {kept} kept, {changed} role changes, {suspended} suspended.',
  'kasl.review.accounts.rejected': 'Nothing was saved. {detail} Fix the decision and save again.',
  'kasl.review.accounts.done.title': 'Saved review result',
  'kasl.review.accounts.done.caption': 'Decisions saved at {at}',
  'kasl.review.schedule.title': 'Review dates',
  'kasl.review.schedule.current': 'A review alert appears every year on {dates}.',
  'kasl.review.schedule.default': 'These are the default dates.',
  'kasl.review.schedule.customized': 'These dates were customised. The defaults are {dates}.',
  'kasl.review.schedule.edit': 'Change review dates',
  'kasl.review.schedule.dates': 'Review dates',
  'kasl.review.schedule.dates.help':
    'Remove all dates to go back to the defaults. The dates repeat every year, so February goes up to the 28th.',
  'kasl.review.schedule.save': 'Save dates',
  'kasl.review.schedule.saved': 'Saved the review dates.',
  'kasl.review.schedule.cancelled': 'Cancelled changing the review dates.',
  'kasl.review.dormant.title': 'Unused accounts',
  'kasl.review.dormant.description':
    'Accounts that have not signed in for more than {days} days, and accounts that never finished setup before the invitation expired. Suspend each one or record why it is kept. The standard sets no period; the default of 90 days is a recommended value.',
  'kasl.review.dormant.description.basis.article': 'Article 5 (2)',
  'kasl.review.dormant.description.basis.summary':
    'When a personal information handler or their duties change, their access to the personal information processing system must be changed or revoked without delay.',
  'kasl.review.dormant.autoSuspend':
    'Automatic suspension is on. Unused accounts without a recorded reason to keep them are suspended overnight.',
  'kasl.review.dormant.caption': 'Accounts needing a decision',
  'kasl.review.dormant.summary': '{total} in total. Choose keep or suspend from the Manage menu.',
  'kasl.review.dormant.empty': 'No accounts need a decision',
  'kasl.review.dormant.empty.body': 'Accounts that go unused or never finish setup appear here.',
  'kasl.review.dormant.column.kind': 'Kind',
  'kasl.review.dormant.column.since': 'Since (KST)',
  'kasl.review.dormant.kind.dormant': 'Unused',
  'kasl.review.dormant.kind.setupExpired': 'Setup not finished',
  'kasl.review.dormant.keep': 'Keep',
  'kasl.review.dormant.keep.body':
    'The account {name} will be kept. After you record a reason it is not listed again for another {days} days.',
  'kasl.review.dormant.keep.done':
    'Keeping the account {name}. It will not be listed again until {next}.',
  'kasl.review.plan.title': 'Internal plan compliance review',
  'kasl.review.plan.description':
    'Check at least once a year whether the organization follows its internal management plan, and record the result. The privacy officer does it, or it is done under their responsibility. A saved record cannot be changed or deleted.',
  'kasl.review.plan.description.basis.article': 'Article 4 (4)',
  'kasl.review.plan.description.basis.summary':
    'The privacy officer must review and manage, at least once a year, how the internal management plan is carried out, including access control, access log retention and review, and encryption.',
  'kasl.review.plan.reviewedOn': 'Review date',
  'kasl.review.plan.reviewedOn.help':
    'The date the review was actually done. It cannot be later than today.',
  'kasl.review.plan.reviewedOn.future': 'The review date must be today or earlier. Check the date.',
  'kasl.review.plan.item.organization.basis.article': 'Article 4 (1) 1',
  'kasl.review.plan.item.organization.basis.summary':
    'The internal management plan must cover how the privacy organization is set up and run.',
  'kasl.review.plan.item.officer.basis.article': 'Article 4 (1) 2',
  'kasl.review.plan.item.officer.basis.summary':
    'The internal management plan must cover the qualifications and designation of the privacy officer.',
  'kasl.review.plan.item.roles.basis.article': 'Article 4 (1) 3',
  'kasl.review.plan.item.roles.basis.summary':
    'The internal management plan must cover the roles and responsibilities of the privacy officer and the people who handle personal information.',
  'kasl.review.plan.item.supervision-training.basis.article': 'Article 4 (1) 4, (2)',
  'kasl.review.plan.item.supervision-training.basis.summary':
    'The internal management plan must cover supervising and training the people who handle personal information, and training must be given regularly with set goals, audience, content and schedule.',
  'kasl.review.plan.item.access-rights.basis.article': 'Article 4 (1) 5, Article 5',
  'kasl.review.plan.item.access-rights.basis.summary':
    'The internal management plan must cover access rights. Grant only what the job needs, change or remove rights without delay when duties change, and keep the history for at least three years.',
  'kasl.review.plan.item.access-control.basis.article': 'Article 4 (1) 6, Article 6',
  'kasl.review.plan.item.access-control.basis.summary':
    'The internal management plan must cover access control: block unauthorized access and detect and respond to attempts to leak personal information.',
  'kasl.review.plan.item.encryption.basis.article': 'Article 4 (1) 7, Article 7',
  'kasl.review.plan.item.encryption.basis.summary':
    'The internal management plan must cover encryption. Passwords, unique identifiers and similar data are encrypted in storage and in transit.',
  'kasl.review.plan.item.access-logs.basis.article': 'Article 4 (1) 8, Article 8',
  'kasl.review.plan.item.access-logs.basis.summary':
    'The internal management plan must cover keeping and reviewing access logs: keep them, review them as often as the plan says, and investigate and act on anything unusual.',
  'kasl.review.plan.item.malware.basis.article': 'Article 4 (1) 9, Article 9',
  'kasl.review.plan.item.malware.basis.summary':
    'The internal management plan must cover malware prevention: install antivirus software, update it at least once a day, and apply security updates as soon as they are announced.',
  'kasl.review.plan.item.vulnerability.basis.article': 'Article 4 (1) 10',
  'kasl.review.plan.item.vulnerability.basis.summary':
    'The internal management plan must cover vulnerability checks to prevent leaks and theft of personal information.',
  'kasl.review.plan.item.physical.basis.article': 'Article 4 (1) 11, Article 10',
  'kasl.review.plan.item.physical.basis.summary':
    'The internal management plan must cover physical safeguards: keep documents and storage media with personal information in a locked place and control taking them in and out.',
  'kasl.review.plan.item.output-copy.basis.article': 'Article 4 (1) 12, Article 12',
  'kasl.review.plan.item.output-copy.basis.summary':
    'The internal management plan must cover safeguards for printing and copying: set the purpose and keep only the items the purpose needs.',
  'kasl.review.plan.item.destruction.basis.article': 'Article 4 (1) 13, Article 13',
  'kasl.review.plan.item.destruction.basis.summary':
    'The internal management plan must cover destruction of personal information so that it cannot be recovered.',
  'kasl.review.plan.item.breach-response.basis.article': 'Article 4 (1) 14',
  'kasl.review.plan.item.breach-response.basis.summary':
    'The internal management plan must cover setting up and carrying out a response plan for leaks of personal information.',
  'kasl.review.plan.item.risk.basis.article': 'Article 4 (1) 15',
  'kasl.review.plan.item.risk.basis.summary':
    'The internal management plan must cover risk analysis and management.',
  'kasl.review.plan.item.trustees.basis.article': 'Article 4 (1) 16',
  'kasl.review.plan.item.trustees.basis.summary':
    'The internal management plan must cover managing and supervising processors when processing is entrusted to them.',
  'kasl.review.plan.item.plan-upkeep.basis.article': 'Article 4 (1) 17, (3)',
  'kasl.review.plan.item.plan-upkeep.basis.summary':
    'The internal management plan must cover how the plan is set up, changed and approved. Reflect important changes right away and keep the revision history.',
  'kasl.review.plan.item.others.basis.article': 'Article 4 (1) 18',
  'kasl.review.plan.item.others.basis.summary':
    'The internal management plan may cover other matters needed to protect personal information.',
  'kasl.review.plan.checklist.lead':
    'The 18 items the law requires in the internal management plan are asked in five groups. For each group, look at the current values and the statements to check, then answer. The record keeps all 18 items one by one.',
  'kasl.review.plan.checklist.lead.basis.article': 'Article 4 (1), (4)',
  'kasl.review.plan.checklist.lead.basis.summary':
    'The internal management plan must cover items 1 to 18 of Article 4 (1), and the privacy officer must review and manage how it is carried out at least once a year. Asking the items in groups is the way this site records the review, not a format set by law.',
  'kasl.review.plan.checklist.viewPlan': 'View the internal management plan in force',
  'kasl.review.plan.noPlan.title': 'No internal management plan is in force',
  'kasl.review.plan.noPlan.body':
    'There is no plan to review, so the review cannot be recorded. Write an internal management plan and put it in force. A small business, individual or group handling fewer than 10,000 data subjects may omit it and records that on the same screen.',
  'kasl.review.plan.revisionChanged':
    'The items required in the plan changed by law after the last review. The current items are asked.',
  'kasl.review.plan.item.status.label': '{number}. {title}: result',
  'kasl.review.plan.status.COMPLIANT': 'Followed',
  'kasl.review.plan.status.INSUFFICIENT': 'Falls short',
  'kasl.review.plan.status.NOT_APPLICABLE': 'Not applicable',
  'kasl.review.plan.insufficient.title': 'There are things to fix',
  'kasl.review.plan.insufficient.body':
    'Fix them by the dates you set. For problems that could cause serious harm, the privacy officer should report the result to the head of the organization so that measures can be decided.',
  'kasl.review.plan.insufficient.source':
    "Guide to the Standards for Ensuring the Safety of Personal Information (Nov. 2026), page 58: the privacy officer should act on the results of the review and, for matters that could have a serious impact or cause harm, report the results to the business owner or head and decide on measures. This is the guide's explanation, not text of the law.",
  'kasl.review.plan.summary': 'Overall comments',
  'kasl.review.plan.summary.help':
    'Note what the answers above do not cover, such as who took part, how the review was done, and whether it was reported to the head of the organization. You can leave it empty.',
  'kasl.review.plan.answer.clear': 'Clear the answer',
  'kasl.review.plan.answer.clearOf': '{label}: Clear the answer',
  'kasl.review.plan.answer.cleared': 'The answer was cleared. Answer it again before saving.',
  'kasl.review.plan.errors.summary': '{count} fields need attention',
  'kasl.review.plan.errors.other': 'Other fields',
  'kasl.review.plan.save.note':
    'This button saves the answers of the five groups above and the overall comments together. After saving, the record cannot be changed or deleted.',
  'kasl.review.plan.column.result': 'Summary',
  'kasl.review.plan.result.counts':
    'Followed {compliant} · Falls short {insufficient} · Not applicable {notApplicable}',
  'kasl.review.plan.column.manage': 'Manage',
  'kasl.review.plan.detail.link': 'Details',
  'kasl.review.plan.detail.linkName': 'Details of the review on {date}',
  'kasl.review.plan.detail.title': 'Compliance review record ({date})',
  'kasl.review.plan.detail.description':
    'This is a saved review record. It cannot be changed or deleted.',
  'kasl.review.plan.detail.back': 'Internal plan compliance review',
  'kasl.review.plan.detail.notFound': 'No such review record.',
  'kasl.review.plan.detail.meta':
    'Reviewer {reviewer} · plan version {version} · item list: notice No. {revision}',
  'kasl.review.plan.detail.items': 'Results by item',
  'kasl.review.plan.detail.items.summary':
    'In item order. Items that differ from the previous review are noted in the comparison column.',
  'kasl.review.plan.column.item': 'Item',
  'kasl.review.plan.column.status': 'Status',
  'kasl.review.plan.column.memo': 'Memo',
  'kasl.review.plan.column.action': 'Next action',
  'kasl.review.plan.column.due': 'Deadline',
  'kasl.review.plan.column.change': 'Compared with last review',
  'kasl.review.plan.change.same': 'Same',
  'kasl.review.plan.change.changed': 'Last review: {before} → this review: {after}',
  'kasl.review.plan.change.new': 'New item',
  'kasl.review.plan.change.none': 'No previous review',
  'kasl.review.plan.followUp.title': 'To be fixed since the last review',
  'kasl.review.plan.followUp.lead':
    'Statements answered as not true in the review of {date}. Record completion when they are fixed. Dashboard alerts appear from 14 days before the due date. Due dates and completion records are how this site helps you keep track, not a format set by law.',
  'kasl.review.plan.followUp.none':
    'The review of {date} found nothing that was not true. Nothing is left to do.',
  'kasl.review.plan.followUp.currentDue': 'Current due date',
  'kasl.review.plan.followUp.dueChanged': '{due} (originally {original})',
  'kasl.review.plan.followUp.DONE': 'Done',
  'kasl.review.plan.followUp.DONE.on': 'Done ({date})',
  'kasl.review.plan.followUp.IN_PROGRESS': 'In progress (due {due})',
  'kasl.review.plan.followUp.OVERDUE': 'Overdue (due {due}, {days} days ago)',
  'kasl.review.plan.followUp.CARRIED': 'Reassessed in the next review',
  'kasl.review.plan.followUpCounts.overdue': 'Overdue {count}',
  'kasl.review.plan.followUpCounts.inProgress': 'In progress {count}',
  'kasl.review.plan.followUpCounts.done': 'Done {count}',
  'kasl.review.plan.followUpCounts.carried': 'Reassessed {count}',
  'kasl.review.plan.followUpCounts.none': 'None',
  'kasl.review.plan.column.followUp': 'Follow-up',
  'kasl.review.plan.column.followUpCounts': 'To be fixed',
  'kasl.review.plan.actionKind.DONE': 'Done',
  'kasl.review.plan.actionKind.DUE_CHANGED': 'Due date changed',
  'kasl.review.plan.actionKind.REOPENED': 'Completion cancelled',
  'kasl.review.plan.actionKind.DONE.button': 'Record completion',
  'kasl.review.plan.actionKind.DUE_CHANGED.button': 'Change due date',
  'kasl.review.plan.actionKind.REOPENED.button': 'Cancel completion',
  'kasl.review.plan.actionKind.DONE.open': '{item}: record completion',
  'kasl.review.plan.actionKind.DUE_CHANGED.open': '{item}: change due date',
  'kasl.review.plan.actionKind.REOPENED.open': '{item}: cancel completion',
  'kasl.review.plan.actionKind.DONE.title': 'Record completion',
  'kasl.review.plan.actionKind.DUE_CHANGED.title': 'Change due date',
  'kasl.review.plan.actionKind.REOPENED.title': 'Cancel completion',
  'kasl.review.plan.actionKind.DONE.confirm': 'Record completion',
  'kasl.review.plan.actionKind.DUE_CHANGED.confirm': 'Record due date change',
  'kasl.review.plan.actionKind.REOPENED.confirm': 'Record cancellation',
  'kasl.review.plan.actionKind.DONE.saved': 'Recorded completion for {item}.',
  'kasl.review.plan.actionKind.DUE_CHANGED.saved': 'Changed the due date for {item}.',
  'kasl.review.plan.actionKind.REOPENED.saved': 'Cancelled completion for {item}.',
  'kasl.review.plan.actionKind.DONE.note': 'What was done',
  'kasl.review.plan.actionKind.DONE.note.help':
    'Describe how the shortfall was fixed, so the next review can see what changed. Do not enter personal data such as names or contacts.',
  'kasl.review.plan.actionKind.DONE.note.required': 'Enter what was done.',
  'kasl.review.plan.actionKind.DUE_CHANGED.note': 'Reason',
  'kasl.review.plan.actionKind.DUE_CHANGED.note.help':
    'Explain why the action could not be finished in time, so later readers know why it changed.',
  'kasl.review.plan.actionKind.DUE_CHANGED.note.required': 'Enter a reason.',
  'kasl.review.plan.actionKind.REOPENED.note': 'Reason',
  'kasl.review.plan.actionKind.REOPENED.note.help':
    'Explain why the completion was wrong or the shortfall came back, so later readers know why it changed.',
  'kasl.review.plan.actionKind.REOPENED.note.required': 'Enter a reason.',
  'kasl.review.plan.actionKind.DONE.doneOn': 'Completion date',
  'kasl.review.plan.actionKind.DONE.doneOn.help':
    'The day the action was actually finished, between the review date and today.',
  'kasl.review.plan.actionKind.DONE.doneOn.required': 'Enter the completion date.',
  'kasl.review.plan.actionKind.DONE.doneOn.future': 'The completion date must be today or earlier.',
  'kasl.review.plan.actionKind.DONE.doneOn.before':
    'The completion date must be on or after the review date.',
  'kasl.review.plan.actionKind.DONE.doneBy': 'Person or department who acted',
  'kasl.review.plan.actionKind.DONE.doneBy.help':
    'If empty, the administrator recording this is taken as the one who acted. A department or title is fine instead of a name.',
  'kasl.review.plan.actionKind.DONE.evidence': 'Where the evidence is',
  'kasl.review.plan.actionKind.DONE.evidence.help':
    'Only where the evidence is kept, such as an approval document number. No files are uploaded (evidence may contain personal data). Optional.',
  'kasl.review.plan.actionKind.DUE_CHANGED.newDueOn': 'New due date',
  'kasl.review.plan.actionKind.DUE_CHANGED.newDueOn.help':
    'Between today and one year after the review date. Longer actions are reassessed in the next review. Dashboard alerts appear from 14 days before.',
  'kasl.review.plan.actionKind.DUE_CHANGED.past': 'The new due date must be today or later.',
  'kasl.review.plan.actionKind.DUE_CHANGED.same':
    'Choose a date different from the current due date.',
  'kasl.review.plan.actionKind.DONE.saveNote':
    'Records cannot be changed or deleted after saving. If you made a mistake, record a cancellation.',
  'kasl.review.plan.actionKind.DUE_CHANGED.saveNote':
    'Records cannot be changed or deleted after saving. If you made a mistake, change the due date again.',
  'kasl.review.plan.actionKind.REOPENED.saveNote':
    'Records cannot be changed or deleted after saving. If you cancelled by mistake, record the completion again.',
  'kasl.review.plan.history.title': 'Follow-up records',
  'kasl.review.plan.history.none': 'No follow-up records yet.',
  'kasl.review.plan.history.by': '{at}, {name}',
  'kasl.review.plan.history.doneOn': 'Completed: {date}',
  'kasl.review.plan.history.newDueOn': 'New due date: {date}',
  'kasl.review.plan.history.note.DONE': 'What was done: {note}',
  'kasl.review.plan.history.note.DUE_CHANGED': 'Reason: {note}',
  'kasl.review.plan.history.note.REOPENED': 'Reason: {note}',
  'kasl.review.plan.history.doneBy': 'Person or department: {doneBy}',
  'kasl.review.plan.history.evidence': 'Evidence: {evidence}',
  'kasl.review.plan.reviewedOn.beforeLast':
    'A later review exists ({date}). What this review plans to fix will not trigger alerts.',
  'kasl.review.plan.detail.summary': 'Overall comments',
  'kasl.review.plan.detail.summary.none': 'No overall comments.',
  'kasl.review.plan.detail.pageTitle': 'Compliance review record',
  'kasl.review.plan.start': 'Start the review',
  'kasl.review.plan.form.title': 'Review how the internal plan is carried out',
  'kasl.review.plan.state.never':
    'No review record is kept. Review at least once a year after the internal plan takes effect.',
  'kasl.review.plan.state.last': 'The last review was on {date}. Review at least once a year.',
  'kasl.review.plan.save': 'Save review answers',
  'kasl.review.plan.saved': 'Saved the internal plan compliance review.',
  'kasl.review.plan.records': 'Past compliance reviews',
  'kasl.review.plan.column.version': 'Plan version',
  'kasl.review.plan.version': 'Version {version}',
  'kasl.review.plan.formError':
    'The review items could not be loaded, so the review cannot be recorded. Please try again.',
  'kasl.review.plan.reload': 'Reload the values',
  'kasl.review.plan.reload.help':
    'After changing a value on another screen, select this to refresh the values and statements below. The answers you chose or entered stay.',
  'kasl.review.plan.reload.done':
    'Values reloaded at {time}. The answers you chose or entered are still here.',
  'kasl.review.plan.reload.failed':
    'The values could not be reloaded. The values below are the ones loaded earlier.',
  'kasl.review.plan.group.values': 'Current values',
  'kasl.review.plan.group.checks': 'Statements to check',
  'kasl.review.plan.group.notices': 'Facts to check before you answer',
  'kasl.review.plan.group.question': 'Are all the statements above true?',
  'kasl.review.plan.group.name': '{group}: Are all the statements above true?',
  'kasl.review.plan.group.ALL_TRUE': 'All are true',
  'kasl.review.plan.group.SOME_NOT': 'Some are not true',
  'kasl.review.plan.group.SOME_NOT.help':
    'Choose this too if there is anything you could not confirm.',
  'kasl.review.plan.group.required': 'Choose either "All are true" or "Some are not true".',
  'kasl.review.plan.group.which': 'Statements that are not true',
  'kasl.review.plan.group.which.lead':
    'Choose everything that is not true or that you could not confirm, and enter how and by when you will fix it. For anything you could not confirm, enter who will confirm it, how and by when. Statements you do not choose are recorded as true.',
  'kasl.review.plan.group.which.required': 'Choose at least one statement that is not true.',
  'kasl.review.plan.accounts': 'People with admin accounts (suspended accounts excluded)',
  'kasl.review.plan.accounts.name': 'Name',
  'kasl.review.plan.accounts.role': 'Role',
  'kasl.review.plan.accounts.personalData': 'Menus with personal information',
  'kasl.review.plan.accounts.personalData.yes': 'Can use',
  'kasl.review.plan.accounts.personalData.no': 'Cannot use',
  'kasl.review.plan.accounts.lastLogin': 'Last sign-in',
  'kasl.review.plan.accounts.lastLogin.never': 'Never signed in',
  'kasl.review.plan.check.memo': 'What is different?',
  'kasl.review.plan.check.memo.help':
    'Describe how the actual situation differs. Do not enter personal information such as names or contact details.',
  'kasl.review.plan.check.memo.required': 'Enter what is different.',
  'kasl.review.plan.check.action': 'How will it be fixed?',
  'kasl.review.plan.check.action.help':
    'Enter who will do what. A department or job title is enough instead of a name.',
  'kasl.review.plan.check.action.required': 'Enter how it will be fixed.',
  'kasl.review.plan.check.dueOn': 'By when?',
  'kasl.review.plan.check.dueOn.help':
    'Set a date within one year of the review date. Dashboard alerts appear from 14 days before the due date.',
  'kasl.review.plan.check.dueOn.required': 'Choose the date it will be fixed by.',
  'kasl.review.plan.check.dueOn.before': 'The due date must be on or after the review date.',
  'kasl.review.plan.check.dueOn.tooLate':
    'Set a due date within one year of the review date. Enter longer work again at the next review.',
  'kasl.review.plan.check.fixed': 'How was it fixed?',
  'kasl.review.plan.check.fixed.help':
    'The last review planned to fix this and no completion was recorded. Enter what was done. Do not enter personal information such as names or contact details.',
  'kasl.review.plan.check.fixed.required': 'Enter how it was fixed.',
  'kasl.review.plan.check.last': 'To be fixed since the last review ({date}): {action} (due {due})',
  'kasl.review.plan.check.last.state': 'Follow-up',
  'kasl.review.plan.check.name': 'Item {numbers}: {title}',
  'kasl.review.plan.sections.summary': 'View the text in the plan',
  'kasl.review.plan.sections.name': 'Internal management plan, item {number}: {title}',
  'kasl.review.plan.sections.missing':
    'Heading {number} was not found in the plan in force. Check it on the internal management plan screen.',
  'kasl.review.plan.link.policy-contacts': 'Open the privacy policy contacts',
  'kasl.review.plan.link.accounts': 'Open account management',
  'kasl.review.plan.link.account-review': 'Open the regular access review',
  'kasl.review.plan.link.privacy-training': 'Open privacy training',
  'kasl.review.plan.link.dormant-accounts': 'Open unused accounts',
  'kasl.review.plan.link.access-rules': 'Open IP access control',
  'kasl.review.plan.link.access-review': 'Open the access log review',
  'kasl.review.plan.link.audit': 'Open the audit log',
  'kasl.review.plan.link.retention-holds': 'Open deletion holds',
  'kasl.review.plan.link.privacy-incidents': 'Open breach records',
  'kasl.review.plan.link.internal-plan': 'Open the internal management plan',
  'kasl.review.plan.link.policy-questions': 'Open the drafting helper answers',
  'kasl.review.plan.omitted.title':
    'The internal management plan is omitted, so this review is not done',
  'kasl.review.plan.omitted.body':
    'On {date}, {name} recorded that the internal management plan is omitted (a small business, individual or group handling fewer than 10,000 data subjects). There is no plan to review, so this review is not asked. The organization must still do the following.',
  'kasl.review.plan.omitted.training': 'Privacy training: train regularly and record it.',
  'kasl.review.plan.omitted.access': 'Access log review: once a month.',
  'kasl.review.plan.omitted.accounts': 'Regular access review: when the dashboard alert appears.',
  'kasl.review.plan.omitted.dormant': 'Unused accounts: when the dashboard alert appears.',
  'kasl.review.plan.omitted.link': 'View or cancel the omission record',
  'kasl.review.plan.noPlan.link': 'Go to the internal management plan',
  'kasl.review.plan.column.checkText': 'Statement checked',
  'kasl.review.plan.followUp.memo': 'What is different',
  'kasl.review.plan.followUp.action': 'How to fix it',
  'kasl.review.usageNotice.title': 'Notice of use and provision of personal information',
  'kasl.review.usageNotice.description':
    'An organization that handles personal information of a very large number of people must tell them (the data subjects), at least once a year, how it used their personal information and to whom it provided it. Most small organizations are not covered. Choose here every year whether your organization is covered, and if it is, notify the data subjects and record it.',
  'kasl.review.usageNotice.description.subject': 'Who must notify',
  'kasl.review.usageNotice.description.basis.article': 'Article 20-2 (1)',
  'kasl.review.usageNotice.description.basis.summary':
    'Personal information controllers that meet the criteria set by Presidential Decree must periodically notify data subjects of how their personal information was used and provided, or of how to reach a system that shows it. The criteria and frequency are in Article 15-3 of the Enforcement Decree of the same Act.',
  'kasl.review.usageNotice.guide.summary': 'What to notify, how, and who is excluded',
  'kasl.review.usageNotice.guide.items':
    'What to tell: the purposes of collection and use and the items collected; the third parties that received personal information, the purposes, and the items provided. Information provided to investigators under the Protection of Communications Secrets Act or the Telecommunications Business Act is excluded.',
  'kasl.review.usageNotice.guide.items.basis.article': 'Article 15-3 (3)',
  'kasl.review.usageNotice.guide.items.basis.summary':
    'The notice covers the purposes of collection and use and the items collected, and the third parties that received personal information, the purposes and the items provided. Information provided under Articles 13, 13-2 and 13-4 of the Protection of Communications Secrets Act and Article 83 (3) of the Telecommunications Business Act is excluded.',
  'kasl.review.usageNotice.guide.method':
    'How (paragraph 4): mail, email, phone, text message, or another way the data subject can easily check. A pop-up may be used only to tell how to reach a screen that shows the history.',
  'kasl.review.usageNotice.guide.excluded':
    'Who is excluded (paragraph 2): people who refused the notice (members can refuse in My account), your own staff and the contacts of staff at other public institutions, corporations or organizations or of individuals, processed for work, and data subjects whose information was used or provided under a specific law or legal obligation, or by a public institution for its duties.',
  'kasl.review.usageNotice.guide.noContact':
    'You need not notify data subjects whose contact details you did not collect (for example, submitters of a form without email). If you collected contact details of non-members (form submitters, guest commenters), notify them outside the site and record it below.',
  'kasl.review.usageNotice.guide.noContact.basis.article': 'Article 20-2 (1), proviso',
  'kasl.review.usageNotice.guide.noContact.basis.summary':
    'Notice may be omitted when no personal information that allows notifying the data subject, such as contact details, was collected or kept.',
  'kasl.review.usageNotice.channel': 'Send the notice: {channel}',
  'kasl.review.usageNotice.manual.title': 'Notices you sent yourself',
  'kasl.review.usageNotice.manual.description':
    'Record notices sent outside the site (mail, text messages, emails you sent). Notices the site sends to members are recorded automatically. Records cannot be changed or deleted.',
  'kasl.review.usageNotice.noticedOn': 'Notice date',
  'kasl.review.usageNotice.noticedOn.help':
    'The day you actually notified. The next deadline (one year later) counts from this day. It must be today or earlier.',
  'kasl.review.usageNotice.noticedOn.required': 'Enter the notice date.',
  'kasl.review.usageNotice.noticedOn.future': 'The notice date must be today or earlier.',
  'kasl.review.usageNotice.method': 'Method',
  'kasl.review.usageNotice.method.help': 'Asked to record that you used a method the law allows.',
  'kasl.review.usageNotice.method.help.basis.article': 'Article 15-3 (4)',
  'kasl.review.usageNotice.method.help.basis.summary':
    'The notice must be given at least once a year by a method the data subject can easily check, such as letter, email, phone or text message, or by an in-service notice.',
  'kasl.review.usageNotice.method.required': 'Choose the method.',
  'kasl.review.usageNotice.method.EMAIL': 'Email',
  'kasl.review.usageNotice.method.WRITTEN': 'Letter',
  'kasl.review.usageNotice.method.SMS': 'Text message',
  'kasl.review.usageNotice.method.PHONE': 'Phone',
  'kasl.review.usageNotice.method.POPUP': 'Pop-up (only to tell how to reach the history screen)',
  'kasl.review.usageNotice.method.OTHER': 'Other (describe it in the summary)',
  'kasl.review.usageNotice.method.channel': '{method} (sent by the site)',
  'kasl.review.usageNotice.recipientCount': 'People notified',
  'kasl.review.usageNotice.recipientCount.help':
    'The number of data subjects notified, so you can later check that everyone was notified.',
  'kasl.review.usageNotice.recipientCount.invalid': 'Enter the number of people as digits.',
  'kasl.review.usageNotice.summary': 'Summary',
  'kasl.review.usageNotice.summary.help':
    'Briefly describe whom you notified and what you told them. Do not enter contact details.',
  'kasl.review.usageNotice.summary.help.more':
    'For example: event applicants whose contact details were collected',
  'kasl.review.usageNotice.summary.required': 'Enter a short summary.',
  'kasl.review.usageNotice.add': 'Add a notice record',
  'kasl.review.usageNotice.add.title': 'Add a record of a notice you sent',
  'kasl.review.usageNotice.save': 'Save usage notice record',
  'kasl.review.usageNotice.saved': 'Saved the notice record at {time}.',
  'kasl.review.usageNotice.mail.pending': '{count} emails being sent',
  'kasl.review.usageNotice.mail.sent': '{count} emails sent',
  'kasl.review.usageNotice.mail.failed': '{count} emails failed',
  'kasl.review.usageNotice.people': 'People to notify',
  'kasl.review.usageNotice.mailPending':
    '{count} notice emails to data subjects are still being sent. Emails that cannot be sent are retried for up to 5 days.',
  'kasl.review.usageNotice.mailFailed':
    '{count} emails of the most recent notice sent by email could not be sent to the data subjects. This screen does not show who was not reached. If many failed, check the mail settings and send the notice again. People whose email was already sent will be sent it once more. If you told them by text message, phone or letter, record it with [Add a notice record].',
  'kasl.review.usageNotice.records': 'Past notices',
  'kasl.review.usageNotice.omitted':
    'The record of omitting the internal management plan says your organization handles fewer than 10,000 data subjects. If that is right, this duty does not apply to your organization.',
  'kasl.review.usageNotice.target.title': 'Whether your organization must notify in {year}',
  'kasl.review.usageNotice.target.question':
    'On a daily average from October to December {year}, did your organization handle personal information of 1,000,000 or more people, or unique identifying information (such as resident registration numbers) or sensitive information (such as health) of 50,000 or more people?',
  'kasl.review.usageNotice.target.subject': 'Duty to notify',
  'kasl.review.usageNotice.target.lead':
    'Count all personal information your organization handles, not only what is on this site (include other systems and paper lists). If it applies, notify the data subjects at least once within {year}.',
  'kasl.review.usageNotice.target.more':
    'Unique identifying information means resident registration, passport, driver license and alien registration numbers. Sensitive information covers ideology and belief, joining or leaving a labor union or political party, political opinion, health, sex life, genetic information, criminal records, biometric data made to recognize a person such as face or fingerprint templates, and race or ethnicity. Lists of church, party or labor union members and patient records contain sensitive information. The number changes every year, so choose again every year. Failing to notify can lead to a fine of up to 30 million won (Article 75 (2) item 3 of the Personal Information Protection Act).',
  'kasl.review.usageNotice.target.NOT_TARGET': 'No',
  'kasl.review.usageNotice.target.NOT_TARGET.help':
    'Neither applies. Your organization has no duty to notify in {year}.',
  'kasl.review.usageNotice.target.TARGET': 'Yes',
  'kasl.review.usageNotice.target.TARGET.help':
    'At least one applies. Notify the data subjects at least once within {year} and record it here.',
  'kasl.review.usageNotice.target.required': 'Choose either "No" or "Yes".',
  'kasl.review.usageNotice.target.current':
    'The answer for {year} is "{answer}". If it changed, choose again and save. Earlier answers stay in the record.',
  'kasl.review.usageNotice.target.save': 'Save the answer for {year}',
  'kasl.review.usageNotice.target.saved': 'Saved the answer for {year} at {time}.',
  'kasl.review.usageNotice.target.answers': 'Past answers',
  'kasl.review.usageNotice.target.year': 'Year',
  'kasl.review.usageNotice.target.answer': 'Answer',
  'kasl.review.usageNotice.target.answeredBy': 'Answered by',
  'kasl.review.usageNotice.target.answeredAt': 'Answered on',
  'kasl.review.usageNotice.counts.title': 'People whose personal information this site keeps',
  'kasl.review.usageNotice.counts.kind': 'Kind',
  'kasl.review.usageNotice.counts.count': 'Number',
  'kasl.review.usageNotice.counts.PEOPLE': '{count} people',
  'kasl.review.usageNotice.counts.RECORDS': '{count} records',
  'kasl.review.usageNotice.counts.total': 'Total',
  'kasl.review.usageNotice.counts.total.value': 'Up to {count} people',
  'kasl.review.usageNotice.counts.note':
    'A person listed in several places is counted several times. Personal information your organization handles outside this site (other systems, paper lists) is not included. These are current numbers; the criteria use the daily average from October to December last year.',
  'kasl.review.usageNotice.counts.none':
    'This site has no feature that keeps personal information of visitors (admin accounts are not counted).',
  'kasl.review.usageNotice.tell.title': 'Notify the data subjects',
  'kasl.review.usageNotice.tell.notTarget':
    'Use this for a year in which your organization must notify. You can also add a notice you sent without the duty to the past notice records below.',
  'kasl.review.usageNotice.tell.open': 'Show how to notify',
  'kasl.review.usageNotice.tell.noChannel':
    'This screen has no way to send the notice. Notify the data subjects yourself by email, text message, mail or phone using the contacts your organization has, then record the date, the method and the number of people below. Leave out people who refused notices. You need not notify people whose contact details you do not have.',
  'kasl.review.usageNotice.tell.noChannel.basis.article': 'Article 15-3 (2), (4)',
  'kasl.review.usageNotice.tell.noChannel.basis.summary':
    'Data subjects who refused notices and others listed are left out, and the notice is given at least once a year by mail, email, phone, text message or another way the data subject can easily check.',
  'kasl.review.usageNotice.target.lead.basis.article': 'Article 15-3 (1)',
  'kasl.review.usageNotice.target.lead.basis.summary':
    'The duty to notify use and provision applies to controllers that, by the daily average over the last three months of the previous year, process sensitive or unique identifying information of 50,000 or more people or personal information of 1,000,000 or more people.',
  'kasl.review.training.title': 'Privacy training for administrators',
  'kasl.review.training.description':
    'Decide when and how your organization trains the administrators who handle the personal data of members and applicants, and record the training date and who was trained.',
  'kasl.review.training.description.basis.article': 'Article 28 (2)',
  'kasl.review.training.description.basis.summary':
    'A personal information controller must regularly give personal information handlers the training needed to ensure personal information is handled properly.',
  'kasl.review.training.duty.REQUIRED.title': 'Required by law',
  'kasl.review.training.duty.REQUIRED':
    'Regardless of its size, your organization must regularly train the administrators who handle personal data. Even an organization that may omit the internal management plan cannot omit this training.',
  'kasl.review.training.duty.DEPENDS.title':
    'Required by law if you have staff or people who run the site with you',
  'kasl.review.training.duty.DEPENDS':
    'Regardless of its size, your organization must regularly train the staff who handle personal data. If the representative runs the site alone without staff, it is not a duty, but we recommend that the representative also takes the training.',
  'kasl.review.training.duty.RECOMMENDED.title':
    'Recommended, not required, when the representative runs the site alone',
  'kasl.review.training.duty.RECOMMENDED':
    'Even with no staff to train, incidents are less likely when the representative knows how to handle personal data. Once you have staff or another administrator, your organization must train that person.',
  'kasl.review.training.how.title': 'What to do',
  'kasl.review.training.how.check':
    'In "Training status by administrator" below, check who needs training and by when.',
  'kasl.review.training.how.train':
    'Have those administrators take the training. Online courses are available on the Personal Information Education site of the Personal Information Protection Commission.',
  'kasl.review.training.how.train.link': 'Personal Information Education site',
  'kasl.review.training.how.record':
    'After the training, choose [Add a training record] and enter the date and the trained administrators. The to-do alert then disappears and the next due date is set.',
  'kasl.review.training.people.title': 'Training status by administrator',
  'kasl.review.training.people.description':
    'Administrators with permissions on menus that handle personal data need training. Invited administrators who have not signed in yet are included.',
  'kasl.review.training.people.excluded':
    '{count} administrator(s) without permissions on personal data are not in this table because they do not need this training.',
  'kasl.review.training.people.none': 'No administrator has permissions on personal data.',
  'kasl.review.training.people.column.name': 'Administrator',
  'kasl.review.training.people.column.role': 'Role',
  'kasl.review.training.people.column.last': 'Last trained on',
  'kasl.review.training.people.column.due': 'Next training due',
  'kasl.review.training.people.column.state': 'Status',
  'kasl.review.training.people.last.none': 'No record',
  'kasl.review.training.people.due.beforeAccess': 'Before handling personal data',
  'kasl.review.training.people.due.unknown': 'Training needed now',
  'kasl.review.training.state.FIRST_OVERDUE': 'First training overdue',
  'kasl.review.training.state.OVERDUE': 'Regular training overdue',
  'kasl.review.training.state.NO_RECORD': 'No training record kept',
  'kasl.review.training.state.FIRST_NEEDED': 'First training needed',
  'kasl.review.training.state.FIRST_SOON': 'First training needed (not yet due)',
  'kasl.review.training.state.SOON': 'Regular training due within a month',
  'kasl.review.training.state.DONE': 'Trained',
  'kasl.review.training.add': 'Add a training record',
  'kasl.review.training.add.description':
    'Add it after the training. This is evidence that your organization gave the training, so a saved record cannot be changed or deleted. If you saved it wrong, add a new record with the correct content.',
  'kasl.review.training.waiting': '{count} administrator(s) need training',
  'kasl.review.training.waiting.body':
    '{names}. If they have not been trained yet, have them take the training first, then record it here. Online courses are available on the Personal Information Education site.',
  'kasl.review.training.saved': 'Saved the training record.',
  'kasl.review.training.schedule.edit': 'Change training schedule',
  'kasl.review.training.trainedOn': 'Training date',
  'kasl.review.training.trainedOn.help':
    'The next due date of the trained administrators is counted from this date. You can record a past training, but not a date after today.',
  'kasl.review.training.trainedOn.required': 'Enter the training date.',
  'kasl.review.training.trainedOn.future':
    'The training date must be today or earlier. Check the date.',
  'kasl.review.training.attendees': 'Trained administrators',
  'kasl.review.training.attendees.help':
    'The last training date of each selected administrator changes, and the training alert for that administrator disappears. Leave this empty if only people without an administrator account were trained.',
  'kasl.review.training.attendees.all': 'Select all administrators who need training',
  'kasl.review.training.attendees.allDone':
    'Selected all {count} administrators who need training.',
  'kasl.review.training.attendees.notHandler': 'No permissions on personal data',
  'kasl.review.training.attendees.required':
    'Select the trained administrators, or enter people without an administrator account below.',
  'kasl.review.training.otherAudience': 'People without an administrator account',
  'kasl.review.training.otherAudience.help':
    'If you also trained people who handle personal data without an administrator account, enter who they are. Example: 3 volunteers who help with event registration',
  'kasl.review.training.summary': 'Training content',
  'kasl.review.training.summary.help':
    'Briefly enter what was covered and how. Example: the course for personal information handlers on the Personal Information Education site, online',
  'kasl.review.training.summary.help.more':
    'It shows what your organization covered when the internal management plan is reviewed or a supervisory authority asks for material. The guide to the security standards says to record the date, content and attendees.',
  'kasl.review.training.summary.required': 'Briefly enter the training content.',
  'kasl.review.training.recorder':
    'The account you are signed in with is recorded as the admin who entered this record.',
  'kasl.review.training.save': 'Save training record',
  'kasl.review.training.schedule.title': 'Training schedule',
  'kasl.review.training.schedule.description':
    'Decide when and how your organization trains administrators. The due dates and to-do alerts for each administrator follow this schedule.',
  'kasl.review.training.schedule.interval': 'Regular training interval',
  'kasl.review.training.schedule.interval.help':
    'For each administrator, a to-do alert appears one month before this period has passed since the last training. The law only says "regularly"; the guide to the security standards recommends at least once a year.',
  'kasl.review.training.schedule.interval.YEARLY': 'Every year (default)',
  'kasl.review.training.schedule.interval.HALF_YEARLY': 'Every 6 months',
  'kasl.review.training.schedule.firstTraining': 'First training for a new administrator',
  'kasl.review.training.schedule.firstTraining.help':
    'Incidents can happen when a new administrator views or downloads personal data without knowing how to handle it, so decide by when the first training must take place. The site does not block permissions when the training is missing.',
  'kasl.review.training.schedule.firstTraining.BEFORE_ACCESS':
    'Before handling personal data (default)',
  'kasl.review.training.schedule.firstTraining.WITHIN_7_DAYS':
    'Within 7 days after the account is created',
  'kasl.review.training.schedule.firstTraining.WITHIN_30_DAYS':
    'Within 30 days after the account is created',
  'kasl.review.training.schedule.methods': 'Training methods',
  'kasl.review.training.schedule.methods.help':
    'Select every method your organization mainly uses. Your organization must decide the methods in advance, and the guide says you can choose what suits your situation.',
  'kasl.review.training.schedule.methods.ONLINE':
    'Online courses on the Personal Information Education site (default)',
  'kasl.review.training.schedule.methods.HANDOUT': 'Circulating training material',
  'kasl.review.training.schedule.methods.IN_PERSON': 'Group training',
  'kasl.review.training.schedule.methods.EXTERNAL': 'Training by an outside organization',
  'kasl.review.training.schedule.methods.required': 'Select at least one training method.',
  'kasl.review.training.schedule.save': 'Save training schedule',
  'kasl.review.training.schedule.saved': 'Saved the training schedule at {time}.',
  'kasl.review.training.records': 'Past training records',
  'kasl.review.training.column.recorder': 'Recorded by',
  'kasl.review.training.invite.title': 'A role that handles personal data also needs training',
  'kasl.review.training.invite.BEFORE_ACCESS':
    'Under the training schedule, a new administrator must take the first training before handling personal data. Have the new administrator take the training by then, and record the administrator as trained on the privacy training screen afterwards.',
  'kasl.review.training.invite.WITHIN_7_DAYS':
    'Under the training schedule, a new administrator must take the first training within 7 days after the account is created. Have the new administrator take the training by then, and record the administrator as trained on the privacy training screen afterwards.',
  'kasl.review.training.invite.WITHIN_30_DAYS':
    'Under the training schedule, a new administrator must take the first training within 30 days after the account is created. Have the new administrator take the training by then, and record the administrator as trained on the privacy training screen afterwards.',
  'kasl.review.training.invite.link': 'Open the privacy training screen',
  'kasl.review.operatorTasks.title': 'Operator routine tasks',
  'kasl.review.operatorTasks.description':
    'When the server operator last did their routine tasks. The server access record review is done every month for the previous month, and the restore drill every year. After the operator does a task and records the result on the server, it shows here. If a due date has passed or there is no record, tell the operator.',
  'kasl.review.operatorTasks.description.basis.article': 'Article 8 (2)',
  'kasl.review.operatorTasks.description.basis.summary':
    'The frequency, method and follow-up procedure for checking the access logs and personal information downloads of personal information handlers must be set in the internal management plan and carried out.',
  'kasl.review.operatorTasks.description.more':
    'These cycles are the defaults. The restore drill is part of the backup and recovery plan for disasters. Article 11 of the Standards for Ensuring the Safety of Personal Information makes that plan mandatory for large and mid-sized companies with 100,000 or more data subjects, and for small businesses and organizations with 1,000,000 or more.',
  'kasl.review.operatorTasks.column.task': 'Task',
  'kasl.review.operatorTasks.column.last': 'Last done',
  'kasl.review.operatorTasks.column.result': 'Result',
  'kasl.review.operatorTasks.column.due': 'Next due',
  'kasl.review.operatorTasks.column.note': "Operator's note",
  'kasl.review.operatorTasks.firstDue': '{date} (first due date)',
  'kasl.review.operatorTasks.firstDue.help':
    'First due date: for a task with no record yet, the first due date is one interval after the missing record was first noticed.',
  'kasl.review.operatorTasks.result.ok': 'No issues',
  'kasl.review.operatorTasks.result.failed': 'Issues found',
  'kasl.review.operatorTasks.result.none': 'No record',
  'kasl.review.operatorTasks.result.unreadable': 'Result could not be read',
  'kasl.review.records.title': 'Export review records',
  'kasl.review.records.description':
    'Download review result records as a zip of spreadsheet files (CSV), one per type. Use them as evidence of data protection efforts or in operations reports.',
  'kasl.review.records.contents':
    'Only review results are included. IP addresses, raw access records, data subject references, email addresses and phone numbers are not. The download is recorded in the audit log.',
  'kasl.review.records.period.help':
    'Dates are in Korea Standard Time. Choose up to one year at a time within the retained records; download longer periods in parts.',
  'kasl.review.records.period.tooLong':
    'You can download up to one year at a time. Split the period so that the server does not build one very large file.',
  'kasl.review.records.from.required': 'Enter the start date.',
  'kasl.review.records.to.required': 'Enter the end date.',
  'kasl.review.records.kinds': 'Records to download',
  'kasl.review.records.kinds.required': 'Choose at least one type of record.',
  'kasl.review.records.kind.privacyTraining': 'Privacy staff training records',
  'kasl.review.records.kind.usageNotice': 'Use and provision notice records',
  'kasl.review.records.kind.dormantKeep': 'Reasons for keeping unused accounts',
  'kasl.review.records.kind.malwareScan': 'Malware scan summary',
  'kasl.review.records.kind.destructionRegister': 'Destruction records',
  'kasl.review.records.kind.destructionRegister.help':
    'Counts, by date, kind and basis, the personal data the site deleted automatically, the form submissions admins destroyed directly and what was destroyed when a legal hold ended. Other things admins deleted (forced member withdrawal, deleted posts and so on) and paper or off-server destruction are not included: add them after downloading if needed.',
  'kasl.review.records.kind.scaleDuty': 'Liability guarantee and CISO records',
  'kasl.review.records.download': 'Download',
  'kasl.review.records.preparing': 'Preparing the file.',
  'kasl.review.records.reason.body':
    'Enter why you are downloading the review records. You may need to verify with your passkey again.',
  'kasl.review.records.done': 'Downloaded {name}.',
  'kasl.access.title': 'IP access control',
  'kasl.access.description':
    'Use this to limit where the admin area can be opened from (for example, only the office) or to block troublesome visitors. Decide which IP addresses can reach the admin area and the site. Every change is recorded in the audit log with its reason. Changes that would block the IP you are using are not saved, because you would lock yourself out.',
  'kasl.access.status.title': 'Current status',
  'kasl.access.status.currentIp': 'Your current IP',
  'kasl.access.domestic.title': 'Admin access from domestic IPs only',
  'kasl.access.domestic.on': 'In use',
  'kasl.access.domestic.off': 'Not in use',
  'kasl.access.domestic.enable': 'Turn on domestic only',
  'kasl.access.domestic.disable': 'Turn off domestic only',
  'kasl.access.domestic.enable.body':
    'The admin area will open only from domestic IP addresses. Add an exception rule first for anyone who needs access from abroad. Administrators in Korea can also be blocked if they use iCloud Private Relay on an iPhone or Mac, a VPN, or roaming on a foreign carrier, because their IP address looks foreign. They see only a "page not found" screen with no reason, so tell your administrators in advance to turn these off and try again.',
  'kasl.access.domestic.disable.body':
    'The admin area will also open from foreign IP addresses. Turn this off only when necessary and give the reason.',
  'kasl.access.domestic.enabled': 'Turned on domestic-only admin access.',
  'kasl.access.domestic.disabled': 'Turned off domestic-only admin access.',
  'kasl.access.domestic.notEnforced.title': 'The domestic-only rule is not being applied',
  'kasl.access.domestic.notEnforced.body':
    'The domestic IP list is not available, so foreign IPs are not blocked. Block and allow-only rules still apply. Ask the operator to check.',
  'kasl.access.allowOnly.none':
    'None (any IP can open the admin area unless another rule blocks it)',
  'kasl.access.allowOnly.active': '{count} active (at least one does not expire)',
  'kasl.access.allowOnly.activeUntil':
    '{count} active (other IPs can also open the admin area once all of them expire. They apply until {at})',
  'kasl.access.allowOnly.untilNotice':
    'When every allow-only rule has expired, the restriction ends and other IPs can also open the admin sign-in page. If other allow-only rules remain, admins who rely on this rule cannot connect after it expires. For a rule you want to keep, do not set an expiry date.',
  'kasl.access.krList.title': 'Domestic IP list',
  'kasl.access.krList.available': '{ipv4} IPv4 ranges and {ipv6} IPv6 ranges (loaded at {at})',
  'kasl.access.krList.unavailable': 'No usable list.',
  'kasl.access.krList.overdue': 'The list update is overdue.',
  'kasl.access.krList.problem.notConfigured':
    'No domestic IP list is connected to this server. Please check with the person who runs the server.',
  'kasl.access.krList.problem.missing':
    'The list file is missing. The server may not have updated it yet.',
  'kasl.access.krList.problem.empty': 'The list file has no usable ranges.',
  'kasl.access.krList.problem.invalid': 'The list file content is not valid.',
  'kasl.access.krList.problem.tooLarge': 'The list file is too large.',
  'kasl.access.krList.problem.unreadable': 'The list file cannot be read.',
  'kasl.access.rules.title': 'Rules',
  'kasl.access.rules.caption': 'IP rules',
  'kasl.access.rules.summary':
    '{total} in total, newest first. Expired rules are deleted automatically every night. The audit log keeps the history of added and deleted rules.',
  'kasl.access.rules.empty':
    'There are no rules. You can add one with the [Add rule] button above.',
  'kasl.access.filter.all': 'All',
  'kasl.access.filter.includeExpired': 'Include expired rules',
  'kasl.access.kind.allowOnly': 'Allow only',
  'kasl.access.kind.allowException': 'Allow exception',
  'kasl.access.kind.block': 'Block',
  'kasl.access.scope.admin': 'Admin area',
  'kasl.access.scope.site': 'Whole site',
  'kasl.access.column.expiresAt': 'Expires (KST)',
  'kasl.access.column.createdAt': 'Added (KST)',
  'kasl.access.until': 'Until {at}',
  'kasl.access.noExpiry': 'No expiry',
  'kasl.access.expired': 'Expired',
  'kasl.access.remove.action': 'Delete rule',
  'kasl.access.remove.body': 'The {kind} rule {range} will be deleted.',
  'kasl.access.remove.lastAllowOnly':
    'This is the only active allow-only rule. If you delete it, the restriction ends and other IPs can also open the admin sign-in page.',
  'kasl.access.remove.done': 'Deleted the rule {range}.',
  'kasl.access.selfLockout':
    'This change would block the IP you are using, so it was not saved. Saving it would lock you out of the admin area.',
  'kasl.access.add.title': 'Add a rule',
  'kasl.access.add.action': 'Add rule',
  'kasl.access.check.action': 'Preview before saving',
  'kasl.access.check.allowed':
    'With this rule, the IP you are connected from ({ip}) can still open the admin screens.',
  'kasl.access.check.blocked':
    'This rule would block the IP you are connected from ({ip}). You would lose access to the admin area, so such a rule is not saved. Change the range.',
  'kasl.access.add.done': 'Added the {kind} rule {range} at {time}.',
  'kasl.access.field.kind': 'Kind',
  'kasl.access.field.kind.help':
    'Allow only: only listed IPs can reach the admin area. Allow exception: the IP is let in even when domestic only is on (an expiry date is required). Block: the IP is blocked.',
  'kasl.access.field.range': 'IP address or range',
  'kasl.access.field.range.help':
    'For example 203.0.113.7, 203.0.113.0/24, 2001:db8::/32. Your current IP is {ip}.',
  'kasl.access.field.range.required': 'Enter an IP address or range, for example 203.0.113.7',
  'kasl.access.field.scope': 'Scope',
  'kasl.access.field.scope.help': 'Block this IP from the admin area only, or from the whole site.',
  'kasl.access.field.until': 'Expiry date',
  'kasl.access.field.until.help':
    'Applies until the end of that day in Korea Standard Time, then lifts by itself.',
  'kasl.access.field.until.mode': 'How long it applies',
  'kasl.access.field.until.none': 'Until deleted',
  'kasl.access.field.until.date': 'Set an expiry date',
  'kasl.access.field.until.missing': 'Enter the expiry date.',
  'kasl.access.field.until.exception':
    'An allow exception must have an expiry date. It applies until the end of that day in Korea Standard Time.',
  'kasl.access.field.until.required': 'Enter the expiry date for the allow exception.',
  // Legal holds
  'kasl.retention.title': 'Legal holds',
  'kasl.retention.description':
    'When data must not be deleted, for example after a preservation request from an investigating authority or during a dispute, register the target here. With a warrant, court order or statutory retention duty, the content at the moment of registration is kept separately; with "Other", automatic deletion skips the target for a while.',
  'kasl.retention.description.more':
    'A hold for a warrant, court order or statutory retention duty keeps a copy of the target as it is at registration (for a member, also what the member wrote). Later edits, deletions and withdrawals by the person and deletions by administrators are handled as usual, and the copy stays under "Kept copies" in the hold details. When the hold ends (released or expired), the copy is destroyed at once. A hold with the basis "Other" keeps no copy; it only makes automatic deletion skip the target, and an administrator who deletes it sees a warning and must give a reason.',
  'kasl.retention.list.title': 'Holds',
  'kasl.retention.list.caption': 'Legal holds',
  'kasl.retention.list.summary': '{total} in total. Soonest expiry first.',
  'kasl.retention.list.empty': 'There are no holds.',
  'kasl.retention.filter.form': 'Legal hold list filter',
  'kasl.retention.includeEnded': 'Also show released or expired holds',
  'kasl.retention.ended.purge':
    'Ended holds are deleted automatically 7 days after they end, or 7 days after the last change if the record was changed later. A hold stays until you record the notice to the data subject and answer any open access request. After deletion, the registration, release and notice records remain in the audit log.',
  'kasl.retention.target': '{typeName} no. {id}',
  'kasl.retention.target.log': '{typeName} (hold no. {id})',
  'kasl.retention.period': 'Period: {from} to {to}',
  'kasl.retention.period.open': 'no limit',
  'kasl.retention.column.target': 'Target',
  'kasl.retention.column.createdBy': 'Registered',
  'kasl.retention.state.active': 'On hold',
  'kasl.retention.state.released': 'Released',
  'kasl.retention.state.expired': 'Expired',
  'kasl.retention.field.type': 'Target type',
  'kasl.retention.field.type.help':
    'Choosing a member applies the hold to that member and to the comments they wrote, the forms they submitted while signed in and the reports they filed.',
  'kasl.retention.field.type.help.more':
    'Only types whose automatic deletion jobs honor holds can be chosen.',
  'kasl.retention.search.query': 'Target to hold',
  'kasl.retention.search.choose': 'Find and select the target to hold.',
  'kasl.retention.field.periodFrom': 'Period start',
  'kasl.retention.field.periodTo': 'Period end',
  'kasl.retention.field.period.help':
    'Choose which period of the comments and reports by this member is held along. Dates are in Korea Standard Time and the period can end today at the latest. The member record itself is held regardless of the period.',
  'kasl.retention.field.periodMode': 'Period to hold along',
  'kasl.retention.field.periodMode.all': 'Everything written so far',
  'kasl.retention.field.periodMode.range': 'Set a period',
  'kasl.retention.field.period.required': 'Enter the start and end dates of the period.',
  'kasl.retention.field.period.order':
    'The end of the period must be the same as or after the start.',
  'kasl.retention.field.period.future':
    'The period must end today or earlier. If data created later is needed, register a new hold then.',
  'kasl.retention.field.basis': 'Basis',
  'kasl.retention.field.basis.help':
    'A warrant or court order and a statutory retention duty keep a copy of the content at the moment of registration. Choose "Other" for any other reason.',
  'kasl.retention.field.basis.help.more':
    'For a preservation request, set the expiry to the end of the preservation period in the request.',
  'kasl.retention.field.basis.help.basis.article': 'Article 21 (1) proviso',
  'kasl.retention.field.basis.help.basis.summary':
    'Personal information must be destroyed without delay once no longer needed, except where another law requires it to be kept.',
  'kasl.retention.field.basis.required': 'Choose the basis of the hold.',
  'kasl.retention.basis.COURT_ORDER': 'Warrant or court order',
  'kasl.retention.basis.COURT_ORDER.help':
    'Search and seizure warrant, court order to produce or preserve evidence, or a court-approved request for communication records',
  'kasl.retention.basis.STATUTORY': 'Statutory retention duty',
  'kasl.retention.basis.STATUTORY.help':
    'A law requires the data to be kept, such as a preservation request under Article 215-2 of the Criminal Procedure Act. If the site is not an information and communications service provider under the Network Act, choose "Other".',
  'kasl.retention.basis.OTHER': 'Other',
  'kasl.retention.basis.OTHER.help':
    "Informal requests without a warrant, disputes, internal investigations. No copy is kept; only automatic deletion is skipped. The person's own edits, deletions and withdrawal are handled as usual.",
  'kasl.retention.field.reason.help':
    'Write why it must not be deleted. It is kept in the audit log. Do not write ID numbers such as a resident registration number or personal data that is not needed.',
  'kasl.retention.field.reference': 'Reference number',
  'kasl.retention.field.reference.help':
    'A number that leads to the grounds, such as an official letter number or a case number.',
  'kasl.retention.field.expiresOn': 'Expiry date',
  'kasl.retention.field.expiresOn.help':
    'The hold lasts until the end of that day in Korea Standard Time. It must be within one year from today; extend before it expires if you need longer. From 7 days before expiry, the admin dashboard and the operations alert email remind you.',
  'kasl.retention.field.expiresOn.required': 'Enter an expiry date that is today or later.',
  'kasl.retention.add.title': 'Register a hold',
  'kasl.retention.add.action': 'Register hold',
  'kasl.retention.add.description':
    'Enter what must not be deleted, the basis and the expiry date. The fields depend on the basis.',
  'kasl.retention.add.doneNotice': 'Registered a hold on {target}.',
  'kasl.retention.extend.action': 'Change expiry date',
  'kasl.retention.extend.title': 'Change the expiry date of the hold on {target}',
  'kasl.retention.extend.body':
    'The current expiry date is {date}. Enter the new expiry date and the reason for the change.',
  'kasl.retention.extend.save': 'Save expiry date',
  'kasl.retention.extend.done': 'Changed the expiry date of the hold on {target}.',
  'kasl.retention.release.action': 'Release hold',
  'kasl.retention.release.body':
    'The hold on {target} will be released. Any copy kept separately is destroyed at once, and anything past its retention period is removed by the next automatic deletion.',
  'kasl.retention.release.done': 'Released the hold on {target}.',
  // Legal checks of holds
  'kasl.retention.noticeMissing': 'No notice record',
  'kasl.retention.type.comment.note':
    'A hold on a comment keeps only that comment. The post can still be deleted as usual; if it is, the comment keeps only the post number, board, address and deletion time. To keep the post too, put a separate hold on the post.',
  'kasl.retention.type.access-log.note':
    'Copies the server access log records between the chosen times and keeps them apart. No target number is needed. The preserved records cannot be viewed or downloaded on this screen; when they must be submitted to an investigative agency, the operator takes them out on the server.',
  'kasl.retention.type.access-log.unavailable':
    'The server of this site does not keep visitor access logs (an organization proxy or similar keeps them), so access logs cannot be preserved here. If they need to be preserved, ask whoever keeps the access logs to preserve them, giving the period, IP and legal basis.',
  'kasl.retention.field.logFrom': 'Log start time',
  'kasl.retention.field.logTo': 'Log end time',
  'kasl.retention.field.log.help': 'Korea Standard Time. The end must be after the start.',
  'kasl.retention.field.log.required':
    'Enter the start and end time of the log. The end must be after the start.',
  'kasl.retention.field.logIp': 'IP address',
  'kasl.retention.field.logIp.help': 'The one IP written in the warrant or request.',
  'kasl.retention.field.logIpMode': 'Access records to keep',
  'kasl.retention.field.logIpMode.help':
    'If the warrant or request names a single IP, keep only that IP.',
  'kasl.retention.field.logIpMode.all': 'Every access record of that time',
  'kasl.retention.field.logIpMode.one': 'One IP only',
  'kasl.retention.field.logIp.required': 'Enter the IP address to keep.',
  'kasl.retention.field.reasonType': 'Ongoing matter',
  'kasl.retention.field.reasonType.help':
    'Use "Other" only for an investigation, inquiry or dispute that is under way now.',
  'kasl.retention.field.reasonType.help.more':
    '"Other" relies on the legitimate interest of the controller. Keeping data in case something happens later is not a basis.',
  'kasl.retention.field.reasonType.help.basis.article': 'Article 15 (1) item 6',
  'kasl.retention.field.reasonType.help.basis.summary':
    "Processing for the controller's legitimate interest is allowed only where it is necessary and clearly overrides the data subject's rights, and only within a reasonable scope closely related to that interest.",
  'kasl.retention.field.reasonType.required': 'Choose the ongoing matter.',
  'kasl.retention.reasonType.INVESTIGATION': 'Investigation or inquiry',
  'kasl.retention.reasonType.LITIGATION': 'Lawsuit',
  'kasl.retention.reasonType.MEDIATION_COMPLAINT': 'Mediation or complaint',
  'kasl.retention.reasonType.RIGHTS_INFRINGEMENT': 'Rights infringement report',
  'kasl.retention.field.legalBasis': 'Legal basis',
  'kasl.retention.field.legalBasis.help':
    'The provision of law that allows the hold (for example, Criminal Procedure Act, Article 215-2).',
  'kasl.retention.field.legalBasis.statutory':
    'Enter either the provision the preservation request relies on or the number of the request.',
  'kasl.retention.other.period':
    'For "Other" the expiry date is filled in as 90 days from today. If longer is needed, check again then and extend (re-check at least yearly).',
  'kasl.retention.courtOrder.help':
    'Register only a warrant or order that has been issued. Either its number or its issue date is required. A request without a warrant is a "statutory duty" (preservation request) or "Other".',
  'kasl.retention.courtOrder.help.basis.article': 'Article 215 (2)',
  'kasl.retention.courtOrder.help.basis.summary':
    'A judicial police officer may search, seize or inspect under a warrant issued by a district court judge at the prosecutor’s request when needed for an investigation.',
  'kasl.retention.field.reference.courtOrder': 'Warrant or order number',
  'kasl.retention.field.issuedOn': 'Issue date',
  'kasl.retention.field.issuedOn.help': 'Enter the issue date if the number is not known.',
  'kasl.retention.field.courtOrder.required':
    'Enter either the warrant or order number or its issue date.',
  'kasl.retention.field.secrecy': 'Request for secrecy',
  'kasl.retention.field.secrecy.help':
    'Whether the authority or court asked you not to tell the person. If there is one, no notice to the person can be sent from this screen.',
  'kasl.retention.field.secrecy.required': 'Choose whether there is a request for secrecy.',
  'kasl.retention.secrecy.yes': 'Yes',
  'kasl.retention.secrecy.no': 'No',
  'kasl.retention.statutory.help':
    'A preservation request lasts up to 60 days and can be extended once by up to 30 days with court permission. Match the expiry date to the period in the request.',
  'kasl.retention.statutory.help.basis.article': 'Article 215-2 (1) and (3)',
  'kasl.retention.statutory.help.basis.summary':
    'A prosecutor may ask a service provider in writing to preserve electronic information related to a case for up to 60 days, and to extend it once by up to 30 days with court permission.',
  'kasl.retention.statutory.nonCommercial':
    'A preservation request under the Criminal Procedure Act is addressed to for-profit information and communications service providers. This site is set up as not-for-profit, so check the provision in the request again. If it does not apply, register it as "Other".',
  'kasl.retention.statutory.nonCommercial.basis.article': 'Article 215-2 (1)',
  'kasl.retention.statutory.nonCommercial.basis.summary':
    'Preservation requests are addressed to information and communications service providers under Article 2 (1) item 3 of the Network Act (those who provide or mediate information for profit).',
  'kasl.retention.investigation.title': 'Agreed with the authority',
  'kasl.retention.investigation.help':
    'Ask the authority before registering. These answers guide what you do when an access or withdrawal request comes in and when the hold ends.',
  'kasl.retention.field.scope': 'Scope',
  'kasl.retention.field.scope.help':
    'Copy the "scope of necessary information" set by the warrant or request. Information outside that scope is not held.',
  'kasl.retention.field.accessHandling': 'Handling access and withdrawal requests',
  'kasl.retention.field.accessHandling.help':
    'How the authority wants you to handle the person asking for access or withdrawing while the hold lasts. Example: asked to be told first if the person requests access',
  'kasl.retention.field.noticePlan': "Authority's planned notice",
  'kasl.retention.field.noticePlan.help':
    'When the authority plans to tell the person. If unknown, write "unknown" and why. Example: said they will tell the person after the investigation',
  'kasl.retention.field.releaseContact':
    'I asked the authority to tell us when preservation is no longer needed',
  'kasl.retention.field.releaseContact.help':
    'This site releases the hold on the expiry date if the authority does not contact you. When it does, release it at once; the copy kept separately is destroyed right away.',
  'kasl.retention.field.releaseContact.required':
    'Ask the authority to tell you when preservation is no longer needed, then tick this.',
  'kasl.retention.field.text.required': 'Fill in this field.',
  'kasl.retention.field.consentItems': 'Consent-based items in the warrant or request',
  'kasl.retention.field.consentItems.help':
    'Tick consent-based items only if they fall within the "scope of necessary information" of the warrant or request. Only ticked items go into the copy kept separately.',
  'kasl.retention.consentItem.SENSITIVE': 'Sensitive data consent and its values',
  'kasl.retention.consentItem.OPTIONAL': 'Other optional consents and their values',
  'kasl.retention.consentItem.MARKETING': 'Marketing consent and its contact details',
  'kasl.retention.choice.title': 'Choices the law leaves open',
  'kasl.retention.choice.intro':
    'The law and the courts have not settled the questions below. The site does not decide them for you. Read the provision, the two readings and what each choice changes, then choose. The choice and your reason are kept in the audit log.',
  'kasl.retention.field.disclosure': 'Whether to tell the person',
  'kasl.retention.disclosure.law':
    'The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.retention.disclosure.law.more':
    'Criminal Procedure Act, Article 215-2(8) says whoever receives a preservation request "shall not disclose or leak it to the outside", with no time limit. Whether the data subject is "the outside" is unsettled. One reading says the person is outside too and must not be told (the Supreme Court applied the Protection of Communications Secrets Act, Article 11(2) to data subjects: 2010Da79206, 2011Da76617); the other says the person is not outside and must be told under the right of access (Personal Information Protection Act, Article 35).',
  'kasl.retention.disclosure.HIDE_WHILE_HELD': 'Hide (while held only)',
  'kasl.retention.disclosure.HIDE_WHILE_HELD.help':
    'While held, no notice can be sent from this screen and access responses do not reveal the hold. After it ends, answer access requests truthfully.',
  'kasl.retention.disclosure.HIDE_AFTER_RELEASE': 'Hide (also after release)',
  'kasl.retention.disclosure.HIDE_AFTER_RELEASE.help':
    'Treats paragraph 8 as having no time limit and does not reveal it even after the hold ends. No notice can be sent.',
  'kasl.retention.disclosure.NOTIFY': 'Tell the person',
  'kasl.retention.disclosure.NOTIFY.help':
    'Treated as not secret. You can record a notice below and send it from this screen.',
  'kasl.retention.field.disclosure.required': 'Choose whether to tell the person.',
  'kasl.retention.field.consentNotice': 'If the person withdraws a kept consent',
  'kasl.retention.consentNotice.law':
    'The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.retention.consentNotice.law.more':
    'Personal Information Protection Act, Article 37(4) requires telling the person why processing is not stopped. Article 6 of the same Act gives way to special provisions of other Acts, and Criminal Procedure Act, Article 215-2(8) forbids disclosing a preservation request. Which prevails is unsettled.',
  'kasl.retention.consentNotice.NONE':
    'Do not tell (Article 6 of the Personal Information Protection Act, Article 215-2(8) of the Criminal Procedure Act)',
  'kasl.retention.consentNotice.NONE.help':
    'The withdrawal is handled as usual, the item stays in the copy kept separately until the hold ends, and the person is not told why.',
  'kasl.retention.consentNotice.GENERIC': 'Tell with a general sentence',
  'kasl.retention.consentNotice.GENERIC.help':
    'Tell the person with a general sentence that some information must be kept for a period by law, without revealing the preservation request.',
  'kasl.retention.field.consentNotice.required':
    'Choose whether to tell the person why the data is kept when they withdraw consent.',
  'kasl.retention.field.choiceReason': 'Reason for the choice',
  'kasl.retention.field.choiceReason.help':
    'Why you chose so (for example, the authority asked, legal advice). It is kept in the audit log. Do not enter ID numbers such as a resident registration number.',
  'kasl.retention.agencyNotice.title':
    'Report the preservation result to the investigating authority',
  'kasl.retention.agencyNotice.help':
    'If this hold follows a preservation request from an investigating authority, take the preservation measure immediately and then report the result to the prosecutor or judicial police officer. This site keeps a separate copy as of the request when the hold is registered, and the author can still edit or delete the original as usual. Tell the authority that the data was preserved this way, and record the date and method here.',
  'kasl.retention.agencyNotice.help.basis.article': 'Article 215-2 (5)',
  'kasl.retention.agencyNotice.help.basis.summary':
    'A service provider that receives a preservation request must immediately take the measures needed to preserve the electronic information, such as preventing its loss, and then report the result to the prosecutor or judicial police officer.',
  'kasl.retention.agencyNotice.recorded': 'Recorded as reported on {date}.',
  'kasl.retention.field.agencyNotifiedOn': 'Date reported',
  'kasl.retention.field.agencyNotifiedOn.help':
    'The date you told the investigating authority the result of the preservation measure.',
  'kasl.retention.field.agencyNotifiedOn.required': 'Enter the date reported as today or earlier.',
  'kasl.retention.field.agencyNote': 'Report note',
  'kasl.retention.field.agencyNote.help':
    "How you reported and to which agency or department (for example, a reply letter to the requesting department). Do not enter personal data such as the officer's name or phone number.",
  'kasl.retention.agencyNotice.save': 'Save report record',
  'kasl.retention.agencyNotice.saved': 'Saved the report record at {time}.',
  'kasl.retention.notice.title': 'Notice to the person',
  'kasl.retention.notice.help':
    'Only a hold without a request for secrecy can be disclosed to the person. Notices are never sent automatically. Ask the authority whether you may tell the person, record the answer and send it yourself here.',
  'kasl.retention.field.noticeAnswer': "Authority's answer",
  'kasl.retention.field.noticeAnswer.help':
    'What the authority answered when you asked whether you may tell the person (who answered and when).',
  'kasl.retention.field.noticePermitted': 'The authority confirmed that we may tell the person',
  'kasl.retention.field.noticeRecord': 'Notice record',
  'kasl.retention.field.noticeRecord.help':
    'If you told the person another way, such as by phone or letter, write how and when.',
  'kasl.retention.notice.save': 'Save notice record',
  'kasl.retention.notice.saved': 'Saved the notice record at {time}.',
  'kasl.retention.notice.preview': 'Preview the notice',
  'kasl.retention.notice.send': 'Send notice',
  'kasl.retention.notice.send.body':
    'The email below is sent to the recipient ({to}). A sent email cannot be recalled.',
  'kasl.retention.notice.send.again':
    'This notice was already sent at {at}. Sending again delivers the same email once more.',
  'kasl.retention.notice.sent': 'Sent the notice.',
  'kasl.retention.notice.sentAt': 'Sent by {name} at {at}.',
  'kasl.retention.notice.secret':
    'This hold has a request for secrecy or was set to hide, so no notice to the person can be recorded or sent.',
  'kasl.retention.notice.endedNone':
    'The hold has ended. It was decided not to notify the person, or confidentiality was requested, so no notice is recorded.',
  'kasl.retention.notice.afterEnd.title': 'Time to notify the person',
  'kasl.retention.notice.afterEnd.body':
    'The hold has ended and it was decided to notify the person. After notifying them, enter how and when under "Notice record". The dashboard shows an alert until you do.',
  'kasl.retention.field.answeredOn': 'Answered on',
  'kasl.retention.field.answeredOn.help':
    'The date you sent the access notice. Entering it closes this request and turns off the dashboard alert for the deadline.',
  'kasl.retention.field.answeredOn.invalid':
    'The answer date must be between the received date and today.',
  'kasl.retention.access.answered': 'Received on {received}, answered on {answered}.',
  'kasl.retention.access.overdue':
    'Received on {received}; the deadline ({deadline}) has passed. Answer now and enter the date.',
  'kasl.retention.access.ended':
    'The duty to answer an open access request remains after the hold ends. No new request is recorded on an ended hold. The received date is the basis of the answer deadline, so it cannot change; enter only the answer date and note.',
  'kasl.retention.release.after.title': 'After releasing',
  'kasl.retention.release.after.notice':
    'It was decided to notify the person about this hold. After releasing, notify them and enter the "Notice record" in this hold’s details. The dashboard shows an alert until you do.',
  'kasl.retention.release.after.access':
    'There is an unanswered access request. Even after releasing, answer by {deadline}, then enter the "Answered on" date.',
  'kasl.retention.access.title': 'Access request by the person',
  'kasl.retention.access.help':
    'If the person asks for access to personal data while the hold lasts, enter the date received with [Add access request]. The answer is due within 10 days. Even when the hold is hidden, never answer that there is no information. Answer with the access notice leaving out only the hidden part, and give a general sentence for what is left out.',
  'kasl.retention.access.help.basis.article': 'Article 41 (4)',
  'kasl.retention.access.help.basis.summary':
    'Access must be given within 10 days of the request (the period Article 35 (3) of the Act leaves to the Decree).',
  'kasl.retention.access.help.more':
    'When only part is disclosed, the notice still states the information and the date and place (Article 41 (5) of the Enforcement Decree of the Personal Information Protection Act). Postponing or refusing access requires telling the reason and how to object (Article 42 (2) of the same Decree).',
  'kasl.retention.field.requestedOn': 'Received on',
  'kasl.retention.field.requestedOn.required': 'Enter a date that is today or earlier.',
  'kasl.retention.field.accessNote': 'Handling note',
  'kasl.retention.field.accessNote.help':
    'How you answered. Do not write ID numbers such as a resident registration number or personal data that is not needed.',
  'kasl.retention.access.save': 'Save access request record',
  'kasl.retention.access.saved': 'Saved the access request record at {time}.',
  'kasl.retention.access.deadline': 'Received on {received}. Answer by {deadline}.',
  'kasl.retention.provision.title': 'Data given to the authority',
  'kasl.retention.provision.help':
    'When you hand data to the authority under a warrant or by voluntary submission, record it with [Add data handed over]. You can also add data handed over after the hold ended.',
  'kasl.retention.provision.warrantNote':
    'For data handed over under a warrant, the investigating authority notifies the person.',
  'kasl.retention.provision.warrantNote.basis.article': 'Article 219, Article 106 (4)',
  'kasl.retention.provision.warrantNote.basis.summary':
    'Information received through seizure must be notified to the data subject without delay (Article 106 (4)), and this applies to seizures by judicial police too (Article 219).',
  'kasl.retention.provision.caption': 'Data given',
  'kasl.retention.provision.empty': 'No data handed over is recorded.',
  'kasl.retention.field.providedOn': 'Given on',
  'kasl.retention.field.recipient': 'Recipient',
  'kasl.retention.field.recipient.help': 'The authority and its unit.',
  'kasl.retention.field.items': 'Items and scope',
  'kasl.retention.field.requestType': 'Type of request',
  'kasl.retention.field.requestType.more':
    "For a voluntary submission, the investigative agency's duty to notify (Criminal Procedure Act, Articles 219 and 106 (4)) may not apply.",
  'kasl.retention.provisionType.WARRANT': 'Warrant',
  'kasl.retention.provisionType.WARRANT.help':
    'Handed over under a warrant or order issued by a court.',
  'kasl.retention.provisionType.VOLUNTARY': 'Voluntary submission',
  'kasl.retention.provisionType.VOLUNTARY.help':
    'Handed over on request without a warrant. A ground under Article 18(2) of the Personal Information Protection Act is required.',
  'kasl.retention.field.voluntaryBasis': 'Provision relied on and why',
  'kasl.retention.field.voluntaryBasis.help':
    'Why the data was handed over without a warrant, and the provision the chosen item relies on. If the basis is a special provision of another Act, always cite that Act. Do not enter ID numbers such as a resident registration number.',
  'kasl.retention.field.visibility': "In the person's access response",
  'kasl.retention.visibility.law':
    'The law sets no rule for this, so you decide. Write down your reason for later reference.',
  'kasl.retention.visibility.law.more':
    "The law does not say whether a provision to an investigative agency may be left out of the person's access. In cases about telecom operators, courts held a refusal unlawful where no rule required secrecy, and allowed it where such a rule existed.",
  'kasl.retention.visibility.SHOWN': 'Shown',
  'kasl.retention.visibility.SHOWN.help':
    'The handover appears under "provision to third parties" when the person asks for access.',
  'kasl.retention.visibility.HIDDEN': 'Hidden',
  'kasl.retention.visibility.HIDDEN.help':
    'You must give the legal ground (a provision that requires secrecy).',
  'kasl.retention.field.hiddenBasis': 'Legal ground for hiding',
  'kasl.retention.field.choice.required': 'Choose one.',
  'kasl.retention.provision.scopes.target': '{typeName} {id}',
  'kasl.retention.provision.scopes.auto':
    'The held record ({target}) is added to the data subjects automatically. If you provided other data subjects too, add groups.',
  'kasl.retention.provision.scopes.content':
    'The held item is content such as a post, not a data subject. Record the data subjects in the provided material as groups.',
  'kasl.retention.provision.save': 'Add data handed over',
  'kasl.retention.provision.saved': 'Added the data given to the authority.',
  'kasl.retention.access.caption': 'Access requests linked to this hold',
  'kasl.retention.access.summary':
    'Shows the date received, the channel, the status and a link to the data subject request record.',
  'kasl.retention.access.empty': 'No access request is linked.',
  'kasl.retention.access.column.state': 'Status',
  'kasl.retention.access.column.record': 'Request record',
  'kasl.retention.access.open': 'View in data subject requests',
  'kasl.retention.access.closedElsewhere':
    'The result was sent and the request closed in the data subject requests screen.',
  'kasl.retention.field.requestedOn.help':
    'The 10-day deadline counts from the date received. Enter that date even if you record it later.',
  'kasl.retention.field.accessChannel': 'Received through',
  'kasl.retention.field.accessChannel.help':
    'Requests must also be accepted through the same channel used to collect the data.',
  'kasl.retention.field.accessChannel.help.more': 'Used to review handling by channel.',
  'kasl.retention.field.accessChannel.help.basis.article': 'Article 41 (2) item 2',
  'kasl.retention.field.accessChannel.help.basis.summary':
    'Unless there is a justifiable reason, access requests must be accepted at least through the same channel or method used to collect the data.',
  'kasl.retention.accessChannel.ONLINE': 'Website',
  'kasl.retention.accessChannel.EMAIL': 'Email',
  'kasl.retention.accessChannel.PHONE': 'Phone',
  'kasl.retention.accessChannel.LETTER': 'Post or fax',
  'kasl.retention.accessChannel.VISIT': 'In person',
  'kasl.retention.accessChannel.OTHER': 'Other',
  'kasl.retention.accessChannel.UNRECORDED': 'Not recorded',
  'kasl.retention.provision.ledger':
    'A handover recorded here is also kept as the same row in the disclosure ledger, where it can be edited.',
  'kasl.retention.field.recipientContact': 'Recipient contact',
  'kasl.retention.field.recipientContact.help':
    'Optional. A work contact such as the officer’s direct line helps when you later need to confirm the handover.',
  'kasl.retention.field.purpose': 'Purpose',
  'kasl.retention.field.purpose.help':
    'Enter the purpose stated in the request. Required in the ledger. Example: investigation of the ○○ case named in the request',
  'kasl.retention.field.items.help':
    'The person may see this in an access response, so enter item names and periods, not the personal data itself. Required in the ledger.',
  'kasl.retention.field.provisionBasis':
    'Ground (Personal Information Protection Act, Article 18(2))',
  'kasl.retention.field.provisionBasis.help':
    'Data may be handed over for another purpose without a warrant only in the cases of Article 18(2) of the Personal Information Protection Act. Items 5 to 9 (including item 7, criminal investigation) apply only to public institutions, so they are not listed. Even if the request cites item 7, you need another ground, such as item 2.',
  'kasl.retention.field.provisionBasis.help.basis.article': 'Article 18 (2)',
  'kasl.retention.field.provisionBasis.help.basis.summary':
    'Personal information may be used or provided for another purpose only in the listed cases, such as separate consent or a special provision of another law; items 5 to 9 apply only to public institutions.',
  'kasl.retention.field.limitationRequest': 'Limits requested of the recipient',
  'kasl.retention.field.limitationRequest.help':
    'Without a warrant, you must ask the recipient to limit the purpose and method of use or take the necessary safeguards. Enter what you asked and the document number.',
  'kasl.retention.field.limitationRequest.help.basis.article': 'Article 18 (5)',
  'kasl.retention.field.limitationRequest.help.basis.summary':
    'When providing personal information to a third party for another purpose, the controller must ask the recipient to limit the purpose and method of use or to prepare the necessary safeguards.',
  'kasl.retention.detail.title': 'Hold on {target}',
  'kasl.retention.detail.pageTitle': 'Legal hold details',
  'kasl.retention.detail.notFound':
    'This hold does not exist. Check the address or find it in the list of legal holds.',
  'kasl.retention.detail.period': 'Period of the records on hold',
  'kasl.retention.access.add': 'Add access request',
  'kasl.retention.access.edit': 'Edit access request record',
  'kasl.retention.access.dialog':
    'Record a request for access to personal data received from the person on hold. The answer to the person is due within 10 days of receipt.',
  'kasl.retention.access.oneAtATime':
    'There is an access request you have not answered yet. Once you have answered the person, enter the answer date with [Edit access request record] on that request. After that you can add a new access request.',
  'kasl.retention.provision.add': 'Add data handed over',
  'kasl.retention.provision.new': 'Add data given to the authority',
  'kasl.retention.provision.new.help':
    'Record data handed to the authority under a warrant or by voluntary submission. Also choose whether it appears under "provision to third parties" when the person asks for access to personal data.',
  'kasl.retention.provision.notForOther':
    'Data given to the authority is not added to a hold whose basis is "Other".',
  'kasl.retention.detail.none': 'None',
  'kasl.retention.detail.logScope': '{from} to {to}',
  'kasl.retention.add.check': 'Check what will be kept',
  'kasl.retention.preview.title': 'What will be kept on registration',
  'kasl.retention.preview.lead':
    'The moment this hold is registered, the following is kept separately as it is. Check it, then select [Register hold].',
  'kasl.retention.preview.count': '{typeName}: {count}',
  'kasl.retention.preview.files': 'Files kept along: {count} ({size})',
  'kasl.retention.preview.noFiles': 'No files kept along',
  'kasl.retention.preview.why':
    'The current content is kept separately so that information a warrant, order or law requires to be preserved remains even if it is edited or deleted later. Edits and new writing after registration are not kept; register a new hold then if needed.',
  'kasl.retention.preview.why.more':
    'The copy is stored apart from the working data (files encrypted). Only a super administrator can open it in the hold details, and every opening is recorded. When the hold ends (released or expired), it is destroyed at once. Backups made during the hold keep it for the backup retention period.',
  'kasl.retention.snapshot.title': 'Kept copies',
  'kasl.retention.snapshot.help':
    'The content as of registration ({at}) was kept separately. Later edits and deletions are not reflected. Every opening is kept in the audit log and the personal data access record.',
  'kasl.retention.snapshot.help.more':
    'Only a super administrator can see it. When the hold ends (released or expired), it is destroyed at once and recorded in the destruction record. To hand it to an investigating authority, use "Export for the investigating authority" below.',
  'kasl.retention.snapshot.loadFailed': 'Could not load the kept copies.',
  'kasl.retention.snapshot.empty': 'There are no kept copies.',
  'kasl.retention.snapshot.destroyed': 'The hold ended and the kept copies were destroyed.',
  'kasl.retention.snapshot.caption': 'Kept copies',
  'kasl.retention.snapshot.summary': '{count} in total. Select [Open] to see the content.',
  'kasl.retention.snapshot.column.via': 'Why it was kept',
  'kasl.retention.snapshot.via.DIRECT': 'Target of the hold',
  'kasl.retention.snapshot.via.MEMBER': 'Written by the member on hold',
  'kasl.retention.snapshot.column.capturedAt': 'Kept on',
  'kasl.retention.snapshot.column.size': 'Size',
  'kasl.retention.snapshot.size': '{fields} items, {files} files ({bytes})',
  'kasl.retention.snapshot.column.access': 'Access',
  'kasl.retention.snapshot.access.normal': 'Open without a reason',
  'kasl.retention.snapshot.access.restricted': 'Restricted: reason required',
  'kasl.retention.snapshot.column.open': 'Content',
  'kasl.retention.snapshot.open': 'Open',
  'kasl.retention.snapshot.open.named': 'Open the kept content of {target}',
  'kasl.retention.snapshot.reason':
    'Access to this content is restricted because of a report of illegally filmed material. Enter the reason for opening it. The reason and who opened it are kept in the audit log, and images are shown blurred first.',
  'kasl.retention.snapshot.restricted.title.short': 'Restricted copies',
  'kasl.retention.snapshot.restricted.title': 'Some copies are restricted',
  'kasl.retention.snapshot.restricted':
    'These are copies of posts deleted after a report of illegally filmed material. Possessing or viewing such material can itself be an offence. They open only with a reason, and images are shown blurred first. To hand them to an investigating authority, use only "Export for the investigating authority" below.',
  'kasl.retention.snapshot.restricted.basis.article': 'Article 14 (4)',
  'kasl.retention.snapshot.restricted.basis.summary':
    'Possessing, buying, storing or viewing illegally filmed material or its copies is punishable by up to 3 years in prison or a fine of up to 30 million won.',
  'kasl.retention.snapshot.opened.title': 'Kept content of {target}',
  'kasl.retention.snapshot.opened.help': 'As kept on {at}.',
  'kasl.retention.snapshot.opened.close': 'Close content',
  'kasl.retention.snapshot.record.help':
    'This is the record exactly as the system stores it. The exported file contains it in the same form.',
  'kasl.retention.snapshot.files': 'Kept files',
  'kasl.retention.snapshot.file.open': 'Open file',
  'kasl.retention.snapshot.file.open.named': 'Open file {name}',
  'kasl.retention.snapshot.file.imageAlt': 'Kept file {name}',
  'kasl.retention.snapshot.file.notImage':
    'This file is not an image, so it is not shown here. Download it to check.',
  'kasl.retention.snapshot.file.drawFailed':
    'This image could not be drawn on screen. Download the original only when you must check it.',
  'kasl.retention.snapshot.file.save': 'Download file',
  'kasl.retention.snapshot.file.blurred':
    'Shown blurred. Select the button only if you must check the original.',
  'kasl.retention.snapshot.file.reveal': 'Show original',
  'kasl.retention.snapshot.file.close': 'Close file',
  'kasl.retention.snapshot.export.title': 'Export for the investigating authority',
  'kasl.retention.snapshot.export.description':
    'Downloads all kept copies (items and files) in one ZIP with a list (manifest.json: hold and reference numbers, when kept, SHA-256 of each file, export time and administrator, reason). The export is kept in the audit log and the personal data download record.',
  'kasl.retention.snapshot.export.download': 'Download ZIP',
  'kasl.retention.snapshot.export.reason':
    'Enter the reason for the export (for example, the request document number from the police).',
  'kasl.retention.snapshot.export.done': 'Downloaded {name}.',
  'kasl.retention.accessResponse.title':
    'Notice included when answering requests to access personal data',
  'kasl.retention.accessResponse.help.right':
    'Under Article 35 of the Personal Information Protection Act, anyone can ask to see how this site keeps their personal data and to whom it has been provided (a request for access to personal data). This site’s privacy policy explains how to make a request.',
  'kasl.retention.accessResponse.help.secrecy':
    'Investigative authorities, however, may ask for personal data to be provided or preserved for an investigation, and in some cases the law forbids disclosing that fact (for example, Article 215-2 (8) of the Criminal Procedure Act).',
  'kasl.retention.accessResponse.help':
    'This setting prepares for cases where the law requires data provided to or preserved for investigative authorities to be hidden from the person concerned. It decides how the notice below is shown in answers to access requests and in the privacy policy.',
  'kasl.retention.accessResponse.help.basis.article': 'Article 42 (2)',
  'kasl.retention.accessResponse.help.basis.summary':
    'Postponing or refusing access requires a notice of the reason and how to object within 10 days of the request.',
  'kasl.retention.accessResponse.notice': 'Notice',
  'kasl.retention.accessResponse.choice': 'How to show the notice',
  'kasl.retention.accessResponse.INCLUDE': 'Always show the notice above to everyone',
  'kasl.retention.accessResponse.INCLUDE.help':
    'Answers to people who request access to their personal data always include the notice above, whether or not anything is hidden.\nThe privacy policy also says the same.\nAdvantage: everyone gets the same notice, so the person concerned is unlikely to notice an investigation.\nDisadvantage: people with nothing hidden may wrongly think that something is.',
  'kasl.retention.accessResponse.OMIT':
    'Show the notice above only to people with something hidden',
  'kasl.retention.accessResponse.OMIT.help':
    'Answers to people who request access to their personal data include the notice above only when something is hidden.\nAdvantage: people with nothing hidden do not get the notice, so there is nothing to misunderstand.\nDisadvantage: only the person concerned gets the notice, so they may notice an investigation.',
  'kasl.retention.accessResponse.undecided':
    'Not decided yet. You must decide before the drafting assistant can create a privacy policy draft.',
  'kasl.retention.accessResponse.places.auto':
    'Added automatically: new privacy policy drafts and the member’s “My info” page (on sites with membership)',
  'kasl.retention.accessResponse.places.manual':
    'Add it yourself: answers you send by email or on paper (copy and paste the notice above)',
  'kasl.retention.accessResponse.text.edit': 'Edit the notice',
  'kasl.retention.accessResponse.text.cancel': 'Cancel editing',
  'kasl.retention.accessResponse.text.help': 'Include how to object.',
  'kasl.retention.accessResponse.text.reset': 'Restore the default text',
  'kasl.retention.accessResponse.text.required':
    'Enter the text. To use the default text, select [Restore the default text].',
  'kasl.retention.accessResponse.save': 'Save notice setting',
  'kasl.retention.accessResponse.saved': 'Saved the notice setting at {time}.',
  'kasl.retention.accessResponse.undecidedWarning':
    'You have not yet decided how to show the notice included when answering requests to access personal data. Decide it in advance in case a hold is hidden from the person concerned. You must decide before the drafting assistant can create a privacy policy draft.',
  'kasl.retention.accessResponse.settingsLink':
    'Decide it on the Privacy policy tab of site settings',
};
