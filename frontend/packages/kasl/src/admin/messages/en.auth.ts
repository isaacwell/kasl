import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koAuthAdmin } from './ko.auth.ts';

/** 관리자 인증 화면 문구(영어). */
export const enAuthAdmin: Dictionary<typeof koAuthAdmin> = {
  'kasl.error.rateLimited': 'Too many requests. Please try again shortly.',
  'kasl.error.rateLimitedFor': 'Too many requests. Please try again in {minutes} minutes.',
  'kasl.error.network': 'Could not reach the server. Check your connection and try again.',
  'kasl.error.server':
    'Something went wrong on the server. Please try again shortly. If it continues, contact the operator.',
  'kasl.error.serverTrace':
    'Something went wrong on the server. Please try again shortly. If it continues, give the operator this number: {traceId}',
  'kasl.error.unknown': 'The request could not be completed. Please try again shortly.',
  'kasl.passkey.name.label': 'Passkey name',
  'kasl.passkey.name.help':
    'A name to tell this passkey apart later in the passkey list. Example: My phone, Office security key',
  'kasl.passkey.about':
    'Administrators sign in with a passkey instead of a password. A passkey is a sign-in key stored on your phone or a security key (a small sign-in device, such as a YubiKey, that you plug into USB or tap on a phone). When you sign in, you confirm it is you with your fingerprint, face or screen lock PIN. There is no password to remember, and the key does not leak even if the site is hacked.',
  'kasl.passkey.preferPhone':
    'We recommend storing it on your phone. If you store it only on this PC, you cannot sign in when you replace the PC or it breaks.',
  'kasl.passkey.bluetooth':
    'On a PC without Bluetooth, plug in a USB Bluetooth dongle, or register a security key as a passkey and use it.',
  'kasl.passkey.name.required': 'Enter a passkey name.',
  'kasl.passkey.name.tooLong': 'A passkey name can be up to 50 characters.',

  'kasl.login.title': 'Administrator sign-in',
  'kasl.login.guide':
    'Sign in with a passkey stored on your phone or a security key (a small sign-in device, such as a YubiKey, that you plug into USB or tap on a phone). Press the button and your browser will ask which passkey to use.',
  'kasl.login.action': 'Sign in with a passkey',
  'kasl.login.failed':
    'Sign-in failed. Check that this is a registered passkey and try again. If the account is suspended or past its expiry date you cannot sign in; ask a super administrator. After several failures sign-in is blocked for a while.',
  'kasl.login.failed.locking':
    'Sign-in failed. Check that this is a registered passkey and try again. If the account is suspended or past its expiry date you cannot sign in; ask a super administrator. After {limit} failures in a row, sign-in is blocked for {minutes} minutes, and during that time even the right passkey does not work. Wait for that time to pass before using a recovery code.',
  'kasl.login.loggedOut': 'You have signed out.',
  'kasl.login.phone.title': 'To sign in with your phone or a security key',
  'kasl.login.phone.body':
    'Press [Sign in with a passkey] and choose your phone; a QR code appears on the screen. Scan it with your phone camera. The PC and the phone then connect over Bluetooth, so the PC needs Bluetooth.',
  'kasl.login.sharedPc.title': 'On a PC used by several people',
  'kasl.login.sharedPc.windowsHello':
    "Do not register a passkey in Windows Hello on a Windows account shared by several people, because anyone who knows that PC's PIN could sign in to this account.",
  'kasl.login.sharedPc.public':
    'Do not sign in as an administrator on PCs anyone can use, such as in internet cafes or libraries. You cannot know what has been installed, so a program may be watching your typing or screen, and if you forget to sign out, the next person can keep using the admin screens.',
  'kasl.login.lost.title': 'If you cannot use your passkey',
  'kasl.login.lost.body':
    'If you have lost all your devices, you can register a new passkey with a recovery code. Without a recovery code, ask another super administrator for a reset link.',
  'kasl.recovery.title': 'Sign in with a recovery code',

  'kasl.auth.logout': 'Sign out',
  'kasl.auth.relogin.action': 'Sign in again with a passkey',
  'kasl.auth.relogin.done': 'Signed in again. You can continue your work.',
  'kasl.auth.ended.idle':
    'You were signed out due to inactivity. The screen is hidden so that no one else can see it. Sign in again with a passkey to continue with everything you entered.',
  'kasl.auth.ended.max':
    'You were signed out because you had been signed in for a long time. The screen is hidden so that no one else can see it. Sign in again with a passkey to continue with everything you entered.',
  'kasl.auth.ended.server':
    'Your sign-in has ended. A super administrator may have suspended this account, signed it out or changed its role or permissions, or someone may have pressed "Sign out on other devices" on another device or paused or deleted the passkey used for this sign-in. The screen is hidden so that no one else can see it. Sign in again with a passkey to continue with everything you entered. If you cannot sign in again, ask a super administrator.',
  'kasl.auth.ended.otherTab':
    'You signed out in another window. The screen is hidden so that no one else can see it. Sign in again with a passkey to continue with everything you entered.',
  'kasl.auth.maxWarning.title': 'Your sign-in time is about to end',
  'kasl.auth.maxWarning.body':
    'You have been signed in for a long time and will be signed out in {minutes} minutes. Sign in again with a passkey now to continue on this screen.',
  'kasl.auth.maxWarning.later': 'Later',

  'kasl.admin.toDashboard': 'Go to dashboard',
  'kasl.admin.forbidden.title': 'You do not have access',
  'kasl.admin.forbidden.body':
    'You do not have permission to view this screen. If you need it, ask a super administrator.',
  'kasl.admin.notFound.body':
    'The address has changed or the screen does not exist. Find it again from the menu.',

  'kasl.setup.title': 'Register a passkey',
  'kasl.setup.checking': 'Checking the link',
  'kasl.setup.account': 'Account',
  'kasl.setup.account.displayName': 'Name',
  'kasl.setup.where':
    'When you press [Register passkey], your browser asks where to store it. If you choose your phone, a QR code appears on the screen; scan it with your phone camera to store the passkey on the phone. The PC and the phone then connect over Bluetooth, so the PC needs Bluetooth.',
  'kasl.setup.action': 'Register passkey',
  'kasl.setup.pending': 'Waiting for passkey registration.',
  'kasl.setup.invalid.title': 'This link cannot be used',
  'kasl.setup.invalid.body':
    'The link has expired or was already used. Ask the administrator who sent it for a new one.',
  'kasl.setup.failed.title': 'The link could not be checked',
  'kasl.setup.email.required': 'Enter an email address.',
  'kasl.setup.email.format': 'Check the email address. Example: name@example.org',
  'kasl.setup.email.help':
    'Security notices are sent here. After registering, notices start once you open the link in the confirmation email sent to this address.',
  'kasl.setup.email.help.more':
    'For example, when someone signs in from a new place (IP address), when a passkey is registered or deleted, or when a recovery code is used. Recovery with a recovery code also sends its confirmation link here.',
  'kasl.setup.done.title': 'Passkey registered',
  'kasl.setup.done.body': 'You can now sign in with the passkey you registered.',
  'kasl.setup.done.emailSent':
    'A confirmation email was sent to the address you entered. Security notices start, and your recovery codes become usable, once you open the link in it (recovery sends its confirmation link to this address). Please check your inbox now.',
  'kasl.setup.codes.title': 'Keep your recovery codes now',
  'kasl.setup.codes.body':
    'If you can no longer use any of your passkeys, for example because you lost your phone, these codes let you back in. They cannot be shown again after you leave this screen. Print them or write them on paper and keep them somewhere safe. Do not save them as a file on the PC you use to sign in to the admin screens: if the codes and your sign-in name leak together, someone else can register a new passkey.',
  'kasl.setup.codes.saved': 'I have kept the recovery codes',
  'kasl.setup.codes.savedRequired':
    'Keep the recovery codes, then check this box. You cannot see the codes again after you leave this screen.',
  'kasl.setup.codes.print': 'Print',
  'kasl.setup.codes.copy': 'Copy',
  'kasl.setup.codes.copied': 'Copied {count} recovery codes. Paste them somewhere safe.',
  'kasl.setup.codes.copyFailed':
    'Could not copy. Select the codes above and copy them yourself, write them down, or print them.',
  'kasl.setup.next.title': 'What to do next',
  'kasl.setup.next.second':
    'After signing in, register one more passkey in [My account] (for example a security key or another phone if you stored this one on your phone). If you lose one, you can still sign in with the other.',
  'kasl.setup.next.invite':
    'Invite the other administrators in [Accounts], and add one more super administrator. With only one super administrator, if that person loses all passkeys and recovery codes, nobody can send a reset link and you must ask the operator.',
  'kasl.setup.next.launch':
    'After you sign in, "Site launch preparation" on the dashboard guides you through what to finish before launch, in order.',

  'kasl.account.title': 'My account',
  'kasl.account.description': 'Manage your details and the passkeys you sign in with.',
  'kasl.account.reminders': 'Account notices',
  'kasl.account.reminder.singlePasskey':
    'You have only one passkey. If you lose the device you cannot sign in, so please add another.',
  'kasl.account.reminder.emailUnverified':
    'Your email address is not verified yet. Until it is, you cannot receive security alerts or use recovery codes. Open the link in the confirmation email.',
  'kasl.account.reminder.emailPending':
    'Waiting for {email} to be verified. Until then you cannot receive security notices or use recovery codes. Follow the link in the email sent to that address. If it did not arrive, select [Resend verification email] in My account.',
  'kasl.account.reminder.noEmail':
    'No email address is registered. You cannot receive security notices or use recovery codes.',
  'kasl.account.reauthCancelled':
    'The action was cancelled because you did not verify your identity.',
  'kasl.account.working': 'Working on it.',
  'kasl.account.tabs': 'My account sections',
  'kasl.account.tab.info': 'My details',
  'kasl.account.tab.login': 'Sign-in methods',
  'kasl.account.tab.history': 'Sign-in history',
  'kasl.account.info': 'My details',
  'kasl.account.displayName': 'Name',
  'kasl.account.username': 'Sign-in name',
  'kasl.account.email': 'Email',
  'kasl.account.emailNone': 'None',
  'kasl.account.emailVerified': 'Verified',
  'kasl.account.emailUnverified': 'Not verified',
  'kasl.account.emailPending': 'New address awaiting verification',
  'kasl.account.role': 'Role',
  'kasl.account.role.help':
    'You only see the menus your role can view. If a menu you need is missing, ask a super administrator for permission.',
  'kasl.account.passkeys': 'Passkeys',
  'kasl.account.passkeys.help':
    'You can register up to 10 passkeys. Changing passkeys asks you to verify your identity again.',
  'kasl.account.passkey.current': 'This device',
  'kasl.account.passkey.suspendedBadge': 'Suspended',
  'kasl.account.passkey.synced': 'Synced',
  'kasl.account.passkey.dates': 'Registered {created} · Last used {used}',
  'kasl.account.passkey.never': 'Never',
  'kasl.account.passkey.lastOne':
    'Without a passkey you cannot sign in, so your last passkey cannot be deleted or suspended. Add another passkey first.',
  'kasl.account.passkey.add': 'Add a passkey on this device',
  'kasl.account.passkey.addBody':
    'Creates one more passkey on this device or a connected security key. After you verify your identity, the browser asks for the passkey.',
  'kasl.account.passkey.rename': 'Rename',
  'kasl.account.passkey.renameOf': 'Rename {name}',
  'kasl.account.passkey.renameBody': 'Enter a new name for {name}.',
  'kasl.account.passkey.suspend': 'Suspend',
  'kasl.account.passkey.suspendOf': 'Suspend {name}',
  'kasl.account.passkey.suspendBody':
    '{name} can no longer be used to sign in. Other devices signed in with it are signed out. You can resume it later.',
  'kasl.account.passkey.suspendCurrentBody':
    '{name} is the passkey you signed in with. Suspending it signs you out now, and you must sign in with another passkey to resume it.',
  'kasl.account.passkey.resume': 'Resume',
  'kasl.account.passkey.resumeOf': 'Resume {name}',
  'kasl.account.passkey.delete': 'Delete passkey',
  'kasl.account.passkey.deleteShort': 'Delete',
  'kasl.account.passkey.deleteOf': 'Delete {name}',
  'kasl.account.passkey.deleteBody':
    'Deletes {name}. It can no longer be used to sign in, and other devices signed in with it are signed out. This cannot be undone.',
  'kasl.account.passkey.deleteCurrentBody':
    '{name} is the passkey you signed in with. Deleting it signs you out now and you must sign in with another passkey. This cannot be undone.',
  'kasl.account.passkey.added': 'Passkey added at {time}: {name}',
  'kasl.account.passkey.renamed': 'Passkey renamed at {time}: {name}',
  'kasl.account.passkey.suspended': 'Passkey suspended at {time}: {name}',
  'kasl.account.passkey.resumed': 'Passkey resumed at {time}: {name}',
  'kasl.account.passkey.deleted': 'Passkey deleted at {time}: {name}',
  'kasl.account.device.title': 'Add another device',
  'kasl.account.device.body':
    'Use this to create a passkey on another device such as a phone. It shows a link and QR code valid for 10 minutes.',
  'kasl.account.codes.title': 'Recovery codes',
  'kasl.account.codes.body':
    'Codes for registering a new passkey when you have lost all your passkeys.',
  'kasl.account.codes.remaining': 'Recovery codes left: {count}.',
  'kasl.account.emailChange.title': 'Change email',
  'kasl.account.emailChange.body':
    'A confirmation email is sent to the new address, and the address changes once it is verified.',
  'kasl.account.sessions.title': 'Sign-in sessions',
  'kasl.account.sessions.body':
    'Ends all of your sign-ins on other devices and browsers. This screen stays signed in.',
  'kasl.account.sessions.action': 'Sign out all other sessions',
  'kasl.account.sessions.confirm':
    'Signs you out on every device except this browser. Work in progress on those devices may not be saved.',
  'kasl.account.sessions.done': 'Signed out {count} other sessions.',
  'kasl.account.history.title': 'My sign-in history',
  'kasl.account.history.body':
    'Shows when sign-ins succeeded or failed and from which IP address. If you see a record you do not recognise, tell another administrator.',
};
