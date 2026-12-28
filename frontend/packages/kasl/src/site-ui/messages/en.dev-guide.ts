import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koDevGuide } from './ko.dev-guide.ts';

export const enDevGuide: Dictionary<typeof koDevGuide> = {
  'kasl.shell.devGuide.title': 'Developer guide',
  'kasl.shell.devGuide.intro':
    'This guide appears only when the site runs for development. It is not shown on the live site.',

  'kasl.shell.devGuide.admin.title': 'Open the admin screens',
  'kasl.shell.devGuide.admin.first':
    'The first time, open the setup link for the first administrator and register a passkey. To see the file with the link, run this command in the site repository folder.',
  'kasl.shell.devGuide.admin.after':
    'Once the passkey is registered, sign in on the admin screens.',
  'kasl.shell.devGuide.admin.link': 'Open the admin screens ({path})',

  'kasl.shell.devGuide.feature.title': 'Create a feature',
  'kasl.shell.devGuide.feature.body':
    'Run this command in the site repository folder to create a new feature from a sample. Give --type only one of the three types.',
  'kasl.shell.devGuide.feature.command': './kasl new feature <name> --type post|ordered|page',
  'kasl.shell.devGuide.feature.windows':
    'On Windows, use .\\kasl.cmd in PowerShell or kasl in Command Prompt instead of ./kasl.',
  'kasl.shell.devGuide.feature.post':
    'Posts. A list and a detail page, with a publishing status for each post.',
  'kasl.shell.devGuide.feature.ordered':
    'Ordered list. A small number of items in the order the administrator sets.',
  'kasl.shell.devGuide.feature.page': 'Single page. One piece of content for each language.',
  'kasl.shell.devGuide.feature.register':
    'Then register the feature by adding the lines the command prints to these three files.',

  'kasl.shell.devGuide.change.title': 'Change the home page, menu and footer',
  'kasl.shell.devGuide.change.site':
    'Sets the menu and the footer. A page for the / address in routes replaces this default home page.',
  'kasl.shell.devGuide.change.i18n':
    'Holds the text used in the menu, the footer and the fixed pages.',

  'kasl.shell.devGuide.more.title': 'Read more',
  'kasl.shell.devGuide.more.develop':
    'The steps for creating and changing features, and the rules to follow.',
  'kasl.shell.devGuide.more.styleguide': 'See the UI components and colours in the style guide',
};
