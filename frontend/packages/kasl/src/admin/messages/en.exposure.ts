/** Personal data exposure prevention: the warning on save and the exposure check screen */
export const enExposure = {
  'kasl.exposure.title': 'Personal data exposure check',
  'kasl.exposure.description':
    'Every night, the titles and bodies of posts and comments on the website are checked for values that look like personal data that must not be exposed to the public, such as resident registration, account and card numbers. The values found are not shown in this list. If administrators can edit the post, select its name to check it on the edit screen. If the name of a post or comment is not a link, use View content in its menu.',
  'kasl.exposure.description.basis.article': 'Article 34-2 (1)',
  'kasl.exposure.description.basis.summary':
    'A personal information controller must keep personal information such as unique identifiers, account and credit card information from being exposed to the public over information networks.',
  'kasl.exposure.request':
    'If the Personal Information Protection Commission or the Korea Internet & Security Agency asks you to delete or block exposed personal data, edit or hide the post right away.',
  'kasl.exposure.request.basis.article': 'Article 34-2 (2)',
  'kasl.exposure.request.basis.summary':
    'When the Personal Information Protection Commission or a specialized agency designated by Presidential Decree (the Korea Internet & Security Agency) asks, a personal information controller must delete or block personal data exposed to the public or take other necessary measures.',
  'kasl.exposure.request.register':
    'Register each such request under institutional requests with the basis "Request to delete or block exposed personal data".',
  'kasl.exposure.scope':
    'The content of attached files is not checked. Only post titles, bodies and comments are checked. Checked types: {types}.',
  'kasl.exposure.lastScan': 'Last full check: {at}',
  'kasl.exposure.lastScan.never': 'No full check has run yet. The check runs early every morning.',
  'kasl.exposure.filter.form': 'Exposure findings filter',
  'kasl.exposure.filter.status': 'Status',
  'kasl.exposure.filter.grade': 'Grade',
  'kasl.exposure.filter.kind': 'Kind',
  'kasl.exposure.filter.all': 'All',
  'kasl.exposure.status.OPEN': 'Not handled',
  'kasl.exposure.status.HIDDEN': 'Hidden',
  'kasl.exposure.status.AUTHOR_EDITED': 'Edited by the author, check again',
  'kasl.exposure.status.DISMISSED': 'No problem',
  'kasl.exposure.grade.CERTAIN': 'Certain',
  'kasl.exposure.grade.SUSPECT': 'Suspected',
  'kasl.exposure.kind.RESIDENT_NUMBER': 'Resident registration number',
  'kasl.exposure.kind.FOREIGNER_NUMBER': 'Alien registration number',
  'kasl.exposure.kind.PASSPORT_NUMBER': 'Passport number',
  'kasl.exposure.kind.DRIVER_LICENSE': "Driver's license number",
  'kasl.exposure.kind.CARD_NUMBER': 'Card number',
  'kasl.exposure.kind.ACCOUNT_NUMBER': 'Account number',
  'kasl.exposure.kind.PHONE': 'Phone number',
  'kasl.exposure.kind.EMAIL': 'Email address',
  'kasl.exposure.field.title': 'Title',
  'kasl.exposure.field.body': 'Body',
  'kasl.exposure.finding': '{field}: {kind}, {count} ({grade})',
  'kasl.exposure.finding.list': '{field}: {kind}, {count} ({grade}, looks like a list)',
  'kasl.exposure.list.caption': 'Personal data exposure check results',
  'kasl.exposure.list.summary': '{total} in total',
  'kasl.exposure.list.empty': 'Nothing found.',
  'kasl.exposure.list.noOpen': 'Nothing is waiting to be handled.',
  'kasl.exposure.list.hidden': 'Hidden posts that need a decision before the deadline: {count}.',
  'kasl.exposure.list.showHidden': 'Show hidden posts',
  'kasl.exposure.list.authorEdited':
    'Hidden posts that their authors edited and that await your check: {count}. Check the content and decide before the deadline.',
  'kasl.exposure.list.showAuthorEdited': 'Show posts edited by their authors',
  'kasl.exposure.column.target': 'Post',
  'kasl.exposure.column.findings': 'Found',
  'kasl.exposure.column.status': 'Handling',
  'kasl.exposure.column.checkedAt': 'Checked',
  'kasl.exposure.rowName': '{typeName} #{id}',
  'kasl.exposure.untitled': '(No title)',
  'kasl.exposure.origin.WRITE_CONFIRM': 'The author saw the warning and posted anyway',
  'kasl.exposure.handled': '{name}, {at}',
  'kasl.exposure.edit': 'Edit',
  'kasl.exposure.content': 'View content',
  'kasl.exposure.content.title': 'Post content',
  'kasl.exposure.content.about':
    'This is the current content of "{name}". It may contain personal data, so make sure nobody else can see your screen. Opening it is recorded in the access log.',
  'kasl.exposure.content.unavailable':
    'The content could not be loaded. The post may have been deleted, or action may have been taken on it after a report.',
  'kasl.exposure.content.close': 'Close',
  'kasl.exposure.content.closed':
    'This post is already out of sight for another reason, such as action on a report or waiting for guardian consent, so its content cannot be opened. You can still handle it without opening it.',
  'kasl.exposure.hide': 'Hide',
  'kasl.exposure.hide.body':
    '"{name}" is taken off the public pages. Within {max} days of hiding it, you must choose to delete it, fix and publish it, or restore it. While it is hidden, its place and the reason stay so the author can fix it. Delete posts you want gone, such as advertising, instead of hiding them.',
  'kasl.exposure.hidden':
    '"{name}" was hidden at {time}. Filter by the status "Hidden" and use [Decide] by {at}.',
  'kasl.exposure.unhide': 'Restore',
  'kasl.exposure.unhide.body':
    '"{name}" is published again. First check that the personal data has been fixed. It is checked again when published: if nothing is found it leaves this list, otherwise it goes back to "Not handled".',
  'kasl.exposure.unhidden.FINISHED':
    '"{name}" was published again at {time}. Nothing was found when it was checked again, so it is finished and has left the list.',
  'kasl.exposure.unhidden.FOUND':
    '"{name}" was published again at {time}. Values were still found when it was checked again, so it went back to "Not handled". If they are not personal data, choose [No problem].',
  'kasl.exposure.unhidden.NOT_CHECKED':
    '"{name}" was restored at {time}. It is still not shown for another reason and could not be checked again, so it stays under "Not handled".',
  'kasl.exposure.dismiss': 'No problem',
  'kasl.exposure.dismiss.body':
    'You judge that the values found in "{name}" are not personal data that must not be exposed. It is not listed again until its content changes.',
  'kasl.exposure.dismiss.reason': 'Reason for the judgement',
  'kasl.exposure.dismiss.reasonHelp':
    "For example: it is the organization's public account, it is a sample number. The reason is kept in the audit log.",
  'kasl.exposure.dismiss.reasonHelp.more':
    'A post marked as no problem stays off the open list until its content changes and it is flagged again.',
  'kasl.exposure.dismissed': '"{name}" was marked as no problem at {time}.',
  'kasl.exposure.authorEdited': 'Edited by the author at {at}',
  'kasl.exposure.recheck.none': 'Checked again on save: nothing found',
  'kasl.exposure.recheck.found': 'Checked again on save: still found',
  'kasl.exposure.keepHidden': 'Keep hidden',
  'kasl.exposure.keepHidden.body':
    'Use this when the author\'s edit is not enough: "{name}" stays hidden and the author can edit it again. It comes back to this list after the edit. The deadline is not extended. Deadline {at} (days left: {days})',
  'kasl.exposure.keepHidden.overdue': 'Keep hidden (not available after the deadline)',
  'kasl.exposure.keptHidden': 'At {time}, "{name}" was kept hidden. The deadline has not changed.',
  'kasl.exposure.changed': 'Another administrator handled it first. The list was reloaded.',
  'kasl.exposure.allowed.title': 'Allowed values',
  'kasl.exposure.allowed.description':
    'Values of the organization that may be public, such as its main phone number, donation account or main email address. These values are not reported.',
  'kasl.exposure.allowed.value': 'Value',
  'kasl.exposure.allowed.value.help': 'Numbers are the same value with or without hyphens.',
  'kasl.exposure.allowed.note': 'Description',
  'kasl.exposure.allowed.note.help': 'What it is. For example: donation account (XX Bank)',
  'kasl.exposure.allowed.add': 'Add allowed value',
  'kasl.exposure.allowed.added': 'Allowed value added at {time}. It applies from the next check.',
  'kasl.exposure.allowed.remove': 'Remove {value}',
  'kasl.exposure.allowed.removed': 'Allowed value removed.',
  'kasl.exposure.allowed.empty': 'No allowed values yet.',
  'kasl.exposure.allowed.value.required': 'Enter the value to allow.',
  'kasl.exposure.allowed.note.required': 'Enter a description of what it is.',
  'kasl.exposure.allowed.caption': 'Allowed values',

  // The deadline for hidden posts and the decision for each
  'kasl.exposure.overdue.notice':
    '{count} hidden posts or comments are past the {days}-day deadline. Nothing is deleted or published automatically, so use Decide on each one right away.',
  'kasl.exposure.overdue.show': 'Show overdue posts',
  'kasl.exposure.soon.notice':
    '{count} hidden posts or comments reach their deadline within {days} days. Use Decide on each one within {max} days of hiding it.',
  'kasl.exposure.soon.show': 'Show posts due soon',
  'kasl.exposure.filter.SOON': 'Hidden (due soon)',
  'kasl.exposure.filter.OVERDUE': 'Hidden (overdue)',
  'kasl.exposure.remainingDays': 'Days left: {days}',
  'kasl.exposure.overdueDays': 'Days overdue: {days}',
  'kasl.exposure.hideDeadline': 'Deadline {at}',
  'kasl.exposure.trashed': 'In the trash',
  'kasl.exposure.decide': 'Decide',
  'kasl.exposure.decide.title': 'Decide on a hidden post',
  'kasl.exposure.decide.body': 'Choose what to do with "{name}".',
  'kasl.exposure.decide.remaining': 'Deadline {at} (days left: {days})',
  'kasl.exposure.decide.overdue': 'Deadline {at} (days overdue: {days})',
  'kasl.exposure.decide.authorNotice':
    'If a member or visitor wrote this, the author is not notified automatically that it was hidden. The author sees why it was hidden only when they come back to it.',
  'kasl.exposure.decide.choice': 'What to do',
  'kasl.exposure.decide.choice.help':
    'You must choose one within {days} days of hiding it, and the deadline cannot be extended. Nothing is deleted or published automatically after the deadline.',
  'kasl.exposure.decide.choice.more':
    "This Act applies to sites such as those that provide information for profit, but this site uses the same deadline however it is run. If you do not have permission to delete it, or it cannot be deleted because a report is being handled, ask the person in charge of that content or a super administrator. Content that uses the trash goes to the trash when deleted and is permanently deleted after the retention period. The admin screens do not show the deadline while it is in the trash. If the post contains another person's information, that person can request its deletion.",
  'kasl.exposure.decide.choice.help.basis.article':
    'Article 44-3 (2), Article 44-2 (4), second sentence',
  'kasl.exposure.decide.choice.help.basis.summary':
    "When a provider of information and communications services takes a temporary measure on its own because it finds that content infringes another person's rights, such as privacy, the period of the measure must also be 30 days or less.",
  'kasl.exposure.decide.delete': 'Delete',
  'kasl.exposure.decide.delete.screen':
    'Goes to the management screen for this post, where you delete it. The deletion is recorded there.',
  'kasl.exposure.decide.delete.here':
    'Deletes it right from this list. In the next window you check whether it can be undone and enter a reason.',
  'kasl.exposure.decide.delete.superAdminOnly':
    'Not available: only a super administrator can delete this kind of post. Ask a super administrator.',
  'kasl.exposure.decide.delete.noPermission':
    'Not available: you do not have permission to delete in the menu for this post. Ask the person in charge of that content or a super administrator.',
  'kasl.exposure.decide.delete.noScreen':
    'Not available: the management screen for deleting this post was not found. Ask the person in charge of that content or a super administrator.',
  'kasl.exposure.decide.fix': 'Fix and publish',
  'kasl.exposure.decide.fix.screen':
    'Goes to the management screen for this post. Fix the personal data, save, and then publish it there. It leaves this list if nothing is found when it is published.',
  'kasl.exposure.decide.fix.authorEdited':
    'The author edited it and nothing was found when it was checked again. Once you have checked the edited post, it is published again right away. It is checked once more when published, and leaves the list if nothing is found.',
  'kasl.exposure.decide.fix.stillFound':
    'Not available: the author edited it, but values that look like personal data were still found. You can choose this after the author edits it again.',
  'kasl.exposure.decide.fix.authorOnly':
    'Not available yet: only the author can edit this post. When the author edits it, it is shown in this list as edited by the author, and you can choose this then.',
  'kasl.exposure.decide.fix.noScreen':
    'Not available: the management screen for editing this post was not found. Ask the person in charge of that content or a super administrator.',
  'kasl.exposure.decide.unhide': 'Restore',
  'kasl.exposure.decide.unhide.help':
    'Publishes it again as it is now. Choose this when you have checked that it has no personal data that must not be exposed. If values are still found it goes back to "Not handled"; if they are not personal data, choose [No problem] next.',
  'kasl.exposure.decide.choiceRequired': 'Choose what to do.',
  'kasl.exposure.decide.confirm': 'Proceed with the choice',
  'kasl.exposure.delete': 'Delete hidden post',
  'kasl.exposure.delete.body.permanent': 'Deletes "{name}". This cannot be undone.',
  'kasl.exposure.delete.body.restorable': 'Deletes "{name}". It can be restored afterwards.',
  'kasl.exposure.delete.authorNotice':
    'The author is told by email when you delete it. The email gives a fixed reason, that the post had been hidden because it exposed personal information, not the reason you enter here. Posts left by members who have closed their account are not notified.',
  'kasl.exposure.delete.held':
    'This post is on hold with the basis "Other". It may be needed for an ongoing dispute or investigation.',
  'kasl.exposure.delete.reason': 'Reason for deleting',
  'kasl.exposure.delete.reasonHelp':
    'Example: the author did not edit it. The reason is kept only in the audit log and is not sent to the author. Do not write the personal data that was found.',
  'kasl.exposure.deleted': '"{name}" was deleted at {time}.',

  'kasl.exposure.warning.title': 'This seems to contain personal data',
  'kasl.exposure.warning.body':
    'The values below may be personal data that must not be exposed to the public. Fixing them before saving is recommended. If you save anyway, that is kept in the audit log and in the exposure check list.',
  'kasl.exposure.warning.body.basis.article': 'Article 34-2 (1)',
  'kasl.exposure.warning.body.basis.summary':
    'A personal information controller must keep personal information such as unique identifiers, account and credit card information from being exposed to the public over information networks.',
  'kasl.exposure.warning.body.more':
    '"Certain" means a value whose format matches and whose surrounding text or leading digits make its type clear; "Suspected" means only the format matches. When the same type repeats over several lines as a list, it is raised to "Certain". Phone numbers and email addresses are shown here only when they form a list. These criteria are not set by law; they only help find values.',
  'kasl.exposure.warning.fix': 'Fix',
  'kasl.exposure.warning.proceed': 'Save anyway',
} as const;
