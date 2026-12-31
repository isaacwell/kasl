import type { Dictionary } from '../dictionary.ts';
import { enAuth } from './en.auth.ts';
import { enForms } from './en.forms.ts';
import { enParts } from './en.parts.ts';
import { enSite } from './en.site.ts';
import { enTerms } from './en.terms.ts';
import type { ko } from './ko.ts';

/** 코어 화면 문구(영어). 기준 사전과 키가 다르면 타입 오류가 난다. */
export const en: Dictionary<typeof ko> = {
  'kasl.title.format': '{page} - {site}',

  'kasl.route.loading': 'Loading',
  'kasl.route.error': 'Error',
  'kasl.route.notFound': 'Page not found',
  'kasl.route.failed.title': 'This page could not be displayed',
  'kasl.route.failed.body':
    'Try reloading the page. If it keeps happening, tell the site operator when and on which page it happened.',
  'kasl.route.failed.reload': 'Reload',
  'kasl.route.failed.home': 'Go to the home page',
  'kasl.route.failed.dashboard': 'Go to the dashboard',
  'kasl.route.titlePage': '{title} - Page {page}',
  'kasl.route.titleSearch': 'Search results for "{query}" - {title}',
  'kasl.route.titleSearchPage': 'Search results for "{query}" - Page {page} - {title}',

  'kasl.locale.onlyIn': 'This page is only available in {languages}',

  'kasl.link.reopen':
    'This page opens from the link in your email. If you refreshed it or opened a copied address, the link information is gone. Please open the link in your email again. A link that has not expired and has not been used can be opened again.',

  // System maintenance notice
  'kasl.maintenanceNotice.label': 'System maintenance notice',
  'kasl.maintenanceNotice.upcoming': 'Scheduled system maintenance:',
  'kasl.maintenanceNotice.period.before': 'The site will be unavailable from ',
  'kasl.maintenanceNotice.period.middle': ' to ',
  'kasl.maintenanceNotice.period.after': '.',
  'kasl.maintenanceNotice.ongoing': 'System maintenance in progress:',
  'kasl.maintenanceNotice.until.before': 'Maintenance is expected to end at ',
  'kasl.maintenanceNotice.until.after': '. The site may be unavailable until then.',
  'kasl.maintenanceNotice.reason': 'Details:',

  // Web accessibility certification mark
  'kasl.accessibilityMark.alt':
    'Web accessibility quality certification mark (certified by {certifier}, valid until {expiresOn})',
  'kasl.accessibilityMark.certifier': 'Certified by',
  'kasl.accessibilityMark.period': 'Valid',
  'kasl.accessibilityMark.periodValue': '{from} to {to}',
  'kasl.accessibilityMark.scope': 'Scope',

  'kasl.businessInfo.label': 'Business information',
  'kasl.businessInfo.tradeName': 'Trade name',
  'kasl.businessInfo.representative': 'Representative',
  'kasl.businessInfo.address': 'Address',
  'kasl.businessInfo.complaintAddress': 'Address for complaints',
  'kasl.businessInfo.phone': 'Phone',
  'kasl.businessInfo.email': 'Email',
  'kasl.businessInfo.registrationNumber': 'Business registration number',
  'kasl.businessInfo.check': 'Check the business',
  'kasl.businessInfo.mailOrder': 'Mail-order business report',
  'kasl.businessInfo.mailOrder.exempt': 'Exempt from reporting',
  'kasl.businessInfo.hostingProvider': 'Hosting service provider',
  'kasl.businessInfo.safety': 'Purchase safety service',
  'kasl.businessInfo.safety.body':
    'You can choose to use the purchase safety service when you pay by a method other than credit card, such as a bank transfer.',
  'kasl.businessInfo.safety.provider': 'Provider',
  'kasl.businessInfo.safety.registration': 'Electronic finance registration number',
  'kasl.businessInfo.safety.check': 'Check the service',
  'kasl.businessInfo.safety.fss':
    'You can check on the Financial Supervisory Service website whether the provider is registered.',

  'kasl.theme.label': 'Display mode',
  'kasl.theme.light': 'Light',
  'kasl.theme.dark': 'Dark',
  'kasl.theme.system': 'System',
  'kasl.theme.changed': 'Display mode changed to {theme}.',

  'kasl.a11y.skipToMain': 'Skip to main content',
  'kasl.a11y.newWindow': 'opens in a new window',
  'kasl.a11y.required': 'required',
  'kasl.a11y.optional': 'optional',
  'kasl.switch.on': 'On',
  'kasl.switch.off': 'Off',

  'kasl.leave.title': 'You have unfinished work',
  'kasl.leave.stay': 'Keep editing',
  'kasl.leave.leave': 'Leave',
  'kasl.dialog.close': 'Close',
  'kasl.dialog.cancel': 'Cancel',
  'kasl.pagination.label': 'Pagination',
  'kasl.pagination.previous': 'Previous page',
  'kasl.pagination.next': 'Next page',
  'kasl.pagination.page': 'Page {page}',
  'kasl.pagination.current': 'Current page, page {page}',
  'kasl.carousel.roledescription': 'carousel',
  'kasl.carousel.slide': 'slide',
  'kasl.carousel.stop': 'Stop automatic slide show',
  'kasl.carousel.start': 'Start automatic slide show',
  'kasl.carousel.previous': 'Previous',
  'kasl.carousel.next': 'Next',
  'kasl.carousel.position': '{current} / {total}',
  'kasl.tone.info': 'Information',
  'kasl.tone.success': 'Done',
  'kasl.tone.warning': 'Caution',
  'kasl.tone.error': 'Error',
  'kasl.notice.dismiss': 'Dismiss notice',
  'kasl.breadcrumb.label': 'Breadcrumb',
  'kasl.date.invalid': 'Enter the year, month and day of a date that exists.',
  'kasl.date.range': 'You can enter a date from {min} to {max}.',
  'kasl.date.range.min': 'You can enter {min} or a later date.',
  'kasl.date.range.max': 'You can enter {max} or an earlier date.',
  'kasl.date.outOfRange': 'Enter a date from {min} to {max}.',
  'kasl.date.outOfRange.min': 'Enter {min} or a later date.',
  'kasl.date.outOfRange.max': 'Enter {max} or an earlier date.',
  'kasl.number.range': 'You can enter a number from {min} to {max}.',
  'kasl.number.range.min': 'You can enter {min} or more.',
  'kasl.number.range.max': 'You can enter {max} or less.',
  'kasl.number.outOfRange': 'Enter a number from {min} to {max}.',
  'kasl.number.outOfRange.min': 'Enter {min} or more.',
  'kasl.number.outOfRange.max': 'Enter {max} or less.',
  'kasl.number.only': 'You can enter digits only.',
  'kasl.number.only.negative': 'You can enter only digits and a leading minus sign (-).',
  'kasl.number.only.decimal': 'You can enter only digits and a decimal point (.).',
  'kasl.number.only.negativeDecimal':
    'You can enter only digits, a decimal point (.), and a leading minus sign (-).',
  'kasl.number.invalid': 'Enter a number without a decimal point (.) or minus sign (-).',
  'kasl.number.invalid.negative':
    'Enter a number without a decimal point (.). A minus sign (-) can only come first.',
  'kasl.number.invalid.decimal':
    'Enter a number without a minus sign (-). Only one decimal point (.) is allowed.',
  'kasl.number.invalid.negativeDecimal':
    'Only one decimal point (.) and one leading minus sign (-) are allowed.',
  'kasl.number.maxDigits': 'You can enter up to {max} digits.',
  'kasl.spinbutton.increase': 'Increase {label}',
  'kasl.spinbutton.decrease': 'Decrease {label}',
  'kasl.feed.more': 'Load more',
  'kasl.popupZone.showAll': 'Show all: {title}',
  'kasl.image.longDescription': 'Read the image as text',
  'kasl.image.asText': 'As text',
  'kasl.image.textTitle': 'Image content',
  'kasl.gallery.open': 'Enlarge {name}',
  'kasl.gallery.photo': 'photo {index}',
  'kasl.gallery.dialogTitle': 'Enlarged photo',
  'kasl.gallery.previous': 'Previous photo',
  'kasl.gallery.next': 'Next photo',
  'kasl.media.pause': 'Pause video',
  'kasl.media.play': 'Play video',
  'kasl.form.errorSummary': {
    one: 'There is {count} error in the form. Focus moved to the field with the error.',
    other: 'There are {count} errors in the form. Focus moved to the first field with an error.',
  },
  'kasl.form.count.value': '{length}/{max}',
  'kasl.form.count.limit': 'You can enter up to {max} characters.',
  'kasl.form.count.near': 'Characters remaining: {remaining}.',
  'kasl.form.count.over': 'This is {over} over the {max}-character limit. Please remove {over}.',
  'kasl.form.count.within': 'Now within the {max}-character limit.',
  'kasl.form.moreHelp': 'Help for {label}',
  'kasl.form.basis': 'Legal basis',
  'kasl.form.basis.of': 'Legal basis for {subject}',
  'kasl.form.basis.law': '{law}, {article}',
  'kasl.form.basis.source': 'Read the {law} at the National Law Information Center',
  'kasl.combobox.showOptions': 'Show options',
  'kasl.combobox.results': { one: '{count} matching option', other: '{count} matching options' },
  'kasl.combobox.noResults': 'No matching options',

  'kasl.session.notice': 'You will be signed out in {minutes} minutes due to inactivity.',
  'kasl.session.warningTitle': 'You will be signed out soon',
  'kasl.session.extended': 'Your sign-in time has been extended.',
  'kasl.session.extendFailed':
    'Could not extend your sign-in time. Check your internet connection and try again.',
  'kasl.session.countdown': 'Automatic sign-out in {minutes} min',
  'kasl.session.countdownExtend': 'Extend',
  'kasl.session.expiredTitle': 'You have been signed out',
  'kasl.session.login': 'Go to sign in',

  'kasl.state.loading': 'Loading',
  'kasl.state.errorTitle': 'Could not load the content',
  'kasl.state.errorBody': 'Try again in a moment. If it keeps happening, tell the site operator.',
  'kasl.state.retry': 'Try again',
  'kasl.state.backToList': 'Back to the list',
  'kasl.state.notFoundTitle': 'Not found',
  'kasl.state.notFoundBody':
    'It may have been deleted or moved to the trash. Look for it again in the list.',
  'kasl.state.forbiddenTitle': 'You do not have permission',
  'kasl.state.forbiddenBody':
    'You do not have permission to see this. If you need it, ask a super administrator for the permission.',
  'kasl.state.networkBody': 'Check your internet connection and try again.',
  'kasl.state.errorBodyTrace':
    'Try again in a moment. If it keeps happening, tell the site operator this number: {traceId}',

  'kasl.code.label': 'Verification code (6 digits)',
  'kasl.code.help':
    'Type or paste the 6 digits from the email. The code works only in this browser.',
  'kasl.code.sent':
    'We sent a verification code to {email}. If it does not arrive, check your spam folder or request a new code.',
  'kasl.code.timeLeft': 'The code works until {time} (about {minutes} min left).',
  'kasl.code.expiredTime':
    'The verification code has expired. Press [Get a new code] to receive a new one.',
  'kasl.code.submit': 'Confirm',
  'kasl.code.resend': 'Get a new code',
  'kasl.code.resent': 'We sent a new code to {email}. The earlier code no longer works.',
  'kasl.code.changeEmail': 'Use a different email',
  'kasl.code.extend': 'Extend time',
  'kasl.code.extendHelp': {
    one: 'If you need more time, press [Extend time] to keep using the same code for 10 minutes from now ({count} extension left).',
    other:
      'If you need more time, press [Extend time] to keep using the same code for 10 minutes from now ({count} extensions left).',
  },
  'kasl.code.extendNone':
    'This code cannot be extended any more. If you need more time, press [Get a new code] to receive a new one.',
  'kasl.code.extended': 'Time extended. The code works until {time}.',
  'kasl.code.notice':
    'You have {minutes} minutes left to enter the verification code. You can extend it with [Extend time].',
  'kasl.code.noticeNoExtend':
    'You have {minutes} minutes left to enter the verification code. It cannot be extended any more, so press [Get a new code] if you need more time.',
  'kasl.code.warningTitle': 'Time to enter the code is almost up',
  'kasl.code.warningBody': {
    one: 'The code works until {time}. Press [Extend time] to keep using the same code for 10 minutes from now ({count} extension left).',
    other:
      'The code works until {time}. Press [Extend time] to keep using the same code for 10 minutes from now ({count} extensions left).',
  },
  'kasl.code.warningBodyNoExtend':
    'The code works until {time}. It cannot be extended any more, so press [Get a new code] if you need more time.',
  'kasl.code.close': 'Close',
  'kasl.code.error.digits':
    'The verification code is 6 digits. Please check the code in the email.',
  'kasl.code.error.wrong':
    'The verification code is not correct. Please check the code in the email.',
  'kasl.code.error.extensionLimit':
    'This verification code cannot be extended any more. Press [Get a new code] to receive a new one.',
  'kasl.code.error.expired':
    'There is no usable verification code. Press [Get a new code] to receive a new one.',

  'kasl.aiAssist.public.WRITING': 'AI-assisted: this post was written with help from AI.',
  'kasl.aiAssist.public.TRANSLATION':
    'AI translation: this post was translated by AI. The meaning may differ from the original.',
  ...enAuth,
  ...enForms,
  ...enParts,
  ...enSite,
  ...enTerms,
};
