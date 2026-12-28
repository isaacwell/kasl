import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koAccount } from './ko.account.ts';

/** 내 계정의 기기 추가·복구 코드·이메일·로그인 기록, 복구, 이메일 확인 화면 문구(영어). */
export const enAccount: Dictionary<typeof koAccount> = {
  'kasl.setup.guide.invite':
    'You have been invited to an administrator account. Register the passkey you will use to sign in to it.',
  'kasl.setup.guide.reset':
    'You are setting this account up again. The passkeys and recovery codes registered before no longer work. Registering a new passkey gives you new recovery codes.',
  'kasl.setup.guide.device':
    'Register one more passkey on this device. The link works once, for 10 minutes after it was created.',
  'kasl.setup.guide.recovery':
    'Your recovery code was confirmed. Register a new passkey, then sign in again with it.',
  'kasl.setup.first.title': 'First-time setup',
  'kasl.setup.guide.first':
    'Create the first administrator account to manage this site. This account is a super administrator who can change every menu and setting.',
  'kasl.setup.done.firstBody':
    'First-time setup is complete. You can now sign in with the passkey you registered.',
  'kasl.setup.invalid.deviceBody':
    'The link has expired or was already used. Create a new link from My account on a device where you are signed in.',
  'kasl.setup.done.deviceBody':
    'You can now sign in with the passkey on this device. On the device that created the link, the new passkey appears in the passkey list in My account.',
  'kasl.setup.codes.usage':
    'Each code works once. Enter one with your sign-in name under "Sign in with a recovery code" on the sign-in screen.',

  'kasl.account.device.action': 'Add another device',
  'kasl.account.device.linkTitle': 'Open this address on the new device',
  'kasl.account.device.step1':
    'Scan this QR code with your phone camera to open the registration screen in the phone browser. If you cannot scan it, open the address below on the device you are adding.',
  'kasl.account.device.step2':
    'On the screen that opens, enter a passkey name and register the passkey.',
  'kasl.account.device.step3':
    'When registration is finished, press Close on this screen. The new device appears in the passkey list.',
  'kasl.account.device.bluetooth':
    "You do not need Bluetooth to register now. But to sign in on a PC with this phone's passkey, that PC needs Bluetooth (when you scan the QR code on the sign-in screen with your phone, the PC and the phone connect over Bluetooth). On a PC without Bluetooth, plug in a USB Bluetooth dongle, or register a security key (a small sign-in device, such as a YubiKey, that you plug into USB or tap on a phone) as a passkey and use it.",
  'kasl.account.device.qrLabel':
    'QR code of the address for adding a device. The same address is shown as text next to it.',
  'kasl.account.device.linkLabel': 'Address for adding a device',
  'kasl.account.device.until': 'This address works once, until {time}.',
  'kasl.account.device.expiring': 'The address for adding a device expires in 1 minute.',
  'kasl.account.device.expired':
    'The address for adding a device has expired. Press Create a new address to make another.',
  'kasl.account.device.close': 'Close',
  'kasl.account.device.again': 'Create a new address',

  'kasl.account.codes.low':
    'You have 3 or fewer recovery codes left. Regenerate them to get 10 new codes.',
  'kasl.account.codes.regenerate': 'Regenerate recovery codes',
  'kasl.account.codes.regenerateBody':
    'This issues 10 new recovery codes. All codes you received before, including unused ones, stop working. The new codes are shown only once.',
  'kasl.account.codes.newTitle': 'New recovery codes',
  'kasl.account.codes.newBody':
    'Recovery codes were regenerated. The previous codes no longer work.',
  'kasl.account.codes.newDone': 'I have stored them. Back to My account',

  'kasl.account.emailChange.action': 'Change email',
  'kasl.account.emailChange.dialogBody':
    'A verification email is sent to the new address. The address changes only after you follow the link in it, and the previous address is then told about it.',
  'kasl.account.emailChange.newEmail': 'New email address',
  'kasl.account.emailChange.submit': 'Send verification email',
  'kasl.account.emailChange.format': 'Check the email address. Example: name@example.org',
  'kasl.account.emailChange.pending':
    'Waiting for {email} to be verified. Follow the link in the email sent to that address to change your address.',
  'kasl.account.emailChange.resend': 'Resend verification email',
  'kasl.account.emailChange.resendHint': 'Sending again cancels the link in the earlier email.',
  'kasl.account.emailChange.sent':
    'A verification email was sent to {email}. Follow the link in it.',

  'kasl.account.history.action': 'Show sign-in history',
  'kasl.account.history.reauth':
    'You need to verify your identity to see the sign-in history. Press Try again.',
  'kasl.account.history.caption': 'My sign-in history',
  'kasl.account.history.summary': 'Most recent first. {total} records in total.',
  'kasl.account.history.at': 'Date and time',
  'kasl.account.history.result': 'Result',
  'kasl.account.history.success': 'Succeeded',
  'kasl.account.history.failure': 'Failed',
  'kasl.account.history.ip': 'IP address',
  'kasl.account.history.none': 'None',
  'kasl.account.history.reason': 'Reason for failure',
  'kasl.account.history.empty': 'There is no sign-in history.',
  'kasl.account.history.reason.unknownKey': 'Passkey not registered',
  'kasl.account.history.reason.signature': 'Passkey signature did not match',
  'kasl.account.history.reason.userVerification':
    'The device did not verify the user (fingerprint, face or PIN)',
  'kasl.account.history.reason.signCount': 'Passkey use count did not match (possible copy)',
  'kasl.account.history.reason.origin': 'Attempt from an address that is not allowed',
  'kasl.account.history.reason.challenge': 'Request timed out or was sent again',
  'kasl.account.history.reason.suspended': 'Suspended passkey',
  'kasl.account.history.reason.locked': 'Locked account',
  'kasl.account.history.reason.disabled': 'Suspended account',
  'kasl.account.history.reason.expired': 'Account past its period of use',
  'kasl.account.history.reason.malformed': 'Malformed request',
  'kasl.account.history.reason.otherAccount': 'Passkey that does not belong to this account',
  'kasl.account.history.reason.pending': 'Account that has not finished setup',
  'kasl.account.history.reason.other': 'Other reason',

  'kasl.recovery.guide':
    'Use this only when you have lost all your passkeys. If you still have even one, sign in with it: recovery makes every remaining passkey invalid. Enter your sign-in name and a recovery code, and a confirmation link is sent to your registered email.',
  'kasl.recovery.username.required': 'Enter your sign-in name.',
  'kasl.recovery.code.label': 'Recovery code',
  'kasl.recovery.code.help':
    '12 characters in the form XXXX-XXXX-XXXX. Hyphens, spaces and letter case do not matter. You can paste it.',
  'kasl.recovery.code.required': 'Enter a recovery code.',
  'kasl.recovery.code.format':
    'A recovery code has 12 characters (XXXX-XXXX-XXXX). Check that none are missing.',
  'kasl.recovery.request.action': 'Get confirmation email',
  'kasl.recovery.request.pending': 'Checking.',
  'kasl.recovery.mailUnavailable':
    'Recovery email cannot be sent right now. Ask another super administrator or the operator for a reset link.',
  'kasl.recovery.noCode.title': 'If you have no recovery code',
  'kasl.recovery.noCode.body':
    'Ask another super administrator for a reset link. If there is only one super administrator, ask the operator.',
  'kasl.recovery.sent.title': 'Check your email',
  'kasl.recovery.sent.body':
    'If the sign-in name and recovery code are correct, a confirmation link valid for 10 minutes was sent to the registered email.',
  'kasl.recovery.sent.sameBrowser':
    'Open the link on the device where you will register the new passkey. Registration continues in the browser that opens the link.',
  'kasl.recovery.sent.noMail':
    'If no email arrives after a few minutes, check the sign-in name and recovery code and request again. After several wrong attempts you cannot request for 30 minutes.',
  'kasl.recovery.sent.again': 'Enter again',
  'kasl.recovery.confirm.body':
    'You opened a recovery confirmation link. If you continue, the recovery code you entered is used up and you must register a new passkey within 15 minutes. If you need more time, press [Extend time] to add 15 minutes, up to 10 times.',
  'kasl.recovery.confirm.device':
    'You register the new passkey in this browser and can store it on this PC, a phone or a security key (a small sign-in device, such as a YubiKey, that you plug into USB or tap on a phone). To register in your phone browser, open the link from the email on your phone.',
  'kasl.recovery.confirm.revoke':
    'Registering the new passkey makes every existing passkey on this account invalid and signs out all signed-in devices.',
  'kasl.recovery.confirm.action': 'Continue recovery',
  'kasl.recovery.invalid.body':
    'The link has expired or was already used. Start again from entering a recovery code.',
  'kasl.recovery.expired.title': 'Recovery time is over',
  'kasl.recovery.expired.body':
    'Recovery ended because no passkey was registered in time. The recovery code you used cannot be used again. Start again with another recovery code.',
  'kasl.recovery.register.title': 'Register a new passkey',
  'kasl.recovery.register.until':
    'Register by {time} (about {minutes} min left). After that you have to start again from the beginning.',
  'kasl.recovery.extend.action': 'Extend time',
  'kasl.recovery.extend.help': {
    one: 'If you need more time, press [Extend time] to continue for 15 minutes from now ({count} extension left).',
    other:
      'If you need more time, press [Extend time] to continue for 15 minutes from now ({count} extensions left).',
  },
  'kasl.recovery.extend.none':
    'The time cannot be extended any more. If you cannot register a passkey in time, start again with a recovery code.',
  'kasl.recovery.extend.done': 'Time extended. You can register until {time}.',
  'kasl.recovery.extend.notice':
    'You have {minutes} minutes left to register a passkey. You can extend it with [Extend time].',
  'kasl.recovery.extend.noticeNone':
    'You have {minutes} minutes left to register a passkey. It cannot be extended any more.',
  'kasl.recovery.extend.warningTitle': 'Recovery time is almost up',
  'kasl.recovery.extend.warningBody': {
    one: 'Register a passkey by {time}. Press [Extend time] to continue for 15 minutes from now ({count} extension left).',
    other:
      'Register a passkey by {time}. Press [Extend time] to continue for 15 minutes from now ({count} extensions left).',
  },
  'kasl.recovery.extend.warningBodyNone':
    'Register a passkey by {time}. It cannot be extended any more, so please register now.',
  'kasl.recovery.extend.close': 'Close',
  'kasl.recovery.extend.limit':
    'The recovery time cannot be extended any more. Please register a passkey before it ends.',
  'kasl.recovery.done.title': 'New passkey registered',
  'kasl.recovery.done.body':
    'You are not signed in yet. Sign in with the new passkey on the sign-in screen.',
  'kasl.recovery.done.revoked':
    'All your previous passkeys are now invalid, and so are your previous recovery codes. Keep the new recovery codes below somewhere safe.',

  'kasl.verifyEmail.title': 'Verify email',
  'kasl.verifyEmail.invalid':
    'The link has expired or was already used. Resend the verification email from My account.',
  'kasl.verifyEmail.done.title': 'Email address verified',
  'kasl.verifyEmail.done.body': 'Security notifications will now be sent to this address.',
};
