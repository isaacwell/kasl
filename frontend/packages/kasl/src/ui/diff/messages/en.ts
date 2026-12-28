import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koDiff } from './ko.ts';

/** 변경 전후 비교표의 영어 문구. 키는 `koDiff`와 같아야 한다(타입 검사) */
export const enDiff = {
  'kasl.diff.caption': 'Comparison of {before} ({beforeDate}) and {after} ({afterDate})',
  'kasl.diff.version': 'version {version}',
  'kasl.diff.date.enforced': 'effective {date}',
  'kasl.diff.date.scheduled': 'takes effect {date}',
  'kasl.diff.date.draft': 'not yet in effect',
  'kasl.diff.count': { one: '{count} place differs.', other: '{count} places differ.' },
  'kasl.diff.count.renumbered': {
    one: '{count} place has only a new number.',
    other: '{count} places have only a new number.',
  },
  'kasl.diff.identical': 'The two versions have the same text.',
  'kasl.diff.marks': 'Changed words are struck through before and underlined after.',
  'kasl.diff.showSame': 'Also show unchanged parts',
  'kasl.diff.column.change': 'Change',
  'kasl.diff.column.before': 'Before ({version})',
  'kasl.diff.column.after': 'After ({version})',
  'kasl.diff.same': 'Same',
  'kasl.diff.renumbered': 'Renumbered',
  'kasl.diff.changed': 'Changed',
  'kasl.diff.added': 'Added',
  'kasl.diff.removed': 'Removed',
  'kasl.diff.pending.renumbered': 'To be renumbered',
  'kasl.diff.pending.changed': 'To be changed',
  'kasl.diff.pending.added': 'To be added',
  'kasl.diff.pending.removed': 'To be deleted',
  'kasl.diff.absent': '(none)',
} satisfies Dictionary<typeof koDiff>;
