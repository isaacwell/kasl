import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koEditorBody } from './ko.body.ts';

/** 본문 폼 칸(`BodyField`)의 문구: 저장할 수 없는 이유, 자동 보관한 작성 내용 */
export const enEditorBody: Dictionary<typeof koEditorBody> = {
  'kasl.content.body.notReady': 'The editor is still loading. Please save again in a moment.',
  'kasl.content.body.blocked':
    'The body has {count} item(s) that must be fixed before saving. Moved to the first one. See the "Checks before saving" list below the body for all of them.',
  'kasl.content.body.required': 'The {label} field is empty. Please enter some content.',
  'kasl.content.body.error.htmlGuide': 'Fix that part of the body and save again.',
  'kasl.content.body.error.imageTooLong':
    'The description of image {image} in the body is too long (up to {max} characters).',
  'kasl.content.body.error.imagesGuide':
    'Select the image in the body, check its description and save again.',
  'kasl.content.autosave.title': 'You have unsaved writing',
  'kasl.content.autosave.body':
    'The “{label}” text was kept automatically in this tab at {time}. Restoring it replaces what is in “{label}” now. Closing this tab or signing out in this tab removes it. If you are signed out automatically, it is kept so that you can sign in again and continue.',
  'kasl.content.autosave.bodyWithTitle':
    'The title and the “{label}” text were kept automatically in this tab at {time}. Restoring them replaces the title and the text you have now. Closing this tab or signing out in this tab removes them. If you are signed out automatically, they are kept so that you can sign in again and continue.',
  'kasl.content.autosave.outdated':
    'This content was saved again after that. If you restore and save, you will be told so that the newer version is not overwritten.',
  'kasl.content.autosave.restore': 'Restore',
  'kasl.content.autosave.discard': 'Discard',
  'kasl.content.autosave.restored': 'Your writing was restored. Save to keep it.',
  'kasl.content.autosave.discarded': 'The kept writing was discarded.',
};
