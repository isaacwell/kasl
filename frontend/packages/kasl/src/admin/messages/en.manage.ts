import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koManage } from './ko.manage.ts';

/** 계정 관리, 역할과 권한 화면 문구(영어). */
export const enManage: Dictionary<typeof koManage> = {
  'kasl.manage.reauthNeeded':
    'You need to verify your identity to see this screen. Press Try again and verify with your passkey.',
  'kasl.manage.conflict': 'This cannot be done in the current state.',
  'kasl.manage.conflict.reloaded': 'The latest content was loaded again. Check it and try again.',
  'kasl.manage.conflict.refresh': 'Reload the page, check the latest content, and try again.',

  'kasl.accounts.title': 'Accounts',
  'kasl.accounts.description':
    'Create administrator accounts and manage their role, period of use and status.',
  'kasl.accounts.singleSuperAdmin':
    'There is only one super administrator. If all passkeys and recovery codes of that account are lost, you must ask the operator. Adding one more super administrator is recommended.',
  'kasl.accounts.create': 'Create account',
  'kasl.accounts.create.body':
    'Creating an account sends an invitation link, valid for 48 hours, to the email you enter. The recipient registers a passkey through that link.',
  'kasl.accounts.create.submit': 'Create account and send invitation',
  'kasl.accounts.create.done': 'Created the account {name} and sent an invitation to {email}.',
  'kasl.accounts.onePerson':
    'Create one account per person. Several people must not share one account.',
  'kasl.accounts.search.label': 'Search accounts (sign-in name, name, email)',
  'kasl.accounts.search.action': 'Search',
  'kasl.accounts.caption': 'Administrator accounts',
  'kasl.accounts.summary': 'Ordered by sign-in name. {total} in total.',
  'kasl.accounts.empty': 'There are no accounts.',
  'kasl.accounts.emptySearch': 'No accounts match "{q}". Try a different search.',
  'kasl.accounts.column.name': 'Name and sign-in name',
  'kasl.accounts.column.state': 'Status',
  'kasl.accounts.column.role': 'Role',
  'kasl.accounts.column.lastLogin': 'Last sign-in',
  'kasl.accounts.column.lastLoginKst': 'Last sign-in (KST)',
  'kasl.accounts.column.passkeys': 'Passkeys',
  'kasl.accounts.column.mail': 'Invitation email',
  'kasl.accounts.state.pending': 'Invitation pending',
  'kasl.accounts.state.active': 'Active',
  'kasl.accounts.state.disabled': 'Suspended',
  'kasl.accounts.state.locked': 'Locked',
  'kasl.accounts.state.expired': 'Expired',
  'kasl.accounts.mail.sending': 'Sending',
  'kasl.accounts.mail.sent': 'Sent',
  'kasl.accounts.mail.failed': 'Sending failed',
  'kasl.accounts.mail.resend': 'Resend invitation',
  'kasl.accounts.mail.resendOf': 'Resend invitation to {name}',
  'kasl.accounts.mail.resendShort': 'Resend',
  'kasl.accounts.never': 'None',
  'kasl.accounts.noExpiry': 'No limit',
  'kasl.accounts.passkeyCount': '{count}',
  'kasl.accounts.lockedUntil': 'The lock is released at {time}.',
  'kasl.accounts.action.detail': 'Details and edit',
  'kasl.accounts.detail.title': 'Account details',
  'kasl.accounts.detail.heading': 'Account: {name}',
  'kasl.accounts.notFound.title': 'Account not found',
  'kasl.accounts.notFound.body':
    'The address is wrong or the account does not exist. Find it again in the list.',
  'kasl.accounts.tabs': 'Account detail sections',
  'kasl.accounts.tab.info': 'Account information',
  'kasl.accounts.tab.access': 'Role and suspension',
  'kasl.accounts.tab.login': 'Sign-in links and sessions',
  'kasl.accounts.section.status': 'Account information',
  'kasl.accounts.section.edit': 'Edit information',
  'kasl.accounts.section.role': 'Change role',
  'kasl.accounts.section.access': 'Suspend and lift suspension',
  'kasl.accounts.section.links': 'Links and sessions',
  'kasl.accounts.field.username.help':
    '3 to 32 characters: lowercase letters, digits, dot (.), underscore (_), hyphen (-). Choose a name different from the email address.',
  'kasl.accounts.field.username.format':
    'A sign-in name must be 3 to 32 characters of lowercase letters, digits, dot (.), underscore (_) and hyphen (-).',
  'kasl.accounts.field.displayName': 'Name',
  'kasl.accounts.field.displayName.required': 'Enter a name.',
  'kasl.accounts.field.email.help':
    'The address that receives the invitation link and security notifications.',
  'kasl.accounts.field.email.editHelp':
    'Changing the address sends a verification email to the new address and tells the previous one about the change if it was verified. It shows as "Not verified" until verified. Invitation and reset links sent to this account before stop working. An account waiting for its invitation gets a new invitation link at the new address instead of a verification email.',
  'kasl.accounts.field.role.choose': 'Select',
  'kasl.accounts.field.role.can': 'This role can: {menus}',
  'kasl.accounts.field.role.none': 'This role has no permissions yet.',
  'kasl.accounts.field.role.required': 'Choose a role.',
  'kasl.accounts.field.expiresOn': 'Last day of use',
  'kasl.accounts.field.expiresOn.help':
    'The account can sign in until the end of that day (Korea time) and not from the next day.',
  'kasl.accounts.field.expiry': 'Usage period',
  'kasl.accounts.field.expiry.help':
    'Set an end date only for temporary accounts (outside partners, fixed-term staff, etc.).',
  'kasl.accounts.field.expiry.help.more':
    'After the date the account can no longer sign in, so accounts of people who have left do not stay open.',
  'kasl.accounts.field.expiry.none': 'No limit',
  'kasl.accounts.field.expiry.date': 'Set an end date',
  'kasl.accounts.field.expiresOn.required': 'Enter the last day of use.',
  'kasl.accounts.field.expiresOn.past':
    'Enter today or a later date. To block the account now, suspend it instead.',
  'kasl.accounts.superAdmin.noExpiry': 'Super administrator accounts have no expiry date.',
  'kasl.accounts.field.reason': 'Reason for granting',
  'kasl.accounts.field.reason.help':
    'Why this person is given this role. Example: joined the PR team. It is kept in the audit log.',
  'kasl.accounts.update.action': 'Save changes',
  'kasl.accounts.update.title': 'Edit account information',
  'kasl.accounts.update.body': 'Saves the name, email and period of use of the account {name}.',
  'kasl.accounts.update.done': 'Saved the information of the account {name}.',
  'kasl.accounts.role.title': 'Change role',
  'kasl.accounts.role.hint': 'Changing the role signs the account out of every device immediately.',
  'kasl.accounts.role.body':
    'Changes the role of the account {name}. The account is signed out of every device and the new permissions apply at the next sign-in.',
  'kasl.accounts.role.done': 'Changed the role of the account {name}: {role}',
  'kasl.accounts.suspend.title': 'Suspend account',
  'kasl.accounts.suspend.offboarding':
    'If this person has left or changed duties, suspend the account or change its role that same day. The change is kept in the audit log for 3 years.',
  'kasl.accounts.suspend.offboarding.subject': 'Leaving or changing duties',
  'kasl.accounts.suspend.offboarding.basis.article': 'Article 5 (2)',
  'kasl.accounts.suspend.offboarding.basis.summary':
    'When a personal information handler or their duties change, access rights to the personal information processing system must be changed or revoked without delay.',
  'kasl.accounts.suspend.offboarding.more':
    'Records of granting, changing and revoking access rights must be kept for at least 3 years (Article 5 (3) of the Standards for Ensuring the Safety of Personal Information).',
  'kasl.accounts.suspend.hint':
    'A suspended account cannot sign in, is signed out of every device immediately, and its links are revoked. You can lift the suspension later.',
  'kasl.accounts.suspend.body':
    'Suspends the account {name}. It is signed out of every device and cannot sign in again.',
  'kasl.accounts.suspend.done': 'Suspended the account {name}.',
  'kasl.accounts.resume.title': 'Lift suspension',
  'kasl.accounts.resume.hint':
    'This account is suspended. Lifting the suspension lets it sign in again with its registered passkeys.',
  'kasl.accounts.resume.body': 'Lets the account {name} be used again.',
  'kasl.accounts.resume.done': 'Lifted the suspension of the account {name}.',
  'kasl.accounts.resend.body':
    'Sends a new invitation link to the email of the account {name}. The link sent before stops working.',
  'kasl.accounts.resend.done': 'Sent the invitation to the account {name} again.',
  'kasl.accounts.reset.title': 'Issue reset link',
  'kasl.accounts.reset.warning':
    'Issuing a reset link immediately invalidates every passkey and recovery code of this account and signs it out of every device. Use it only when all passkeys are lost or the account appears to be taken over.',
  'kasl.accounts.reset.body':
    'Invalidates the passkeys and recovery codes of the account {name} right now and sends a reset link to its email. This cannot be undone.',
  'kasl.accounts.reset.done':
    'Invalidated the passkeys of the account {name} and sent a reset link by email.',
  'kasl.accounts.revoke.title': 'Revoke sent links',
  'kasl.accounts.revoke.body':
    'Revokes every link sent to the account {name} that has not been used yet.',
  'kasl.accounts.revoke.done': 'Revoked {count} links.',
  'kasl.accounts.terminate.title': 'End sessions',
  'kasl.accounts.terminate.body': 'Signs the account {name} out of every device.',
  'kasl.accounts.terminate.done': 'Ended {count} sessions.',
  'kasl.accounts.self.role':
    'To prevent raising your own permissions, you cannot change your own role. Ask another super administrator.',
  'kasl.accounts.self.suspend':
    'To prevent locking yourself out, you cannot suspend your own account. Ask another super administrator.',
  'kasl.accounts.self.reset': 'Manage your own passkeys and recovery codes under My account.',
  'kasl.accounts.lastSuperAdmin':
    'Without a super administrator nobody can manage the site, so the last super administrator cannot be suspended or moved to another role. Create another super administrator first.',

  'kasl.roles.title': 'Roles and permissions',
  'kasl.roles.description':
    'A role is a set of permissions per menu and action. Each account has one role. Grant only what the work requires.',
  'kasl.roles.create': 'Create role',
  'kasl.roles.create.body':
    'A new role starts with no permissions. Turn on only the cells that are needed.',
  'kasl.roles.create.submit': 'Create role',
  'kasl.roles.create.reasonBody': 'Creates a new role. Write why this role is needed.',
  'kasl.roles.create.done': 'Created the role {name}.',
  'kasl.roles.caption': 'Roles',
  'kasl.roles.summary': 'The super administrator comes first, then by name.',
  'kasl.roles.column.name': 'Name',
  'kasl.roles.column.description': 'Description',
  'kasl.roles.column.permissions': 'Permissions',
  'kasl.roles.column.accounts': 'Accounts using it',
  'kasl.roles.system': 'Fixed role',
  'kasl.roles.allPermissions': 'All permissions',
  'kasl.roles.permissionCount': '{count}',
  'kasl.roles.accountCount': { one: '{count} account', other: '{count} accounts' },
  'kasl.roles.edit.title': 'Edit role',
  'kasl.roles.edit.body': 'Change the name, description and permissions per menu.',
  'kasl.roles.heading': 'Role: {name}',
  'kasl.roles.notFound.title': 'Role not found',
  'kasl.roles.notFound.body':
    'The address is wrong or the role was deleted. Find it again in the list.',
  'kasl.roles.field.name': 'Role name',
  'kasl.roles.field.name.required': 'Enter a role name.',
  'kasl.roles.field.description': 'Description',
  'kasl.roles.field.description.help':
    'Describe who this role is for. Example: handles event applications',
  'kasl.roles.section.permissions': 'Permissions per menu',
  'kasl.roles.section.exclusive': 'Super administrator only',
  'kasl.roles.section.delete': 'Delete role',
  'kasl.roles.system.body':
    'The super administrator is a fixed role and cannot be edited or deleted.',
  'kasl.roles.system.all': 'It has every permission on every menu.',
  'kasl.roles.exclusive.body':
    'Only the super administrator can use the following. They cannot be granted to other roles.',
  'kasl.roles.grid.caption': 'Permissions by menu and action',
  'kasl.roles.grid.summary':
    'Rows are menus and columns are actions. Turning a cell on allows that action on that menu. Use the arrow keys to move between cells.',
  'kasl.roles.grid.help':
    'A menu is visible only with View turned on. Cells for actions a menu does not use are empty.',
  'kasl.roles.grid.viewRequired':
    'Create, edit, delete and download permissions require view permission.',
  'kasl.roles.grid.exposureView':
    'View permission for {menu} lets a person open the content of member posts found by the check that still need handling. Posts may contain personal data, so each opening is kept in the access records. Give it only to people who do this work.',
  'kasl.roles.grid.menu': 'Menu',
  'kasl.roles.grid.rowAll': 'All actions',
  'kasl.roles.grid.rowAllOf': 'All actions for {menu}',
  'kasl.roles.grid.columnAll': '{action} for all menus',
  'kasl.roles.grid.columnAllRow': 'All menus',
  'kasl.roles.grid.cell': '{menu}, {action}',
  'kasl.roles.grid.personalData': 'Handles personal data',
  'kasl.roles.grid.personalData.help':
    'Menus marked "Handles personal data" show or change personal data of people such as members and applicants. Give them only to those who need them for their work, with only the actions they need.',
  'kasl.roles.grid.personalData.help.basis.article': 'Article 5 (1)',
  'kasl.roles.grid.personalData.help.basis.summary':
    'Access rights to the personal information processing system must be granted differentially, within the minimum scope needed for the work.',
  'kasl.roles.grid.personalData.help.more':
    'Whoever gets these permissions handles personal data, so they are part of the privacy training, and the regular permission review checks whether they still need them.',
  'kasl.roles.grid.summary.readOnly':
    'Rows are menus and columns are actions. "Allowed" means the role can do that action in that menu.',
  'kasl.roles.grid.granted': 'Allowed',
  'kasl.roles.grid.denied': 'None',
  'kasl.roles.grid.unused': 'Not used',
  'kasl.roles.copy.field': 'Start from an existing role',
  'kasl.roles.copy.help':
    'Fills the table below with the permissions of the role you choose. Then turn off what is not needed and keep only what is. The chosen role does not change.',
  'kasl.roles.copy.none': 'None (start with no permissions)',
  'kasl.roles.grid.selected': 'Selected permissions: {count}',
  'kasl.roles.grid.empty': 'No menus are registered.',
  'kasl.roles.action.view': 'View',
  'kasl.roles.action.create': 'Create',
  'kasl.roles.action.update': 'Edit',
  'kasl.roles.action.delete': 'Delete',
  'kasl.roles.action.export': 'Download',
  'kasl.roles.save.action': 'Save role',
  'kasl.roles.save.sessions':
    'Changing permissions signs out the {count} accounts with this role from every device. The new permissions apply at the next sign-in.',
  'kasl.roles.save.reasonBody':
    'Saves the role. Changing permissions ends the sessions of the {count} accounts with this role. Write why you are changing it.',
  'kasl.roles.save.done': 'Saved the role {name}.',
  'kasl.roles.save.doneSessions':
    'Saved the role {name}. The {count} accounts with this role were signed out.',
  'kasl.roles.delete.action': 'Delete role',
  'kasl.roles.delete.body':
    'No account has this role, so it can be deleted. Deleting cannot be undone.',
  'kasl.roles.delete.inUse':
    '{count} accounts have this role, so it cannot be deleted. Change the role of those accounts in Accounts first.',
  'kasl.roles.delete.reasonBody': 'Deletes the role {name}. This cannot be undone.',
  'kasl.roles.delete.done': 'Deleted the role {name}.',
  'kasl.roles.unassigned.title': 'Menus not assigned to any role',
  'kasl.roles.unassigned.body':
    'The following menus are not yet assigned to any role, so for now only the super administrator can use them: {menus}. If other administrators need them, grant permission to a role; if only the super administrator will use a menu, mark it "Super administrator only".',
  'kasl.roles.superAdminOnly.title': 'Menus only the super administrator uses',
  'kasl.roles.superAdminOnly.help':
    'Menus marked "Super administrator only". They are not reported on the dashboard even when no role has them. If other administrators start using one, remove the mark and grant permission to a role.',
  'kasl.roles.superAdminOnly.mark': '{menu}: mark as super administrator only',
  'kasl.roles.superAdminOnly.markBody':
    'Marks the {menu} menu as used only by the super administrator. It leaves the dashboard notice of menus not assigned to any role, and no permission changes. The reason is kept in the audit log.',
  'kasl.roles.superAdminOnly.markAction': 'Mark',
  'kasl.roles.superAdminOnly.unmark': '{menu}: remove the mark',
  'kasl.roles.superAdminOnly.unmarkBody':
    'Removes the "Super administrator only" mark from the {menu} menu. If no role has it, the dashboard reports it again. The reason is kept in the audit log.',
  'kasl.roles.superAdminOnly.unmarkAction': 'Remove the mark',
  'kasl.roles.superAdminOnly.marked': 'Marked the {menu} menu as super administrator only.',
  'kasl.roles.superAdminOnly.unmarked':
    'Removed the super administrator only mark from the {menu} menu.',
  'kasl.roles.orphaned.badge': 'Has permissions of removed menus',
  'kasl.roles.orphaned.title': 'Leftover permissions of removed menus',
  'kasl.roles.orphaned.body':
    'This role still has permissions for menus or actions that no longer exist: {permissions}. They are not used when checking permissions. Cleaning up or saving the role removes them.',
  'kasl.roles.orphaned.action': 'Clean up leftover permissions',
  'kasl.roles.orphaned.reasonBody':
    'Removes the leftover permissions of removed menus. The permissions in use do not change.',
  'kasl.roles.orphaned.done': 'Cleaned up the leftover permissions of the role {name}.',
};
