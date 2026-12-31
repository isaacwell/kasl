import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koMember } from './ko.ts';
import { enMemberShell } from './en.shell.ts';

export const enMember: Dictionary<typeof koMember> = {
  ...enMemberShell,
  'kasl.member.field.email': 'Email',
  'kasl.member.field.newEmail': 'New email',
  'kasl.member.field.password': 'Password',
  'kasl.member.field.newPassword': 'New password',
  'kasl.member.field.currentPassword': 'Current password',
  'kasl.member.field.passwordConfirm': 'Confirm password',
  'kasl.member.field.newPasswordConfirm': 'Confirm new password',
  'kasl.member.field.nickname': 'Nickname',
  'kasl.member.password.show': 'Show {label}',
  'kasl.member.password.rule':
    '{min} to {max} characters. Mix at least two of: uppercase letters, lowercase letters, digits, symbols. Korean characters are not allowed. You can paste.',
  'kasl.member.password.rule.more':
    'Longer passwords are harder for others to guess, which is why they must be long. Joining three or four easy English words and a number keeps a long password easy to remember. Example: sunny-garden-river-2026. Korean characters can be entered differently depending on the device or input method, so the same password might not let you sign in.',
  'kasl.member.password.confirmHelp':
    'Enter it once more so we can check for typos. You can paste.',
  'kasl.member.error.emailRequired': 'Enter your email.',
  'kasl.member.error.emailFormat':
    'That does not look like an email address. Enter it like name@example.com.',
  'kasl.member.error.nicknameRequired': 'Enter a nickname.',
  'kasl.member.error.password.required': 'Enter your password.',
  'kasl.member.error.password.characters':
    'Use only English letters, digits and symbols in the password.',
  'kasl.member.error.password.tooShort':
    'The password must be at least {min} characters. It is {length} now.',
  'kasl.member.error.password.tooLong':
    'The password must be at most {max} characters. It is {length} now.',
  'kasl.member.error.password.kinds':
    'Mix at least two of: uppercase letters, lowercase letters, digits, symbols.',
  'kasl.member.error.passwordConfirm.required': 'Enter the password once more to confirm it.',
  'kasl.member.error.passwordConfirm.mismatch':
    'This does not match the password above. Enter the same password.',
  'kasl.member.error.currentPasswordRequired': 'Enter your current password to confirm it is you.',
  'kasl.member.error.ageRequired': 'Choose whether you are 14 or older.',
  'kasl.member.error.under14': 'People under 14 cannot sign up.',
  'kasl.member.error.fieldRequired': 'Enter {label}.',
  'kasl.member.error.fieldChoiceRequired': 'Select {label}.',
  'kasl.member.error.sensitiveConsent':
    'This consent is needed to enter sensitive information. Agree, or leave those fields empty.',
  'kasl.member.error.contentChoice': 'Choose whether to keep or delete what you wrote.',
  'kasl.member.error.rateLimited': 'Too many requests. Try again in a little while.',
  'kasl.member.error.rateLimitedFor': 'Too many requests. Try again in {minutes} minutes.',
  'kasl.member.error.network': 'Could not reach the server. Check your connection and try again.',
  'kasl.member.error.unknown': 'Something went wrong. Try again in a little while.',
  'kasl.member.error.unknownTrace':
    'Something went wrong. Try again in a little while. If it keeps happening, contact the site and give this number: {traceId}',
  'kasl.member.link.unusable':
    'This link cannot be used. It has expired or was already used. Request a new email.',
  'kasl.member.login.already': 'You are already signed in.',
  'kasl.member.login.submit': 'Sign in',
  'kasl.member.login.newHere': 'New here?',
  'kasl.member.login.failed':
    'Could not sign in. Check your email and password. After several failed attempts, password sign-in is blocked for {minutes} minutes.',
  'kasl.member.login.forgot': 'Forgot your password',
  'kasl.member.login.keepLogin': 'Keep me signed in',
  'kasl.member.login.keepLoginHelp': {
    one: 'You will not need to sign in again on this device for up to {count} day. Do not use this on a shared device, because others could use your account.',
    other:
      'You will not need to sign in again on this device for up to {count} days. Do not use this on a shared device, because others could use your account.',
  },
  'kasl.member.login.inactive.APPROVAL_PENDING':
    'Your account is waiting for approval. We will let you know by email.',
  'kasl.member.login.inactive.SUSPENDED':
    'This account is suspended. We emailed you the reason. If you disagree, contact us at the address given in the terms of use.',
  'kasl.member.login.inactive.SUSPENDED.selfService':
    'While suspended, you can still delete the posts and comments you wrote or delete your account.',
  'kasl.member.login.inactive.SUSPENDED.selfServiceLink': 'Delete my posts, comments or account',
  'kasl.member.login.inactive.SUSPENDED.identity':
    'While we were recovering from a failure, the email address of this account went back to an earlier one, so you cannot sign in until we confirm it is yours. Contact us at the address given in the terms of use. We will lift the suspension as soon as we confirm.',
  'kasl.member.suspended.title': 'Suspended account',
  'kasl.member.suspended.lead':
    'Here you can only delete the posts and comments you wrote, or delete your account. After 15 minutes you need to sign in again.',
  'kasl.member.suspended.content.title': 'Posts and comments you wrote',
  'kasl.member.suspended.content.empty': 'There are no posts or comments you can delete.',
  'kasl.member.suspended.content.measured': 'A hidden post or comment. Its text is not shown.',
  'kasl.member.suspended.content.delete': 'Delete',
  'kasl.member.suspended.content.deleteLabel': 'Delete: {summary}',
  'kasl.member.suspended.content.deleteTitle': 'Delete this?',
  'kasl.member.suspended.content.deleteConfirm': 'This will be deleted. You cannot undo it.',
  'kasl.member.suspended.content.deleted': 'Deleted.',
  'kasl.member.suspended.content.pages': '{name} pages',
  'kasl.member.suspended.content.page': 'Page {page}',
  'kasl.member.suspended.content.previous': 'Previous page',
  'kasl.member.suspended.content.next': 'Next page',
  'kasl.member.suspended.withdraw.title': 'Delete account',
  'kasl.member.suspended.withdraw.help':
    'Your account and personal data are deleted right away, and any objection to the suspension ends too. Posts and comments you keep are shown as written by a "former member". After that it is hard to confirm you wrote them, so it is hard to ask for their deletion.',
  'kasl.member.suspended.withdraw.jump': 'Go to account deletion',
  'kasl.member.suspended.leave': 'Leave',
  'kasl.member.suspended.left': 'You left the suspended account screen.',
  'kasl.member.suspended.ended': 'Your time is up. Please sign in again.',
  'kasl.member.signup.alreadyMember': 'Already a member?',
  'kasl.member.signup.submit': 'Sign up',
  'kasl.member.signup.approvalLead':
    'After you verify your email and sign up, you can use the site once an administrator approves.',
  'kasl.member.signup.emailHelp':
    'You sign in with this address. We send a 6-digit verification code to it.',
  'kasl.member.signup.nicknameHelp':
    'The name other people see on your posts and comments. You cannot use a nickname that another member is already using.',
  'kasl.member.signup.age.legend': 'Age',
  'kasl.member.signup.age.help':
    "We ask because, by law, children under 14 need a parent or guardian's consent to sign up. We do not ask for your date of birth.",
  'kasl.member.signup.age.over': 'I am 14 or older',
  'kasl.member.signup.age.under': 'I am under 14',
  'kasl.member.signup.extension.required': 'More about you',
  'kasl.member.signup.extension.optional': 'More about you',
  'kasl.member.signup.extension.sensitiveField': '{label} (sensitive)',
  'kasl.member.extension.noChoice': 'Not selected',
  'kasl.member.extension.unknownChoice': '{value} (no longer available)',
  'kasl.member.signup.sensitiveHelp':
    'We collect sensitive information only with this consent. You can sign up without it and withdraw it any time in My account.',
  'kasl.member.signup.consents.legend': 'Optional consents',
  'kasl.member.signup.consents.help':
    'You can sign up without these. You can change them any time in My account.',
  'kasl.member.signup.required.notice':
    'Email, password and nickname are needed to provide membership, so we process them without separate consent. Details:',
  'kasl.member.signup.closed': 'Sign-up is closed.',
  'kasl.member.signup.pending':
    'Sign-up is not open yet. Please sign up after the terms of use and the privacy policy are published.',
  'kasl.member.signup.terms.legend': 'Terms of Use',
  'kasl.member.signup.terms.help':
    'Signing up is a contract with this site. Please read the terms and agree to them.',
  'kasl.member.signup.terms.view': 'Read the Terms of Use',
  'kasl.member.signup.terms.agree':
    'I agree to the Terms of Use (version {version}, effective {date}).',
  'kasl.member.error.termsAgreement': 'You must agree to the terms of use to sign up.',
  'kasl.member.error.termsChanged':
    'The terms of use have just changed. Please review the new terms and agree again.',
  'kasl.member.signup.inviteOnly':
    'This site is invitation-only. Use the link in your invitation email.',
  'kasl.member.signup.sendCode': 'Get verification code',
  'kasl.member.signup.steps': 'Step {current} of {total}',
  'kasl.member.signup.keepOpen':
    'Keep this page open until you finish. What you enter is not saved on this device, so you would have to start again.',
  'kasl.member.signup.leaveConfirm':
    'You have not finished signing up. If you leave this page, what you entered is erased and you will need to verify your email again. Leave?',
  'kasl.member.signup.step.email': 'Email',
  'kasl.member.signup.step.code': 'Enter verification code',
  'kasl.member.signup.step.details': 'Enter your details',
  'kasl.member.signup.registeredNotice':
    'If the address is already registered, we send a sign-in notice instead of a code. Please check your inbox.',
  'kasl.member.signup.verifiedEmail': 'Verified email: {email}',
  'kasl.member.signup.timeLeft': 'Please finish signing up by {time} (about {minutes} min left).',
  'kasl.member.signup.extend': 'Extend time',
  'kasl.member.signup.extendHelp':
    'If you need more time, select [Extend time] to get 30 more minutes from now ({count} extensions left). What you entered stays.',
  'kasl.member.signup.extendNone':
    'You cannot extend any more. After {time} you need to verify your email again.',
  'kasl.member.signup.extended': 'Time extended. Please finish signing up by {time}.',
  'kasl.member.signup.notice':
    '{minutes} minutes left to finish signing up. You can extend it with [Extend time].',
  'kasl.member.signup.noticeNoExtend':
    '{minutes} minutes left to finish signing up. You cannot extend any more, so please finish by {time}.',
  'kasl.member.signup.warningTitle': 'Your time to sign up is almost over',
  'kasl.member.signup.warningBody':
    'Please finish signing up by {time}. Select [Extend time] to get 30 more minutes from now ({count} extensions left). What you entered stays.',
  'kasl.member.signup.warningBodyNoExtend':
    'Please finish signing up by {time}. You cannot extend any more.',
  'kasl.member.signup.error.extensionLimit':
    'You cannot extend any more. Please finish signing up by {time}.',
  'kasl.member.signup.deadlineExpired':
    'The time to finish signing up has passed. Please verify your email again. Your nickname and optional choices are kept; you need to enter your password again.',
  'kasl.member.signup.draftKept':
    'We filled in the nickname and optional choices you entered before. Please enter your password again.',
  'kasl.member.signup.restartEmail': 'Verify email again',
  'kasl.member.signup.done': 'You have signed up. You can sign in now.',
  'kasl.member.signup.doneNext': 'You have signed up. Sign in to go back to the page you were on.',
  'kasl.member.signup.doneApproval':
    'We received your sign-up. We will email you once an administrator approves it.',
  'kasl.member.signup.verificationExpired':
    'The time to finish signing up after verifying your email has passed. Please verify it again.',
  'kasl.member.reset.requestLead':
    'Enter the email you signed up with and we will send a link to reset your password.',
  'kasl.member.reset.requestSubmit': 'Send reset email',
  'kasl.member.reset.sent':
    'If the address is registered, we sent a reset link. It works once, for 30 minutes.',
  'kasl.member.reset.confirmLead':
    'Choose a new password. Changing it logs you out on every device. This link works once, for 30 minutes after it was sent.',
  'kasl.member.reset.linkUntil': 'This link works until {time}.',
  'kasl.member.reset.confirmSubmit': 'Change password',
  'kasl.member.reset.done': 'Your password is changed. Sign in with the new one.',
  'kasl.member.reset.again': 'Request a new reset email',
  'kasl.member.reset.unlinkNotice.passkeys':
    'Resetting your password from the email link removes every passkey on this account. To use them again, sign in and register them in My account.',
  'kasl.member.reset.unlinkNotice':
    'Resetting your password from the email link unlinks every social account and removes every passkey on this account. To use them again, sign in and link or register them in My account.',
  'kasl.member.invite.lead': 'The invitation is valid until {until}.',
  'kasl.member.invite.leaveConfirm':
    'You have not finished signing up. If you leave this page, what you entered is erased, and you will need to open the link in your invitation email again. Leave?',
  'kasl.member.invite.email': 'Invited email: {email}',
  'kasl.member.invite.submit': 'Sign up',
  'kasl.member.invite.done': 'You are signed up. You can sign in now.',
  'kasl.member.me.lead': 'Account of {nickname}.',
  'kasl.member.me.leaveConfirm':
    'You have entries that are not saved or not finished. If you leave this page, what you entered is erased. Leave?',
  'kasl.member.me.loginNeeded': 'Sign in to see your account.',
  'kasl.member.me.selfCheckLimit':
    'The current password was wrong several times, so you were signed out on this device. Please sign in again.',
  'kasl.member.me.saved': 'Saved.',
  'kasl.member.me.conflict.body':
    'What you entered was not saved and is still in the fields. Reloading the latest version replaces what is in the fields, so copy anything you need first.',
  'kasl.member.me.conflict.reload': 'Reload the latest version',
  'kasl.member.me.conflict.reloaded': 'The latest version is loaded. Check it and edit again.',
  'kasl.member.me.conflict.reloadFailed':
    'The latest version could not be loaded. Copy anything you need, then refresh the page.',
  'kasl.member.me.policy.changed': 'The privacy policy has changed. Please review it.',
  'kasl.member.me.policy.acknowledge': 'I have reviewed the new policy',
  'kasl.member.me.policy.acknowledged': 'Your review of the policy is recorded.',
  'kasl.member.me.profile.title': 'Profile',
  'kasl.member.me.profile.joined': 'Joined',
  'kasl.member.me.profile.lastLogin': 'Last sign-in',
  'kasl.member.me.profile.never': 'Never',
  'kasl.member.me.terms.title': 'Terms of Use',
  'kasl.member.me.terms.agreed': 'You agreed to version {version} on {date}.',
  'kasl.member.me.terms.previous': 'Terms you agreed to before the changed terms: {versions}',
  'kasl.member.me.terms.record': 'version {version} ({date})',
  'kasl.member.me.terms.minorCancel':
    'If you are a minor and agreed again without the consent of your parent or legal guardian, you or they can cancel that agreement. You then return to the version you agreed to before. To cancel, contact us at the address given in the terms of use.',
  'kasl.member.me.terms.minorCancel.many':
    'Cancelling an earlier agreement also cancels the ones made after it.',
  'kasl.member.me.terms.view': 'See the current Terms of Use',
  'kasl.member.me.terms.upcomingAdverse':
    'New Terms of Use (version {version}) take effect on {date}. They include changes unfavorable to members, so we will ask you to agree again once they take effect.',
  'kasl.member.me.terms.upcomingLink': 'See the upcoming terms',
  'kasl.member.terms.reagree.title': 'The terms of use have changed',
  'kasl.member.terms.reagree.body':
    'New terms of use (version {version}) took effect on {date}. They include a change that may be unfavorable to members, so we ask for your agreement again.',
  'kasl.member.terms.reagree.viewNew': 'Read the new terms of use (version {version})',
  'kasl.member.terms.reagree.viewAgreed': 'Read the terms you agreed to before (version {version})',
  'kasl.member.terms.reagree.minor':
    'If you are a minor, please read the terms and agree together with your parent or legal guardian. An agreement made without their consent can be cancelled by you or by them. To cancel, contact us at the address given in the terms of use.',
  'kasl.member.terms.reagree.agree': 'I agree to the new terms of use',
  'kasl.member.terms.reagree.done': 'You agreed to the terms of use (version {version}).',
  'kasl.member.terms.reagree.changed':
    'The terms of use have changed again. Please review version {version} and agree again.',
  'kasl.member.terms.reagree.decline':
    'If you do not agree, you cannot use member features. You can still view and edit your account, view and delete your posts and comments, exercise your rights over your personal information, and delete your account. Your account is not deleted because you do not agree, and you can agree and use the site again at any time. To delete your account, use the "Delete account" tab on this page.',
  'kasl.member.me.profile.save': 'Save nickname',
  'kasl.member.me.consents.title': 'Consents',
  'kasl.member.me.consents.none': 'There are no optional consents.',
  'kasl.member.me.consents.agreed': 'agreed on {date}',
  'kasl.member.me.consents.notAgreed': 'not agreed',
  'kasl.member.me.consents.agree': 'Agree to {label}',
  'kasl.member.me.consents.withdraw': 'Withdraw consent to {label}',
  'kasl.member.me.consents.saved': 'You agreed to {label}.',
  'kasl.member.me.consents.withdrawn': 'You withdrew your consent to {label}.',
  'kasl.member.me.consents.help':
    'Withdrawing a sensitive-information consent deletes that information right away.',
  'kasl.member.confirm.cancel': 'Cancel',
  'kasl.member.me.consents.withdrawConfirm.title': 'Withdraw consent to {label}?',
  'kasl.member.me.consents.withdrawConfirm.body':
    'The sensitive information you entered under this consent will be deleted right away and cannot be restored. If you consent again, you will need to enter it again.',
  'kasl.member.me.extension.title': 'More about you',
  'kasl.member.me.extension.needConsent':
    'Sensitive fields appear after you agree in Consents above.',
  'kasl.member.me.section.failed':
    'This part could not be shown. If it still does not appear after you refresh the page, let the site operator know.',
  'kasl.member.me.extension.unreadable':
    'We could not load your saved information, so you cannot view or change it now. Nothing was deleted. If this continues, contact the site.',
  'kasl.member.me.extension.save': 'Save',
  'kasl.member.me.email.title': 'Change email',
  'kasl.member.me.email.help':
    'Current email: {email}. It changes only after you enter the 6-digit code sent to the new address on this page.',
  'kasl.member.me.email.open': 'Change to a new email address',
  'kasl.member.me.email.submit': 'Get verification code',
  'kasl.member.me.email.resendHelp':
    'To get a new code, enter your current password again. Once a new code is sent, the earlier code can no longer be used.',
  'kasl.member.me.email.codeStep': 'Enter the code for the new email',
  'kasl.member.me.email.registeredNotice':
    'If the address is already registered, an email saying the address is already registered is sent instead of a verification code.',
  'kasl.member.me.email.confirm': 'Change email',
  'kasl.member.me.email.changed':
    'Your email is changed. You were signed out on every device; sign in again with the new email.',
  'kasl.member.me.email.same': 'This is the email you already use. Enter a new email address.',
  'kasl.member.me.email.checkStep': 'Enter the code sent to your current email',
  'kasl.member.me.email.checkSubmit': 'Confirm and send a code to the new email',
  'kasl.member.me.email.cancelled': 'Email change cancelled. Your email is unchanged.',
  'kasl.member.me.password.title': 'Change password',
  'kasl.member.me.password.open': 'Change to a new password',
  'kasl.member.me.password.submit': 'Change password',
  'kasl.member.me.password.done': 'Your password is changed. Other devices were signed out.',
  'kasl.member.me.inquiries.title': 'My inquiries',
  'kasl.member.me.inquiries.empty':
    'You have not sent an inquiry while signed in. For inquiries sent without signing in, use the link in the notification email.',
  'kasl.member.me.inquiries.answered': 'Answered',
  'kasl.member.me.inquiries.waiting': 'Waiting for an answer',
  'kasl.member.me.inquiries.show': 'Show the {form} inquiry and answer',
  'kasl.member.me.inquiries.hide': 'Hide the {form} inquiry and answer',
  'kasl.member.me.tab.profile': 'Profile and consents',
  'kasl.member.me.tab.records': 'Inquiries and records',
  'kasl.member.me.tab.security': 'Sign-in and security',
  'kasl.member.me.tab.withdraw': 'Delete account',
  'kasl.member.me.logout.action': 'Sign out',
  'kasl.member.me.withdraw.title': 'Delete account',
  'kasl.member.me.withdraw.help':
    'Deleting your account erases your information right away. This cannot be undone. Inquiries you sent while signed in are only unlinked from your account; they are kept until the form’s retention period ends and then destroyed.',
  'kasl.member.me.withdraw.content.legend': 'Posts and comments you wrote',
  'kasl.member.me.withdraw.content.keep': 'Keep it (your name is removed)',
  'kasl.member.me.withdraw.content.keepNotice':
    'Posts and comments you keep no longer show who wrote them, so if you later ask us to delete one, we cannot confirm that you wrote it. If there is anything you want removed, delete it before you leave or choose "Delete all of it". If you want a kept post or comment deleted after you leave, ask through the contact in the privacy policy. Staff will review it and tell you their decision.',
  'kasl.member.me.withdraw.content.delete': 'Delete all of it',
  'kasl.member.me.withdraw.content.deleteExcept': 'Delete all of it except what is listed below',
  'kasl.member.me.withdraw.kept.title':
    'The following stays whichever option you choose. Your author information is removed.',
  'kasl.member.me.withdraw.kept.item': '{name} ({count}): {text}',
  'kasl.member.me.withdraw.notices.failed':
    'We could not check whether anything stays after you leave. Check again, or delete your account a little later.',
  'kasl.member.me.withdraw.notices.retry': 'Check again what stays',
  'kasl.member.me.withdraw.submit': 'Delete my account',
  'kasl.member.me.withdraw.confirm.title': 'Delete your account?',
  'kasl.member.me.withdraw.confirm.body':
    'Your member information will be deleted right away and cannot be restored.',
  'kasl.member.me.withdraw.confirm.keep':
    'Your posts and comments will stay, without your author information.',
  'kasl.member.me.withdraw.confirm.delete': 'All your posts and comments will be deleted too.',
  'kasl.member.me.withdraw.confirm.deleteExcept':
    'All your posts and comments will be deleted too, except what is listed below.',
  'kasl.member.me.withdraw.confirm.code':
    'In the next step, your account is deleted when you enter the code sent to {email}.',
  'kasl.member.me.withdraw.checkStep': 'Enter the code to delete your account',
  'kasl.member.me.withdraw.done':
    'Your account is deleted. Information that the law requires us to keep is stored separately and destroyed without delay when that period ends.',
  'kasl.member.guardian.childNotice.who':
    '{site} (contact: {contact}). Children under 14 can join only after a parent or guardian consents first.',
  'kasl.member.guardian.childNotice.why':
    'Do the next step together with your parent or guardian. On this screen they check that they consent to you joining and to the processing of your personal information, and verify with their phone.',
  'kasl.member.guardian.childNotice.use':
    "Until your guardian consents, we do not take any of your information (email, nickname, password). We do not take your guardian's name or contact either.",
  'kasl.member.guardian.childNotice.guide':
    'Read how we use and protect your information, in plain words',
  'kasl.member.me.consents.reconsent':
    'The consent text has changed. We do not process this item until you agree again.',
  'kasl.member.login.nextChosen': 'After signing in you return to the page you were on.',
  'kasl.member.login.next':
    'You need to sign in to see that page. After signing in you return to it.',
  'kasl.member.passkey.login': 'Sign in with a passkey',
  'kasl.member.passkey.loginHelp.subject': 'Signing in on a PC with the passkey on your phone',
  'kasl.member.passkey.loginHelp.short':
    'You can also sign in on a PC with the passkey saved on your phone.',
  'kasl.member.passkey.loginHelp':
    'To sign in on a PC with a passkey stored on your phone, select [Sign in with a passkey], choose your phone, and scan the QR code on the screen with your phone camera. The PC and the phone connect over Bluetooth, so the PC needs Bluetooth. On a PC without Bluetooth, plug in a USB Bluetooth dongle, or register a security key as a passkey and use it.',
  'kasl.member.login.otherFailed':
    'Sign-in failed. Check that this passkey or account is registered or linked; otherwise sign in with your email and password.',
  'kasl.member.passkey.title': 'Passkeys',
  'kasl.member.passkey.lead':
    'With a passkey you can sign in without your password. You can register up to 5; deleting one does not affect password sign-in.',
  'kasl.member.passkey.bluetooth':
    'To sign in on a PC with a passkey stored on your phone, that PC needs Bluetooth (when you choose your phone on the sign-in screen and scan the QR code with it, the PC and the phone connect over Bluetooth). On a PC without Bluetooth, plug in a USB Bluetooth dongle, or register a security key (a small sign-in device, such as a YubiKey, that you plug into USB or tap on a phone) as a passkey and use it.',
  'kasl.member.passkey.none': 'No passkeys registered.',
  'kasl.member.passkey.item': '{name} (registered {date})',
  'kasl.member.passkey.delete': 'Delete {name}',
  'kasl.member.passkey.deleted': 'Deleted the passkey {name}.',
  'kasl.member.passkey.deleteConfirm.title': 'Delete the passkey {name}?',
  'kasl.member.passkey.deleteConfirm.body':
    'A deleted passkey cannot be restored. To sign in with a passkey on this device again, register a new one.',
  'kasl.member.passkey.name': 'Passkey name',
  'kasl.member.passkey.name.help':
    'A name to recognize the device. The operating system and browser of this device are filled in. You can change it to a name that is easy to recognize (for example, Home laptop).',
  'kasl.member.passkey.name.required':
    'Enter a passkey name. It helps you tell which device a passkey belongs to in the list later.',
  'kasl.member.passkey.name.fallback': 'My device',
  'kasl.member.passkey.open': 'Add a passkey',
  'kasl.member.passkey.register': 'Register a passkey',
  'kasl.member.passkey.registered': 'Passkey registered. You can sign in with it from now on.',
  'kasl.member.passkey.checkStep': 'Enter the emailed code before registering a passkey',
  'kasl.member.passkey.checkSubmit': 'Confirm and continue',
  'kasl.member.passkey.readyStep': 'Confirmed. Now register the passkey',
  'kasl.member.passkey.readyLead':
    'Choose [Register a passkey] to open the passkey window of your browser. It is registered as "{name}".',
  'kasl.member.passkey.cancelled': 'No passkey was registered.',
  'kasl.member.passkey.unsupported':
    'This browser cannot register passkeys. Use a browser that supports passkeys, over a secure connection (https).',
  'kasl.member.twoStep.login.title': 'One more check',
  'kasl.member.twoStep.login.lead.password':
    'Two-step sign-in is on for this account. Your password is correct. Confirm once more below to finish signing in.',
  'kasl.member.twoStep.login.lead.social':
    'Two-step sign-in is on for this account. Your social account is confirmed. Confirm once more below to finish signing in.',
  'kasl.member.twoStep.login.passkey': 'Confirm with a passkey',
  'kasl.member.twoStep.login.emailCode': 'Email me a code',
  'kasl.member.twoStep.login.emailCodeHelp':
    'If you choose email, we send a 6-digit code to the email address of this account.',
  'kasl.member.twoStep.login.sending': 'Sending a code to the email address of this account.',
  'kasl.member.twoStep.login.codeHeading': 'Enter the emailed code',
  'kasl.member.twoStep.login.codeNote':
    'If the email still does not arrive after you get a new code, contact the site operator.',
  'kasl.member.twoStep.login.submit': 'Confirm and sign in',
  'kasl.member.twoStep.login.restart': 'Start sign-in again',
  'kasl.member.twoStep.login.passkeyFailed':
    'We could not confirm with the passkey. Check that it is a passkey registered to this account and try again, or use an emailed code.',
  'kasl.member.twoStep.login.mailLimit':
    'Too many emails were sent to the address of this account, so we could not send a code. Try again in an hour. If the daily limit is also reached, you can receive a code the next day.',
  'kasl.member.twoStep.title': 'Two-step sign-in',
  'kasl.member.twoStep.state.off': 'Status: off',
  'kasl.member.twoStep.state.on': 'Status: on (since {date})',
  'kasl.member.twoStep.lead':
    'When two-step sign-in is on, signing in with your password or a social account also asks for a registered passkey or a code sent to your email ({email}). If someone else learns your password, they cannot sign in with the password alone.',
  'kasl.member.twoStep.lead.passwordOnly':
    'When two-step sign-in is on, signing in with your password also asks for a registered passkey or a code sent to your email ({email}). If someone else learns your password, they cannot sign in with the password alone.',
  'kasl.member.twoStep.noExtra':
    'Signing in with a passkey asks for nothing more: a passkey already checks both the device and its unlock (fingerprint, face or PIN). A device where you chose to stay signed in is not asked again during that period.',
  'kasl.member.twoStep.limit':
    'There is a case two-step sign-in does not stop. Anyone who can use the {email} mailbox can receive both the password reset email and the codes. Please also look after the password and security settings of your email account.',
  'kasl.member.twoStep.onEffect':
    'Turning it on signs you out on every other device and ends staying signed in on all devices, including this one.',
  'kasl.member.twoStep.passkeys':
    'Passkeys registered now: {count}. They can still sign in without the second step after two-step sign-in is on. If there is a passkey you did not register, delete it from the passkey list below before you turn it on.',
  'kasl.member.twoStep.lostMail':
    'Change your email before you lose access to this one. If you cannot receive this email and have no registered passkey, you cannot sign in, and even on a signed-in device you cannot change your email or turn two-step sign-in off. In that case contact the site operator, who turns two-step sign-in off after confirming it is you.',
  'kasl.member.secondCheck.email': 'change your email',
  'kasl.member.secondCheck.passkey': 'register a passkey',
  'kasl.member.secondCheck.withdraw': 'delete your account',
  'kasl.member.secondCheck.why':
    'Two-step sign-in is on, so to {subject} you enter your current password and then confirm once more with a code sent to your current email ({email}) or a passkey you already registered.',
  'kasl.member.secondCheck.lost':
    'If you cannot receive your current email and have no registered passkey, contact the site operator. After the operator confirms it is you and turns two-step sign-in off, your current password is enough to continue.',
  'kasl.member.secondCheck.passwordHelp':
    'Enter your current password to confirm it is you, then confirm with a registered passkey or a code sent to {email}.',
  'kasl.member.twoStep.turnOn': 'Turn on two-step sign-in',
  'kasl.member.twoStep.turnOff': 'Turn off two-step sign-in',
  'kasl.member.twoStep.passwordHelp':
    'Enter your current password to confirm it is you. We then send a code to {email}.',
  'kasl.member.twoStep.sendCode': 'Send the code',
  'kasl.member.twoStep.codeHeading.on': 'Enter the code to turn two-step sign-in on',
  'kasl.member.twoStep.codeHeading.off': 'Enter the code to turn two-step sign-in off',
  'kasl.member.twoStep.cancel': 'Cancel',
  'kasl.member.twoStep.cancelled': 'Your two-step sign-in setting was not changed.',
  'kasl.member.twoStep.done.on': 'Two-step sign-in is on. All other devices were signed out.',
  'kasl.member.twoStep.done.off': 'Two-step sign-in is off. Your password alone now signs you in.',
  'kasl.member.usageNotice.title': 'Notice of use and provision of personal information',
  'kasl.member.usageNotice.lead':
    'This site emails you at least once a year how your personal information was used and provided to others, as the law requires. You can turn the notice off below and turn it back on at any time. The privacy policy and the records on this page show the same information.',
  'kasl.member.usageNotice.receiving': 'You are receiving the notice.',
  'kasl.member.usageNotice.refused': 'You turned the notice off at {at}.',
  'kasl.member.usageNotice.refuse': 'Turn the notice off',
  'kasl.member.usageNotice.accept': 'Turn the notice back on',
  'kasl.member.usageNotice.refusedDone': 'We will no longer send you the notice.',
  'kasl.member.usageNotice.accepted': 'You will receive the notice again.',
  'kasl.member.usageNoticeLink.lead':
    'Choose whether this email address receives the notice of use and provision of personal information. Nothing changes until you press the button below.',
  'kasl.member.usageNoticeLink.receiving': 'This email address receives the notice.',
  'kasl.member.usageNoticeLink.refused': 'This email address does not receive the notice.',
  'kasl.member.usageNoticeLink.refuse': 'Stop the notice',
  'kasl.member.usageNoticeLink.accept': 'Receive the notice again',
  'kasl.member.usageNoticeLink.alternative':
    'You can also change this under "Notice of use and provision of personal information" in My account after signing in.',
  'kasl.member.usageNoticeLink.me': 'Go to My account',
  'kasl.member.usageNoticeLink.unusable':
    'This link cannot be used. It may have expired or been cut off. Sign in and choose in My account instead.',
  'kasl.member.usageNoticeLink.notTarget':
    'This site does not send the notice of use and provision of personal information now.',
  'kasl.member.accessInfo.title':
    'Records of providing my personal data to others or using it further',
  'kasl.member.accessInfo.lead':
    'Records of this site providing your personal data to others, such as investigative agencies, or using it beyond the purposes of collection, as the law allows. You have the right by law to see these records. For more detail, use the request page below or the methods in the privacy policy.',
  'kasl.member.accessInfo.requestLink':
    'Request access, correction, deletion or suspension of your personal data',
  'kasl.member.accessInfo.none': 'There are no provision records to show.',
  'kasl.member.accessInfo.item':
    '{on}: {items} provided to {recipient} (purpose: {purpose}; {basis})',
  'kasl.member.accessInfo.thirdParty': 'Provision to third parties',
  'kasl.member.accessInfo.additionalUses': 'Uses beyond the purposes first stated',
  'kasl.member.accessInfo.additionalUses.lead':
    'Records of this site using your personal data, as the law allows, for purposes beyond those it was first collected for.',
  'kasl.member.accessInfo.additionalUses.none': 'There are no additional uses to show.',
  'kasl.member.accessInfo.additionalUse':
    '{on}: {items} used by {recipient} for {purpose} ({basis})',
  'kasl.member.accessInfo.dateUnknown': 'date not recorded',
  'kasl.member.accessInfo.basis.WARRANT': 'under a warrant',
  'kasl.member.accessInfo.basis.A18_2.1': 'with your separate consent',
  'kasl.member.accessInfo.basis.A18_2.2': 'under a special provision of another Act',
  'kasl.member.accessInfo.basis.A18_2.3': 'for an urgent interest of life, body or property',
  'kasl.member.accessInfo.basis.A18_2.5':
    'for official duties (deliberated by the Personal Information Protection Commission)',
  'kasl.member.accessInfo.basis.A18_2.6': 'to perform a treaty or international agreement',
  'kasl.member.accessInfo.basis.A18_2.7': 'for criminal investigation and prosecution',
  'kasl.member.accessInfo.basis.A18_2.8': 'for court proceedings',
  'kasl.member.accessInfo.basis.A18_2.9': 'to execute a sentence or protective measure',
  'kasl.member.accessInfo.basis.A18_2.10': 'for public health and public safety',
  'kasl.member.accessInfo.basis.A18_2': 'as a use beyond the original purpose permitted by law',
  'kasl.member.accessInfo.basis.A17_1_1': 'with your consent',
  'kasl.member.accessInfo.basis.A17_1_2': 'as permitted by law within the purpose of collection',
  'kasl.member.accessInfo.basis.A17_4':
    'within a scope reasonably related to the purpose of collection',
  'kasl.member.accessInfo.continuous': 'Ongoing provision',
  'kasl.member.accessInfo.continuous.lead':
    'Where your information goes to the same recipient on an ongoing basis, we show the period instead of each date.',
  'kasl.member.accessInfo.continuous.item':
    '{period}: {items} to {recipient} for {purpose} ({basis})',
  'kasl.member.accessInfo.continuous.since': 'since {from}',
  'kasl.member.accessInfo.continuous.between': '{from} to {to}',
  'kasl.member.accessInfo.consent.now': 'consented on {from}',
  'kasl.member.accessInfo.consent.between': 'consented on {from}, withdrawn on {to}',
  'kasl.member.provision.recipient': 'Recipient',
  'kasl.member.provision.recipientWithContact': '{recipient} (contact: {contact})',
  'kasl.member.provision.purpose': 'Purpose of the recipient',
  'kasl.member.provision.items': 'Items provided',
  'kasl.member.provision.retention': 'Retention by the recipient',
  'kasl.member.provision.refusal': 'Your right to refuse and any disadvantage',
  'kasl.member.provision.none': 'Not set',
  'kasl.member.devices.title': 'Devices that keep you signed in',
  'kasl.member.devices.lead':
    'Devices where you signed in with "Keep me signed in". If you do not recognise one, end it and change your password. An ended device has to sign in again.',
  'kasl.member.devices.none': 'No device keeps you signed in.',
  'kasl.member.devices.unknown': 'Unknown device',
  'kasl.member.devices.item': '{name} (turned on {created}, last used {used})',
  'kasl.member.devices.current': '- this device',
  'kasl.member.devices.end': 'End {name}',
  'kasl.member.devices.ended': 'Ended "Keep me signed in" on {name}.',
  'kasl.member.devices.endAll': 'End all',
  'kasl.member.devices.endedAll': 'Ended "Keep me signed in" on all devices.',
  'kasl.member.social.loginWith': 'Sign in with {provider}',
  'kasl.member.social.title': 'Linked social accounts',
  'kasl.member.social.open': 'Link another account',
  'kasl.member.social.lead':
    'Link a social account to sign in with it. Accounts are never linked automatically, even with the same email.',
  'kasl.member.social.linked': '{provider}: linked {date}',
  'kasl.member.social.notLinked': '{provider}: not linked',
  'kasl.member.social.link': 'Link {provider}',
  'kasl.member.social.unlink': 'Unlink {provider}',
  'kasl.member.social.unlinked': 'Unlinked {provider}.',
  'kasl.member.social.unlinkConfirm.title': 'Unlink {provider}?',
  'kasl.member.social.unlinkConfirm.body':
    'You will no longer be able to sign in with your {provider} account. To use it again, enter your current password and link it again.',
  'kasl.member.social.passwordHelp':
    'To link a social account, enter your current password again to confirm it is you. You get an email when an account is linked or unlinked.',
  'kasl.member.socialCallback.linked':
    'Social account linked. You can sign in with it from now on.',
  'kasl.member.socialCallback.notLinked':
    'No member is linked to this social account. Sign in with your email and password, then link the social account in My account.',
  'kasl.member.socialCallback.alreadyLinked':
    'This social account is already linked to another member. Try again with a different account.',
  'kasl.member.socialCallback.invalid':
    'Social sign-in could not be completed. The request expired or was already used. Try again from the sign-in page.',
  'kasl.member.identity.title': 'Identity verification',
  'kasl.member.identity.none': 'You have not verified your identity yet.',
  'kasl.member.identity.verified': 'Identity verified on {date}.',
  'kasl.member.identity.adult': 'Confirmed as an adult.',
  'kasl.member.identity.name': 'Name: {name}',
  'kasl.member.identity.verify': 'Verify identity with {provider}',
  'kasl.member.identity.again': 'Verify identity again with {provider}',
  'kasl.member.identity.done': 'Identity verification is complete.',
  'kasl.member.identity.cancelled':
    'You cancelled the identity verification. To try again, use the button below.',
  'kasl.member.identity.duplicate':
    'The same person has already verified with another account. Sign in with that account.',
  'kasl.member.identity.failed': 'The verification result could not be confirmed. Verify again.',
  'kasl.member.identity.expired':
    'The verification request expired (10 minutes) or was already used. Select the button to start again.',
  'kasl.member.body.loading': 'Loading the editor.',
  'kasl.member.body.notReady':
    'The editor has not loaded yet. Wait until it appears, write your content and save again.',
  'kasl.member.body.loadFailed': 'The editor could not be loaded.',
  'kasl.member.body.loadFailed.help':
    'Check your internet connection and select “Reload the editor”. If it keeps happening, copy what you entered in the other fields and refresh this page.',
  'kasl.member.body.reload': 'Reload the editor',
  'kasl.member.image.loading': 'Loading the image field.',
  'kasl.member.image.notReady':
    'The image field has not loaded yet. Wait until it appears and save again.',
  'kasl.member.image.loadFailed': 'The image field could not be loaded.',
  'kasl.member.image.loadFailed.help':
    'Check your internet connection and select “Reload the image field”.',
  'kasl.member.image.reload': 'Reload the image field',
  'kasl.member.image.unavailable': 'Images cannot be uploaded to this site right now.',
  'kasl.member.image.required': 'Choose an image and upload it.',
  'kasl.member.image.busy': 'The image is still uploading. Save again when the upload finishes.',
  'kasl.member.document.loading': 'Checking which documents you can upload.',
  'kasl.member.document.loadFailed': 'The allowed formats and storage could not be checked.',
  'kasl.member.document.reload': 'Check again',
  'kasl.member.document.disabled': 'This site does not accept document uploads from members.',
  'kasl.member.document.choose': 'Choose a file: {label}',
  'kasl.member.document.help':
    'Upload one document at a time. Accepted formats: {formats}. Maximum size: {limit} each.',
  'kasl.member.document.remaining': 'Storage left: {remaining} of {quota}',
  'kasl.member.document.personalData':
    'Make sure the document contains no personal data such as resident registration numbers, bank account numbers or contact details. The contents of uploaded documents are not checked automatically.',
  'kasl.member.document.metadata':
    'File properties may contain the author or company name, and anyone who downloads the file can see them. Check for tracked changes and comments as well.',
  'kasl.member.document.accessible':
    'Write the key points of the document in the post as well, so that people who cannot open it can still read them. A scanned PDF stores text as images, which screen readers cannot read.',
  'kasl.member.document.uploading': 'Uploading and scanning {name}.',
  'kasl.member.document.uploaded': '{name} was uploaded.',
  'kasl.member.document.cancel': 'Cancel upload',
  'kasl.member.document.cancelled': 'The upload was cancelled.',
  'kasl.member.document.list': '{label}: attached files',
  'kasl.member.document.remove': 'Remove {name}',
  'kasl.member.document.removed': '{name} was removed from the list. Save to apply the change.',
  'kasl.member.document.full':
    'You can attach up to {max} documents. Remove one from the list to attach another.',
  'kasl.member.document.error.empty': '{name} is empty. Choose another file.',
  'kasl.member.document.error.unsupported':
    '{name} is not an accepted format, or its contents do not match its extension. Choose one of these: {formats}.',
  'kasl.member.document.error.tooLarge': '{name} is too large. Choose a file of {limit} or less.',
  'kasl.member.document.error.blocked':
    '{name} was blocked by the security scan and was not uploaded.',
  'kasl.member.document.error.scanUnavailable':
    'The security scan is unavailable, so {name} was not uploaded. Please try again shortly.',
  'kasl.member.document.error.unscannable':
    '{name} is password-protected or too complex to scan. Remove the password and upload it again.',
  'kasl.member.document.error.macro':
    '{name} contains macros and was not uploaded. Remove the macros, save the file and upload it again.',
  'kasl.member.document.error.quota':
    '{name} was not uploaded because it exceeds the total storage limit. Delete files from posts you no longer need and try again.',
  'kasl.member.document.caution':
    'This file was attached by a member. It was scanned when uploaded, but its safety is not guaranteed. Download it only if you trust the author, and do not enter personal data or passwords if the file asks for them.',
  'kasl.member.error.under14Unavailable':
    'This site does not accept sign-ups from children under 14.',
  'kasl.member.error.under14Invite':
    'Children under 14 cannot sign up through an invitation. Please contact the site administrator.',
  'kasl.member.guardian.law':
    "Processing a child's personal information requires a legal guardian's consent (Personal Information Protection Act, Article 22-2).",
  'kasl.member.guardian.method':
    'We confirm you are the guardian with phone identity verification. The verified person must be an adult.',
  'kasl.member.guardian.keep':
    "We do not take the guardian's name or contact. We keep only the consent time, the statement version and a scrambled identifier from the verification until the child leaves the site.",
  'kasl.member.guardian.consent': 'Consent with {provider} phone verification',
  'kasl.member.guardian.unavailable':
    'This site does not offer phone verification right now, so it cannot take guardian consent. Please contact the site.',
  'kasl.member.guardian.expired': 'The verification timed out. Select the consent button again.',
  'kasl.member.guardian.failed': 'The verification result could not be confirmed. Try again.',
  'kasl.member.signup.step.age': 'Age check',
  'kasl.member.signup.step.guardian': 'Parent or guardian consent',
  'kasl.member.signup.next': 'Next',
  'kasl.member.signup.backToAge': 'Back to the age check',
  'kasl.member.signup.guardianExpired':
    'Guardian consent is missing or more than 30 minutes old. Start again from guardian consent.',
  'kasl.member.guardian.childNotice.later':
    'We keep a record that your guardian consented (the time and a scrambled value from the verification) until you leave the site.',
  'kasl.member.login.inactive.GUARDIAN_REQUIRED':
    'Your account is on hold because you were found to be under 14. It can be used again once your parent or guardian consents.',
  'kasl.member.login.guardianRequired.how':
    'If your guardian consents below by {until}, you can use the account again. Without consent by then, the account, its posts and its information are deleted. Meanwhile, your posts are hidden from others and show again once your guardian consents.',
  'kasl.member.login.guardianRequired.unavailable':
    'This site does not accept members under 14, so it cannot take guardian consent. The account, its posts and its information will be deleted on {until}. If you are 14 or older, contact the site administrator.',
  'kasl.member.login.guardianRequired.done': 'Your guardian consented. Sign in again.',
  'kasl.member.guardian.forGuardian': 'This step is for the parent or legal guardian to complete.',
  'kasl.member.guardian.subject.signup':
    'If you consent, the child then enters an email, nickname and password to join. Member information is processed under the privacy policy.',
  'kasl.member.guardian.subject.restore':
    "This account is on hold because the member was found to be under 14. If you consent, the child's member information is processed again under the privacy policy and the account can be used again.",
  'kasl.member.guardian.subject.consent':
    'The child wants to agree to the optional item "{label}". Until the child turns 14, a guardian must consent together.',
  'kasl.member.guardian.statement': 'I consent as the legal guardian of this child',
  'kasl.member.guardian.statement.contract':
    'As the legal guardian of this child, I consent to the child joining and using the site as a member under the Terms of Use',
  'kasl.member.guardian.statement.privacy':
    'As the legal guardian of this child, I consent to the processing of the child’s personal information',
  'kasl.member.guardian.terms': 'Read the Terms of Use',
  'kasl.member.guardian.statementRequired': 'The guardian must check the statement.',
  'kasl.member.me.child.mark': 'Joined as a child: a parent or guardian consented on {date}.',
  'kasl.member.me.child.help':
    'When you turn 14, press the button below to tell the site. From then on you agree to optional items and exercise your privacy rights yourself. Consent your guardian gave before stays valid.',
  'kasl.member.me.child.turned14': 'I have turned 14',
  'kasl.member.me.child.confirm.title': 'Have you turned 14?',
  'kasl.member.me.child.confirm':
    'This cannot be undone, and the time is recorded. From then on you agree to optional items yourself. Consent your guardian gave before stays valid.',
  'kasl.member.me.child.confirmYes': 'Yes, I have turned 14',
  'kasl.member.me.child.done': 'Recorded that you have turned 14. You now give consent yourself.',
  'kasl.member.me.child.turnedAt': 'You told us you turned 14 on {date}.',
  'kasl.member.me.consents.withGuardian':
    'Until you turn 14, your parent or guardian consents with you to optional items by phone verification.',
  'kasl.member.me.consents.guardianTitle': 'Agree to "{label}" with your guardian',
  'kasl.member.me.consents.guardianCancel': 'Stop guardian consent',
  'kasl.member.login.guardianRequired.howMailed':
    'If your guardian consents below by the deadline in our email, you can use the account again. Without consent by then, the account, its posts and its information are deleted. Meanwhile, your posts are hidden from others and show again once your guardian consents.',
  'kasl.member.login.guardianRequired.unavailableMailed':
    'This site does not accept members under 14, so it cannot take guardian consent. The account, its posts and its information will be deleted on the date in our email. If you are 14 or older, contact the site administrator.',
  'kasl.member.signup.sensitiveMembership.legend':
    'Separate consent to processing sensitive information',
  'kasl.member.signup.sensitiveMembership.notice':
    'Being a member of this site may by itself reveal sensitive information such as health, beliefs or political views. The member list is not public, but your nickname appears on public posts and comments. To stay private, use a nickname that is not your real or recognizable name, and do not post publicly.',
  'kasl.member.error.sensitiveMembershipConsent':
    'Separate consent to processing sensitive information is required to sign up.',
  'kasl.member.me.consents.sensitiveMembership':
    'This consent is required to stay a member. To withdraw it, leave the site.',
};
