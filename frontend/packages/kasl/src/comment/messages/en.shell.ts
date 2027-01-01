import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koCommentShell } from './ko.shell.ts';

export const enCommentShell: Dictionary<typeof koCommentShell> = {
  'kasl.comment.title': 'Comments',
  'kasl.comment.loading': 'Loading comments.',
  'kasl.comment.deletePage.title': 'Delete a comment',
  'kasl.comment.deletePage.lead': 'Delete your guest comment with the link from the email.',
  'kasl.comment.emailRemove.title': 'Remove your email address',
  'kasl.comment.emailRemove.lead':
    'Remove the email address you left with your comment. After that you cannot get reply notifications, notices about measures taken on the comment, or a delete link if you forget the password. The comment stays.',
  'kasl.comment.noticeOff.title': 'Turn off reply notifications',
  'kasl.comment.noticeOff.lead':
    'Turn off reply notifications for the one comment in the email. Notifications for your other comments stay on.',
  'kasl.comment.postNoticeOff.title': 'Turn off comment notifications',
  'kasl.comment.postNoticeOff.lead':
    'Turn off comment notifications for the one post in the email. Notifications for your other posts stay on.',
  'kasl.comment.loadFailed': 'Could not load the comments. Try again in a little while.',
};
