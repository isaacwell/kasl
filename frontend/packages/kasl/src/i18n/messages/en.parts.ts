import type { Dictionary } from '../dictionary.ts';
import type { koParts } from './ko.parts.ts';

export const enParts: Dictionary<typeof koParts> = {
  'kasl.reorder.moveUp': 'Move {name} up',
  'kasl.reorder.moveDown': 'Move {name} down',
  'kasl.reorder.position': '{position} / {total}',
  'kasl.reorder.moved': '{name}: moved to position {position} of {total}.',
  'kasl.reorder.atTop': '{name}: already at the top.',
  'kasl.reorder.atBottom': '{name}: already at the bottom.',
  'kasl.reorder.help':
    'Use the Move up and Move down buttons to change the order. You can also drag with a mouse.',

  'kasl.searchPicker.guide.single': 'Search, choose one and select [Select].',
  'kasl.searchPicker.guide':
    'Search, choose up to {max} and select [Select]. Your choices stay when you search again with other words.',
  'kasl.searchPicker.query': 'Search words',
  'kasl.searchPicker.queryShort': 'Enter at least {min} characters to search.',
  'kasl.searchPicker.search': 'Search',
  'kasl.searchPicker.status.idle':
    'Enter search words and select [Search]. The results appear in a table.',
  'kasl.searchPicker.status.searching': 'Searching.',
  'kasl.searchPicker.status.count': '{count} found.',
  'kasl.searchPicker.status.empty': 'Nothing was found. Try other search words.',
  'kasl.searchPicker.failed': 'The search failed. Please try again later.',
  'kasl.searchPicker.results': 'Search results',
  'kasl.searchPicker.count': '{count} chosen (up to {max})',
  'kasl.searchPicker.limit':
    'You can choose up to {max}. Clear one of your choices first to choose another.',
  'kasl.searchPicker.choose': 'Choose from the table of results first.',
  'kasl.searchPicker.confirm': 'Select',
  'kasl.searchPicker.cancel': 'Cancel',
  'kasl.searchPicker.picked': '{label}: chosen items',
  'kasl.searchPicker.applied': 'Selected "{name}".',
  'kasl.searchPicker.applied.count': '{count} selected in total.',
  'kasl.searchPicker.remove': 'Remove',
  'kasl.searchPicker.remove.named': 'Remove {name}',
  'kasl.searchPicker.removed': 'Removed "{name}" from the selection.',
  'kasl.searchPicker.close.body':
    'If you close this window, your choices are not applied. Close it?',
  'kasl.searchPicker.close.keep': 'Keep choosing',
  'kasl.searchPicker.close.discard': 'Close without applying',

  'kasl.imagePreview.loading': 'Preparing the preview.',
  'kasl.imagePreview.failed': 'A preview cannot be shown for this file.',
};
