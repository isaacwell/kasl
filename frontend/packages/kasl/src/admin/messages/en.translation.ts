import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koTranslationAdmin } from './ko.translation.ts';

export const enTranslationAdmin: Dictionary<typeof koTranslationAdmin> = {
  'kasl.aiAssist.WRITING': 'AI-assisted',
  'kasl.aiAssist.TRANSLATION': 'AI translation',
  'kasl.aiAssist.clear': 'Remove AI label',
  'kasl.aiAssist.keep': 'Keep AI label',
  'kasl.aiAssist.clearing':
    'Saving the post removes the "AI-assisted" label. Remove it only when nothing made by AI is left in the post.',

  'kasl.translation.panel.title': 'Translations',
  'kasl.translation.panel.description':
    'Translations of this post in other languages. Each translation is written and published separately.',
  'kasl.translation.panel.failed':
    'Could not load the translations. Reload the page and try again.',
  'kasl.translation.panel.missing': 'None',
  'kasl.translation.panel.trashed': 'In the trash',
  'kasl.translation.panel.trashed.help':
    'A post in the trash returns to this list when it is restored. If you create a new translation in that language first, the restored post becomes a separate post outside this list.',
  'kasl.translation.panel.current': '(this post)',
  'kasl.translation.panel.sameAsOriginal':
    'Some parts are identical to the original: {parts}. Check that they are translated.',
  'kasl.translation.panel.part.TITLE': 'title',
  'kasl.translation.panel.part.BODY': 'body',
  'kasl.translation.panel.part.IMAGES': 'image descriptions',
  'kasl.translation.panel.original': 'Original',
  'kasl.translation.panel.create': 'Create {language} translation',
  'kasl.translation.new.title': 'Create translation',
  'kasl.translation.new.description':
    'Create a translation in another language from the {language} original ({kind}). It is saved as a draft and published from its own edit screen.',
  'kasl.translation.new.original': 'Show original ({language})',
  'kasl.translation.new.field.locale': 'Target language',
  'kasl.translation.new.field.locale.help':
    'Only languages without a translation can be chosen. Translations of a post are grouped with one per language, so the language cannot be changed afterwards.',
  'kasl.translation.new.field.title': 'Title',
  'kasl.translation.new.field.body': 'Body',
  'kasl.translation.new.field.body.help':
    'Filled with the original. Rewrite it in the target language. Image alternative text must also be rewritten in that language.',
  'kasl.translation.new.save': 'Create translated post',
  'kasl.translation.new.error.locale': 'Choose a target language.',
  'kasl.translation.new.error.title': 'Enter a title.',
  'kasl.translation.new.created':
    'The {language} translation was saved as a draft. Check it and publish it below.',
  'kasl.translation.new.aiApplied':
    'The AI translation draft was put into the form. Check and edit it before saving. The saved post is recorded as "AI translation". Whether the public page shows "AI translation" is decided when the site is built.',
  'kasl.translation.new.complete.title': 'No translation to create',
  'kasl.translation.new.complete.body':
    'This post already exists in every language of the site. Open each translation from "Translations" on the edit screen.',
  'kasl.translation.new.forbidden.title': 'You cannot create a translation',
  'kasl.translation.new.forbidden.body':
    'You do not have permission to create this kind of post. Ask a super administrator to check your permissions.',
  'kasl.translation.new.missing': 'The original was not found',
  'kasl.translation.new.missingBody':
    'The post was deleted or this kind of content does not support translations. Go back to the list and try again.',
};
