import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koFormsAdmin } from './ko.forms.ts';

export const enFormsAdmin: Dictionary<typeof koFormsAdmin> = {
  'kasl.popupZone.title': 'Notice zone',
  'kasl.popupZone.description':
    'Notices shown inside the page layout instead of pop-ups. Only notices within their posting period are shown to visitors, in this order. Changes to the order are saved right away.',
  'kasl.popupZone.new': 'New notice',
  'kasl.popupZone.edit': 'Edit notice',
  'kasl.popupZone.edit.description':
    'There is no separate publish status. A notice is shown to visitors as soon as it is saved if it is within its posting period, and it comes down by itself when the period ends. Create a separate notice for each language.',
  'kasl.popupZone.list.label': 'Order of notices',
  'kasl.popupZone.empty': 'There are no notices yet.',
  'kasl.popupZone.empty.body':
    'When there are no notices, visitors do not see the notice zone. Once you add notices you can set their order here.',
  'kasl.popupZone.state.scheduled': 'Scheduled',
  'kasl.popupZone.state.active': 'Showing',
  'kasl.popupZone.state.ended': 'Ended',
  'kasl.popupZone.state.notPlaced': 'This position is not shown on the site',
  'kasl.popupZone.placement.top': 'Top',
  'kasl.popupZone.placement.left': 'Left',
  'kasl.popupZone.placement.right': 'Right',
  'kasl.popupZone.placement.content': 'In the content',
  'kasl.popupZone.period.open': 'From {from} (until taken down)',
  'kasl.popupZone.period.closed': 'From {from} to {to}',
  'kasl.popupZone.item.meta': 'Placement: {placement} · Language: {language}',
  'kasl.popupZone.item.placement': 'Placement: {placement}',
  'kasl.popupZone.filter.form': 'Popup zone notice filter',
  'kasl.popupZone.filter.orderNote':
    'The order cannot be changed in a list filtered by language. Notices in all languages share one order, so choose "All languages" first.',
  'kasl.popupZone.emptyLocale': 'There are no notices in {language}.',
  'kasl.popupZone.action.edit': 'Edit',
  'kasl.popupZone.action.editOf': 'Edit {title}',
  'kasl.popupZone.action.trash': 'Move to trash',
  'kasl.popupZone.action.trashOf': 'Move to trash: {title}',
  'kasl.popupZone.saved': 'The notice "{title}" was saved.',
  'kasl.popupZone.trashed': 'The notice "{title}" was moved to the trash.',
  'kasl.popupZone.savingOrder': 'Saving the order',
  'kasl.popupZone.field.title': 'Title',
  'kasl.popupZone.field.title.help':
    'The name always shown on the card and in the "show all" list. Keep it short and do not repeat the image.',
  'kasl.popupZone.field.title.required': 'Enter a title.',
  'kasl.popupZone.field.text': 'Content',
  'kasl.popupZone.field.text.help':
    'Short text shown on the card. It can be empty for an image card.',
  'kasl.popupZone.field.image': 'Image',
  'kasl.popupZone.field.href': 'Link address',
  'kasl.popupZone.field.href.help':
    'Enter an address inside the site (starting with /, for example /boards/notice/12) or an https:// address.',
  'kasl.popupZone.field.href.help.more':
    'Where the card leads. For a translation, enter the address exactly as the address bar shows it, including the language prefix (for example /en/boards/notice/12).',
  'kasl.popupZone.field.linkMode': 'Card link',
  'kasl.popupZone.field.linkMode.none': 'No link (the card cannot be clicked)',
  'kasl.popupZone.field.linkMode.link': 'Link',
  'kasl.popupZone.field.href.invalid':
    'Enter an address inside the site (starting with /) or an https:// address. Spaces are not allowed.',
  'kasl.popupZone.field.newWindow': 'Open in a new window',
  'kasl.popupZone.field.newWindow.help':
    'A "new window" notice is added automatically to links that open in a new window.',
  'kasl.popupZone.section.display': 'Placement and period',
  'kasl.popupZone.section.localePeriod': 'Language and period',
  'kasl.popupZone.field.placement': 'Placement',
  'kasl.popupZone.field.placement.help': 'Choose where it appears.',
  'kasl.popupZone.field.placement.required': 'Choose where it appears.',
  'kasl.popupZone.field.locale': 'Language',
  'kasl.popupZone.field.locale.help':
    'Shown only on pages in the selected language. The title, content and alt text are written in that language, so the language cannot be changed after the notice is created. To show it in another language, create a new notice in that language.',
  'kasl.popupZone.field.locale.fixed': 'Language: {language}',
  'kasl.popupZone.field.period': 'Posting period',
  'kasl.popupZone.field.period.help':
    'Enter Korea Standard Time (KST). A new notice is filled in to start at 00:00 today. If you set an end, the end date follows the start date (or today, if the start date has passed) until you change it yourself.',
  'kasl.popupZone.field.endsMode': 'End of posting',
  'kasl.popupZone.field.endsMode.none': 'Until taken down',
  'kasl.popupZone.field.endsMode.date': 'Set an end',
  'kasl.popupZone.field.startsAt': 'Start date',
  'kasl.popupZone.field.startsAtTime': 'Start time',
  'kasl.popupZone.field.endsAt': 'End date',
  'kasl.popupZone.field.endsAtTime': 'End time',
  'kasl.popupZone.field.startsAt.required': 'Enter the date the notice starts.',
  'kasl.popupZone.field.startsAtTime.required': 'Enter the time the notice starts.',
  'kasl.popupZone.field.endsAt.dateRequired':
    'Enter the end date. To leave the end open, choose "Until taken down".',
  'kasl.popupZone.field.endsAt.timeRequired':
    'Enter the end time. To leave the end open, choose "Until taken down".',
  'kasl.popupZone.field.endsAt.order':
    'The end must be after the start. Check the dates and times.',
  'kasl.popupZone.field.date.invalid': 'That date does not exist. Check the date.',
};
