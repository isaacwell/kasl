import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koCommentAdmin } from './ko.ts';

export const enCommentAdmin: Dictionary<typeof koCommentAdmin> = {
  'kasl.comments.title': 'Comments',
  'kasl.comments.description':
    'Approve, hide or delete comments left by visitors. Only comments on posts in menus you can view are shown.',
  'kasl.comments.settings.link': 'Comment settings',
  'kasl.comments.filter.form': 'Filter comments',
  'kasl.comments.filter.all': 'All statuses',
  'kasl.comments.filter.q': 'Search',
  'kasl.comments.filter.q.help':
    "Enter part of the comment or of the author's nickname. Digits alone also match a comment number.",
  'kasl.comments.filter.sameVisitor':
    'Showing only comments by the visitor who wrote comment {id}.',
  'kasl.comments.filter.clear': 'Show all comments',
  'kasl.comments.status.PENDING': 'Awaiting approval',
  'kasl.comments.status.PUBLISHED': 'Public',
  'kasl.comments.status.HIDDEN': 'Hidden',
  'kasl.comments.status.DELETED': 'Deleted',
  'kasl.comments.state.BLOCKED': 'Temporarily blocked after a report',
  'kasl.comments.state.REMOVED': 'Removed after a report',
  'kasl.comments.underReport': 'Open report',
  'kasl.comments.field.id': 'Comment number',
  'kasl.comments.field.status': 'Status',
  'kasl.comments.field.body': 'Content',
  'kasl.comments.field.author': 'Author',
  'kasl.comments.field.target': 'Post',
  'kasl.comments.field.createdAt': 'Written',
  'kasl.comments.field.editedAt': 'Edited',
  'kasl.comments.field.flags': 'Why it awaits approval',
  'kasl.comments.field.sameVisitor': 'Comments by the same visitor',
  'kasl.comments.field.parent': 'Replying to',
  'kasl.comments.author.GUEST': 'Guest {name}',
  'kasl.comments.author.MEMBER': 'Member {name}',
  'kasl.comments.author.MEMBER.left': 'Former member',
  'kasl.comments.author.ADMIN': 'Administrator',
  'kasl.comments.body.deleted': '(Content deleted)',
  'kasl.comments.target': '{typeName} #{id}',
  'kasl.comments.target.private': '{typeName} #{id} (not public)',
  'kasl.comments.flag.review': 'Set to publish after approval',
  'kasl.comments.flag.banned-word': 'Banned word',
  'kasl.comments.flag.banned-word.word': 'Banned word "{word}"',
  'kasl.comments.flag.links': 'Too many links',
  'kasl.comments.flag.too-fast': 'Written too fast',
  'kasl.comments.flag.personal-data': 'Looks like personal data',
  'kasl.comments.flag.blocked-visitor': 'Blocked visitor',
  'kasl.comments.list.caption': 'Comments',
  'kasl.comments.list.summary': '{total} in total',
  'kasl.comments.list.pendingNote':
    'Select "Awaiting approval" in Status to list the oldest comments first. "All statuses" and other statuses list the newest first.',
  'kasl.comments.empty': 'There are no comments.',
  'kasl.comments.emptySearch': 'No comments match. Try a different status or search term.',
  'kasl.comments.emptyPending': 'No comments are awaiting approval.',
  'kasl.comments.open': 'Details',
  'kasl.comments.bulk.title': 'Handle selected comments',
  'kasl.comments.bulk.hint': 'Select the comments to handle in the table.',
  'kasl.comments.bulk.selected': '{count} comments selected',
  'kasl.comments.bulk.skip.HIDE':
    '{count} of the selected comments cannot be hidden in their current state and will be skipped.',
  'kasl.comments.bulk.skip.DELETE':
    '{count} of the selected comments cannot be deleted in their current state and will be skipped.',
  'kasl.comments.bulk.limit': 'You can handle up to {max} comments at once.',
  'kasl.comments.bulk.done.APPROVE': 'Approved {ok} comments.',
  'kasl.comments.bulk.done.HIDE': 'Hid {ok} comments.',
  'kasl.comments.bulk.done.UNHIDE': 'Made {ok} comments visible again.',
  'kasl.comments.bulk.done.DELETE': 'Deleted {ok} comments.',
  'kasl.comments.bulk.partial.title': 'Some comments could not be handled',
  'kasl.comments.bulk.partial':
    '{failed} comments could not be handled (changed by someone else, or not possible in their current state).',
  'kasl.comments.action.APPROVE': 'Approve',
  'kasl.comments.action.HIDE': 'Hide',
  'kasl.comments.action.UNHIDE': 'Unhide',
  'kasl.comments.action.DELETE': 'Delete',
  'kasl.comments.action.done.APPROVE': 'The comment was approved.',
  'kasl.comments.action.done.HIDE': 'The comment was hidden.',
  'kasl.comments.action.done.UNHIDE': 'The comment is visible again.',
  'kasl.comments.action.done.DELETE': 'The comment was deleted.',
  'kasl.comments.action.hideVsDelete':
    'Hide only keeps the comment from visitors and can be undone with Unhide. Delete erases the content and cannot be undone. An author who was emailed that the comment was hidden is also emailed when it becomes visible again.',
  'kasl.comments.action.hide.title': 'Hide comment',
  'kasl.comments.action.hide.description':
    'This keeps the comment from visitors. You can undo it with Unhide.',
  'kasl.comments.action.hide.bulk':
    'This keeps {count} selected comments from visitors. You can undo it for each comment with Unhide.',
  'kasl.comments.action.delete.title': 'Delete comment',
  'kasl.comments.retention.REASON_REQUIRED':
    'A hold based on "Other" covers this comment. It may be needed for an ongoing dispute or inquiry. To delete it you must give a reason, which is kept in the audit log.',
  'kasl.comments.retention.reasonBody':
    'A hold based on "Other" covers this comment. Deleting the content cannot be undone. Give the reason for deleting it; it is kept in the audit log.',
  'kasl.comments.retention.holdReason': 'Reason for deleting a comment on hold',
  'kasl.comments.retention.link': 'View legal holds',
  'kasl.comments.retention.bulk':
    '{count} of them are covered by a legal hold and will not be deleted (handle them one by one on the comment page).',
  'kasl.comments.action.delete.description':
    'This deletes the content of the comment and cannot be undone. If it has replies, a "deleted comment" placeholder remains.',
  'kasl.comments.action.delete.bulk':
    'This deletes the content of {count} selected comments and cannot be undone.',
  'kasl.comments.action.none':
    'No action is available in the current state. Comments acted on after a report are handled in the reports menu.',
  'kasl.comments.reason.label': 'Reason',
  'kasl.comments.reason.help':
    'The chosen reason is recorded and emailed to the author. Authors without an email address are not notified. If it is hard to tell whether rights are infringed, do not hide the comment; register the request under Reports and handle it with a temporary measure.',
  'kasl.comments.reason.help.admin':
    'The chosen reason is recorded. No email is sent because an administrator wrote this reply.',
  'kasl.comments.reason.choose': 'Select',
  'kasl.comments.reason.required': 'Select a reason.',
  'kasl.comments.reason.SPAM': 'Advertising or spam',
  'kasl.comments.reason.ABUSE': 'Abuse or insults',
  'kasl.comments.reason.PERSONAL_DATA': 'Exposes personal data',
  'kasl.comments.reason.RIGHTS': 'Infringement of rights (defamation, privacy, copyright, etc.)',
  'kasl.comments.reason.OFF_TOPIC': 'Off topic',
  'kasl.comments.reason.OTHER':
    'Other prohibited conduct (impersonation, illegal content, disruption, etc.)',
  'kasl.comments.detail.title': 'Comment details',
  'kasl.comments.detail.notFound': 'The comment could not be found.',
  'kasl.comments.detail.thread': 'All comments on this post',
  'kasl.comments.detail.publicPage': 'View the post on the site',
  'kasl.comments.detail.report': 'Go to reports',
  'kasl.comments.detail.sameVisitor': 'View {count}',
  'kasl.comments.detail.sameVisitor.none': 'Unknown (visitor data already cleared)',
  'kasl.comments.section.info': 'Comment',
  'kasl.comments.section.actions': 'Handle',
  'kasl.comments.section.reply': 'Administrator reply',
  'kasl.comments.section.block': 'Block this visitor',
  'kasl.comments.section.edit': 'Edit administrator reply',
  'kasl.comments.edit.body': 'Reply',
  'kasl.comments.edit.required': 'Enter a reply.',
  'kasl.comments.edit.submit': 'Save reply',
  'kasl.comments.edit.done': 'The reply was updated.',
  'kasl.comments.edit.underReport':
    'This cannot be edited while a report on it is being handled, so that the content does not change during the review. Handle the report first, then edit.',
  'kasl.comments.edit.reportLink': 'View this report',
  'kasl.comments.reply.body': 'Reply',
  'kasl.comments.reply.help':
    'Published at once under the administrator name set by the site (default "운영자"). Replies cannot be replied to.',
  'kasl.comments.reply.required': 'Enter a reply.',
  'kasl.comments.reply.submit': 'Post reply',
  'kasl.comments.reply.done': 'The reply was posted.',
  'kasl.comments.reply.unavailable':
    'Replies cannot be replied to. Reply to the original comment instead.',
  'kasl.comments.block.help':
    'Comments this visitor writes until the end date go to the approval queue. Visitors are recognized by IP address, so the block also applies to other visitors who share it, such as people at the same company or school, and does not apply to the same person writing from elsewhere.',
  'kasl.comments.block.help.more':
    'Blocked visitors are not sent the verification code email needed to post a comment. A comment with an email address is therefore not posted and does not appear in the approval queue. If the visitor has already verified the address, the comment goes to the queue. Visitors are identified by a value derived from their IP address.',
  'kasl.comments.block.days': 'Block period',
  'kasl.comments.block.days.help': '1 to {max} days',
  'kasl.comments.block.days.invalid': 'Enter a number from 1 to {max}.',
  'kasl.comments.block.reason': 'Reason',
  'kasl.comments.block.reason.help':
    'The reason is shown as is in the list of blocked visitors, so do not enter personal data.',
  'kasl.comments.block.submit': 'Block',
  'kasl.comments.block.done': 'The visitor is blocked until {until}.',
  'kasl.comments.block.unknown':
    'This visitor cannot be blocked because no data to recognize them remains. That data is cleared when the comment is deleted or its retention period passes.',
  'kasl.comments.field.actionReason': 'Reason for the action',
  'kasl.comments.detail.actionReason':
    'If an administrator hid or deleted this comment, the reason is in the audit log.',
  'kasl.comments.detail.actionReason.link': 'See the reason in the audit log',
  'kasl.comments.detail.actionReason.ask': 'Ask a super administrator, who can view the audit log.',
  'kasl.comments.thread.title': 'Comments on a post',
  'kasl.comments.thread.publicCount': '{count} public comments',
  'kasl.comments.thread.state': 'Comment status',
  'kasl.comments.close.heading': 'Comments',
  'kasl.comments.close.state.OPEN': 'Open',
  'kasl.comments.close.state.NEW_ONLY': 'Closed — new comments blocked',
  'kasl.comments.close.state.HIDE_ALL': 'Closed — existing comments hidden too',
  'kasl.comments.close.state.notAccepting': 'Not accepted (comment settings)',
  'kasl.comments.close.notAccepting':
    'The comment settings let no one comment on this post. Comments are not shown to visitors.',
  'kasl.comments.close.reasonShown': 'Reason for closing: {reason}',
  'kasl.comments.close.at': 'Closed at {at}.',
  'kasl.comments.close.action': 'Close comments',
  'kasl.comments.close.reopen': 'Reopen comments',
  'kasl.comments.close.noPermission':
    'You need the update permission for comment management to close or reopen comments.',
  'kasl.comments.close.viewThread': 'View all comments on this post',
  'kasl.comments.close.dialog.title': 'Close comments on this post',
  'kasl.comments.close.dialog.body':
    'Choose how to close and enter the reason. You can undo this later with [Reopen comments].',
  'kasl.comments.close.mode': 'How to close',
  'kasl.comments.close.mode.more':
    'Even when comments are hidden, members who wrote them still see their own comments under "My comments" in their account.',
  'kasl.comments.close.mode.NEW_ONLY': 'Block new comments only',
  'kasl.comments.close.mode.NEW_ONLY.help':
    'New comments and replies are not accepted. Existing comments stay visible.',
  'kasl.comments.close.mode.HIDE_ALL': 'Hide existing comments too',
  'kasl.comments.close.mode.HIDE_ALL.help':
    'All comments on this post are hidden on the public site. Nothing is deleted: they come back when you reopen.',
  'kasl.comments.close.reason': 'Reason for closing',
  'kasl.comments.close.reason.example':
    'Example: abusive comments kept coming, so no more are accepted',
  'kasl.comments.close.reason.required': 'Enter the reason for closing.',
  'kasl.comments.close.done.closed': 'Closed comments at {time}.',
  'kasl.comments.close.done.opened': 'Reopened comments at {time}.',
  'kasl.commentSettings.title': 'Comment settings',
  'kasl.comments.guestBlocked':
    'Comments from guests are turned on, but no terms of use that cover them are in effect, so they are not accepted for now. They are accepted once a super administrator puts a version that covers comments written by guests into effect on the terms of use screen.',
  'kasl.comments.guestBlocked.guestsOnly':
    'Comments from guests are turned on, but no terms of use are in effect, so they are not accepted for now. They are accepted once a super administrator puts the terms of use into effect.',
  'kasl.comments.guestBlocked.link': 'Go to terms of use',
  'kasl.comments.guestBlocked.privacy':
    'Comments from guests are turned on, but no privacy policy that covers the personal information this site collects from guests who write comments (nickname, connection data and so on) is in effect, so they are not accepted for now. They are accepted once a super administrator creates a new version that reflects this setting on the privacy policy screen and puts it into effect.',
  'kasl.comments.guestBlocked.privacy.link': 'Go to privacy policy',
  'kasl.commentSettings.description':
    'Choose who can comment on each content type and whether comments need approval. Banned words and blocked visitors are managed here too.',
  'kasl.commentSettings.tabs': 'Comment settings sections',
  'kasl.commentSettings.policy.title': 'Commenting and review',
  'kasl.commentSettings.policy.caption': 'Comment settings per content type',
  'kasl.commentSettings.field.target': 'Content type',
  'kasl.commentSettings.field.scope': 'Scope',
  'kasl.commentSettings.field.audience': 'Who can comment',
  'kasl.commentSettings.field.memberReview': 'Member comments',
  'kasl.commentSettings.field.guestReview': 'Guest comments',
  'kasl.commentSettings.scope.all': 'All',
  'kasl.commentSettings.customized': 'Changed',
  'kasl.commentSettings.default': 'Default',
  'kasl.commentSettings.audience.OFF': 'No one',
  'kasl.commentSettings.audience.MEMBERS': 'Members only',
  'kasl.commentSettings.audience.GUESTS': 'Guests only',
  'kasl.commentSettings.audience.BOTH': 'Members and guests',
  'kasl.commentSettings.review.IMMEDIATE': 'Publish at once',
  'kasl.commentSettings.review.APPROVAL': 'Publish after approval',
  'kasl.commentSettings.review.none': 'Not applicable',
  'kasl.commentSettings.boardSummary.label': 'Comments on this board:',
  'kasl.commentSettings.boardSummary.audience': 'Who can comment: {audience}',
  'kasl.commentSettings.boardSummary.review': '{who}: {review}',
  'kasl.commentSettings.boardSummary.change': 'Change in comment settings',
  'kasl.commentSettings.edit': 'Change',
  'kasl.commentSettings.edit.title': 'Comment settings for {target}',
  'kasl.commentSettings.edit.help':
    'Even when publishing at once, comments caught by the banned word, link or personal data checks go to the approval queue. Sites without member sign-up do not accept member comments.',
  'kasl.commentSettings.edit.guestPolicy':
    'If the privacy policy in effect does not cover the personal information this site collects from guests who write comments (nickname, connection data and so on), comments from guests are not accepted until you put a new version that covers it into effect. After saving, create a new version on the privacy policy screen and put it into effect.',
  'kasl.commentSettings.edit.guestTerms':
    'If the terms of use in effect do not cover comments written by guests, comments from guests are not accepted until you put a new version that covers them into effect. After saving, create a new version on the terms of use screen and put it into effect.',
  'kasl.commentSettings.edit.guestTerms.guestsOnly':
    'If no terms of use are in effect, comments from guests are not accepted. They are accepted once you put the terms of use into effect on the terms of use screen.',
  'kasl.commentSettings.save': 'Save',
  'kasl.commentSettings.saved': 'The comment settings were saved.',
  'kasl.commentSettings.empty': 'No content type accepts comments.',
  'kasl.commentSettings.words.title': 'Banned words',
  'kasl.commentSettings.words.help':
    'Comments containing a banned word go to the approval queue. Spacing and letter case are ignored.',
  'kasl.commentSettings.words.word': 'Banned word',
  'kasl.commentSettings.words.required': 'Enter a banned word.',
  'kasl.commentSettings.words.add': 'Add banned word',
  'kasl.commentSettings.words.addConfirm': 'Add',
  'kasl.commentSettings.words.added': 'Added the banned word "{word}".',
  'kasl.commentSettings.words.delete': 'Remove "{word}"',
  'kasl.commentSettings.words.deleteConfirm.title': 'Delete banned word',
  'kasl.commentSettings.words.deleteConfirm.body':
    'Deletes the banned word "{word}". Comments containing it can be posted again.',
  'kasl.commentSettings.words.deleted': 'Removed the banned word "{word}".',
  'kasl.commentSettings.words.empty': 'There are no banned words.',
  'kasl.commentSettings.words.search': 'Search banned words',
  'kasl.commentSettings.words.emptySearch': 'No banned word contains "{q}".',
  'kasl.commentSettings.words.caption': 'Banned words',
  'kasl.commentSettings.blocks.title': 'Blocked visitors',
  'kasl.commentSettings.blocks.help':
    'To block a visitor, use [Block this visitor] on the comment details. Blocks end automatically.',
  'kasl.commentSettings.blocks.caption': 'Blocked visitors',
  'kasl.commentSettings.blocks.until': 'Until',
  'kasl.commentSettings.blocks.reason': 'Reason',
  'kasl.commentSettings.blocks.createdAt': 'Blocked',
  'kasl.commentSettings.blocks.name': 'Visitor blocked at {at}',
  'kasl.commentSettings.blocks.unblock': 'Unblock',
  'kasl.commentSettings.blocks.unblocked': 'The visitor was unblocked.',
  'kasl.commentSettings.blocks.empty': 'There are no blocked visitors.',
  // 유출 사고의 비회원 댓글 작성자 메일 통지
  'kasl.commentIncident.title': 'Notify guest commenters by email',
  'kasl.commentIncident.description':
    'Email guest commenters about the breach incident at the address they left with their comment. Addresses are not shown, only counts. Member commenters are notified by member email.',
  'kasl.commentIncident.period': 'Period written',
  'kasl.commentIncident.period.help':
    'The dates (Korean time) when the breached guest comments were written. Comments on the end date are included. Deleted comments count if their address is still kept.',
  'kasl.commentIncident.from': 'Start date',
  'kasl.commentIncident.until': 'End date',
  'kasl.commentIncident.error.from': 'Enter the start date of the period.',
  'kasl.commentIncident.error.until': 'Enter the end date of the period.',
  'kasl.commentIncident.error.range': 'The start date is after the end date. Change the dates.',
  'kasl.commentIncident.error.noRecipients':
    'No guest comment in this period left an email address. Change the period or notify by homepage posting.',
  'kasl.commentIncident.preview.count':
    'There are {mails} recipients. Even if someone commented several times with the same email address, only one email is sent.',
  'kasl.commentIncident.preview.unknown':
    '{count} comments left no email address, so their authors cannot be notified by email.',
  'kasl.commentIncident.preview.posting':
    "If some people will not get the email: some people may have left no email address or fall outside these criteria, so there is no way to reach them by email. For them, post the same text on the site's homepage (notice board or popup zone) for at least {period}, and record it with [Record a homepage posting] on the incident page.",
  'kasl.commentIncident.preview.posting.basis.article': 'Article 39 (3)',
  'kasl.commentIncident.preview.posting.basis.summary':
    'If there is a good reason, such as unknown contact details, posting the notice items on the website for at least 30 days can replace the notice.',
  'kasl.commentIncident.period.days': '{count} days',
  'kasl.commentIncident.confirm.body':
    '{people} who commented as guests will be sent this email: {kind}.',
  'kasl.comments.menuHint': 'Approve, hide, or delete comments left by visitors.',
  'kasl.commentSettings.menuHint':
    'Decide who can comment and whether comments need approval before they appear.',
};
