import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koMemberAdmin } from './ko.ts';

export const enMemberAdmin: Dictionary<typeof koMemberAdmin> = {
  'kasl.members.title': 'Members',
  'kasl.members.description':
    'Members and sign-up requests. Email addresses are masked, and there is no export.',
  'kasl.members.stats.title': 'Member counts',
  'kasl.members.stats.total': 'Total',
  'kasl.members.stats.signups': 'Sign-up requests in the last 30 days',
  'kasl.members.stats.invites': 'Open invitations',
  'kasl.members.stats.count': '{count}',
  'kasl.members.status.APPROVAL_PENDING': 'Awaiting approval',
  'kasl.members.status.ACTIVE': 'Active',
  'kasl.members.status.SUSPENDED': 'Suspended',
  'kasl.members.filter.form': 'Filter members',
  'kasl.members.filter.all': 'All statuses',
  'kasl.members.filter.q': 'Search',
  'kasl.members.filter.q.help': 'Part of a nickname, or a full email address.',
  'kasl.members.field.status': 'Status',
  'kasl.members.field.nickname': 'Nickname',
  'kasl.members.field.maskedEmail': 'Email (masked)',
  'kasl.members.field.email': 'Email',
  'kasl.members.field.locale': 'Mail language',
  'kasl.members.field.createdAt': 'Signed up',
  'kasl.members.field.lastLoginAt': 'Last sign-in',
  'kasl.members.field.statusChangedAt': 'Status changed',
  'kasl.members.field.approvalExpiresAt': 'Application auto-deletion',
  'kasl.members.approval.expires':
    'If not approved or rejected by {until}, the application is deleted automatically.',
  'kasl.members.field.policyVersion': 'Privacy policy acknowledged',
  'kasl.members.field.terms': 'Agreed terms of use',
  'kasl.members.field.dormantNoticeAt': 'Inactivity notice sent',
  'kasl.members.field.guardian': 'Guardian consent',
  'kasl.members.guardianRequests.title': 'If a guardian makes a request or objects',
  'kasl.members.guardianRequests.lead':
    'The legal guardian of a member under 14 can ask to see, correct or delete the child’s personal data or to suspend its processing. Handle it within 10 days of receipt and tell them the result.',
  'kasl.members.guardianRequests.lead.basis.article': 'Article 38 (2)',
  'kasl.members.guardianRequests.lead.basis.summary':
    'The legal guardian of a child under 14 may make access and other requests about the child’s personal information.',
  'kasl.members.guardianRequests.lead.more':
    'The 10-day deadline is in Articles 41 (4) (access), 43 (3) (correction and deletion) and 44 (2) (suspension) of the Enforcement Decree of the Personal Information Protection Act.',
  'kasl.members.guardianRequests.verify':
    'First confirm the requester is this member’s guardian. Compare with the consent time and provider in the "Guardian consent" line above and, if needed, confirm by the site’s method such as a phone call. A reply from the member’s email alone does not confirm it.',
  'kasl.members.guardianRequests.handle':
    'For access, tell the guardian the information on this screen. For correction, guide the child to edit it under My account, or handle it the way the site has set. For stopping processing, withdrawing consent or deletion, use [Force withdrawal] on the "Actions" tab; keep or delete posts as the guardian wishes.',
  'kasl.members.guardianRequests.objection':
    'For "I never consented", use [Suspend] on the "Actions" tab at once, then [Force withdrawal] after checking. Write in the reason that the guardian objected and when (kept in the audit log).',
  'kasl.members.guardian.consented':
    'Joined as a child: a guardian consented at {at} with phone verification ({provider}, statement version {version}).',
  'kasl.members.list.caption': 'Members',
  'kasl.members.list.summary': '{total} in total, most recent sign-up requests first.',
  'kasl.members.list.note':
    'The member detail screen opens only after you confirm your identity again (re-authentication).',
  'kasl.members.locked': 'Password sign-in locked',
  'kasl.members.lockedUntil': 'Password sign-in locked until {time}',
  'kasl.members.never': 'Never signed in',
  'kasl.members.none': 'None',
  'kasl.members.empty': 'There are no members yet.',
  'kasl.members.emptyFiltered': 'No members match. Change the status or the search text.',
  'kasl.members.notFound.title': 'Member not found',
  'kasl.members.notFound.body':
    'The member may have withdrawn, or the sign-up request was deleted.',
  'kasl.members.detail.title': 'Member detail',
  'kasl.members.detail.heading': 'Member: {name}',
  'kasl.members.detail.audit.sensitive':
    'This member has sensitive information, so which sensitive fields were viewed is recorded separately.',
  'kasl.members.tabs': 'Member detail sections',
  'kasl.members.tab.info': 'Member information',
  'kasl.members.tab.consents': 'Consents',
  'kasl.members.tab.actions': 'Actions',
  'kasl.members.tab.actionsApproval': 'Actions, waiting for approval',
  'kasl.members.section.basic': 'Basic information',
  'kasl.members.section.consents': 'Optional consents',
  'kasl.members.section.extensions': 'Additional information',
  'kasl.members.extension.yes': 'Yes',
  'kasl.members.extension.no': 'No',
  'kasl.members.extension.unreadable': 'The saved value could not be loaded. It was not deleted.',
  'kasl.members.section.site.failed':
    'This section could not be shown. Reload the page, and tell the site developer if it keeps happening.',
  'kasl.members.section.site.unregistered':
    'This section is hidden because its menu is not registered as one that handles personal information, so views by administrators would not be recorded. Tell the site developer.',
  'kasl.members.section.actions': 'Actions',
  'kasl.members.section.usageNotice': 'Notice of use and provision of personal information',
  'kasl.members.usageNotice.lead':
    'Our organization answered on the Notice of use and provision of personal information screen that it must notify the data subjects. People who refuse the notice are left out. The law does not fix how to refuse, so record here refusals received by phone, in writing, by email reply or in person, and follow them.',
  'kasl.members.usageNotice.lead.basis.article': 'Article 15-3 (2) item 1',
  'kasl.members.usageNotice.lead.basis.summary':
    'Data subjects who have said they refuse the notice are excluded from it.',
  'kasl.members.usageNotice.status': 'Notice',
  'kasl.members.usageNotice.receiving': 'Receiving',
  'kasl.members.usageNotice.refused': 'Not receiving ({how}, recorded at {at})',
  'kasl.members.usageNotice.via.SELF': 'chosen by the member in My account',
  'kasl.members.usageNotice.via.MAIL_LINK': 'chosen by the member from the link in the notice mail',
  'kasl.members.usageNotice.via.proxy': 'received by {method} on {date} and recorded by an admin',
  'kasl.members.usageNotice.refuse.title': 'Record a refusal',
  'kasl.members.usageNotice.accept.title': 'Record a request to receive again',
  'kasl.members.usageNotice.refuse.done':
    'Refusal recorded. This member is left out from the next notice.',
  'kasl.members.usageNotice.accept.done': 'Request recorded. This member receives the next notice.',
  'kasl.members.usageNotice.dialog.why':
    'Record how and when the person said they refuse the notice. It shows later why they were left out. What you record stays in the audit log.',
  'kasl.members.usageNotice.method': 'How it was received',
  'kasl.members.usageNotice.method.required': 'Choose how it was received.',
  'kasl.members.usageNotice.method.PHONE': 'Phone',
  'kasl.members.usageNotice.method.PAPER': 'In writing',
  'kasl.members.usageNotice.method.EMAIL_REPLY': 'Email reply',
  'kasl.members.usageNotice.method.VISIT': 'In person',
  'kasl.members.usageNotice.method.OTHER': 'Other',
  'kasl.members.usageNotice.method.SELF': 'My account',
  'kasl.members.usageNotice.method.MAIL_LINK': 'Mail link',
  'kasl.members.usageNotice.methodNote': 'Description of the method',
  'kasl.members.usageNotice.methodNote.help':
    'Required when the method is Other (for example, text message). It is kept in the audit log, so do not enter ID or certificate numbers such as a resident registration number, or names and contact details. Up to 200 characters.',
  'kasl.members.usageNotice.methodNote.required': 'Describe the method when you choose Other.',
  'kasl.members.usageNotice.receivedOn': 'Date received',
  'kasl.members.usageNotice.receivedOn.help':
    'The day the person told you. Between the sign-up date and today.',
  'kasl.members.usageNotice.receivedOn.invalid': 'Enter a date between the sign-up date and today.',
  'kasl.members.emailVerified': 'Confirmed {date}',
  'kasl.members.policyVersion': 'Version {version}',
  'kasl.members.terms': 'Version {version}, {date}',
  'kasl.members.termsRequired':
    'Has not agreed to version {version} yet (member features are unavailable).',
  'kasl.members.termsPrevious': 'Before agreeing to the changed terms: {versions}',
  'kasl.members.termsRecord': 'version {version} ({date})',
  'kasl.members.termsCancel.title': 'Cancel terms re-agreement',
  'kasl.members.termsCancel.hint':
    'When a minor agreed to changed terms of use without the consent of a parent or legal guardian, and the member or the guardian tells you to cancel that agreement, this returns the member to the version agreed to before. A request to cancel the sign-up itself is handled with [Force withdrawal].',
  'kasl.members.termsCancel.hint.more':
    'An agreement made after coming of age, or one the guardian consented to or later accepted (ratified), cannot be cancelled this way. Adult members who do not want the changed terms can delete their account. The agreement must be cancelled within 3 years of the day it can be ratified (for the member, the day of coming of age) and within 10 years of the agreement (Article 146 of the Civil Act).',
  'kasl.members.termsCancel.hint.basis.article': 'Article 5',
  'kasl.members.termsCancel.hint.basis.summary':
    'A minor must have the consent of a legal representative to perform a juristic act, and an act performed without it may be cancelled.',
  'kasl.members.termsCancel.body':
    'This cancels the agreement of {name} to version {version} of the terms of use and returns the member to version {previous} (agreed on {date}).',
  'kasl.members.termsCancel.body.many':
    '{name} agreed to changed terms of use more than once. Select the agreement to cancel, and the member returns to the version agreed to before it. The agreement made at sign-up (version {signup}) is not cancelled here. A request to cancel the sign-up itself is handled with [Force withdrawal].',
  'kasl.members.termsCancel.effect':
    'If the terms enforced after the restored version include changes unfavorable to members, the member cannot use member features until agreeing again. Meanwhile, the member can still use My account, view and delete their own posts and comments, and delete the account. Only the member can agree again, in My account.',
  'kasl.members.termsCancel.mail':
    'The member is told by email that the agreement was cancelled and which version applies. What you enter below is not included in the email.',
  'kasl.members.termsCancel.noMail':
    'The email address of this account went back to an earlier value, so no email is sent. Tell the member yourself, using the contact details you verified.',
  'kasl.members.termsCancel.termsVersion': 'Agreement to cancel',
  'kasl.members.termsCancel.termsVersion.help':
    'Cancelling an earlier agreement also cancels the agreements to later terms, which include the earlier changes. Do not select it if any agreement cancelled with it was made after coming of age or with the consent of the parent or legal guardian.',
  'kasl.members.termsCancel.termsVersion.required': 'Select the agreement to cancel.',
  'kasl.members.termsCancel.termsVersion.option': 'Version {version} (agreed on {date})',
  'kasl.members.termsCancel.termsVersion.restores':
    'Returns to version {version} (agreed on {date}).',
  'kasl.members.termsCancel.termsVersion.together':
    'Also cancels the agreement to version {versions} and returns to version {version} (agreed on {date}).',
  'kasl.members.termsCancel.requestedBy': 'Who asked for the cancellation',
  'kasl.members.termsCancel.requestedBy.help':
    'Both the member and the guardian may cancel. This is kept in the audit log so that you can check later whose request it was.',
  'kasl.members.termsCancel.requestedBy.required': 'Select who asked for the cancellation.',
  'kasl.members.termsCancel.requestedBy.MEMBER': 'The member',
  'kasl.members.termsCancel.requestedBy.GUARDIAN': 'Parent or legal guardian',
  'kasl.members.termsCancel.requestedBy.GUARDIAN.help':
    'First verify, by phone or another method your site has set, that this person is the guardian of the member. A reply from the email address of the member is not enough.',
  'kasl.members.termsCancel.verification': 'How you verified it',
  'kasl.members.termsCancel.verification.help':
    'Enter how it was confirmed. It is kept in the audit log in case of a dispute. If an ID or certificate was used, enter only that fact, and do not enter the numbers on it such as a resident registration number, or names and contact details. Example: replied to a request received from the sign-up email address and confirmed it was the member',
  'kasl.members.termsCancel.verification.required': 'Enter how you verified it.',
  'kasl.members.termsCancel.done':
    'Cancelled the terms re-agreement of {name} and returned to version {version}.',
  'kasl.members.field.twoStep': 'Two-step sign-in',
  'kasl.members.twoStep.on': 'On (turned on by the member on {date})',
  'kasl.members.twoStep.off': 'Off',
  'kasl.members.twoStep.title': 'Turn off two-step sign-in',
  'kasl.members.twoStep.hint':
    'An administrator turns this off only when the member cannot sign in because neither their email nor a passkey is usable. The member turns it back on from their account page.',
  'kasl.members.twoStep.body':
    'This turns off two-step sign-in for {name}. The member then signs in with the password alone.',
  'kasl.members.twoStep.risk':
    'First confirm that the person asking is the member. If you act on someone else’s request, that person may get into the member’s account.',
  'kasl.members.twoStep.mail':
    'The member is told by email that an administrator turned two-step sign-in off. What you enter below is not included in the email.',
  'kasl.members.twoStep.noMail':
    'The email address of this account went back to an earlier value, so no email is sent to the member. Tell the member yourself through the contact you used to confirm their identity.',
  'kasl.members.twoStep.verification': 'How the administrator confirmed the member’s identity',
  'kasl.members.twoStep.verification.help':
    'This is kept in the audit log. If you checked an ID document, write only that you did, not the numbers on it. Example: checked the visiting member’s ID against the sign-up details',
  'kasl.members.twoStep.verification.required':
    'Enter how the administrator confirmed the member’s identity.',
  'kasl.members.twoStep.reason': 'Reason for turning it off',
  'kasl.members.twoStep.reason.help':
    'This is kept in the audit log. Example: the member closed the email account and cannot receive codes',
  'kasl.members.twoStep.reason.required': 'Enter the reason for turning two-step sign-in off.',
  'kasl.members.twoStep.done': 'Two-step sign-in is off for {name}. The member was told by email.',
  'kasl.members.twoStep.done.noMail':
    'Two-step sign-in is off for {name}. No email was sent, so please tell the member yourself.',
  'kasl.members.consents.none': 'This site has no optional items.',
  'kasl.members.consents.agreed': 'Agreed ({date})',
  'kasl.members.consents.notAgreed': 'Not agreed',
  'kasl.members.sensitive': 'Sensitive',
  'kasl.members.reason.optional':
    'If you write one, it is recorded in the audit log. Do not enter ID numbers such as a resident registration number.',
  'kasl.members.reject.reasonExample': 'Example: the person already has an account',
  'kasl.members.resume.reasonExample':
    'Example: rechecked after an objection and the post did not break the rules',
  'kasl.members.under14.reasonHelp':
    'Enter how you learned of it. It is kept in the audit log. Leave out ID numbers such as a resident registration number and personal data that is not needed. Example: a guardian called and it was confirmed',
  'kasl.members.under14Revert.reasonExample': 'Example: marked by mistake for another member',
  'kasl.members.withdraw.reasonExample':
    'Example: kept posting ads after a suspension, against the terms of use',
  'kasl.members.approve.title': 'Approve sign-up',
  'kasl.members.approve.body': 'Approve the sign-up of {name}. The applicant is told by email.',
  'kasl.members.approve.done': 'Approved the sign-up of {name}.',
  'kasl.members.reject.title': 'Reject sign-up',
  'kasl.members.reject.body':
    'Reject the sign-up of {name}. The request is deleted immediately and cannot be restored. The applicant is told by email.',
  'kasl.members.reject.done': 'Rejected the sign-up of {name} and deleted the request.',
  'kasl.members.suspend.title': 'Suspend',
  'kasl.members.suspend.body':
    'Suspend {name}. They can no longer sign in, and are signed out on every device. While suspended, they get no inactivity notice and are not deleted automatically.',
  'kasl.members.suspend.done': 'Suspended {name}.',
  'kasl.members.suspend.reasonHelp':
    'Write the facts (when, what happened) and the terms or rules it is based on. The reason is recorded in the audit log. Do not enter ID numbers such as a resident registration number.',
  'kasl.members.suspend.reasonHelp.more':
    'This reason is what you look at if the member objects to the suspension or a dispute arises, and later when deciding whether to lift it.',
  'kasl.members.memberNotice.label': 'Reason to tell the member',
  'kasl.members.memberNotice.required': 'Enter the reason to tell the member.',
  'kasl.members.suspend.memberNotice.help':
    'Describe which action falls under which article of the terms of use. This text is emailed to the member together with how to object. Do not include personal information about others, such as the person who reported.',
  'kasl.members.suspend.memberNotice.example':
    'Example: On 2026-12-20 you posted 40 comments within one minute of signing up. We are suspending your account under Article 10 of the terms of use (sign-up and use by AI or automated programs).',
  'kasl.members.withdraw.memberNotice.help':
    'Describe why the agreement is terminated. This text is emailed to the member. If you are processing the member’s own request, say so.',
  'kasl.members.terms.link': 'View the terms of use in effect',
  'kasl.members.withdraw.period.passed': 'Suspended on {date}. {days} days have passed.',
  'kasl.members.withdraw.period.early':
    'Suspended on {date}. {days} days have passed. Terms made with the drafting assistant say the agreement is terminated only after hearing the member for {period} days from the day the reason was sent.',
  'kasl.members.withdraw.notSuspended':
    'This member is not suspended. Terms made with the drafting assistant say to suspend the member first, send the reason, and terminate only after hearing the member for {period} days.',
  'kasl.members.withdraw.earlyReason': 'Reason for acting before the period ends',
  'kasl.members.withdraw.earlyReason.help':
    'Explain why you are not waiting for the period set in the terms. Example: the member asked to leave, or a legal guardian cancelled the sign-up. It is kept in the audit log. Do not enter ID numbers such as a resident registration number.',
  'kasl.members.withdraw.earlyReason.required':
    'Enter the reason for acting before the period ends.',
  'kasl.members.resume.title': 'Lift suspension',
  'kasl.members.resume.body':
    'Lift the suspension of {name}. They can sign in again. If the inactivity period has passed since their last sign-in, they get the inactivity notice again after this, and are deleted automatically only once the notice period ends.',
  'kasl.members.resume.mail':
    'The member gets an email saying that the suspension has been lifted and that they can sign in again. The reason entered here is not included in the email.',
  'kasl.members.resume.noMail':
    'No email is sent, because the email address of this account went back to an earlier one. Tell the member yourself, using the contact you verified them with.',
  'kasl.members.suspended.objection':
    'The suspension email promised to review an objection and tell the member the result. If you accept the objection, lift the suspension. An email tells the member. If you do not accept it, email the result to the member yourself.',
  'kasl.members.suspended.reasonLink': 'See the reason for the suspension in the audit log',
  'kasl.members.suspended.reasonAsk':
    'The reason for the suspension is in the audit log. Ask a super administrator, who can view the audit log.',
  'kasl.members.resume.done': 'Lifted the suspension of {name}.',
  'kasl.members.withdraw.title': 'Force withdrawal',
  'kasl.members.withdraw.body':
    'Withdraw {name}. The account and its data are deleted immediately and cannot be restored.',
  'kasl.members.withdraw.done': 'Withdrew {name} and deleted the account data.',
  'kasl.members.retention.REASON_REQUIRED':
    'A hold based on "Other" applies to this member. The information may be needed for an ongoing dispute or inquiry. To reject the sign-up or force withdrawal you must give a reason, which is kept in the audit log.',
  'kasl.members.retention.link': 'View legal holds',
  'kasl.members.retention.new': 'Put a legal hold on this member',
  'kasl.members.withdraw.warning':
    'Forced withdrawal cannot be undone. The account, identity verification data and additional information are deleted immediately.',
  'kasl.members.withdraw.byRequest':
    'Use this button also when the member asks by phone or email to leave (have their data deleted). Registering it first as a data subject request lets you track the deadline and the notice of the result.',
  'kasl.members.withdraw.choice.label': 'Posts by this member',
  'kasl.members.withdraw.choice.help':
    'Choose "delete" if the member asked for the posts to be deleted, and "keep" if they did not say. Delete posts that break the terms of use on the screen that manages them.',
  'kasl.members.identityCheck':
    'This account was suspended automatically because its email address went back to an earlier one after a recovery. Confirm the member’s identity, then lift the suspension. Account and post deletion on the sign-in screen is not open to this account.',
  'kasl.members.withdraw.choice.keep': 'Keep them (the author shows as "withdrawn member")',
  'kasl.members.withdraw.choice.keepNotice':
    'Kept posts keep no record linking them to this member. If this person later asks for a post to be deleted, nobody can confirm they wrote it, and an administrator has to judge the request on the Data subject requests screen. If something has to go, choose "Delete them all".',
  'kasl.members.withdraw.choice.delete': 'Delete them all (hidden immediately, deleted overnight)',
  'kasl.members.withdraw.choice.required': 'Choose whether to keep or delete this member’s posts.',
  'kasl.members.invites.title': 'Invite members',
  'kasl.members.invites.view': 'Invitations',
  'kasl.members.invites.description':
    'On sites that accept sign-ups by invitation, send invitation emails and see open invitations.',
  'kasl.members.invites.send.title': 'Send an invitation',
  'kasl.members.invites.send.help':
    'An email with a sign-up link is sent to this address. Sending requires confirming your identity.',
  'kasl.members.mailLimit.title': 'Reset mail sending limit',
  'kasl.members.mailLimit.description':
    'Verification codes for sign-up and email change, and password reset mails, are limited to 5 per hour and 30 per day for one address. Two-step sign-in codes are counted separately: 10 per hour and 50 per day. If someone tells you they did not receive a code and you have confirmed who they are, you can reset both limits for that address. Addresses that are not members (sign-up attempts) also work.',
  'kasl.members.mailLimit.emailHelp': 'Enter the full email address.',
  'kasl.members.mailLimit.emailHelp.more':
    'The audit log keeps only the beginning of its hash, not the address.',
  'kasl.members.mailLimit.reason': 'Reason',
  'kasl.members.mailLimit.reasonHelp':
    'Write who contacted you, how, and what you confirmed. This is kept in the audit log. Do not enter ID numbers such as a resident registration number.',
  'kasl.members.mailLimit.reasonRequired': 'Please enter a reason.',
  'kasl.members.mailLimit.action': 'Reset the sending limit for this address',
  'kasl.members.mailLimit.done': 'Reset the mail sending limit for {email}.',
  'kasl.members.invites.send.action': 'Send invitation',
  'kasl.members.invites.locale': 'Mail language',
  'kasl.members.invites.sent': 'Sent an invitation to {email}.',
  'kasl.members.invites.off':
    'This site does not take sign-ups by invitation, so invitation emails cannot be sent. The sign-up method was set when the site was built, so the operations staff change it.',
  'kasl.members.invites.notInviteMode':
    'This site does not accept sign-ups by invitation, so invitations cannot be sent.',
  'kasl.members.invites.cancelled': 'Cancelled the invitation to {email}.',
  'kasl.members.invites.caption': 'Open invitations',
  'kasl.members.invites.summary': '{total} in total. Email addresses are masked.',
  'kasl.members.invites.empty': 'There are no open invitations.',
  'kasl.members.invites.sentAt': 'Sent',
  'kasl.members.invites.expiresAt': 'Link expires',
  'kasl.members.invites.cancel': 'Cancel invitation',
  'kasl.members.invites.cancel.body':
    'Cancel the invitation sent to {email} on {at}. The link in the email stops working.',

  'kasl.usageNotice.title': 'Notify members of use and provision',
  'kasl.usageNotice.description':
    'Email members how their personal information was used and provided, at least once a year. Check and edit the text filled in from the privacy policy, then send. The notice is recorded automatically on the Notice of use and provision of personal information screen.',
  'kasl.usageNotice.description.basis.article': 'Article 20-2 (1)',
  'kasl.usageNotice.description.basis.summary':
    'Personal information controllers that meet the criteria in the Decree must periodically tell data subjects how their personal information was used and provided, or how to reach a system where they can check it.',
  'kasl.usageNotice.description.more':
    'The notice is sent at least once a year (Article 15-3 (4) of the Enforcement Decree of the Personal Information Protection Act).',
  'kasl.usageNotice.back': 'Back to the notice of use and provision',
  'kasl.usageNotice.notTarget.title': 'You have not answered that you must notify',
  'kasl.usageNotice.notTarget.body':
    'You can send only when your organization has answered that it must notify the data subjects. Check the criteria on the Notice of use and provision of personal information screen and choose first.',
  'kasl.usageNotice.preview.title': 'Recipients',
  'kasl.usageNotice.preview.recipients':
    'Sends to all {people} members (including pending sign-ups).',
  'kasl.usageNotice.preview.refused': '{people} who refused the notice are excluded.',
  'kasl.usageNotice.preview.last':
    'Administrator {name} last sent this notice by email to {people} on {at}.',
  'kasl.usageNotice.preview.never': 'This notice has never been sent to members by email.',
  'kasl.usageNotice.preview.policy':
    'The text below was filled in from privacy policy version {version}.',
  'kasl.usageNotice.preview.policyNotFound':
    'The sections needed for this notice were not found in privacy policy version {version}, so nothing was filled in. Check the policy and enter the text yourself.',
  'kasl.usageNotice.preview.noPolicy':
    'There is no privacy policy in effect, so enter the text yourself.',
  'kasl.usageNotice.purposes': 'Purposes of collection and use, and the items collected',
  'kasl.usageNotice.purposes.help':
    'Filled in from the privacy policy. Check that it matches what you actually do.',
  'kasl.usageNotice.purposes.help.empty':
    'Enter the purposes of processing and the items of personal information stated in the privacy policy.',
  'kasl.usageNotice.purposes.help.basis.article': 'Article 15-3 (3)',
  'kasl.usageNotice.purposes.help.basis.summary':
    'The notice contains the purposes of collection and use and the items collected (item 1), and the third parties who received data with the purposes and items (item 2), excluding information provided under Article 13 of the Protection of Communications Secrets Act and similar provisions.',
  'kasl.usageNotice.provisions': 'Third parties, purposes, and items provided',
  'kasl.usageNotice.provisions.help':
    'Write where you actually provided information in the last year, or that you did not. Include what you chose to include in the check table above.',
  'kasl.usageNotice.provisions.help.more':
    'Filled in from the "provision to third parties" section of the privacy policy.',
  'kasl.usageNotice.provisions.help.basis.article': 'Article 15-3 (3)',
  'kasl.usageNotice.provisions.help.basis.summary':
    'The notice contains the purposes of collection and use and the items collected (item 1), and the third parties who received data with the purposes and items (item 2), excluding information provided under Article 13 of the Protection of Communications Secrets Act and similar provisions.',
  'kasl.usageNotice.more': 'More information',
  'kasl.usageNotice.more.help':
    'Optional: where to read the privacy policy, whom to contact. Do not add links.',
  'kasl.usageNotice.more.help.more':
    'The only links in the email are "Stop receiving this notice" and, if chosen, My information, added automatically, so the email stands apart from phishing.',
  'kasl.usageNotice.myPageLink': 'Add a My information link to the email',
  'kasl.usageNotice.myPageLink.help':
    'Choose whether the notice email links to the My information page where the use and provision history can be checked.',
  'kasl.usageNotice.myPageLink.help.more':
    'With the link, members can sign in and check the history themselves. Emails with many links are easily mistaken for phishing, so the site decides.',
  'kasl.usageNotice.myPageLink.help.basis.article': 'Article 20-2(1)',
  'kasl.usageNotice.myPageLink.help.basis.summary':
    'The use and provision history, or how to access a system where it can be checked, must be notified to data subjects periodically.',
  'kasl.usageNotice.myPageLink.YES': 'Add the link',
  'kasl.usageNotice.myPageLink.YES.help':
    'A link to the My information page is added to the email.',
  'kasl.usageNotice.myPageLink.NO': 'Do not add the link',
  'kasl.usageNotice.myPageLink.required': 'Choose whether to add the My information link.',
  'kasl.usageNotice.fixed':
    'The email also contains, automatically, a "Stop receiving this notice" link (it opens a page that only lets them choose) and a note that members can also change this in My account or by phone or in writing.',
  'kasl.usageNotice.item.required': 'Enter the text.',
  'kasl.usageNotice.send': 'Send the notice',
  'kasl.usageNotice.sent':
    'The notice emails to {people} are being sent. See the past notices for how many were sent and how many failed.',
  'kasl.usageNotice.confirm.title': 'Send the notice?',
  'kasl.usageNotice.confirm.body':
    'The notice of personal information use and provision goes to {people} by email. Each member gets the email in the language they use.',
  'kasl.usageNotice.confirm.irreversible': 'Sent emails cannot be undone.',
  'kasl.usageNotice.confirm.agree': 'I checked the email and will send it to {people}.',
  'kasl.usageNotice.confirm.last':
    'Administrator {name} already sent this notice to {people} on {at}. If you send it now, members whose email was already sent then will be sent it again.',
  'kasl.usageNotice.confirm.agree.again':
    'I checked the earlier notice and the email, and will send it to {people}.',
  'kasl.usageNotice.confirm.agree.required': 'Confirm that you checked the email.',
  'kasl.usageNotice.mail.incomplete':
    'Fill in the two items above and choose whether to include the My account link to see the email members will receive here.',
  'kasl.usageNotice.mail.help':
    'This is the subject and body of the email that is actually sent. Only the address of the "Stop receiving this notice" link differs for each member; a note stands in its place here.',
  'kasl.usageNotice.confirm.action': 'Send to {people}',
  'kasl.breach.title': 'Notify members by email',
  'kasl.breach.description':
    'Email members about the breach incident. Choose the recipients, preview, then send. The notice is recorded on the incident. Super administrators only.',
  'kasl.breach.period.hours': '{count} hours',
  'kasl.breach.period.days': '{count} days',
  'kasl.breach.people': '{count} people',
  'kasl.breach.scope.ALL': 'All members',
  'kasl.breach.scope.ALL.help':
    'Includes sign-up requests waiting for email confirmation or approval.',
  'kasl.breach.scope.FILTER': 'Choose by condition',
  'kasl.breach.scope.FILTER.help': 'Choose by status and sign-up date.',
  'kasl.breach.scope.MEMBERS': 'Search and choose members',
  'kasl.breach.scope.MEMBERS.help':
    'Search by part of a nickname or a full email address and choose them one by one.',
  'kasl.breach.field.target': 'Recipients chosen by',
  'kasl.breach.error.scope': 'Choose who to send it to.',
  'kasl.breach.error.filter': 'Choose at least one status, or enter a sign-up date.',
  'kasl.breach.error.range': 'The start date is after the end date. Change the dates.',
  'kasl.breach.error.memberIds': 'Search and choose at least one member to send it to.',
  'kasl.breach.error.noRecipients': 'No members match. Change the recipients.',
  'kasl.breach.filter.legend': 'Conditions',
  'kasl.breach.filter.help':
    'Sent to members with a chosen status who signed up within the date range.',
  'kasl.breach.filter.from': 'Signed up from',
  'kasl.breach.filter.to': 'Signed up to',
  'kasl.breach.memberIds': 'Members to send to',
  'kasl.breach.memberIds.help':
    'Search and choose. You can choose up to {max}; for more, choose all members or by conditions.',
  'kasl.breach.preview.recipients': 'Recipients: {people}.',
  'kasl.breach.confirm.body': '{people} will be sent this email: {kind}.',
  'kasl.members.status.GUARDIAN_REQUIRED': 'Guardian consent needed',
  'kasl.members.guardian.required':
    'Found to be under 14: on hold, waiting for guardian consent. Deleted automatically if there is no consent by {until}.',
  'kasl.members.guardian.required.unavailable':
    'Found to be under 14: on hold. This site does not take guardian consent, so the account is deleted automatically on {until}.',
  'kasl.members.guardian.restored':
    'Joined as a child: after being found under 14, a guardian consented at {at} with phone verification ({provider}, statement version {version}).',
  'kasl.members.guardian.turned14': 'The member said they turned 14 at {at}.',
  'kasl.members.under14.title': 'Mark as under 14',
  'kasl.members.under14.hint':
    "Use Mark as under 14 when you learn that a child under 14 joined by giving a false age. It stops the account and waits for a guardian's consent; you see what will change before it is applied.",
  'kasl.members.under14.body':
    'Mark {name} as under 14. The account is put on hold at once (active sessions end), and the member is emailed the deadline and how a guardian can consent. Without guardian consent within {deadline}, the account, its information and its posts are deleted. A wrong mark can be undone only before the deadline.',
  'kasl.members.under14.body.unavailable':
    'Mark {name} as under 14. The account is put on hold at once. This site does not accept members under 14 and cannot take guardian consent, so the member is emailed that the account, its information and its posts will be deleted after {deadline}. A wrong mark can be undone only before the deadline.',
  'kasl.members.under14.body.more':
    'The deadline is not set directly by law. It follows Article 13 (2) of the Standard Personal Information Protection Guidelines, which has a legal guardian’s information destroyed within 5 days of collection if their consent cannot be confirmed. Developers can only shorten it in the configuration file.',
  'kasl.members.deadline.days': '{count} days',
  'kasl.members.deadline.hours': '{count} hours',
  'kasl.members.deadline.minutes': '{count} minutes',
  'kasl.members.under14.subject': 'Guardian consent',
  'kasl.members.under14.body.basis.article': 'Article 22-2 (1)',
  'kasl.members.under14.body.basis.summary':
    'When consent is needed to process the personal information of a child under 14, the consent of the legal guardian must be obtained and confirmed.',
  'kasl.members.under14.done': 'Marked {name} as under 14 and put the account on hold.',
  'kasl.members.under14Revert.title': 'Undo the under-14 mark',
  'kasl.members.under14Revert.body':
    'Undo the under-14 mark on {name}. The account can be used again, and the member is notified. After the deadline ({until}) the account is deleted and this cannot be undone.',
  'kasl.members.under14Revert.done': 'Undid the under-14 mark on {name}.',
  'kasl.breach.preview.posting':
    "If some people will not get the email: some people may not be members (such as non-member enquirers) or may fall outside these criteria, so there is no way to reach them by email. For them, post the same text on the site's homepage (notice board or popup zone) for at least {period}, and record it with [Record a homepage posting] on the incident page.",
  'kasl.breach.preview.posting.basis.article': 'Article 39 (3)',
  'kasl.breach.preview.posting.basis.summary':
    'If there is a good reason, such as unknown contact details, posting the notice items on the website for at least 30 days can replace the notice.',
  'kasl.members.menuHint': 'View members and sign-up requests.',
};
