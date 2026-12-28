/** English messages for the off-hours criteria screen (working hours, excluded accounts) */
export const enWorkHours = {
  'kasl.workHours.title': 'Off-hours criteria',
  'kasl.workHours.description':
    'The working hours of your organization that separate "off-hours" in the access log review and the audit log. Set a start and end for each day, and leave days without work as days off. Public holidays and days off of the organization are set in holiday management.',
  'kasl.workHours.basis.title': 'About the off-hours check',
  'kasl.workHours.basis.body':
    'The off-hours check is not a legal standard of violation. It is a way to pick the records to look at first in the access log review. Signing in outside working hours is not a violation in itself. If it was legitimate work, such as flexible hours or overtime, record "Legitimate work" in the check result of that record in the audit log. If you do not know the reason, request an explanation from the administrator who did it.',
  'kasl.workHours.basis.law':
    'Access and downloads outside working hours are treated as anomalies in the access record review. The law does not say which hours, so you set them as the working hours of your organization.',
  'kasl.workHours.basis.law.basis.article': 'Article 8 (2)',
  'kasl.workHours.basis.law.basis.summary':
    'The frequency, method and follow-up procedure for checking the access logs and personal information downloads of personal information handlers must be set in the internal management plan and carried out.',
  'kasl.workHours.basis.law.more':
    'The guide to the standards (Nov. 2026) gives "views and downloads outside working hours" as an example of a check criterion (p. 94), and "access outside working hours, such as before work, after work, at dawn or on days off" as an example of abnormal behavior in access logs (p. 95).',
  'kasl.workHours.basis.noRoster':
    'Daily individual work schedules are not collected. This avoids accumulating work records of staff, which are personal information, only for this check. Accounts that work differently from the working hours of the organization (shift workers, for example) are added under "Accounts excluded from the check" below.',
  'kasl.workHours.otherChecks':
    'Even with the off-hours check turned off, repeated failures, bulk views, new IPs, foreign IPs, personal data downloads and passkey anomalies are still checked.',

  'kasl.workHours.current.title': 'Current criteria',
  'kasl.workHours.current.since': 'In effect since {at}.',
  'kasl.workHours.current.initial': 'The default values are in effect.',
  'kasl.workHours.current.disabled':
    'The off-hours check is turned off for the whole organization. Reason: {reason}',
  'kasl.workHours.current.caption': 'Working hours by day in the current criteria',
  'kasl.workHours.column.day': 'Day',
  'kasl.workHours.column.time': 'Working hours',
  'kasl.workHours.time': '{start} to {end}',
  'kasl.workHours.dayOff': 'Day off (off-hours all day)',
  'kasl.workHours.holidays.on':
    'Holidays in holiday management (public holidays, days off of the organization) are off-hours all day.',
  'kasl.workHours.holidays.off': 'Holidays are not treated separately.',

  'kasl.workHours.form.open': 'Add new criteria',
  'kasl.workHours.form.title': 'Add new criteria',
  'kasl.workHours.form.help':
    'The current criteria are not edited. New criteria are added with a start date, and past records are checked against the criteria that applied at the time. If you choose today, they apply from when you save; if you choose a later date, from 00:00 on that day. Because the check changes, saving needs another identity check and is recorded in the audit log.',
  'kasl.workHours.effectiveOn': 'Start date',
  'kasl.workHours.effectiveOn.help': 'Choose a date within one year from today.',
  'kasl.workHours.effectiveOn.required': 'Choose a start date.',
  'kasl.workHours.neighbors.previous': 'Criteria just before this date: {summary} ({which})',
  'kasl.workHours.neighbors.current': 'current criteria',
  'kasl.workHours.neighbors.currentDefault': 'current criteria, default',
  'kasl.workHours.neighbors.scheduled': 'scheduled from {date}',
  'kasl.workHours.neighbors.next':
    'These criteria apply only until the criteria scheduled for {date} start.',
  'kasl.workHours.neighbors.duplicate':
    'Criteria starting on this date already exist, so you cannot save. Choose another date or delete those criteria in the history.',
  'kasl.workHours.neighbors.fill': 'Fill in with the criteria just before',
  'kasl.workHours.mode': 'Check',
  'kasl.workHours.mode.on': 'Check for off-hours',
  'kasl.workHours.mode.off': 'Do not check for the whole organization',
  'kasl.workHours.mode.off.help':
    'Choose this when there is no off-hours, for example for an organization that runs 24 hours. Other anomalies are still checked.',
  'kasl.workHours.reason': 'Reason for not checking',
  'kasl.workHours.reason.help': 'For example: 24-hour counseling center',
  'kasl.workHours.reason.required': 'Enter a reason.',
  'kasl.workHours.holidaysOff':
    'Treat holidays (public holidays, days off of the organization) as off-hours all day',
  'kasl.workHours.days': 'Working hours by day',
  'kasl.workHours.days.help':
    'One time range a day. Enter times like 09:00, and enter 24:00 as the end if work lasts until midnight. Clear "Works" for days without work.',
  'kasl.workHours.day.works': 'Works on {day}',
  'kasl.workHours.day.start': '{day} start',
  'kasl.workHours.day.end': '{day} end',
  'kasl.workHours.day.invalid': 'Enter a time like 09:00.',
  'kasl.workHours.day.order': 'The start must be before the end.',
  'kasl.workHours.save': 'Save new criteria',
  'kasl.workHours.saved': 'The criteria starting on {date} were saved.',

  'kasl.workHours.history.title': 'History of changes to the criteria',
  'kasl.workHours.history.help':
    'Criteria that have already taken effect cannot be deleted, so that the off-hours check of past records does not change. Only criteria that have not taken effect yet can be deleted.',
  'kasl.workHours.history.caption': 'History of changes to the working hours criteria',
  'kasl.workHours.history.from': 'Start',
  'kasl.workHours.history.from.initial': 'From the beginning',
  'kasl.workHours.history.rule': 'Criteria',
  'kasl.workHours.history.source': 'Added by',
  'kasl.workHours.history.source.CONFIG': 'System (default)',
  'kasl.workHours.history.source.ADMIN': '{name}, {at}',
  'kasl.workHours.history.status': 'Status',
  'kasl.workHours.history.status.current': 'In effect',
  'kasl.workHours.history.status.scheduled': 'Scheduled',
  'kasl.workHours.history.status.past': 'Past',
  'kasl.workHours.history.disabled': 'Not checked (reason: {reason})',
  'kasl.workHours.history.copy': 'Add new criteria based on these',
  'kasl.workHours.history.remove': 'Delete',
  'kasl.workHours.history.remove.title': 'Delete criteria',
  'kasl.workHours.history.remove.body':
    'The criteria starting on {at} are deleted. To use them again, add them anew.',
  'kasl.workHours.history.removed': 'The criteria starting on {at} were deleted at {time}.',

  'kasl.workHours.summary.time': '{days} {start} to {end}',
  'kasl.workHours.summary.off': '{days} off',
  'kasl.workHours.summary.separator': ', ',
  'kasl.workHours.summary.holidays': 'holidays off',
  'kasl.workHours.dayShort.MONDAY': 'Mon',
  'kasl.workHours.dayShort.TUESDAY': 'Tue',
  'kasl.workHours.dayShort.WEDNESDAY': 'Wed',
  'kasl.workHours.dayShort.THURSDAY': 'Thu',
  'kasl.workHours.dayShort.FRIDAY': 'Fri',
  'kasl.workHours.dayShort.SATURDAY': 'Sat',
  'kasl.workHours.dayShort.SUNDAY': 'Sun',
  'kasl.workHours.dayLong.MONDAY': 'Monday',
  'kasl.workHours.dayLong.TUESDAY': 'Tuesday',
  'kasl.workHours.dayLong.WEDNESDAY': 'Wednesday',
  'kasl.workHours.dayLong.THURSDAY': 'Thursday',
  'kasl.workHours.dayLong.FRIDAY': 'Friday',
  'kasl.workHours.dayLong.SATURDAY': 'Saturday',
  'kasl.workHours.dayLong.SUNDAY': 'Sunday',

  'kasl.workHours.exemptions.title': 'Accounts excluded from the check',
  'kasl.workHours.exemptions.help':
    'Accounts that work differently from the working hours of the organization (shift workers, night counselors and so on) are excluded from the off-hours check. The exclusion starts when you save and ends when you press [Check again]. Past periods are checked by whether the account was excluded at the time. Other anomalies are still checked for excluded accounts. Excluding and checking again need another identity check and are recorded in the audit log.',
  'kasl.workHours.exemptions.account': 'Account',
  'kasl.workHours.exemptions.account.option': '{name} ({role})',
  'kasl.workHours.exemptions.account.choose': 'Select',
  'kasl.workHours.exemptions.account.required': 'Choose an account.',
  'kasl.workHours.exemptions.account.none': 'There are no accounts to exclude.',
  'kasl.workHours.exemptions.reason': 'Reason for exclusion',
  'kasl.workHours.exemptions.reason.help': 'For example: night shift (22:00 to 07:00)',
  'kasl.workHours.exemptions.reason.required': 'Enter a reason for the exclusion.',
  'kasl.workHours.exemptions.add': 'Exclude from the check',
  'kasl.workHours.exemptions.added': '{name} was excluded from the off-hours check at {time}.',
  'kasl.workHours.exemptions.caption': 'Accounts excluded from the check',
  'kasl.workHours.exemptions.empty': 'No accounts are excluded from the check.',
  'kasl.workHours.exemptions.open': 'Add an account to exclude',
  'kasl.workHours.exemptions.startedAt': 'Excluded',
  'kasl.workHours.exemptions.endedAt': 'Checked again',
  'kasl.workHours.exemptions.by': '{at} ({name})',
  'kasl.workHours.exemptions.ongoing': 'Excluded',
  'kasl.workHours.exemptions.end': 'Check again',
  'kasl.workHours.exemptions.ended':
    'Ended the exclusion of {name} at {time}. It is checked again from now on.',

  'kasl.workHours.link': 'Off-hours criteria',
  'kasl.workHours.link.help':
    'Set the working hours by day and the accounts excluded from the check.',
  'kasl.review.access.workHours': 'Working hours: {summary}.',
  'kasl.review.access.workHours.disabled':
    'The off-hours check is turned off for the whole organization (reason: {reason}).',
  'kasl.review.access.workHours.disabledInPeriod':
    'The off-hours check was turned off for the whole organization at some time in this period.',
  'kasl.review.access.workHours.exempted':
    '{count} account(s) were excluded from the off-hours check in this period.',
  'kasl.review.access.workHours.changed':
    'The working hours criteria changed in this period. Records before the change were checked against the criteria at the time.',
} as const;
