/** Data subject picker */
export const enDataSubjects = {
  'kasl.dataSubjects.open': 'Find: {kind}',
  'kasl.dataSubjects.open.any': 'Find people',
  'kasl.dataSubjects.kinds.failed': 'Could not load the kinds you can choose. Refresh the page.',
  'kasl.dataSubjects.kinds.none': 'This site has no kind of data subject you can choose here.',
  'kasl.dataSubjects.query.short': 'Enter at least two characters.',
  'kasl.dataSubjects.column.member': 'Nickname',
  'kasl.dataSubjects.column.name': 'Name',
  'kasl.dataSubjects.column.email': 'Email',
  'kasl.dataSubjects.column.content': 'Comment',
  'kasl.dataSubjects.column.joined': 'Joined on',
  'kasl.dataSubjects.column.submitted': 'Submitted on',
  'kasl.dataSubjects.column.written': 'Written on',
  'kasl.dataSubjects.query.help':
    'Part of a nickname is enough. Enter email addresses, phone numbers and the names of people who sent a form in full.',
  'kasl.dataSubjects.query.help.more':
    'Enter at least two characters. For members, digits only also find the member number. Hyphens in phone numbers are optional. Guest comments are searched by nickname and the first part of the text shown in the results; the text of form submissions is not searched. Results show only part of the email. Viewing the results is recorded as access to personal information; the search words are not recorded.',
  'kasl.dataSubjects.status.empty': 'Nothing found.',
  'kasl.dataSubjects.status.withdrawn': 'Members who left and were destroyed cannot be found.',
  'kasl.dataSubjects.status.withdrawn.held':
    'If material handed over for a withdrawn member relates to a legal hold, record it under "Material provided to investigating authorities" on that hold in the legal hold screen.',
  'kasl.dataSubjects.status.otherKind':
    'Only "{kind}" was searched. If the person is not there, change [Kind to search] and search again.',
  'kasl.dataSubjects.picked': 'Selected people',
  'kasl.dataSubjects.picked.count': 'Selected people: {count}',
  'kasl.dataSubjects.missing': 'Destroyed',
  'kasl.dataSubjects.kind.loading': 'Person',
  'kasl.dataSubjects.memberNumber': 'Member {id}',
  'kasl.dataSubjects.missing.name': '{kind} {id}',
  'kasl.dataSubjects.loading.name': '{kind} {id} (loading the name)',
  'kasl.dataSubjects.failed.name': '{kind} {id} (could not load the name)',
  'kasl.dataSubjects.limit':
    'You can choose up to {max} people at a time. For more, choose everyone or by conditions.',
  'kasl.dataSubjects.limit.type':
    'You can choose up to {max} of {kind}. To change, remove the chosen one first.',

  'kasl.dataSubjects.group.legend': '{kind} group conditions',
  'kasl.dataSubjects.group.help': 'Leave the conditions empty to include everyone of this kind.',
  'kasl.dataSubjects.group.any': 'Any',
  'kasl.dataSubjects.group.asOf': 'List as of',
  'kasl.dataSubjects.group.asOf.help':
    'The list is made of people who signed up or submitted a form by this date.',
  'kasl.dataSubjects.group.asOf.help.more':
    'For a past date, the list is made of people still kept today who signed up or submitted a form by then. People who left in between are not included, and status changes in between are not reflected.',
  'kasl.dataSubjects.group.asOf.required': 'Enter the date of the list.',
  'kasl.dataSubjects.group.preview': 'Preview the count',
  'kasl.dataSubjects.group.previewing': 'Counting.',
  'kasl.dataSubjects.group.result': '{summary}: {count}',
  'kasl.dataSubjects.group.failed': 'Could not count. Try again in a moment.',
};
