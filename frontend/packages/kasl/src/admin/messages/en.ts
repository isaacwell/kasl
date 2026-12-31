import type { Dictionary } from '../../i18n/dictionary.ts';
import { enAuthAdmin } from './en.auth.ts';
import { enAccount } from './en.account.ts';
import { enManage } from './en.manage.ts';
import { enUpload } from './en.upload.ts';
import { enEditorAll } from '../../editor/messages/en.ts';
import { enContent } from './en.content.ts';
import { enFormsAdmin } from './en.forms.ts';
import { enReview } from './en.review.ts';
import { enAuditChecks } from './en.audit-checks.ts';
import { enTermsAdmin } from './en.terms.ts';
import { enWorkHours } from './en.work-hours.ts';
import { enLaunch } from './en.launch.ts';
import { enTranslationAdmin } from './en.translation.ts';
import { enSiteAdmin } from './en.site.ts';
import { enSales } from './en.sales.ts';
import { enPolicyHelper } from './en.policy-helper.ts';
import { enPrivacyRequests } from './en.privacy-requests.ts';
import { enIncidentNotice } from './en.incident-notice.ts';
import { enMailCheck } from './en.mail-check.ts';
import { enIntrusionIncidents } from './en.intrusion-incidents.ts';
import { enPrivacyIncidents } from './en.privacy-incidents.ts';
import { enPrivacyProvisions } from './en.privacy-provisions.ts';
import { enExposure } from './en.exposure.ts';
import { enDataSubjects } from './en.data-subjects.ts';
import { enTargetPicker } from './en.target-picker.ts';
import type { koAdmin } from './ko.ts';

/** 관리자 화면만 쓰는 코어 문구(영어). 기준 사전과 키가 다르면 타입 오류가 난다. */
export const enAdmin: Dictionary<typeof koAdmin> = {
  'kasl.session.warningBody':
    'You will be signed out in {minutes} minutes due to inactivity. Select Keep working to stay signed in.',
  'kasl.session.continue': 'Keep working',
  'kasl.session.expiredBody': 'You were signed out due to inactivity. Please sign in again.',

  'kasl.admin.name': 'Admin',
  'kasl.admin.nav.label': 'Admin menu',
  'kasl.admin.nav.toggle': 'Menu',
  'kasl.admin.nav.site': 'Site features',
  'kasl.admin.nav.group.content': 'Content',
  'kasl.admin.nav.group.engagement': 'Inquiries and community',
  'kasl.admin.nav.group.privacy': 'Personal information',
  'kasl.admin.nav.group.security': 'Security and reviews',
  'kasl.admin.nav.group.settings': 'Settings',
  'kasl.admin.nav.more': 'More menu items',
  'kasl.admin.sidePanel.close': 'Close {title}',
  'kasl.admin.sidePanel.resize': 'Resize {title}',
  'kasl.admin.sidePanel.width': '{width} pixels wide',
  'kasl.admin.sidePanel.body': '{title} content',
  'kasl.admin.sidePanel.keys':
    'Press {keys} to move between this panel and the page, and Esc inside the panel to close it. The panel stays open when you move between menus.',
  'kasl.admin.sidePanel.keys.narrow':
    'Press {keys} or Esc to close it and return to the page. Its contents stay when closed.',
  'kasl.admin.contrast.label': 'Sharper (increase contrast)',
  'kasl.admin.contrast.help': 'Makes secondary text and borders darker.',
  'kasl.admin.contrast.help.more':
    'When off, your device contrast setting applies. Saved in this browser only.',
  'kasl.law.pipa': 'Personal Information Protection Act',
  'kasl.law.pipa.article': 'Personal Information Protection Act, {article}',
  'kasl.law.pipaDecree': 'Enforcement Decree of the Personal Information Protection Act',
  'kasl.law.networkAct':
    'Act on Promotion of Information and Communications Network Utilization and Information Protection',
  'kasl.law.networkActDecree':
    'Enforcement Decree of the Act on Promotion of Information and Communications Network Utilization and Information Protection',
  'kasl.law.copyrightAct': 'Copyright Act',
  'kasl.law.copyrightDecree': 'Enforcement Decree of the Copyright Act',
  'kasl.law.copyrightRule': 'Enforcement Rule of the Copyright Act',
  'kasl.law.digitalInclusionDecree': 'Enforcement Decree of the Digital Inclusion Act',
  'kasl.law.telecomBusinessDecree': 'Enforcement Decree of the Telecommunications Business Act',
  'kasl.law.telecomBusinessAct': 'Telecommunications Business Act',
  'kasl.law.ecommerceAct': 'Act on the Consumer Protection in Electronic Commerce',
  'kasl.law.digitalInclusionAct': 'Digital Inclusion Act',
  'kasl.law.electronicFinanceAct': 'Electronic Financial Transactions Act',
  'kasl.law.electionAct': 'Public Official Election Act',
  'kasl.law.civilAct': 'Civil Act',
  'kasl.law.criminalProcedureAct': 'Criminal Procedure Act',
  'kasl.law.youthSexProtectionAct':
    'Act on the Protection of Children and Youth against Sex Offenses',
  'kasl.law.sexualCrimesAct': 'Act on Special Cases Concerning the Punishment of Sexual Crimes',
  'kasl.law.broadcastCommissionDecree':
    'Enforcement Decree of the Act on the Establishment and Operation of the Korea Media and Communications Commission',
  'kasl.law.publicHolidays': 'Regulations on Holidays of Government Offices',
  'kasl.law.safetyStandard': 'Standards for Ensuring the Safety of Personal Information',
  'kasl.download.personalData.subject': 'Handling downloaded files',
  'kasl.download.personalData.care':
    'The downloaded file contains personal data. Keep it somewhere safe and delete it when you are done.',
  'kasl.download.personalData.care.basis.article': 'Article 12 (2)',
  'kasl.download.personalData.care.basis.summary':
    'A personal information controller must take the safeguards needed to manage printouts and copies of personal data safely, such as paper printouts containing personal data and external storage media to which personal data has been copied.',
  'kasl.law.privacyGuideline': 'Standard Guidelines for Personal Information Protection',
  'kasl.law.communicationsReviewRule': 'Rules on Review of Information and Communications',
  'kasl.law.illegalFilmStandard':
    'Standards for Technical and Administrative Measures to Prevent the Distribution of Illegally Filmed Material',
  'kasl.admin.contrast.on': 'Sharper view is on.',
  'kasl.admin.contrast.off': 'Sharper view is off.',
  'kasl.admin.dashboard.title': 'Dashboard',
  'kasl.admin.dashboard.description':
    'Your first screen, with things to handle and the state of the site. Select Handle now to go to the screen for that task. If you select Later, it shows again the next time you sign in.',
  'kasl.admin.allMenus.title': 'All menus',
  'kasl.admin.homepage': 'View website',
  'kasl.admin.allMenus.description':
    'Every screen you can use, grouped and fully expanded. Groups collapsed in the menu are shown here too.',
  'kasl.admin.menuHint.popupZone':
    'Shows notices in a fixed spot on visitor pages for the period you set.',
  'kasl.admin.menuHint.redirects':
    'Sends visitors who arrive at an old address to the new one. Most rules are added automatically when an address changes.',
  'kasl.admin.menuHint.privacyRequests':
    'Record requests from members or visitors to view, correct, or delete their own personal data made by phone, email, and so on. Used only when such a request arrives.',
  'kasl.admin.menuHint.exposure':
    'Searches posts and comments every night for values such as resident registration numbers that must not be public.',
  'kasl.admin.menuHint.forms':
    'Check what visitors sent through public forms such as inquiries, and record how each was handled.',
  'kasl.admin.menuHint.accounts':
    'Invite administrators and set the role and period of use for each account.',
  'kasl.admin.menuHint.roles':
    'Manage roles: bundles of what each menu lets a person view or change.',
  'kasl.admin.menuHint.audit':
    'Records of what administrators did and when they signed in. They cannot be changed or deleted.',
  'kasl.admin.menuHint.review':
    'Checks done at set times, such as access record and permission reviews. The dashboard tells you when one is due.',
  'kasl.admin.menuHint.access':
    'Limit where the admin screens can be reached from (IP addresses) or block troublesome connections. Used only when needed.',
  'kasl.admin.menuHint.privacyIncidents':
    'When you learn personal data was or may have been leaked, check the notice and report deadlines and keep records. Used only when an incident happens.',
  'kasl.admin.menuHint.intrusionIncidents':
    'When the site is attacked, for example hacked or defaced, check the report deadline, the notice to users and the relief report and keep records. Used only when an incident happens.',
  'kasl.admin.menuHint.privacyProvisions':
    'Record when personal data was given to another party, for example at an investigative agency request. The ledger lists those records by the items the law requires. Used only when data was given.',
  'kasl.admin.menuHint.usageNotices':
    'An organization that handles personal information of a very large number of people tells them every year how it was used and to whom it was provided. Most small organizations are not covered.',
  'kasl.admin.menuHint.policy':
    'Write and put into effect the privacy policy published for visitors. On sites that need the privacy notice for children, write it here too.',
  'kasl.admin.menuHint.internalPlanDocuments':
    'Write and put into effect the internal management plan, the internal rules administrators follow to keep personal data safe.',
  'kasl.admin.menuHint.retention':
    'Temporarily exclude data from automatic deletion when it must not be deleted, for example after a preservation request or in a dispute. Used only in such cases.',
  'kasl.admin.menuHint.settings':
    'Settings that apply to the whole site. Changes are kept in the audit log.',
  'kasl.admin.menuHint.maintenanceSchedule':
    'Announce planned server work that will pause the site. The notice appears in advance at the top of the public and admin screens. Used only when work is scheduled.',
  'kasl.admin.menuHint.legal':
    'View the answers about your organization, such as its type. Guidance and defaults follow these answers. View only.',
  'kasl.admin.menuHint.tradeRecords':
    'Find the trade records of withdrawn buyers and the completed trades of buyers without an account. Open them only at the request of the buyer or for a dispute.',
  'kasl.admin.menuHint.businessInfo':
    'Enter the seller information shown to visitors (representative, address, contacts, business registration number, mail-order business report).',
  'kasl.admin.menuHint.accessibilityMark':
    'Enter the mark and certificate details only if the site received web accessibility certification.',
  'kasl.admin.menuHint.systemInfo':
    'View the site version. Share these values when you ask the operator or a developer about a problem.',
  'kasl.admin.menuHint.trash':
    'Deleted posts stay here for the retention period. You can restore them from here.',
  'kasl.admin.menuHint.internalPlan':
    'Read the internal management plan in effect, which every administrator who handles personal data must follow. A super administrator writes it and puts it into effect.',

  'kasl.table.sort': 'Sort by {column}',
  'kasl.table.sortedAscending': 'Sorted by {column}, ascending.',
  'kasl.table.sortedDescending': 'Sorted by {column}, descending.',
  'kasl.table.ascending': 'ascending',
  'kasl.table.descending': 'descending',
  'kasl.table.selectColumn': 'Select',
  'kasl.table.scrollArea': 'horizontal scroll area',
  'kasl.table.selectAll': 'Select all rows on this page',
  'kasl.table.selectRow': 'Select {name}',
  'kasl.table.selectedCount': '{count} selected',
  'kasl.table.bulk.label': 'Handle selected items',
  'kasl.table.bulk.hint': 'Select the items to handle in the table.',
  'kasl.table.bulk.selected': '{count} selected',
  'kasl.table.bulk.jump': 'Go to the actions for the selected items',
  'kasl.filter.title': 'Search filters',
  'kasl.periodDownload.required': 'Enter the first and last day of the period to download.',
  'kasl.periodDownload.tooLong':
    'You can download up to one year at a time. Split the period so that one file does not hold too much personal information.',
  'kasl.periodDownload.done': 'Downloaded {name}.',
  'kasl.filter.apply': 'Apply',
  'kasl.table.actionsColumn': 'Manage',
  'kasl.table.rowActions': 'Manage {name}',
  'kasl.state.nameUnavailable': 'Item whose name could not be loaded ({key})',
  'kasl.state.nameNotFound': 'Item whose name could not be found ({key})',
  'kasl.table.empty': 'There is nothing to show.',
  'kasl.table.pageChanged': 'Moved to page {page}.',
  'kasl.table.pageSize': 'Items shown',
  'kasl.admin.breadcrumb': 'You are here',
  'kasl.admin.backTo': 'Back to {parent}',
  'kasl.table.range': '{total} in total · {from}–{to}',
  'kasl.table.pageSizeOption': '{size}',
  'kasl.table.pageSizeChanged': 'Showing {size} rows per page.',

  'kasl.status.draft': 'Draft',
  'kasl.status.scheduled': 'Scheduled',
  'kasl.status.published': 'Published',
  'kasl.status.hidden': 'Hidden',
  'kasl.status.trashed': 'Trash',
  'kasl.status.altRequested': 'Description requested',
  'kasl.status.quarantined': 'Quarantined',
  'kasl.status.locked': 'Locked',

  'kasl.notice.region': 'Notices',
  'kasl.failure.title': 'Could not complete the action',
  'kasl.action.status.dirty': 'You have unsaved changes.',
  'kasl.action.status.saved': 'Saved at {time}.',
  'kasl.action.status.done': 'Done at {time}.',
  'kasl.action.status.failed': 'Could not save.',
  'kasl.action.status.failedReason': 'Could not save: {reason}',
  'kasl.action.status.actionFailed': 'Could not complete the action.',
  'kasl.action.status.actionFailedReason': 'Could not complete the action: {reason}',

  'kasl.dialog.discard.body':
    'You have unsaved input. If you close this dialog, what you entered will be lost.',
  'kasl.dialog.discard.form': 'If you close this form, what you entered will be lost.',
  'kasl.dialog.discard.keep': 'Keep editing',
  'kasl.dialog.discard.confirm': 'Close without saving',
  'kasl.confirm.close': 'Close',
  'kasl.confirm.ok': 'OK',
  'kasl.personalData.notice':
    'This screen shows personal information. Open it only when your work requires it. Who viewed it and when is recorded in the audit log.',
  'kasl.reason.label': 'Reason',
  'kasl.reason.help':
    'Enter why you are doing this and what it is based on. It is kept in the audit log. Leave out ID numbers such as a resident registration number and personal data that is not needed.',
  'kasl.reason.help.recipient':
    'Enter why you are doing this and what it is based on. The reason is shown as written to the person this action concerns and is also kept in the records. Write it so that they can understand it, and leave out other people’s personal data and anything meant only for staff. Also leave out ID numbers such as a resident registration number.',
  'kasl.reason.help.internal':
    'Enter why you are doing this and what it is based on. The reason is kept only in internal records such as the audit log and is not shown to the person this action concerns. Leave out ID numbers such as a resident registration number and personal data that is not needed.',
  'kasl.reason.example.accountUpdate':
    'Example: the assignment was extended, so the period of use changes',
  'kasl.reason.example.accountRole':
    'Example: moved to another department and no longer manages members',
  'kasl.reason.example.accountSuspend': 'Example: left the organization',
  'kasl.reason.example.accountResume': 'Example: back from leave and doing the same work',
  'kasl.reason.example.accountKeep': 'Example: on leave and due back in (month)',
  'kasl.reason.example.linkResend': 'Example: the invitation link expired and was requested again',
  'kasl.reason.example.linkReset':
    'Example: confirmed by phone that the passkey is unusable because the phone was lost',
  'kasl.reason.example.linkRevoke':
    'Example: sent to someone else because the email address was wrong',
  'kasl.reason.example.sessions': 'Example: left a shared computer without signing out',
  'kasl.reason.example.roleSave':
    'Example: set permissions to share the work of answering inquiries',
  'kasl.reason.example.roleClean': 'Example: cleaned up permissions of menus no longer used',
  'kasl.reason.example.roleDelete': 'Example: the work ended and no one uses this role',
  'kasl.reason.example.superAdminOnly':
    'Example: it holds much personal data, so only the super administrator will see it',
  'kasl.reason.example.superAdminShared':
    'Example: more people are in charge, so other roles will get permission',
  'kasl.reason.example.ipBlock': 'Example: an address with repeated sign-in failures',
  'kasl.reason.example.ipAllow': 'Example: working from another office until (date)',
  'kasl.reason.example.ipRemove': 'Example: the business trip ended and it is no longer needed',
  'kasl.reason.example.domesticOn': 'Example: no one signs in from abroad',
  'kasl.reason.example.domesticOff': 'Example: someone must sign in during a business trip abroad',
  'kasl.reason.example.reviewDates': 'Example: moved the review dates away from a busy season',
  'kasl.reason.example.setting': 'Example: decided at a meeting of the department in charge',
  'kasl.reason.example.download': 'Example: submitted as material for a regular review',
  'kasl.reason.example.holdRelease': 'Example: the authority said the case is closed',
  'kasl.reason.example.holdExtend':
    'Example: the agency asked to keep the data longer because the investigation is not finished',
  'kasl.reason.example.snapshotOpen':
    'Example: checking whether it is what the authority requested',
  'kasl.reason.example.snapshotExport': 'Example: submitted under request no. ○○',
  'kasl.reason.example.purgeHeld':
    'Example: confirmed that the dispute is over and it need not be kept',
  'kasl.reason.required': 'Enter a reason. Describe in one sentence why you are doing this.',
  'kasl.reauth.title': 'Verify your identity',
  'kasl.reauth.body': 'Verify with your passkey to continue.',
  'kasl.reauth.bodyMinutes':
    'Verify with your passkey to continue. Once verified, you will not be asked again for {minutes} minutes.',
  'kasl.reauth.action': 'Verify with passkey',
  'kasl.reauth.pending': 'Waiting for passkey verification.',
  'kasl.reauth.failed':
    'Verification failed. Select Verify with passkey again. If it keeps failing, use a passkey on another device or a recovery code.',

  'kasl.localeTabs.label': 'Language to enter',
  'kasl.localeTabs.default': '{language} (default)',
  'kasl.localeTabs.invalid': 'Needs checking',
  'kasl.reorder.moveUp': 'Move {name} up',
  'kasl.reorder.moveDown': 'Move {name} down',
  'kasl.reorder.position': '{position} / {total}',
  'kasl.reorder.moved': '{name}: moved to position {position} of {total}.',
  'kasl.reorder.atTop': '{name}: already at the top.',
  'kasl.reorder.atBottom': '{name}: already at the bottom.',
  'kasl.reorder.help':
    'Use the Move up and Move down buttons to change the order. You can also drag with a mouse.',
  ...enAuthAdmin,
  ...enAccount,
  ...enManage,
  ...enUpload,
  ...enEditorAll,
  ...enContent,
  ...enFormsAdmin,
  ...enReview,
  ...enAuditChecks,
  ...enTermsAdmin,
  ...enWorkHours,
  ...enLaunch,
  ...enTranslationAdmin,
  ...enSiteAdmin,
  ...enSales,
  ...enPolicyHelper,
  ...enPrivacyRequests,
  ...enPrivacyIncidents,
  ...enIntrusionIncidents,
  ...enIncidentNotice,
  ...enMailCheck,
  ...enPrivacyProvisions,
  ...enExposure,
  ...enDataSubjects,
  ...enTargetPicker,
};
