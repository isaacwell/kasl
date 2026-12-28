import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koEditor } from './ko.editor.ts';

/** 본문 에디터 문구(영어). */
export const enEditor: Dictionary<typeof koEditor> = {
  // 대화상자의 취소 버튼. 관리자 화면의 확인 대화상자도 함께 쓴다
  'kasl.confirm.cancel': 'Cancel',
  'kasl.editor.loading': 'Loading the editor.',
  'kasl.editor.region': '{label} editor',
  'kasl.editor.toolbar': '{label} formatting tools',
  'kasl.editor.enterHelp':
    'Editing area. Alt+F10 for the toolbar, Escape then Tab to leave, Alt+F9 to read the current formatting, Alt+0 for keyboard shortcuts.',
  'kasl.editor.escapeArmed': 'Press Tab to leave the editing area.',
  'kasl.editor.help.short':
    'Alt+F10: toolbar (Escape to return). Escape then Tab: leave the editing area. Alt+F9: read current formatting. Alt+0: keyboard shortcuts.',

  'kasl.editor.group.format': 'Format',
  'kasl.editor.group.insert': 'Insert',
  'kasl.editor.group.table': 'Table',
  'kasl.editor.group.edit': 'Edit',
  'kasl.editor.tool.bold': 'Bold',
  'kasl.editor.tool.italic': 'Italic',
  'kasl.editor.tool.color': 'Text colour',
  'kasl.editor.tool.lang': 'Mark another language',
  'kasl.editor.tool.blockType': 'Paragraph style',
  'kasl.editor.tool.blockType.help':
    'Choose body text or a heading level. A main heading is the level directly below the page title, a subheading is below a main heading, and a minor heading is below a subheading. Shortcuts: Ctrl+Alt+0 (body text), Ctrl+Alt+2 (main heading), Ctrl+Alt+3 (subheading), Ctrl+Alt+4 (minor heading). Press Enter, Space or Alt+Down Arrow to open the list.',
  'kasl.editor.blockType.mixed': 'Mixed',
  'kasl.editor.blockType.none': 'Not applicable',
  'kasl.editor.tool.paragraph': 'Body text',
  'kasl.editor.heading.2': 'Main heading',
  'kasl.editor.heading.3': 'Subheading',
  'kasl.editor.heading.4': 'Minor heading',
  'kasl.editor.tool.bulletList': 'Bulleted list',
  'kasl.editor.tool.orderedList': 'Numbered list',
  'kasl.editor.tool.quote': 'Quote',
  'kasl.editor.tool.link': 'Link',
  'kasl.editor.tool.image': 'Image',
  'kasl.editor.tool.table': 'Insert table',
  'kasl.editor.tool.video': 'Video',
  'kasl.editor.tool.rule': 'Horizontal line',
  'kasl.editor.tool.tableTitle': 'Edit table title',
  'kasl.editor.tool.rowAdd': 'Add row below',
  'kasl.editor.tool.rowDelete': 'Delete row',
  'kasl.editor.tool.columnAdd': 'Add column to the right',
  'kasl.editor.tool.columnDelete': 'Delete column',
  'kasl.editor.tool.mergeRight': 'Merge with cell to the right',
  'kasl.editor.tool.mergeDown': 'Merge with cell below',
  'kasl.editor.tool.mergeSelected': 'Merge selected cells',
  'kasl.editor.tool.split': 'Split cell',
  'kasl.editor.tool.headerRow': 'Make first row a header row',
  'kasl.editor.tool.headerColumn': 'Make first column a header column',
  'kasl.editor.tool.tableDelete': 'Delete table',
  'kasl.editor.tool.undo': 'Undo',
  'kasl.editor.tool.redo': 'Redo',
  'kasl.editor.tool.readFormat': 'Read current formatting',
  'kasl.editor.readout.label': 'Current formatting',
  'kasl.editor.readout.close': 'Close',
  'kasl.editor.readout.closeNamed': 'Close current formatting',
  'kasl.editor.tool.help': 'Keyboard shortcuts',
  'kasl.editor.disabled.announce': '{name}: not available now. {reason}',
  'kasl.editor.disabled.outsideTable': 'Available only inside a table.',
  'kasl.editor.disabled.insideTable': 'A table cannot be placed inside a table.',
  'kasl.editor.disabled.selectText': 'Select the text to colour first.',
  'kasl.editor.disabled.noVideoProviders': 'No video sources are configured.',
  'kasl.editor.disabled.noRight': 'There is no cell to the right to merge with.',
  'kasl.editor.disabled.noDown': 'There is no cell below to merge with.',
  'kasl.editor.disabled.selectCells': 'Select two or more cells with Shift+arrow keys.',
  'kasl.editor.disabled.notMerged': 'This is not a merged cell.',
  'kasl.editor.disabled.noUndo': 'Nothing to undo.',
  'kasl.editor.disabled.noRedo': 'Nothing to redo.',

  'kasl.editor.bold.on': 'Bold on',
  'kasl.editor.bold.off': 'Bold off',
  'kasl.editor.italic.on': 'Italic on',
  'kasl.editor.italic.off': 'Italic off',
  'kasl.editor.rule.inserted': 'Horizontal line inserted.',
  'kasl.editor.undo.done': 'Undone',
  'kasl.editor.redo.done': 'Redone',

  'kasl.editor.format.paragraph': 'Body paragraph',
  'kasl.editor.format.bulletItem': 'Bulleted list item',
  'kasl.editor.format.orderedItem': 'Numbered list item',
  'kasl.editor.format.listDepth': 'level {depth}',
  'kasl.editor.format.quote': 'Quote',
  'kasl.editor.format.image': 'Image',
  'kasl.editor.format.video': 'Video',
  'kasl.editor.format.missingImage': 'Image placeholder',
  'kasl.editor.format.rule': 'Horizontal line',
  'kasl.editor.format.bold': 'bold',
  'kasl.editor.format.italic': 'italic',
  'kasl.editor.format.plain': 'no text formatting',
  'kasl.editor.format.color': 'text colour {color}',
  'kasl.editor.format.lang': 'language {name}',
  'kasl.editor.format.blockLang': 'paragraph language {name}',
  'kasl.editor.format.link': 'link {href}',
  'kasl.editor.format.linkNewWindow': 'link {href}, opens in a new window',
  'kasl.editor.format.table': 'table "{title}" {position}',
  'kasl.editor.format.headerCell': 'header cell',

  'kasl.editor.color.black': 'black',
  'kasl.editor.color.white': 'white',
  'kasl.editor.color.gray': 'grey',
  'kasl.editor.color.red': 'red',
  'kasl.editor.color.orange': 'orange',
  'kasl.editor.color.brown': 'brown',
  'kasl.editor.color.yellow': 'yellow',
  'kasl.editor.color.green': 'green',
  'kasl.editor.color.cyan': 'teal',
  'kasl.editor.color.blue': 'blue',
  'kasl.editor.color.purple': 'purple',
  'kasl.editor.color.pink': 'pink',
  'kasl.editor.color.dark': 'dark {name}',
  'kasl.editor.color.light': 'light {name}',

  'kasl.editor.dialog.apply': 'Apply',
  'kasl.editor.dialog.discard.body':
    'You have input that is not applied. If you close this dialog, what you entered will be lost.',
  'kasl.editor.dialog.discard.keep': 'Keep editing',
  'kasl.editor.dialog.discard.confirm': 'Close without applying',
  'kasl.editor.dialog.insert': 'Insert',

  'kasl.editor.color.title': 'Text colour',
  'kasl.editor.color.notOnlyColor':
    'People who cannot tell colours apart and screen reader users cannot get meaning from colour alone. Write important content in words as well.',
  'kasl.editor.color.valueLabel': 'Colour value',
  'kasl.editor.color.valueHelp': 'Use the #rrggbb format. Example: {example}',
  'kasl.editor.color.pickerLabel': 'Colour picker',
  'kasl.editor.color.ok': 'Pass',
  'kasl.editor.color.notOk': 'Cannot apply',
  'kasl.editor.color.formatInvalid':
    'The colour value must be in #rrggbb format. Example: {example}',
  'kasl.editor.color.passes':
    'Contrast with the content background is {ratio}:1, above the required {need}:1. In the dark theme it is shown as {dark}.',
  'kasl.editor.color.fails':
    'Contrast with the content background is {ratio}:1, below the required {need}:1, so it cannot be applied. Choose a darker colour.',
  'kasl.editor.color.selectFirst': 'Select the text to colour first.',
  'kasl.editor.color.applied': 'Text colour {color} applied. Contrast {ratio}:1.',
  'kasl.editor.color.remove': 'Remove colour',
  'kasl.editor.color.removed': 'Text colour removed.',
  'kasl.editor.color.sampleLight': 'Light theme Abc',
  'kasl.editor.color.sampleDark': 'Dark theme Abc',

  'kasl.editor.lang.title': 'Mark another language',
  'kasl.editor.lang.description':
    'Marking text written in another language lets screen readers pronounce it in that language.',
  'kasl.editor.lang.scopeLabel': 'Scope',
  'kasl.editor.lang.scopeInline': 'Selected text only',
  'kasl.editor.lang.scopeInlineDisabled': 'Available after selecting text.',
  'kasl.editor.lang.scopeBlock': 'Whole paragraph (or heading)',
  'kasl.editor.lang.languageLabel': 'Language',
  'kasl.editor.lang.clear': 'Remove language mark',
  'kasl.editor.lang.appliedInline': 'Marked the selected text as {name} ({code}).',
  'kasl.editor.lang.appliedBlock': 'Marked the paragraph as {name} ({code}).',
  'kasl.editor.lang.removed': 'Language mark removed.',
  'kasl.editor.lang.en': 'English',
  'kasl.editor.lang.ja': 'Japanese',
  'kasl.editor.lang.zh': 'Chinese',
  'kasl.editor.lang.fr': 'French',
  'kasl.editor.lang.de': 'German',
  'kasl.editor.lang.es': 'Spanish',
  'kasl.editor.lang.ko': 'Korean',

  'kasl.editor.link.title': 'Link',
  'kasl.editor.link.selected': 'Selected text: "{text}"',
  'kasl.editor.link.textLabel': 'Link text',
  'kasl.editor.link.textHelp':
    'Write where the link goes. "Here" or "More" alone does not tell the reader. Example: Read the 2026 scholarship notice',
  'kasl.editor.link.textRequired': 'Enter the link text.',
  'kasl.editor.link.hrefLabel': 'Address',
  'kasl.editor.link.hrefHelp':
    'Starts with https://, http://, mailto:, tel: or /. Spaces are not allowed.',
  'kasl.editor.link.hrefInvalid':
    'The address must start with https://, http://, mailto:, tel: or / and cannot contain spaces. Please check it.',
  'kasl.editor.link.newWindowLabel': 'Open in a new window',
  'kasl.editor.link.newWindowHelp':
    'A "new window" notice is added automatically on the public page.',
  'kasl.editor.link.applied': 'Link applied.',
  'kasl.editor.link.appliedNewWindow': 'Link applied. It opens in a new window.',
  'kasl.editor.link.remove': 'Remove link',
  'kasl.editor.link.removed': 'Link removed.',

  'kasl.editor.table.untitled': 'untitled',
  'kasl.editor.table.titleMissing':
    'No table title (required before saving. Press Alt+Enter inside the table)',
  'kasl.editor.table.insertTitle': 'Insert table',
  'kasl.editor.table.editTitle': 'Edit table title and summary',
  'kasl.editor.table.titleLabel': 'Table title',
  'kasl.editor.table.titleHelp': 'What the table is about. Example: Budget by quarter',
  'kasl.editor.table.titleHelp.advice':
    'Enter what the table is about. It helps people who listen with a screen reader find the table. Example: Budget by quarter',
  'kasl.editor.table.summaryLabel': 'Table summary',
  'kasl.editor.table.summaryHelp':
    'Optional. Describe the structure or how to read the table. Do not repeat the title.',
  'kasl.unit.rows': 'rows',
  'kasl.unit.columns': 'columns',
  'kasl.editor.table.rowsLabel': 'Rows (including the header row)',
  'kasl.editor.table.columnsLabel': 'Columns',
  'kasl.editor.table.titleRequired': 'Enter the table title.',
  'kasl.editor.table.summarySame':
    'The title and the summary are the same. Describe the structure in the summary or leave it empty.',
  'kasl.editor.table.sizeInvalid':
    'Enter a number from 2 to {maxRows} for rows and from 1 to {maxColumns} for columns.',
  'kasl.editor.table.inserted':
    'Table inserted. {rows} rows, {columns} columns, the first row is a header row. You are in the first cell.',
  'kasl.editor.table.updated': 'Table title changed.',
  'kasl.editor.table.position': 'row {row}, column {column} (of {rows} rows, {columns} columns)',
  'kasl.editor.table.positionMerged':
    'row {row}, column {column} to row {toRow}, column {toColumn} (of {rows} rows, {columns} columns)',
  'kasl.editor.table.rowAddedByTab': 'That was the last cell, so a new row was added.',
  'kasl.editor.table.rowAdded': 'Row added.',
  'kasl.editor.table.rowDeleted': 'Row deleted.',
  'kasl.editor.table.columnAdded': 'Column added.',
  'kasl.editor.table.columnDeleted': 'Column deleted.',
  'kasl.editor.table.mergedRight': 'Merged with the cell to the right.',
  'kasl.editor.table.mergedDown': 'Merged with the cell below.',
  'kasl.editor.table.mergedSelected': 'Selected cells merged.',
  'kasl.editor.table.split': 'Cell split.',
  'kasl.editor.table.headerRowToggled': 'Toggled header cells in the first row.',
  'kasl.editor.table.headerColumnToggled': 'Toggled header cells in the first column.',
  'kasl.editor.table.deleted': 'Table deleted.',

  'kasl.editor.image.insertTitle': 'Insert image',
  'kasl.editor.image.editTitle': 'Edit image description',
  'kasl.editor.image.fileLabel': 'Image file',
  'kasl.editor.image.fileName': 'File: {name}',
  'kasl.editor.image.fileRequired': 'Upload an image file first.',
  'kasl.editor.image.replacePrefilled':
    'The description from the pasted original ("{alt}") has been filled in as alternative text. After uploading the image, check that it fits, then edit it or choose another description option.',
  'kasl.editor.image.inserted': 'Image inserted.',
  'kasl.editor.image.updated': 'Image description changed.',
  'kasl.editor.image.edit': 'Edit image description',
  'kasl.editor.image.alt': 'Image, {description}',
  'kasl.editor.image.described': 'description: {alt}',
  'kasl.editor.image.decorative': 'decorative image',
  'kasl.editor.image.requested': 'description requested (cannot be published)',
  'kasl.editor.image.noDescription': 'no description (cannot be saved)',
  'kasl.editor.image.hasLongDescription': 'has the image content as text',
  'kasl.editor.image.loadFailed': 'Could not load the image. Trying again shortly.',
  'kasl.editor.image.selected':
    'Image selected. {description}. Press Enter to edit the description.',
  'kasl.editor.missingImage.text':
    'An image that could not be pasted was here. Select it and press Enter to upload an image in its place, or delete it.',
  'kasl.editor.missingImage.textWithAlt':
    'An image that could not be pasted was here (original description: {alt}). Select it and press Enter to upload an image in its place, or delete it.',
  'kasl.editor.missingImage.copying':
    'An image copied from another post. A copy for this post is being made; the image will appear here when it is ready.',
  'kasl.editor.missingImage.copyFailed':
    'An image copied from another post, but a copy for this post could not be made (images that are not published, that you cannot view, or that are reported or quarantined are not copied). Select it and press Enter to upload an image in its place, or delete it.',
  'kasl.editor.missingImage.originalAlt': '(original description: {alt})',
  'kasl.editor.missingImage.selected':
    'Image placeholder selected. Press Enter to upload an image in its place, or Delete to remove it.',

  'kasl.editor.video.insertTitle': 'Insert video',
  'kasl.editor.video.editTitle': 'Edit video details',
  'kasl.editor.video.providerLabel': 'Video source',
  'kasl.editor.video.idLabel': 'Video address or id',
  'kasl.editor.video.idHelp':
    'Paste the address of the video page, or type the id only. A live broadcast in progress cannot be inserted; insert the replay address after it ends.',
  'kasl.editor.video.idInvalid':
    'The video address or id could not be recognised. Please check it.',
  'kasl.editor.video.titleLabel': 'Video title',
  'kasl.editor.video.titleHelp': 'Screen readers find the video by this name.',
  'kasl.editor.video.titleRequired': 'Enter a title for the video.',
  'kasl.editor.video.titleTooLong': 'The title can be up to 200 characters.',
  'kasl.editor.video.soundLabel': 'Sound',
  'kasl.editor.video.soundHelp':
    'People who cannot hear the sound must still be able to follow the video.',
  'kasl.editor.video.sound.speech': 'Has speech',
  'kasl.editor.video.sound.music': 'Music or sound effects only',
  'kasl.editor.video.sound.musicHelp':
    'The public page also shows "The sound of this video is background music only".',
  'kasl.editor.video.sound.none': 'No sound',
  'kasl.editor.video.soundRequired': 'Choose the sound of the video.',
  'kasl.editor.video.captionsLabel': 'I have checked that the video has captions',
  'kasl.editor.video.captionsHelp': 'A video with speech can be inserted only if it has captions.',
  'kasl.editor.video.captionsHelp.advice':
    'With captions, people who cannot hear can follow what is said. You can insert the video without captions.',
  'kasl.editor.video.captionsHelp.more':
    'Tick this for automatic captions only after reviewing and correcting them. A transcript alone does not replace captions.',
  'kasl.editor.video.captionsRequired':
    'Confirm that the video has captions. If it has none, add captions before inserting it.',
  'kasl.editor.video.descriptionLabel': 'Audio description',
  'kasl.editor.video.descriptionHelp':
    'People who cannot see the screen must still get the information shown only on screen.',
  'kasl.editor.video.description.noneNeeded':
    'Not needed (all important information is in the soundtrack)',
  'kasl.editor.video.description.noneNeededHelp':
    "Listen without watching. If any of these appear only on screen, this is not the right choice: the speaker's name or affiliation, phone numbers, dates, places or addresses, tables or charts, silent actions or demonstrations.",
  'kasl.editor.video.description.talkingHead':
    'One person speaks in front of the same background from start to end (no slides, scene changes or other speakers)',
  'kasl.editor.video.description.talkingHeadHelp':
    'If two or more people appear and their names are shown only on screen, choose "Description is in the soundtrack" or "Separate described version". Name the speaker and place in the transcript.',
  'kasl.editor.video.description.inAudio': 'Description is in the soundtrack',
  'kasl.editor.video.description.inAudioHelp':
    'Choose this if the text and actions on screen were read out while filming or editing. New videos made this way need no separate described version.',
  'kasl.editor.video.description.separate': 'Separate described version',
  'kasl.editor.video.description.separateHelp':
    'Upload a version with descriptions recorded in the pauses, then enter its address.',
  'kasl.editor.video.descriptionRequired': 'Choose one of the audio description options.',
  'kasl.editor.video.describedLabel': 'Described version address or id',
  'kasl.editor.video.describedHelp':
    'Paste the address of the described version uploaded to an allowed source. The public page links to it.',
  'kasl.editor.video.describedInvalid':
    'The described version address or id could not be recognised. Check that it comes from an allowed source.',
  'kasl.editor.video.describedSame':
    'The described version is the same video. If the description is already in the soundtrack, choose "Description is in the soundtrack".',
  'kasl.editor.video.describedCaptionsLabel':
    'I have checked that the described version has captions',
  'kasl.editor.video.describedCaptionsRequired':
    'Confirm that the described version also has captions.',
  'kasl.editor.video.transcriptLabel': 'Transcript',
  'kasl.editor.video.transcriptHelp':
    'Shown below the video. Include the dialogue and who speaks, sound effects and music, and anything shown only on screen.',
  'kasl.editor.video.transcriptHelp.more':
    'For a video without sound or with music only, describe what is on screen. For a single speaker, name the speaker and the place.',
  'kasl.editor.video.transcriptRequired':
    'Enter a transcript. Videos without speech or with a single speaker need one.',
  'kasl.editor.video.inserted': 'Video inserted.',
  'kasl.editor.video.updated': 'Video details changed.',
  'kasl.editor.video.edit': 'Edit video details',
  'kasl.editor.video.summary': 'Video ({title}, {provider} {id}): {sound}, {transcript}',
  'kasl.editor.video.summaryProblem': '{summary}. Needs fixing',
  'kasl.editor.video.untitled': 'untitled',
  'kasl.editor.video.state.speech': 'speech with captions',
  'kasl.editor.video.state.speechNoCaptions': 'speech, captions not confirmed',
  'kasl.editor.video.state.music': 'music or effects only',
  'kasl.editor.video.state.none': 'no sound',
  'kasl.editor.video.state.noSound': 'sound not chosen',
  'kasl.editor.video.transcriptYes': 'has a transcript',
  'kasl.editor.video.transcriptNo': 'no transcript',
  'kasl.editor.video.selected': 'Video selected. {description}. Press Enter to edit the details.',

  'kasl.editor.paste.heading': 'Last paste result',
  'kasl.editor.paste.close': 'Close',
  'kasl.editor.paste.closeNamed': 'Close last paste result',
  'kasl.editor.paste.done': 'Pasted.',
  'kasl.editor.paste.doneFrom': 'Pasted content copied from {source}.',
  'kasl.editor.paste.source.word': 'Word',
  'kasl.editor.paste.source.wordOnline': 'Word (web)',
  'kasl.editor.paste.source.excel': 'Excel',
  'kasl.editor.paste.source.hwp': 'Hangul (HWP)',
  'kasl.editor.paste.source.gdocs': 'Google Docs',
  'kasl.editor.paste.source.gsheets': 'Google Sheets',
  'kasl.editor.paste.tsvTables': {
    one: 'Tab-separated lines were inserted as {count} table.',
    other: 'Tab-separated lines were inserted as {count} tables.',
  },
  'kasl.editor.paste.tablesNeedTitle': {
    one: '{count} table needs a title. Press Alt+Enter inside the table.',
    other: '{count} tables need a title. Press Alt+Enter inside each table.',
  },
  'kasl.editor.paste.captionsAdopted': {
    one: '{count} table uses the adjacent caption paragraph as its title.',
    other: '{count} tables use the adjacent caption paragraph as their title.',
  },
  'kasl.editor.paste.headerRowsSet': {
    one: 'The first row of {count} table was made a header row. Change it if that is wrong.',
    other: 'The first row of {count} tables was made a header row. Change it if that is wrong.',
  },
  'kasl.editor.paste.nestedTables': {
    one: '{count} nested table was flattened into text.',
    other: '{count} nested tables were flattened into text.',
  },
  'kasl.editor.paste.singleCellTables': {
    one: '{count} single-cell table was inserted as paragraphs.',
    other: '{count} single-cell tables were inserted as paragraphs.',
  },
  'kasl.editor.paste.imagesDropped': {
    one: '{count} image could not be pasted. A placeholder marks its place; upload an image to replace it.',
    other:
      '{count} images could not be pasted. Placeholders mark their places; upload images to replace them.',
  },
  'kasl.editor.paste.imagesOmitted': {
    one: '{count} image was left out. Images cannot be used in this text.',
    other: '{count} images were left out. Images cannot be used in this text.',
  },
  'kasl.editor.paste.imagesToCopy': {
    one: 'A copy of {count} image from another post is being made for this post. You will be told when it is done.',
    other:
      'Copies of {count} images from other posts are being made for this post. You will be told when they are done.',
  },
  'kasl.editor.paste.copyDone': {
    one: '{count} image from another post was inserted as a copy for this post. It is managed separately from the original, so check that its description fits this post.',
    other:
      '{count} images from other posts were inserted as copies for this post. They are managed separately from the originals, so check that their descriptions fit this post.',
  },
  'kasl.editor.paste.copyFailed': {
    one: 'A copy of {count} image from another post could not be made, so a placeholder was left. Upload an image to replace it.',
    other:
      'Copies of {count} images from other posts could not be made, so placeholders were left. Upload images to replace them.',
  },
  'kasl.editor.paste.copyTooMany': {
    one: 'Copies are made for up to {max} images at a time. {count} more image was left as a placeholder; paste it again separately or upload an image to replace it.',
    other:
      'Copies are made for up to {max} images at a time. {count} more images were left as placeholders; paste them again separately or upload images to replace them.',
  },
  'kasl.editor.paste.copyError':
    'Could not make image copies. Paste again shortly, or upload images from the placeholders.',
  'kasl.editor.paste.colorsDropped': {
    one: 'A low-contrast text colour was removed in {count} place.',
    other: 'Low-contrast text colours were removed in {count} places.',
  },
  'kasl.editor.paste.headingMove': 'heading {from} → {to}',
  'kasl.editor.paste.headingsMapped': 'Heading levels were adjusted: {list}.',
  'kasl.editor.paste.headingsMerged':
    'There were too many levels, so some were merged into minor headings.',
  'kasl.editor.paste.fakeHeadings': {
    one: '{count} bold paragraph that looks like a heading was inserted as a paragraph. If it is a heading, choose a heading level in Paragraph style.',
    other:
      '{count} bold paragraphs that look like headings were inserted as paragraphs. If they are headings, choose heading levels in Paragraph style.',
  },
  'kasl.editor.paste.listsTypeUnknown': {
    one: '{count} list was inserted as a bulleted list because its numbering style is unknown.',
    other:
      '{count} lists were inserted as bulleted lists because their numbering style is unknown.',
  },
  'kasl.editor.paste.listsRenumbered': {
    one: 'The numbering of {count} list (such as a, b, c or ①) was changed to 1, 2, 3. If your text refers to an item by its number, check it.',
    other:
      'The numbering of {count} lists (such as a, b, c or ①) was changed to 1, 2, 3. If your text refers to an item by its number, check it.',
  },
  'kasl.editor.paste.linksUnwrapped': {
    one: '{count} unusable link was reduced to its text.',
    other: '{count} unusable links were reduced to their text.',
  },
  'kasl.editor.paste.supSub': {
    one: 'Superscript or subscript in {count} place became normal text.',
    other: 'Superscript or subscript in {count} places became normal text.',
  },
  'kasl.editor.paste.imageFiles':
    'Uploading the first of {count} image files from the clipboard. Enter a description after it uploads.',
  'kasl.editor.drop.heading': 'Last drop result',
  'kasl.editor.drop.closeNamed': 'Close last drop result',
  'kasl.editor.drop.imageFiles':
    'Uploading the first of {count} dropped image files. Enter a description after it uploads.',
  'kasl.editor.drop.filesRefused': {
    one: '{count} file that is not an image was left out. Only image files can be dropped into this text.',
    other:
      '{count} files that are not images were left out. Only image files can be dropped into this text.',
  },
  'kasl.editor.drop.noFiles': {
    one: '{count} file was left out. Files cannot be added to this text.',
    other: '{count} files were left out. Files cannot be added to this text.',
  },

  'kasl.editor.issues.heading.none': 'Checks before saving: no problems found',
  'kasl.editor.issues.heading.empty': 'Checks before saving: they run once you write the body',
  'kasl.editor.issues.heading.errors': 'Checks before saving: {errors} must be fixed to save',
  'kasl.editor.issues.heading.warnings': 'Checks before saving: {warnings} worth checking',
  'kasl.editor.issues.heading.both':
    'Checks before saving: {errors} must be fixed to save, {warnings} worth checking',
  'kasl.editor.issues.error': 'Error (blocks saving)',
  'kasl.editor.issues.warning': 'Warning',
  'kasl.editor.issues.goTo': 'Go to that place',
  'kasl.editor.issues.goToNamed': 'Go to that place: {message}',
  'kasl.editor.issues.moved': 'Moved to that place in the content. {where}',
  'kasl.editor.issues.subject': 'Checks before saving',
  'kasl.editor.manual.summary': 'Accessibility checks to do yourself ({count} items)',
  'kasl.editor.manual.intro':
    'The automatic check cannot find every web accessibility problem. Before saving, open “Accessibility checks to do yourself” and check the items yourself.',
  'kasl.editor.manual.altMeaning': 'Image descriptions alone tell what each image means',
  'kasl.editor.manual.altMeaning.subject': 'Meaning of image descriptions',
  'kasl.editor.manual.altMeaning.why':
    'People who cannot see an image learn what it shows from the description their screen reader reads aloud. If the description is missing details or wrong, they cannot get the information in the image.',
  'kasl.editor.manual.altMeaning.how':
    'Read only the description, without looking at the image. It should tell you the same thing as seeing the image. Also check that no image set to "Decorative image" carries content.',
  'kasl.editor.manual.altMeaning.fix':
    'Select the image in the body and press Enter, or press "Edit image description" below the image, and enter what the image conveys. If the image has text or a diagram, enter that content in "Image content as text" too.',
  'kasl.editor.manual.altMeaning.good':
    'About 30 residents planting trees in the square outside City Hall',
  'kasl.editor.manual.altMeaning.bad': 'Event photo',
  'kasl.editor.manual.fakeStructure':
    'No headings faked with bold text and no lists faked with "-"',
  'kasl.editor.manual.fakeStructure.subject': 'Headings and lists',
  'kasl.editor.manual.fakeStructure.why':
    'Screen reader users list the headings and jump straight to the part they need. Text that is only bold is not announced as a heading, so they have to listen from the beginning to find it. Lines starting with "-" are not announced as a list either, nor is the number of items.',
  'kasl.editor.manual.fakeStructure.how':
    'Put the cursor on a line that looks like a heading and check "Paragraph style" under "{format}" in the toolbar. If it says "Body text", the heading is faked. Also look for lists where "-" was typed by hand.',
  'kasl.editor.manual.fakeStructure.fix':
    'For a heading, choose main heading, subheading or minor heading in "Paragraph style" under "{format}" in the toolbar. For a list, delete the typed "-" and press "Bulleted list" or "Numbered list", also under "{format}".',
  'kasl.editor.manual.fakeStructure.good':
    '"How to apply" set to main heading under "Paragraph style"',
  'kasl.editor.manual.fakeStructure.bad': '"How to apply" left as body text and only made bold',
  'kasl.editor.manual.sensory':
    'Nothing is pointed to only by shape or position, such as "the table on the right" or "the red text"',
  'kasl.editor.manual.sensory.subject': 'Words that point by shape or position',
  'kasl.editor.manual.sensory.why':
    'People who cannot see the screen do not know shapes or positions, and people who have trouble telling colours apart cannot tell which text is "the red text". On narrow screens such as phones, the position of content can also change.',
  'kasl.editor.manual.sensory.how':
    'Look for words about position, shape or colour in the body, such as "right", "below", "round" or "red". It should still be clear what is meant when you read the sentence without them.',
  'kasl.editor.manual.sensory.fix':
    'Write the title or name of the thing you are pointing to. Words about position or colour are fine as long as the name is there too.',
  'kasl.editor.manual.sensory.good': 'Check the amount in the table "2026 participation fees".',
  'kasl.editor.manual.sensory.bad': 'Check the amount in the table on the right.',
  'kasl.editor.manual.colorOnly': 'Colour is not the only way meaning is shown',
  'kasl.editor.manual.colorOnly.subject': 'Meaning shown by colour',
  'kasl.editor.manual.colorOnly.why':
    'People who have trouble telling colours apart, and people reading a black and white print, cannot see the difference in colour. Screen readers do not usually announce text colour either.',
  'kasl.editor.manual.colorOnly.how':
    'Read the body as if all the text were black. You should still be able to tell what the colours meant, such as which items are closed or which things to bring are required.',
  'kasl.editor.manual.colorOnly.fix':
    'Say what the colour means in words or symbols too. Use colour only for emphasis.',
  'kasl.editor.manual.colorOnly.good':
    'A closed date shown in red with the word "Closed" next to it',
  'kasl.editor.manual.colorOnly.bad': 'A closed date shown only in red',
  'kasl.editor.manual.textImage': 'No text is put in as an image',
  'kasl.editor.manual.textImage.subject': 'Images that contain text',
  'kasl.editor.manual.textImage.why':
    'Text in an image blurs when enlarged, and people with low vision cannot change its font or colours to make it easier to read. Screen readers cannot read text inside an image.',
  'kasl.editor.manual.textImage.how':
    'Check whether a notice, table or poster was put in the body as an image. Text that is part of a logo or brand name may stay in an image.',
  'kasl.editor.manual.textImage.fix':
    'Write the text from the image as text in the body, and make tables with "Insert table" under "{insert}" in the toolbar. If the image itself should be shown, as with a poster, write the same content in the body too.',
  'kasl.editor.manual.textImage.good':
    'The date and place of the event written in the body, together with the poster image',
  'kasl.editor.manual.textImage.bad':
    'Only a poster image that has the date and place of the event on it',
  'kasl.editor.manual.descriptive': 'Headings and link text make sense on their own',
  'kasl.editor.manual.descriptive.subject': 'Headings and link text',
  'kasl.editor.manual.descriptive.why':
    'Screen reader users often list only the headings or links and choose where to go. If all they hear is "Information" or "Here", they cannot tell what the content is or where the link goes.',
  'kasl.editor.manual.descriptive.how':
    'Read only the headings and link text in order. Each heading should tell what follows, and each link text should tell where the link goes. A link may stay as it is if the rest of its sentence makes clear where it goes.',
  'kasl.editor.manual.descriptive.fix':
    'Make headings say specifically what follows. For link text, write the name of the destination or what the link does instead of "Here" or "More".',
  'kasl.editor.manual.descriptive.good': 'Read the 2026 scholarship notice',
  'kasl.editor.manual.descriptive.bad': 'Here, More',
  'kasl.editor.manual.language':
    'Sentences in another language are marked with {icon}"Mark another language" under "{format}" in the toolbar',
  'kasl.editor.manual.language.subject': 'Language of foreign sentences',
  'kasl.editor.manual.language.why':
    'Screen readers choose the pronunciation from the language mark. Without it, a sentence in another language is read with the pronunciation of the body language and is hard for listeners to understand.',
  'kasl.editor.manual.language.how':
    'Look for sentences or paragraphs written in a language other than that of the body. Put the cursor in the text and press "Read current formatting" under "{edit}" in the toolbar to find out which language is marked. Names of people, technical terms and loanwords used as they are in the body language do not need a mark.',
  'kasl.editor.manual.language.fix':
    'Select the text in the other language and choose its language in "Mark another language" under "{format}" in the toolbar.',
  'kasl.editor.manual.language.good': '"안녕하세요" selected and marked as Korean',
  'kasl.editor.manual.language.bad': '"안녕하세요" left without a language mark',
  'kasl.editor.manual.part.criteria': 'Related criteria',
  'kasl.editor.manual.part.why': 'Why to check',
  'kasl.editor.manual.part.how': 'How to check',
  'kasl.editor.manual.part.fix': 'How to fix it',
  'kasl.editor.manual.part.good': 'Good example',
  'kasl.editor.manual.part.bad': 'Bad example',
  'kasl.editor.manual.criterion.kwcag511':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 5.1.1 Appropriate text alternatives',
  'kasl.editor.manual.criterion.kwcag533':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 5.3.3 Clear instructions',
  'kasl.editor.manual.criterion.kwcag541':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 5.4.1 Content perceivable regardless of colour',
  'kasl.editor.manual.criterion.kwcag642':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 6.4.2 Titles and headings',
  'kasl.editor.manual.criterion.kwcag643':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 6.4.3 Appropriate link text',
  'kasl.editor.manual.criterion.kwcag711':
    'Korean Web Content Accessibility Guidelines (KWCAG) {version}, 7.1.1 Default language',
  'kasl.editor.manual.criterion.wcag131':
    'Web Content Accessibility Guidelines (WCAG) {version}, 1.3.1 Info and Relationships',
  'kasl.editor.manual.criterion.wcag145':
    'Web Content Accessibility Guidelines (WCAG) {version}, 1.4.5 Images of Text',
  'kasl.editor.manual.criterion.wcag312':
    'Web Content Accessibility Guidelines (WCAG) {version}, 3.1.2 Language of Parts',
  // 회원 글쓰기의 웹 접근성 안내
  'kasl.editor.advice.level': 'Suggestion',
  'kasl.editor.advice.intro':
    'You can save without changing the items marked “Suggestion”. They help people who listen with a screen reader, cannot hear, or have trouble telling colors apart to read this post.',
  'kasl.editor.advice.manual.summary': 'Check these so that everyone can read your post ({count})',
  'kasl.editor.advice.manual.intro':
    'The automatic check cannot fully confirm that everyone, including screen reader users, can read your post. If you also open “Check these so that everyone can read your post” and check the items, more people can read it.',
  'kasl.editor.advice.tableNoTitle':
    'The table has no title. With a title, people who listen with a screen reader know what the table is about first.',
  'kasl.editor.advice.tableNoHeader':
    'Table “{title}”: there are no header cells. If you make the first row a header row, people who listen with a screen reader can tell what each cell is.',
  'kasl.editor.advice.imageAlt':
    'The alternative text “{alt}” does not say what the image shows. It takes the place of the image for people who cannot see it. Enter what the image conveys.',
  'kasl.editor.advice.colorContrast':
    'The text color {color} is hard to tell from the background (contrast {ratio}:1, recommended {need}:1), so people with low vision may not be able to read it. It changes to the default text color when you save.',
  'kasl.editor.advice.video.title':
    'Video ({title}): there is no title. With a title, screen reader users know what the video is before they play it.',
  'kasl.editor.advice.video.sound':
    'Video ({title}): no sound type is selected. If you select one, we tell you which captions or transcript people who cannot hear need.',
  'kasl.editor.advice.video.captions':
    'Video ({title}): it has speech, but captions are not marked. With captions, people who cannot hear can follow it.',
  'kasl.editor.advice.video.description':
    'Video ({title}): no audio description option is selected. Audio description tells people who cannot see the screen what appears only on screen.',
  'kasl.editor.advice.video.describedSame':
    'Video ({title}): the described version is the same as the main video, so people who cannot see the screen would open the same video again. If the description is in the soundtrack, select “Description is in the soundtrack”.',
  'kasl.editor.advice.video.describedCaptions':
    'Video ({title}): captions are not marked for the described version. With captions, people who cannot hear can watch it too.',
  'kasl.editor.advice.video.transcript':
    'Video ({title}): there is no transcript. With a transcript, people who cannot hear or cannot see the screen can read what is in the video.',
  'kasl.editor.lint.headingSkipped':
    'A heading level was skipped: {heading} follows {previous} ("{text}")',
  'kasl.editor.lint.headingSkippedFirst':
    'The first heading is at the {heading} level. Headings in the content start at the main heading level ("{text}")',
  'kasl.editor.lint.headingEmpty': 'There is an empty heading ({heading}).',
  'kasl.editor.lint.tableNoTitle': 'A table has no title.',
  'kasl.editor.lint.tableSameSummary': 'Table "{title}": the title and the summary are the same.',
  'kasl.editor.lint.tableNoHeader':
    'Table "{title}": there are no header cells. Keep the first row as a header row.',
  'kasl.editor.lint.tableTooLarge':
    'Table "{title}": the table is too large. A table can have up to {rows} rows, {columns} columns and {cells} cells. Split the table.',
  'kasl.editor.lint.image': 'Image: {reason}',
  'kasl.editor.lint.imageRequested':
    'There is an image with a requested description. It can be saved but not published until the description is filled in.',
  'kasl.editor.lint.imageAltRedundant':
    'Image "{alt}": screen readers already announce it as an image, so this repeats it. If being a photo is the point, leave it as it is.',
  'kasl.editor.lint.missingImage':
    'An image placeholder is left over from pasting. Upload an image in its place or delete it.',
  'kasl.editor.lint.video.title':
    'Video ({title}): no title. Press [Go to that place] and enter a title.',
  'kasl.editor.lint.video.titleTooLong': 'Video ({title}): the title can be up to 200 characters.',
  'kasl.editor.lint.video.sound':
    'Video ({title}): the sound is not chosen. Press [Go to that place] and choose speech, music or effects only, or no sound.',
  'kasl.editor.lint.video.captions':
    'Video ({title}): it has speech but the captions are not confirmed. Check the captions and tick the box.',
  'kasl.editor.lint.video.description':
    'Video ({title}): no audio description option is chosen. Press [Go to that place] and choose one.',
  'kasl.editor.lint.video.describedVersion':
    'Video ({title}): the described version address is missing or not recognised.',
  'kasl.editor.lint.video.describedSame':
    'Video ({title}): the described version is the same video. If the description is in the soundtrack, choose "Description is in the soundtrack".',
  'kasl.editor.lint.video.describedCaptions':
    'Video ({title}): the captions of the described version are not confirmed.',
  'kasl.editor.lint.video.transcript':
    'Video ({title}): no transcript. Videos without speech or with a single speaker need one.',
  'kasl.editor.lint.cellBlock':
    'A table cell cannot contain a {kind}. Move it out of the table or delete it.',
  'kasl.editor.lint.cellBlock.heading': 'heading',
  'kasl.editor.lint.cellBlock.blockquote': 'quotation',
  'kasl.editor.lint.cellBlock.rule': 'divider',
  'kasl.editor.lint.cellBlock.video': 'video',
  'kasl.editor.lint.cellBlock.table': 'table',
  'kasl.editor.lint.nestedTable':
    'There is a table inside a table cell. Tables cannot be nested. Move the inner table out of the table.',
  'kasl.editor.lint.linkInvalid':
    'The address of the link "{text}" cannot be used. Change it to an address without spaces that starts with https://, http://, mailto:, tel: or /.',
  'kasl.editor.cell.fixed': 'A table cell can contain only paragraphs, lists and images. {changes}',
  'kasl.editor.cell.fixed.heading': 'The heading was changed to a paragraph.',
  'kasl.editor.cell.fixed.blockquote': 'The quotation was unwrapped.',
  'kasl.editor.cell.fixed.rule': 'The divider was removed.',
  'kasl.editor.cell.fixed.video': 'The video was moved after the table.',
  'kasl.editor.cell.fixed.table': 'The inner table was turned into paragraphs.',
  'kasl.editor.lint.linkVague':
    'The link text "{text}" alone does not say where it goes. Screen reader users often list the links on a page and hear them on their own. Instead of "More", say what the link does. Example: Read the 2026 scholarship notice. If the same sentence already makes the destination clear, you can leave it.',
  'kasl.editor.lint.linkUrlText':
    'The link text is only the address "{text}". Describe in words where the link goes.',
  'kasl.editor.lint.colorContrast':
    'Text colour {color} has a contrast of {ratio}:1, below the required {need}:1.',
  'kasl.editor.lint.fillIn': 'Still to be filled in: {text}',

  'kasl.editor.fillIn.remaining': '[작성 필요] places left: {count}',
  'kasl.editor.fillIn.next': 'Next place',
  'kasl.editor.fillIn.none': 'No "[작성 필요]" (to be filled in) is left.',
  'kasl.editor.fillIn.moved': 'Selected place {index} of {count}: {text}',

  'kasl.editor.group.move': 'Go to',
  'kasl.editor.tool.moveTarget': 'Go to target',
  'kasl.editor.tool.moveTarget.help':
    'Chooses what the previous and next buttons and Alt+PageUp and Alt+PageDown move to (headings, tables, images, check problems). Alt+Shift+PageDown and Alt+Shift+PageUp also change it. Press Enter, Space or Alt+Down Arrow to open the list.',
  'kasl.editor.move.kind.heading': 'heading',
  'kasl.editor.move.kind.table': 'table',
  'kasl.editor.move.kind.image': 'image',
  'kasl.editor.move.kind.issue': 'check problem',
  'kasl.editor.tool.movePrev': 'Previous {kind}',
  'kasl.editor.tool.moveNext': 'Next {kind}',
  'kasl.editor.tool.find': 'Find in body',
  'kasl.editor.move.target':
    'Go to target: {kind}. Alt+PageDown moves to the next {kind}, Alt+PageUp to the previous {kind}.',
  'kasl.editor.move.named': 'Moved to {kind}: {name}.',
  'kasl.editor.move.described': 'Moved to {kind}. {description}',
  'kasl.editor.move.issue': 'Moved to a check problem. {issues}',
  'kasl.editor.move.issueItem': '{level}: {message}',
  'kasl.editor.move.emptyHeading': 'Moved to {kind} with no text.',
  'kasl.editor.move.noneNext': 'No next {kind}.',
  'kasl.editor.move.nonePrev': 'No previous {kind}.',
  'kasl.editor.move.noneAtAll': 'The body has no {kind}.',
  'kasl.editor.find.label': 'Find in body',
  'kasl.editor.find.input': 'Text to find',
  'kasl.editor.find.help':
    'Enter: next, Shift+Enter: previous, Escape: close and keep writing at the found place. Also finds image descriptions and image content text, table titles and summaries, and video titles and transcripts.',
  'kasl.editor.find.prev': 'Previous',
  'kasl.editor.find.prevNamed': 'Previous match',
  'kasl.editor.find.next': 'Next',
  'kasl.editor.find.nextNamed': 'Next match',
  'kasl.editor.find.close': 'Close',
  'kasl.editor.find.closeNamed': 'Close find in body',
  'kasl.editor.find.empty': 'Enter the text to find.',
  'kasl.editor.find.none': 'No matches.',
  'kasl.editor.find.count': '{count} matches',
  'kasl.editor.find.position': '{index}/{count}',
  'kasl.editor.find.status': '{position}, {where}',
  'kasl.editor.find.at': '{position}. {where}: {text}',
  'kasl.editor.find.wrappedNext': 'Reached the end; continued from the beginning.',
  'kasl.editor.find.wrappedPrev': 'Reached the beginning; continued from the end.',
  'kasl.editor.find.in.text': 'found in the body',
  'kasl.editor.find.in.imageAlt': 'found in an image description',
  'kasl.editor.find.in.imageLong': 'found in image content text',
  'kasl.editor.find.in.missingAlt':
    'found in the original description of an image that could not be pasted',
  'kasl.editor.find.in.tableTitle': 'found in a table title',
  'kasl.editor.find.in.tableSummary': 'found in a table summary',
  'kasl.editor.find.in.videoTitle': 'found in a video title',
  'kasl.editor.find.in.videoTranscript': 'found in a video transcript',

  'kasl.editor.help.title': 'Editor keyboard shortcuts',
  'kasl.editor.help.description':
    'On a Mac use Command instead of Ctrl and Option instead of Alt. On keyboards without PageUp and PageDown, use Fn+↑ and Fn+↓. Every function is also in the toolbar.',
  'kasl.editor.help.keyColumn': 'Key',
  'kasl.editor.help.actionColumn': 'Action',
  'kasl.editor.help.toolbar':
    'Go to the toolbar. In the toolbar, move with the up, down, left and right arrow keys, open a list with Enter, Space or Alt+Down Arrow, and press Escape to return.',
  'kasl.editor.help.escape': 'Then press Tab or Shift+Tab to leave the editing area.',
  'kasl.editor.help.readFormat':
    'Read current formatting: paragraph type, bold and italic, text colour, language, link, position in a table',
  'kasl.editor.help.help': 'Open this help',
  'kasl.editor.help.bold': 'Bold',
  'kasl.editor.help.italic': 'Italic',
  'kasl.editor.help.paragraph': 'Change to body text',
  'kasl.editor.help.heading2':
    'Change to a main heading (directly below the page title). Press again for body text',
  'kasl.editor.help.heading3':
    'Change to a subheading (below a main heading). Press again for body text',
  'kasl.editor.help.heading4':
    'Change to a minor heading (below a subheading). Press again for body text',
  'kasl.editor.help.undo': 'Undo',
  'kasl.editor.help.redo': 'Redo',
  'kasl.editor.help.tab': 'Table: next cell (a new row from the last cell). List: indent one level',
  'kasl.editor.help.shiftTab': 'Table: previous cell. List: outdent one level',
  'kasl.editor.help.tableTitle': 'Inside a table: edit the table title and summary',
  'kasl.editor.help.selectCells': 'Inside a table: select several cells',
  'kasl.editor.help.movePrevNext':
    'Previous or next heading, table, image or check problem (whichever is chosen in the toolbar "Go to target"; headings at first)',
  'kasl.editor.help.moveTarget':
    'Change the go-to target (heading → table → image → check problem)',
  'kasl.editor.help.find':
    'Find in the body (including image descriptions, table titles and summaries, video transcripts). Ctrl+F is the browser find',
  'kasl.editor.help.enterOnNode':
    'After selecting an image or video with the arrow keys: edit its description. On an image placeholder: upload an image',
};
