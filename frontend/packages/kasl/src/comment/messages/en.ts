import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koComment } from './ko.ts';

export const enComment: Dictionary<typeof koComment> = {
  'kasl.comment.title': 'Comments',
  'kasl.comment.count': '{count}',
  'kasl.comment.count.withOwnPending': '{count} published · {pending} of yours under review',
  'kasl.comment.empty': 'No comments yet.',
  'kasl.comment.loading': 'Loading comments.',
  'kasl.comment.loadFailed': 'Could not load the comments. Try again in a little while.',
  'kasl.comment.retry': 'Try again',
  'kasl.comment.policy.guestApproval':
    'Guest comments are shown after an administrator reviews them.',
  'kasl.comment.policy.memberApproval':
    'Member comments are shown after an administrator reviews them.',
  'kasl.comment.policy.allApproval': 'Comments are shown after an administrator reviews them.',
  'kasl.comment.policy.membersOnly': 'Only members can comment.',
  'kasl.comment.policy.closed':
    'An administrator has turned off new comments on this post. Existing comments are still visible.',
  'kasl.comment.privacyPending':
    'This site is preparing the privacy policy that covers guest comments, so it does not accept them for now.',
  'kasl.comment.termsPending':
    'This site has no terms of use yet that apply to comments from visitors who are not signed in, so it is not accepting such comments now.',
  'kasl.comment.policy.hiddenDelete':
    'To delete a comment you posted here as a guest, ask on the page for requesting access to or deletion of personal information.',
  'kasl.comment.policy.hidden':
    'An administrator has hidden the comments on this post and turned off new comments.',
  'kasl.comment.policy.guestsOnly': 'Only visitors who are not signed in can comment on this post.',
  'kasl.comment.policy.unavailable':
    'This post cannot be viewed for now or does not accept comments.',
  'kasl.comment.kind.GUEST': 'Guest',
  'kasl.comment.kind.MEMBER': 'Member',
  'kasl.comment.kind.ADMIN': 'Administrator',
  'kasl.comment.withdrawn': 'Former member',
  'kasl.comment.placeholder.DELETED': 'This comment was deleted.',
  'kasl.comment.placeholder.HIDDEN': 'An administrator hid this comment.',
  'kasl.comment.placeholder.BLOCKED': 'This comment is hidden while the site operator reviews it.',
  'kasl.comment.placeholder.REMOVED': 'This comment was removed after a report.',
  'kasl.comment.placeholder.PENDING': 'This comment is awaiting review.',
  'kasl.comment.pending': 'Pending review',
  'kasl.comment.edited': 'Edited',
  'kasl.comment.replies': '{count} replies to the comment by {name}',
  'kasl.comment.action.reply': 'Reply to {name}',
  'kasl.comment.action.edit': 'Edit the comment by {name}',
  'kasl.comment.action.delete': 'Delete the comment by {name}',
  'kasl.comment.action.report': 'Report the comment by {name}',
  'kasl.comment.action.noticeOff': 'Turn off reply notifications for the comment by {name}',
  'kasl.comment.action.noticeOn': 'Turn on reply notifications for the comment by {name}',
  'kasl.comment.action.cancel': 'Cancel',
  'kasl.comment.form.title': 'Write a comment',
  'kasl.comment.form.editTitle': 'Edit the comment',
  'kasl.comment.field.nickname': 'Nickname',
  'kasl.comment.field.nickname.help': '2 to 20 characters. Other visitors see it.',
  'kasl.comment.field.password': 'Password',
  'kasl.comment.field.password.help':
    '{min} to {max} characters. A short sentence with spaces or several words in a row is fine. You use it to edit or delete this comment.',
  'kasl.comment.field.passwordConfirm': 'Confirm password',
  'kasl.comment.field.passwordConfirm.help': 'Enter it once more so we can check for typos.',
  'kasl.comment.field.currentPassword': 'Password you set when writing the comment',
  'kasl.comment.field.body': 'Comment',
  'kasl.comment.email.open': 'Get contacted by email',
  'kasl.comment.field.email': 'Email',
  'kasl.comment.field.email.help':
    'Used to send you a deletion link if you forget your password, or to contact you about actions taken on this comment. If you enter an email, after pressing [Post] you must enter the verification code sent to that address before the comment is posted. If you leave it empty, the comment is posted without verification and can only be deleted with the password.',
  'kasl.comment.field.emailConsent':
    'I agree to the collection and use of my email (only if entered)',
  'kasl.comment.field.emailConsent.help':
    'Item: email. Purpose: verifying the address (sending a verification code), notice of actions taken, personal data breach notice, confirming deletion by the author. Kept: until the comment is deleted (for a comment with a report being processed, until that report is handled; an unverified address is not stored). You can post a comment without consenting.',
  'kasl.comment.field.replyNotice': 'Email me at this address when someone replies (optional)',
  'kasl.comment.field.replyNotice.help':
    'I agree to my email being used for reply notifications. Item: email. Purpose: notifying replies to this comment. Kept: until you turn notifications off or delete the comment. You can post a comment without consenting. Every notification email has a link to turn them off.',
  'kasl.comment.counter': '{count} of {max} characters',
  'kasl.comment.counter.near': '{remaining} characters left.',
  'kasl.comment.counter.full': 'No more characters. The limit is {max}.',
  'kasl.comment.error.replyNoticeEmail': 'Enter an email to get reply notifications.',
  'kasl.comment.submit': 'Post the comment',
  'kasl.comment.guest.title': 'Post the comment without signing in',
  'kasl.comment.guest.titleReply': 'Post the reply without signing in',
  'kasl.comment.guest.lead':
    'Enter a nickname and a password to post your comment. If you press [Cancel], the comment you wrote stays in the text box.',
  'kasl.comment.guest.leadReply':
    'Enter a nickname and a password to post your reply. If you press [Cancel], the reply you wrote stays in the text box.',
  'kasl.comment.guest.submit': 'Post',
  'kasl.comment.submitReply': 'Post the reply',
  'kasl.comment.save': 'Save changes',
  'kasl.comment.confirmDelete': 'Delete',
  'kasl.comment.result.published': 'Your comment is posted.',
  'kasl.comment.result.emailSaved':
    'We are sending an email to the address you left. It contains a link to delete the address.',
  'kasl.comment.result.emailReused':
    'You verified this address in this browser a moment ago, so we did not ask for a code again.',
  'kasl.comment.result.pending':
    'Your comment is posted. Other people will see it after an administrator reviews it.',
  'kasl.comment.result.guestPending':
    "Your comment is posted. Other people will see it after an administrator reviews it. Until then, it appears in the comment list as 'My comment under review', and you can edit or delete it with the password you entered when posting it.",
  'kasl.comment.guestPending.tag': 'My comment under review',
  'kasl.comment.guestPending.note':
    'This comment is visible only in this browser tab. If you close the tab, you cannot see it until it is published, and we will not tell you when it is published. Once it is published, you can delete it with the password you entered when posting it. To delete it after closing the tab but before it is published, ask on the page for requesting access to or deletion of personal information. We cannot delete it if the person in charge cannot confirm that you wrote it.',
  'kasl.comment.guestPending.noteEmail':
    'This comment is visible only in this browser tab. If you close the tab, you cannot see it until it is published, and we will not tell you when it is published. Once it is published, you can delete it with the password or the email you entered when posting it. To delete it after closing the tab but before it is published, ask on the page for requesting access to or deletion of personal information. We cannot delete it if the person in charge cannot confirm that you wrote it.',
  'kasl.comment.guestPending.requestLink': 'Request access to or deletion of personal information',
  'kasl.comment.guestPending.hiddenTag': 'My comment, hidden by an administrator',
  'kasl.comment.guestPending.hiddenNote':
    'An administrator reviewed this comment and hid it. Other people cannot see it, and it cannot be edited. You can still delete it with the password you entered when posting it. This comment is visible only in this browser tab. To delete it after closing the tab, ask on the page for requesting access to or deletion of personal information. We cannot delete it if the person in charge cannot confirm that you wrote it.',
  'kasl.comment.guestPending.hiddenNoteEmail':
    'An administrator reviewed this comment and hid it. Other people cannot see it, and it cannot be edited. You can still delete it with the password or the email you entered when posting it. This comment is visible only in this browser tab. To delete it after closing the tab, ask on the page for requesting access to or deletion of personal information. We cannot delete it if the person in charge cannot confirm that you wrote it.',
  'kasl.comment.guestPending.published': 'Your comment that was under review is now published.',
  'kasl.comment.guestPending.listed':
    'The content of your comment that was under review is not shown. The comment list shows a notice in its place.',
  'kasl.comment.guestPending.goTo': 'Go to my comment posted at {time}',
  'kasl.comment.guestPending.gone':
    'This comment was edited in another tab or device first, or an administrator has already reviewed it, so it cannot be edited or deleted from this tab.',
  'kasl.comment.guestPending.stale':
    'This comment was edited first in another tab or device and is waiting for an administrator to check it, or an administrator has already handled it. It is not shown in the list for now and cannot be saved from this tab. What you typed is still in the box, so please copy anything you need.',
  'kasl.comment.result.editPending': 'The edited comment will be shown after another review.',
  'kasl.comment.result.edited': 'Your comment is updated.',
  'kasl.comment.result.editHidden':
    'Your comment was edited. After an administrator checks it, it will be shown again.',
  'kasl.comment.exposureHidden.body':
    'An administrator hid this comment because it seems to contain personal information that others should not see. Only you can see it now.',
  'kasl.comment.exposureHidden.finding': '{kind}: {count}',
  'kasl.comment.exposureHidden.fix':
    'Remove that content or mask part of it with *, then save. After an administrator checks your edit, the comment will be shown again.',
  'kasl.comment.exposureHidden.edited':
    'An administrator is checking your edit. After the check, the comment will be shown again.',
  'kasl.comment.exposureHidden.open': 'Open with the password if you wrote this comment',
  'kasl.comment.exposureHidden.openHelp':
    'If a guest comment was hidden because it may expose personal information, its author can see and edit it by entering the password set when writing it.',
  'kasl.comment.exposureHidden.openSubmit': 'Open',
  'kasl.comment.mine.edit': 'Edit the comment written {when}',
  'kasl.comment.result.deleted':
    'Deleted. Information that the law requires us to keep is stored separately and destroyed when the retention period ends.',
  'kasl.comment.privacy':
    'We use your nickname, password (encrypted) and connection information (kept {days} days) to manage comments and stop spam.',
  'kasl.comment.privacyLink': 'Privacy policy',
  'kasl.comment.guestDelete':
    'While the content of a comment you posted as a guest is shown on this page, you can delete it with the password you entered when posting it. If an administrator hides the post or the comment and its content is no longer shown, ask for deletion on the page for requesting access to or deletion of personal information.',
  'kasl.comment.guestTerms':
    'The reporting and moderation procedures in the terms of use also apply to comments from visitors who are not signed in.',
  'kasl.comment.guestTermsLink': 'See the terms of use',
  'kasl.comment.login': 'Sign in to comment.',
  'kasl.comment.loginLink': 'Sign in',
  'kasl.comment.terms': 'Agree to the new terms of use to comment as a member.',
  'kasl.comment.linked.missing':
    'The comment this link points to was not found. It was deleted or cannot be viewed now.',
  'kasl.comment.termsLink': 'Review and agree to the new terms',
  'kasl.comment.membersOnlyTerms':
    'These comments are for members only. Agree to the new terms of use to read and write comments.',
  'kasl.comment.mine.termsUnagreed':
    'You can view and delete your posts and comments before you agree to the new terms.',
  'kasl.comment.membersOnlyLogin':
    'These comments are for members only. Sign in to read and write comments.',
  'kasl.comment.personal.warning':
    'Your text seems to contain personal information ({kinds}). Remove it and send again, or send it as is and an administrator will review it first.',
  'kasl.comment.personal.send': 'Send as is',
  'kasl.comment.personal.editWarning':
    'Your text seems to contain personal information ({kinds}). Remove it and save again, or save it as is: the comment then awaits approval and stays hidden from other people until an administrator reviews it.',
  'kasl.comment.personal.save': 'Save as is',
  'kasl.comment.personal.RESIDENT_NUMBER': 'resident registration number',
  'kasl.comment.personal.FOREIGNER_NUMBER': 'foreigner registration number',
  'kasl.comment.personal.PASSPORT_NUMBER': 'passport number',
  'kasl.comment.personal.DRIVER_LICENSE': 'driver license number',
  'kasl.comment.personal.CARD_NUMBER': 'card number',
  'kasl.comment.personal.ACCOUNT_NUMBER': 'bank account number',
  'kasl.comment.personal.PHONE': 'phone number',
  'kasl.comment.personal.EMAIL': 'email address',
  'kasl.comment.error.bodyLength': 'Write a comment of 1 to {max} characters.',
  'kasl.comment.error.nicknameRequired': 'Enter a nickname.',
  'kasl.comment.error.nicknameLength': 'Use a nickname of 2 to 20 characters. It is {length} now.',
  'kasl.comment.error.passwordLength':
    'Use a password of {min} to {max} characters. It is {length} now.',
  'kasl.comment.error.passwordRequired': 'Enter the password you set when writing the comment.',
  'kasl.comment.error.passwordConfirm.required': 'Enter the password once more to confirm it.',
  'kasl.comment.error.passwordConfirm.mismatch':
    'This does not match the password above. Enter the same password.',
  'kasl.comment.error.rateLimited': 'Too many comments. Try again in {seconds} seconds.',
  'kasl.comment.error.locked':
    'Too many wrong passwords. You cannot edit or delete this comment until {time}.',
  'kasl.comment.error.network': 'Could not reach the server. Check the connection and try again.',
  'kasl.comment.conflict.body':
    'Your changes were not saved and are still in the field. Reloading the latest version replaces what is in the field, so copy anything you need first.',
  'kasl.comment.conflict.reload': 'Reload the latest version',
  'kasl.comment.conflict.reloaded': 'The latest version is loaded. Check it and edit again.',
  'kasl.comment.conflict.reloadFailed':
    'The latest version could not be loaded. Copy anything you need, then refresh the page.',
  'kasl.comment.error.unknown': 'Something went wrong. Try again in a little while.',
  'kasl.comment.error.unknownTrace':
    'Something went wrong. Try again in a little while. If it keeps happening, contact the site and give this number: {traceId}',
  'kasl.comment.forgot':
    'Forgot the password? If you left an email when writing the comment, you can get a delete link',
  'kasl.comment.forgot.help':
    'If you left an email when you wrote the comment, you can get a deletion link at that address. With neither the password nor an email, it cannot be deleted here. You can ask for deletion on the personal information request page; the person in charge will first confirm that you wrote it, and it cannot be deleted if that cannot be confirmed. Report rights infringements or rule violations with [Report].',
  'kasl.comment.forgot.email': 'Email you left when writing the comment',
  'kasl.comment.forgot.send': 'Send a delete link',
  'kasl.comment.forgot.title': 'Get a delete link by email',
  'kasl.comment.forgot.back': 'Delete with the password',
  'kasl.comment.forgot.sent':
    'If the address matches the one left on this comment, we sent a delete link. It works for 24 hours. If no email arrives within a few minutes, check your spam folder and make sure you typed exactly the address you left when writing the comment, then request again. If no email was left on the comment, no message is sent; delete it with the password instead.',
  'kasl.comment.dialog.deleteTitle': 'Delete the comment?',
  'kasl.comment.dialog.deleteBody':
    'You cannot undo this. If it has replies, only a placeholder stays.',
  'kasl.comment.pageLabel': 'Comment pages',
  'kasl.comment.pageAnnounce': 'Comments, page {page}',
  'kasl.comment.illegalFilmingMore': 'Details',
  'kasl.comment.deletePage.title': 'Delete a comment',
  'kasl.comment.deletePage.lead': 'Delete your guest comment with the link from the email.',
  'kasl.comment.deletePage.confirm': 'Delete this comment',
  'kasl.comment.deletePage.done':
    'Deleted. Information that the law requires us to keep is stored separately and destroyed when the retention period ends.',
  'kasl.comment.deletePage.invalid':
    'The link is not valid or has expired (24 hours). Request a new one under the comment.',
  'kasl.comment.emailCode.title': 'Email verification',
  'kasl.comment.emailCode.submit': 'Verify and post',
  'kasl.comment.emailCode.back': 'Back to the previous step',
  'kasl.comment.emailCode.note':
    'We check the address so that only its owner is contacted. Your comment is posted as soon as you verify. What you wrote is kept. Please check your email in another tab or device. To change the email or post without one, press [Back to the previous step].',
  'kasl.comment.emailCode.reused':
    'Enter the verification code we sent a moment ago. We did not send a new one.',
  'kasl.comment.emailCode.afterFailure':
    'Your email is verified. Check the message below and post again. We will not ask for the code again.',
  'kasl.comment.emailCode.withoutEmail': 'To post without an email, clear the email field.',
  'kasl.comment.leave.write':
    'You have not posted your comment yet. If you leave this page, what you wrote in the comment box is lost.',
  'kasl.comment.leave.edit':
    'You have not saved your changes to the comment yet. If you leave this page, your changes are lost and the comment stays as it was.',
  'kasl.comment.write.blocked': 'Your comment cannot be posted for now.',
  'kasl.comment.write.kept':
    'What you wrote is still in the comment box, so please copy anything you need.',
  'kasl.comment.write.needsList': 'The comments have to load before you can comment.',
  'kasl.comment.write.needsList.edit':
    'The comments have to load before your changes can be saved.',
  'kasl.comment.write.kept.edit':
    'Your changes cannot be saved for now. They are still in the comment box, so please copy anything you need.',
  'kasl.comment.unlisted.reply':
    'This is the reply you were writing to the comment by {name} (posted {time}). That comment is not shown for now.',
  'kasl.comment.unlisted.edit':
    'These are your changes to the comment posted {time}. That comment is not shown for now.',
  'kasl.comment.unlisted.editSavable':
    'Your changes are still in the comment box, and you can still save them.',
  'kasl.comment.write.blocked.reply': 'Your reply cannot be posted for now.',
  'kasl.comment.write.kept.reply':
    'What you wrote is still in the reply box, so please copy anything you need.',
  'kasl.comment.write.keptUntilLogin':
    'What you wrote is still in the comment box. Sign in in a new window, come back to this page, and press [Post the comment].',
  'kasl.comment.write.keptUntilLogin.reply':
    'What you wrote is still in the reply box. Sign in in a new window, come back to this page, and press [Post the reply].',
  'kasl.comment.write.membersOnly':
    'Only members can comment on this post. Sign in as a member to comment.',
  'kasl.comment.write.keptForGuest':
    'What you wrote is still in the comment box. If you are a member, sign in in a new window, come back to this page, and press [Post the comment]. If you cannot sign in as a member, please copy anything you need.',
  'kasl.comment.write.keptForGuest.reply':
    'What you wrote is still in the reply box. If you are a member, sign in in a new window, come back to this page, and press [Post the reply]. If you cannot sign in as a member, please copy anything you need.',
  'kasl.comment.terms.refused':
    'Your comment was not posted because the signed-in member has not agreed to the new terms of use yet.',
  'kasl.comment.terms.refused.reply':
    'Your reply was not posted because the signed-in member has not agreed to the new terms of use yet.',
  'kasl.comment.write.keptUntilTerms':
    'What you wrote is still in the comment box. Agree to the new terms of use in a new window, come back to this page, and press [Post the comment].',
  'kasl.comment.write.keptUntilTerms.reply':
    'What you wrote is still in the reply box. Agree to the new terms of use in a new window, come back to this page, and press [Post the reply].',
  'kasl.comment.terms.refused.edit':
    'Your changes cannot be saved because the signed-in member has not agreed to the new terms of use yet.',
  'kasl.comment.write.keptUntilTerms.edit':
    'Your changes are still in the comment box. Agree to the new terms of use in a new window, come back to this page, and press [Save changes].',
  'kasl.comment.write.concealed':
    'What was being written on this page is shown only to the member who wrote it. We have not yet confirmed that the member signed in now is that member. If you wrote it, agree to the new terms of use in a new window and come back to this page. What you wrote will be shown again.',
  'kasl.comment.write.concealed.checking':
    'What was being written on this page is shown only to the member who wrote it. We are checking whether the member signed in now is that member. If so, what you wrote will be shown again.',
  'kasl.comment.write.concealed.failed':
    'What was being written on this page is shown only to the member who wrote it. We could not confirm whether the member signed in now is that member. If you wrote it, press [Check again]. Once confirmed, what you wrote will be shown again.',
  'kasl.comment.write.concealed.retry': 'Check again',
  'kasl.comment.report.concealedTitle': 'Report a comment',
  'kasl.comment.signedOut.login': 'You are signed out. Sign in again to comment.',
  'kasl.comment.signedOut.choice':
    'You are signed out. What you wrote is still in the comment box. To post without signing in, press [Post the comment] below and enter a nickname and password. To post as a member, sign in in a new window, come back to this page, and press [Post the comment].',
  'kasl.comment.signedOut.choiceReply':
    'You are signed out. What you wrote is still in the reply box. To post without signing in, press [Post the reply] below and enter a nickname and password. To post as a member, sign in in a new window, come back to this page, and press [Post the reply].',
  'kasl.comment.signedOut.edit':
    'You are signed out, so your changes cannot be saved. They are still in the comment box. Sign in in a new window, come back to this page, and press [Save changes].',
  'kasl.comment.memberChanged':
    'Another member signed in, so we removed what the previously signed-in member was writing on this page.',
  'kasl.comment.reply.parentGone':
    'The comment you were replying to is not shown in the list for now. Your reply is still in the reply box. If it cannot be posted, please copy anything you need.',
  'kasl.comment.discard.reply':
    'You have not posted your reply yet. If you close the reply form, what you wrote in it is lost.',
  'kasl.comment.discard.edit':
    'You have not saved your changes to the comment yet. If you close the edit form, your changes are lost and the comment stays as it was.',
  'kasl.comment.discard.confirm': 'Discard and close',
  'kasl.comment.emailRemove.title': 'Remove your email address',
  'kasl.comment.emailRemove.lead':
    'Remove the email address you left with your comment. After that you cannot get reply notifications, notices about measures taken on the comment, or a delete link if you forget the password. The comment stays.',
  'kasl.comment.emailRemove.confirm': 'Remove this address',
  'kasl.comment.emailRemove.done':
    'The email address is removed. We will send no more email about this comment.',
  'kasl.comment.emailRemove.invalid':
    'The link is not valid or can no longer be used. If you see this again after reopening the link in the email, ask us to remove your email address on the page for requesting access to or deletion of personal information. To delete the comment as well, use the password you set when you wrote it.',
  'kasl.comment.noticeOff.title': 'Turn off reply notifications',
  'kasl.comment.noticeOff.lead':
    'Turn off reply notifications for the one comment in the email. Notifications for your other comments stay on.',
  'kasl.comment.noticeOff.confirm': 'Turn off reply notifications for this comment',
  'kasl.comment.noticeOff.done':
    'Reply notifications for this comment are off. Members can turn them on again at the comment, and can turn off all comment notifications in My account after signing in.',
  'kasl.comment.noticeOff.invalid':
    'The link is not valid. Open the link in the most recent notification email. Members can turn notifications off in My account after signing in.',
  'kasl.comment.postNoticeOff.title': 'Turn off comment notifications',
  'kasl.comment.postNoticeOff.lead':
    'Turn off comment notifications for the one post in the email. Notifications for your other posts stay on.',
  'kasl.comment.postNoticeOff.confirm': 'Turn off comment notifications for this post',
  'kasl.comment.postNoticeOff.done':
    'Comment notifications for this post are off. You can turn them on again in the comments of the post, and can turn off all comment notifications in My account after signing in.',
  'kasl.comment.postNoticeOff.invalid':
    'The link is not valid. Open the link in the most recent notification email. You can also turn notifications off in My account after signing in.',
  'kasl.comment.notice.commentOff': 'Reply notifications for this comment are off.',
  'kasl.comment.notice.commentOn': 'We will email you when someone replies to this comment.',
  'kasl.comment.notice.post.on': 'This is your post. We email you when a new comment is posted.',
  'kasl.comment.notice.post.off': 'This is your post. Comment notifications for it are off.',
  'kasl.comment.notice.post.turnOff': 'Turn off comment notifications for this post',
  'kasl.comment.notice.post.turnOn': 'Turn on comment notifications for this post',
  'kasl.comment.notice.postOff': 'Comment notifications for this post are off.',
  'kasl.comment.notice.postOn': 'We will email you when a new comment is posted on this post.',
  'kasl.comment.notice.allOff':
    'Comment notifications are off in My account, so none are sent for this post or your comments.',
  'kasl.comment.mine.title': 'My comments',
  'kasl.comment.mine.empty': 'You have not written any comments.',
  'kasl.comment.mine.unavailable': 'Comment on a post that is no longer available',
  'kasl.comment.mine.reply': 'Reply',
  'kasl.comment.mine.state.PUBLISHED': 'Published',
  'kasl.comment.mine.state.PENDING': 'Awaiting approval',
  'kasl.comment.mine.state.HIDDEN': 'Hidden by an administrator',
  'kasl.comment.mine.state.BLOCKED': 'Hidden while the site operator reviews it',
  'kasl.comment.mine.delete': 'Delete the comment written on {when}',
  'kasl.comment.mine.pageLabel': 'My comments pages',
  'kasl.comment.mine.pageAnnounce': 'My comments, page {page}',
  'kasl.comment.settings.title': 'Comment notifications',
  'kasl.comment.settings.notice': 'Email me about comments on my posts and replies to my comments',
  'kasl.comment.settings.notice.help':
    'When off, no notifications are sent for any of your posts or comments. To turn off just one post or comment, use its page or the link in a notification email. Comments within an hour come in one email, up to 10 emails a day. The email does not include the comment.',
  'kasl.comment.settings.saved': 'Saved the comment notification setting.',
  'kasl.comment.placeholder.legal.ELECTION':
    'Hidden at the request of an election commission (Public Official Election Act Art. 82-4(4)). The writer may object to that commission within 3 days of the hiding (same Article (6)).',
  'kasl.comment.placeholder.legal.CANDIDATE':
    'Hidden at the request of a candidate (Public Official Election Act Art. 82-4(4)).',
  'kasl.comment.placeholder.legal.KCC_ORDER':
    'Hidden by order of the Korea Media and Communications Commission (Network Act Art. 44-7).',
  'kasl.comment.placeholder.legal.KCSC_CORRECTION':
    'Hidden after a correction request of the Korea Communications Standards Commission. The writer may object to the Korea Communications Standards Commission (Regulation on Deliberation of Information and Communications Art. 17).',
  'kasl.comment.placeholder.legal.EXPOSED_DATA':
    'Hidden at the request of the Personal Information Protection Commission or the Korea Internet & Security Agency because personal data was exposed (Personal Information Protection Act Art. 34-2).',
  'kasl.comment.placeholder.legal.COPYRIGHT_ORDER':
    'Hidden by order of the Minister of Culture, Sports and Tourism (Copyright Act Art. 133-2).',
  'kasl.comment.placeholder.legal.COPYRIGHT_RECOMMENDATION':
    'Hidden following a correction recommendation of the Korea Copyright Protection Agency (Copyright Act Art. 133-3).',
  'kasl.comment.placeholder.legal.COPYRIGHT_EMERGENCY':
    'Blocked by an emergency order of the Minister of Culture, Sports and Tourism (Copyright Act Art. 133-4). The writer may object to the Minister within 5 days of the block (same Article (3)).',
  'kasl.comment.placeholder.legal.COPYRIGHT_TAKEDOWN':
    'Reproduction and transmission stopped at the request of a rights holder (Copyright Act Art. 103). The writer may ask to resume it as described in "Copyright protection".',
  'kasl.comment.mine.state.LEGAL': "Hidden at an authority's request",
};
