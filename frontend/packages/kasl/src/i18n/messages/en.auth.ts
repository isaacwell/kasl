import type { Dictionary } from '../dictionary.ts';
import type { koAuth } from './ko.auth.ts';

/** 관리자 인증 화면 문구(영어). */
export const enAuth: Dictionary<typeof koAuth> = {
  'kasl.passkey.error.unsupported':
    'This browser cannot use passkeys. Please reopen this page in a recent version of Chrome, Edge, Safari or Firefox.',
  'kasl.passkey.error.cancelled':
    'The passkey was not registered. You may have cancelled, or the time may have run out. Press the button again to retry.',
  'kasl.passkey.error.cancelledOrUnregistered':
    'Could not sign in with a passkey. You may have cancelled, or the passkey or security key you chose may not have an account for this site. Try again with a passkey you registered.',
  'kasl.passkey.error.timeout': 'Passkey verification timed out. Press the button again.',
  'kasl.passkey.error.alreadyRegistered':
    'This device already has a passkey for this account. Register a different device or security key.',
  'kasl.passkey.error.notAllowedHere':
    'Passkeys cannot be used at this address. Check that you opened the administrator address you were given.',
  'kasl.passkey.error.unknown':
    'The passkey could not be verified. Please try again. If it keeps failing, try a passkey on another device.',
  'kasl.passkey.stale.title': 'This passkey is not registered for this page',
  'kasl.passkey.stale.otherOnAdmin':
    'If you chose a member passkey, choose your administrator passkey in the picker and try again.',
  'kasl.passkey.stale.otherOnMember':
    'If you chose an administrator passkey, choose your member passkey in the picker and try again.',
  'kasl.passkey.stale.removed':
    'If the passkey was deleted from the site, it may still be stored on your device and keep appearing in the picker. Choose another passkey and try again, and remove passkeys you no longer use from your device.',
  'kasl.passkey.stale.howTo': 'Show how to remove it',
  'kasl.passkey.stale.where':
    'If you do not know where the passkey is saved, look at the storage location shown in the picker when you sign in. Each location removes passkeys in a different place.',
  'kasl.passkey.stale.place.apple':
    'Apple Passwords (iPhone, iPad, Mac): in the Passwords app, find {host}, then choose Edit → Delete. On macOS 14 or earlier, look in System Settings → Passwords. Passkeys made in Chrome on a Mac signed in to iCloud are saved here too.',
  'kasl.passkey.stale.place.google':
    'Google Password Manager (Chrome, Android): Chrome menu → Passwords and autofill → Google Password Manager, find {host} and delete the passkey. In Chrome on Android: menu → Settings → Autofill and passwords → Google Password Manager.',
  'kasl.passkey.stale.place.windows':
    'Windows Hello (Windows PC): Settings → Accounts → Passkeys, find {host}, then choose the menu next to it → Delete passkey. Passkeys that Chrome on Windows saved to this PC are here too.',
  'kasl.passkey.stale.place.manager':
    'Password manager apps and extensions (1Password, Bitwarden and others): find the {host} item in that app and delete the passkey.',
  'kasl.passkey.stale.place.securityKey':
    'Security key: remove it in the maker’s management app, or in Chrome menu → Settings → Privacy and security → Security → Manage security keys → Sign-in data, find {host} and delete it.',
  'kasl.passkey.stale.firefox':
    'Firefox does not save passkeys in the Firefox Password Manager. A passkey made in Firefox is on your device (operating system), a security key or a password manager extension.',
  'kasl.passkey.stale.versions': 'Menu names may differ by version.',
};
