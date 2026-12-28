import type { Dictionary } from '../dictionary.ts';
import type { koTerms } from './ko.terms.ts';

export const enTerms: Dictionary<typeof koTerms> = {
  'kasl.terms.title': 'Terms of Use',
  'kasl.terms.titleOf': 'Terms of Use of {name}',
  'kasl.terms.versionTitle': 'Terms of Use version {version}',
  'kasl.terms.upcomingTitle': 'Upcoming Terms of Use (version {version})',
  'kasl.terms.versionName': 'version {version}',
  'kasl.terms.comparisonTitle': 'Terms of Use: version {version} compared with version {previous}',
  'kasl.policyVersion.compare': 'Compare with the previous version ({version})',
  'kasl.policyVersion.full': 'Read {version} in full',
  'kasl.terms.effective': 'Version {version}, effective from {date}',
  'kasl.terms.version.scheduledOn': 'Effective from {date}',
  'kasl.terms.upcoming.notice': 'New Terms of Use (version {version}) take effect on {date}.',
  'kasl.terms.upcoming.adverse':
    'They include unfavorable changes. Once they take effect, members are asked to agree again when signed in.',
  'kasl.terms.upcoming.adverse.guest':
    'They include changes unfavorable to people who use this site.',
  'kasl.terms.upcoming.reason': 'Reason for the change: {reason}',
  'kasl.terms.upcoming.link': 'See the upcoming terms',
  'kasl.terms.history': 'Previous versions',
  'kasl.terms.previous.link': 'Version {version} ({from} to {to})',
  'kasl.terms.preparing': 'The terms of use are being prepared.',
  'kasl.terms.version.period': 'In effect',
  'kasl.terms.version.scheduledNotice':
    'These terms are not in effect yet. The current terms apply until the effective date.',
  'kasl.terms.version.archivedNotice': 'This is a previous version and no longer applies.',
  'kasl.terms.version.currentNotice': 'This is the version currently in effect.',
  'kasl.terms.version.toCurrent': 'See the terms of use currently in effect',
};
