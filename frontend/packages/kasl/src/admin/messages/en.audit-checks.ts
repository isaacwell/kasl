/** 감사 기록의 확인 결과·사유 확인(소명)과 근무 시간 외 판정의 휴일 화면의 문구 */
export const enAuditChecks = {
  'kasl.auditCheck.title': 'Check results',
  'kasl.auditCheck.help':
    'Record what you found when you checked this entry. The original entry never changes, and recorded results cannot be edited or deleted (they must remain as evidence of the review). If your judgment changes, add a new result. Opening this history is also recorded in the audit log.',
  'kasl.auditCheck.none': 'No check results yet.',
  'kasl.auditCheck.history': 'Check history',
  'kasl.auditCheck.entry.by': '{name} ({role})',
  'kasl.auditCheck.entry.result': 'Check result, {at}',
  'kasl.auditCheck.entry.request': 'Explanation requested from {name}, {at}',
  'kasl.auditCheck.entry.explanation': 'Explanation, {at}',
  'kasl.auditCheck.verdict': 'Judgment',
  'kasl.auditCheck.verdict.LEGITIMATE': 'Legitimate work',
  'kasl.auditCheck.verdict.MISTAKE': 'Opened by mistake',
  'kasl.auditCheck.verdict.IMPROPER': 'Improper access',
  'kasl.auditCheck.verdict.INVESTIGATING': 'Under review',
  'kasl.auditCheck.verdict.required': 'Choose a judgment.',
  'kasl.auditCheck.note': 'What you checked',
  'kasl.auditCheck.note.help':
    'Write whom you checked with and how. For example: confirmed by phone with the team lead, matched against inquiry no. 123.',
  'kasl.auditCheck.note.required': 'Describe what you checked.',
  'kasl.auditCheck.followUps': 'Follow-up actions',
  'kasl.auditCheck.followUps.help':
    'You can choose several. If the judgment is "Under review", leave this empty and record a new result once decided.',
  'kasl.auditCheck.followUps.later': 'Not decided yet',
  'kasl.auditCheck.followUps.required':
    'Choose at least one follow-up action. If you have not decided yet, choose "Under review".',
  'kasl.auditCheck.followUps.noneAlone': '"None" cannot be chosen together with other actions.',
  'kasl.auditCheck.followUp.NONE': 'None',
  'kasl.auditCheck.followUp.TRAINING': 'Training',
  'kasl.auditCheck.followUp.REVOKE_PERMISSION': 'Permission revoked',
  'kasl.auditCheck.followUp.SUSPEND_ACCOUNT': 'Account suspended',
  'kasl.auditCheck.followUp.REPORT': 'Reported',
  'kasl.auditCheck.followUp.OTHER': 'Other',
  'kasl.auditCheck.followUpOther': 'Other follow-up action',
  'kasl.auditCheck.followUpOther.help':
    'Enter an action that is not in the list. It stays in the check history and cannot be edited. Example: changed duties so fewer people see member data',
  'kasl.auditCheck.followUpOther.required': 'Describe the "Other" follow-up action.',
  'kasl.auditCheck.record.title': 'Record a check result',
  'kasl.auditCheck.record.help':
    'Revoking permissions or suspending an account does not happen here. Take the action on the account screen, then record it here.',
  'kasl.auditCheck.record.action': 'Record check result',
  'kasl.auditCheck.saved': 'The check result was recorded at {time}.',
  'kasl.auditCheck.request.title': 'Request an explanation',
  'kasl.auditCheck.request.help':
    'Ask {name} to explain why this was done. A task to write the explanation appears on their dashboard, and the explanation is added to this history. This is the explanation step of the internal plan (report, explanation, follow-up).',
  'kasl.auditCheck.request.note': 'Request',
  'kasl.auditCheck.request.note.help':
    'Write what you want to confirm. For example: why a member record was opened at 11 p.m.',
  'kasl.auditCheck.request.note.required': 'Write the request.',
  'kasl.auditCheck.request.action': 'Request explanation',
  'kasl.auditCheck.request.saved': 'An explanation was requested from {name} at {time}.',
  'kasl.auditCheck.request.state': 'Status',
  'kasl.auditCheck.request.waiting': 'Waiting for the explanation',
  'kasl.auditCheck.request.answered': 'Explained at {at}',
  'kasl.auditCheck.request.unavailable.notAdmin':
    'This was not done by an administrator, so an explanation cannot be requested.',
  'kasl.auditCheck.request.unavailable.self':
    'You cannot request an explanation for your own action. Another super administrator must check it.',
  'kasl.auditCheck.request.unavailable.selfAlone':
    'You cannot request an explanation for your own action. There is no other super administrator to check it, so record what you checked and why you checked it yourself (for example, there is only one super administrator) in the check result.',
  'kasl.auditCheck.request.unavailable.accountMissing':
    'The account of the administrator who did this no longer exists. Record what you checked yourself in the check result.',
  'kasl.auditCheck.request.unavailable.accountInactive':
    'The administrator who did this cannot sign in (for example, the account is suspended). Record what you checked yourself in the check result.',
  'kasl.auditCheck.explanation': 'Explanation',
  'kasl.auditCheck.column': 'Check result',
  'kasl.auditCheck.column.waiting': '{count} explanations pending',
  'kasl.auditCheck.filter.offHours': 'Working hours',
  'kasl.auditCheck.filter.offHours.help':
    'Shows only entries outside working hours, on weekends, public holidays and days off. The rule is the same as in the access log review.',
  'kasl.auditCheck.filter.offHours.only': 'Outside working hours only',
  'kasl.auditCheck.filter.checked': 'Check result',
  'kasl.auditCheck.filter.checked.yes': 'Recorded',
  'kasl.auditCheck.filter.checked.no': 'Not recorded',
  'kasl.auditCheck.filter.verdict': 'Judgment',
  'kasl.auditCheck.filter.verdict.help':
    'Searches by the judgment of the most recent check result.',
  'kasl.auditCheck.explanations.title': 'Explanation requests',
  'kasl.auditCheck.explanations.description':
    'A super administrator reviewing the audit log asked why you did something. Write the reason. Your explanation is attached to that audit entry and cannot be edited (it becomes part of the audit record).',
  'kasl.auditCheck.explanations.empty': 'You have no explanation requests',
  'kasl.auditCheck.explanations.item.open': 'Request received {at} (explanation needed)',
  'kasl.auditCheck.explanations.item.answered': 'Request received {at} (explained)',
  'kasl.auditCheck.explanations.requestedBy': 'Requested by',
  'kasl.auditCheck.explanations.what': 'What you did',
  'kasl.auditCheck.explanations.note.help':
    'Write why you did it and how it can be confirmed. For example: opened it to check the contact details of inquiry no. 123.',
  'kasl.auditCheck.explanations.note.required': 'Write your explanation.',
  'kasl.auditCheck.explanations.action': 'Save explanation',
  'kasl.auditCheck.explanations.saved': 'Your explanation has been saved.',

  'kasl.holidays.title': 'Holidays for off-hours checks',
  'kasl.holidays.description':
    '"Outside working hours" in the access log review and the audit log means outside the working hours of the organization and these holidays. Statutory and substitute public holidays are added automatically. Add your own days off, temporary holidays set by the government and election days here.',
  'kasl.holidays.disabled':
    'The current working hours criteria do not treat holidays as outside working hours. To change this, save new criteria on the off-hours criteria screen.',
  'kasl.holidays.check.due':
    'Check the public holidays for {year}. Statutory and substitute public holidays are added automatically, but election days and temporary holidays set by the government cannot be. Add the announced days with [Add holiday], then select [Checked]. Add days announced later when they are announced.',
  'kasl.holidays.check.action': 'Checked',
  'kasl.holidays.check.saved': 'Recorded that the holidays for {year} have been checked.',
  'kasl.holidays.check.done': 'The holidays for {year} have been checked ({name}, {at}).',
  'kasl.holidays.add.title': 'Add a holiday',
  'kasl.holidays.add.help':
    'Adding or deleting a day is recorded in the audit log and asks you to verify your identity again (it changes the off-hours checks).',
  'kasl.holidays.date': 'Date',
  'kasl.holidays.date.required': 'Choose a date.',
  'kasl.holidays.date.past':
    'This date is in the past. Access records from that day will be re-evaluated as outside working hours. It can be deleted only today.',
  'kasl.holidays.kind': 'Type',
  'kasl.holidays.kind.help':
    'A temporary holiday is a day set by the government through the Cabinet meeting. An election day is the day of a presidential, National Assembly or local election.',
  'kasl.holidays.kind.PUBLIC': 'Statutory public holiday',
  'kasl.holidays.kind.SUBSTITUTE': 'Substitute holiday',
  'kasl.holidays.kind.ELECTION': 'Election day',
  'kasl.holidays.kind.TEMPORARY': 'Temporary holiday',
  'kasl.holidays.kind.ORGANIZATION': 'Day off',
  'kasl.holidays.name': 'Name',
  'kasl.holidays.name.help':
    'For example: founding day, temporary holiday (announced by the government), 23rd National Assembly election',
  'kasl.holidays.name.required': 'Enter a name.',
  'kasl.holidays.add': 'Add holiday',
  'kasl.holidays.added': '{date} {name} was added as a holiday at {time}.',
  'kasl.holidays.removed': '{date} {name} was deleted from the holidays at {time}.',
  'kasl.holidays.remove': 'Delete',
  'kasl.holidays.remove.title': 'Delete holiday',
  'kasl.holidays.remove.body': '{date} {name} is removed from the holidays.',
  'kasl.holidays.list.title': 'Holidays',
  'kasl.holidays.list.help':
    'Statutory and substitute public holidays from today to the end of next year are added automatically every day (the current version calculates up to {last}). They are set by law, so they cannot be deleted. Holidays before today can be deleted only on the day they were added.',
  'kasl.holidays.list.help.basis.article': 'Articles 2 and 3',
  'kasl.holidays.list.help.basis.summary':
    'Sets the public holidays of government offices (Article 2) and the substitute holidays, the first non-holiday after a holiday that falls on a Saturday, Sunday or another holiday (Article 3).',
  'kasl.holidays.list.help.more':
    'Holidays before today can no longer be deleted after the day they were added, so that the off-hours check of past records does not change.',
  'kasl.holidays.list.caption': 'Holidays in {year}',
  'kasl.holidays.list.none': 'There are no holidays in {year}.',
  'kasl.holidays.list.none.thisYear':
    'There are no holidays left in {year}. Holidays that passed before this site was started are not added.',
  'kasl.holidays.filter.form': 'Holiday list filter',
  'kasl.holidays.year': 'Year',
  'kasl.holidays.year.value': '{year}',
  'kasl.holidays.source': 'Added by',
  'kasl.holidays.source.KASL': 'System (added automatically)',
  'kasl.holidays.source.ADMIN': '{name}, {at}',
  'kasl.holidays.link': 'Manage holidays',
  'kasl.holidays.link.help': 'Public holidays and days off also count as outside working hours.',

  'kasl.review.anomaly.offHoursPersonalData': 'Off-hours personal data views and downloads',
  'kasl.review.access.offHoursPersonalData.open':
    'Record a check result in the audit log: entry {id}',
  'kasl.review.access.offHoursPersonalData.openShort': 'Check in audit log',
  'kasl.review.personalData.list': 'List view',
  'kasl.review.personalData.view': 'Detail view',
  'kasl.review.personalData.export': 'Download',
  'kasl.review.records.kind.auditCheck': 'Audit entry check results',
} as const;
