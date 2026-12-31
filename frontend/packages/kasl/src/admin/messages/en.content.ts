import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koContent } from './ko.content.ts';

/** 콘텐츠 관리 부품과 휴지통 화면의 문구(영어). */
export const enContent: Dictionary<typeof koContent> = {
  'kasl.dateTime.date': 'Date',
  'kasl.dateTime.time': 'Time',
  'kasl.dateTime.date.required': 'Enter the date.',
  'kasl.dateTime.time.required': 'Enter the time.',
  'kasl.dateTime.date.partial': 'Enter the year, month, and day.',
  'kasl.dateTime.time.partial': 'Complete the time, including AM or PM if the field shows it.',
  'kasl.dateTime.now': 'Now',
  'kasl.dateTime.nowOf': 'Now: enter the current date and time for {label}',
  'kasl.dateTime.nowFilled': '{label}: entered {at}',
  'kasl.unit.people': 'people',
  'kasl.unit.days': 'days',
  'kasl.content.working': 'Working…',

  'kasl.content.locale.column': 'Language',
  'kasl.content.locale.filter': 'Language',
  'kasl.content.locale.all': 'All languages',
  'kasl.content.locale.disabled': '{language} (turned off)',
  'kasl.content.locale.disabledHelp':
    'A turned-off language is one removed from the site languages. Posts in it are hidden from visitors but are kept, not deleted. To show them again, ask the operator to add the language back to the site languages.',

  'kasl.content.body.noImageToDescribe':
    'No image in the body needs a description. Check the other image fields, such as the cover image.',

  'kasl.content.publish.heading': 'Publish status',
  'kasl.content.publish.draftNote': 'Not visible to visitors yet.',
  'kasl.content.publish.hiddenNote':
    'This post was unpublished. It is not visible to visitors. Images can remain for up to 1 day in the browsers of people who already saw them, and previews of links already shared and search results can remain for some time. If they must be removed urgently, ask that service, such as KakaoTalk or the search engine, to delete them.',
  'kasl.content.publish.publishedAt': 'Published {at}',
  'kasl.content.publish.scheduledAt': 'Scheduled for {at}',
  'kasl.content.publish.noPermission': 'You do not have permission to change the publish status.',
  'kasl.content.publish.saveFirst':
    'You have unsaved changes. Save first, then change the publish status.',
  'kasl.content.publish.action.publish': 'Publish',
  'kasl.content.publish.action.publishNow': 'Publish now',
  'kasl.content.publish.action.republish': 'Publish again',
  'kasl.content.publish.action.schedule': 'Schedule',
  'kasl.content.publish.action.reschedule': 'Change scheduled time',
  'kasl.content.publish.action.unschedule': 'Cancel schedule',
  'kasl.content.publish.action.hide': 'Hide',
  'kasl.content.publish.action.toDraft': 'Revert to draft',
  'kasl.content.publish.done.published': 'Published. It is now visible to visitors.',
  'kasl.content.publish.viewPublic': 'View on the website',
  'kasl.content.publish.viewPublic.newWindow': 'View on the website (new window)',
  'kasl.content.publish.done.scheduled': 'Scheduled to be published at {at}.',
  'kasl.content.publish.done.hidden': 'Hidden. It is no longer visible to visitors.',
  'kasl.content.publish.done.unscheduled': 'Schedule cancelled. The post is a draft.',
  'kasl.content.publish.done.draft': 'Reverted to draft. It is not visible to visitors.',
  'kasl.content.publish.missingDescriptions':
    '{count} image(s) need a description. Fill them in before publishing.',
  'kasl.content.publish.descriptionRequired':
    'Could not publish: {count} image(s) need a description. Fill in the descriptions, save, then publish again.',
  'kasl.content.publish.descriptionRequired.unknown':
    'This cannot be published because some images need a description. Fill in the descriptions, save, then try again.',
  'kasl.content.publish.goToImages': 'Go to that image',
  'kasl.content.publish.schedule.legend': 'Scheduled publish time',
  'kasl.content.publish.schedule.help':
    'Korea Standard Time (KST). The post is published automatically at that time. If images still need a description then, it is not published.',
  'kasl.content.publish.schedule.submit': 'Schedule',
  'kasl.content.publish.schedule.dateRequired': 'Please enter the date to publish.',
  'kasl.content.publish.schedule.timeRequired': 'Please enter the time to publish.',
  'kasl.content.publish.schedule.invalid':
    'That date does not exist. Please check the date. (e.g. 2026-12-01)',
  'kasl.content.publish.schedule.past':
    'That time has already passed. Enter a time in the future. (Korea Standard Time)',

  'kasl.content.conflict.title': 'Another administrator changed this first.',
  'kasl.content.conflict.body':
    'You cannot save or change the status with what is on screen. Reloading the latest version discards what you entered here, so copy anything you need first.',
  'kasl.content.conflict.status':
    'Press [Reload the latest version] near the top of this screen to be able to save again. What you entered here will be discarded, so copy anything you need first.',
  'kasl.content.conflict.reload': 'Reload the latest version',

  'kasl.content.leave.title': 'You have unsaved changes',
  'kasl.content.leave.body': 'If you leave this page, what you entered will be lost.',
  'kasl.content.leave.confirm': 'Leave without saving',
  'kasl.content.leave.cancel': 'Keep editing',

  // 편집 화면 배치·요약 줄·저장하고 공개
  'kasl.content.layout.aside': 'Publishing',
  'kasl.content.summary.status': 'Status',
  'kasl.content.summary.new': 'New (not saved yet)',
  'kasl.content.summary.language': 'Language',
  'kasl.content.summary.savedAt': 'Last saved',
  'kasl.content.save.andPublish': 'Save and publish',
  'kasl.content.save.savedAndPublished': 'Saved and published at {time}.',
  'kasl.content.save.savedNotPublished': 'Saved, but could not publish. {reason}',
  'kasl.content.save.backToList': 'Back to list',
  'kasl.content.save.backToDetail': 'Back to details',
  'kasl.content.save.backToOriginal': 'Back to original',
  'kasl.content.save.action': 'Save',
  'kasl.content.save.saving': 'Saving…',
  'kasl.content.save.noPermission': 'You do not have permission to edit, so you cannot save.',
  'kasl.content.save.publishedNeedsDescription':
    'A published post cannot contain images without a finished description. Enter the description, or revert the post to draft and then request one.',
  'kasl.content.save.publishedNeedsDescription.count':
    'This was not saved: a published post cannot contain images with a requested description ({count}). Enter the description, or revert the post to draft and then request one.',

  'kasl.content.trash.title': 'Move to trash',
  'kasl.content.trash.body':
    '"{name}" will be moved to the trash. If it is published, it will be unpublished. You can restore it from the trash; after the retention period it is deleted permanently.',
  'kasl.content.trash.confirm': 'Move to trash',

  'kasl.content.reorder.failed': 'The order could not be saved and was put back.',
  'kasl.content.reorder.stale': 'Items were added or removed in the meantime.',
  'kasl.content.reorder.reloaded': 'The list was reloaded; check it and move the item again.',

  'kasl.content.list.search': 'Search',

  'kasl.content.attachments.listLabel': '{label} order',
  'kasl.content.attachments.loadingRule': 'Loading the {label} field',
  'kasl.content.attachments.ruleError': 'Could not load the {label} field',
  'kasl.content.attachments.unknownRule':
    '{label}: the document rule "{place}" is not defined, so files cannot be uploaded. Please tell the operator.',
  'kasl.content.image.loadingSlot': 'Loading the {label} field',
  'kasl.content.image.slotError': 'Could not load the {label} field',
  'kasl.content.image.unknownSlot':
    '{label}: the image slot "{slot}" is not defined, so images cannot be uploaded. Please tell the operator.',
  'kasl.content.image.unavailable':
    'Image processing is unavailable right now, so new images may not upload. If this continues, please tell the operator.',

  'kasl.content.preview.label': 'Preview',
  'kasl.content.preview.body':
    'This is how visitors will see it. Only administrators can see this page.',
  'kasl.content.preview.note.draft': 'It is a draft, so visitors cannot see it now.',
  'kasl.content.preview.note.scheduled':
    'It is scheduled, so visitors cannot see it before the scheduled time.',
  'kasl.content.preview.note.published': 'It is published. Visitors see the saved content now.',
  'kasl.content.preview.note.hidden': 'It is hidden, so visitors cannot see it now.',
  'kasl.content.preview.expiry':
    'Image and attachment addresses here are temporary (about 10 minutes). If an image does not show or a file does not open, refresh.',
  'kasl.content.preview.back': 'Back to editing',
  'kasl.content.preview.refresh': 'Refresh preview',
  'kasl.content.preview.attachments': 'Attachments',

  'kasl.trash.title': 'Trash',
  'kasl.trash.description':
    'Deleted posts are kept here. You only see the kinds you have permission to delete. They are deleted permanently after the date shown.',
  'kasl.trash.caption': 'Posts in the trash',
  'kasl.trash.summary': '{total} in total, most recently deleted first.',
  'kasl.trash.column.title': 'Title',
  'kasl.trash.column.type': 'Kind',
  'kasl.trash.column.deletedBy': 'Deleted by',
  'kasl.trash.column.deletedAt': 'Deleted at',
  'kasl.trash.column.purgeAt': 'Permanent deletion on',
  'kasl.trash.deletedBy.unknown': 'Unknown',
  'kasl.trash.deletedBy.me': '{name} (me)',
  'kasl.trash.deletedBy.admin': 'Administrator #{id}',
  'kasl.trash.filter.label': 'Kind',
  'kasl.trash.filter.all': 'All',
  'kasl.trash.filter.option': '{label} ({count})',
  'kasl.trash.filter.showAll': 'Show all kinds',
  'kasl.trash.filter.showAllLocales': 'Show all languages',
  'kasl.trash.empty': 'The trash is empty',
  'kasl.trash.emptyBody':
    'Deleted posts are moved here and can be restored during the retention period.',
  'kasl.trash.emptyType': 'No "{typeName}" posts in the trash',
  'kasl.trash.emptyLocale': 'No posts in {language} in the trash',
  'kasl.trash.restore.action': 'Restore',
  'kasl.trash.restore.done': '"{title}" was restored. It is not published yet.',
  // Types without a published or hidden state (popup zone, banners, comments): visible again once restored
  'kasl.trash.restore.body.live':
    'Restores "{title}". This type has no published or hidden state, so it becomes visible to visitors again as it was before deletion. Items with a display period are shown only within that period.',
  'kasl.trash.restore.done.live': 'Restored "{title}". It may be visible to visitors again.',
  'kasl.trash.restore.conflict':
    'Another post already uses the same unique value, so this cannot be restored.',
  'kasl.trash.restore.doneWithSlug':
    '"{title}" was restored with the post address {slug}. It is not published yet.',
  'kasl.trash.restore.doneWithSlug.live':
    'Restored "{title}" with the post address {slug}. It may be visible to visitors again.',
  'kasl.trash.slug.title': 'Restore with a different post address',
  'kasl.trash.slug.body':
    'Another post now uses the post address of "{title}" ({slug}), so it cannot be restored as it is. Enter a different post address to restore it with that address.',
  'kasl.trash.slug.bodyUnknown':
    'Another post now uses the post address of "{title}", so it cannot be restored as it is. Enter a different post address to restore it with that address.',
  'kasl.trash.slug.label': 'Post address to restore with',
  'kasl.trash.slug.help':
    'Up to 100 characters: lowercase letters and digits, with hyphens between them. Example: notice-2',
  'kasl.trash.slug.confirm': 'Restore with this address',
  'kasl.trash.slug.required': 'Enter a post address.',
  'kasl.trash.slug.invalid':
    'Use up to 100 lowercase letters and digits, with hyphens between them.',
  'kasl.trash.slug.taken': '{slug} is also used by another post. Enter a different post address.',
  'kasl.trash.purge.action': 'Delete permanently',
  'kasl.trash.purge.body':
    '"{title}" will be deleted permanently, together with its files. This cannot be undone. Images can remain for up to 1 day in the browsers of people who already saw them.',
  'kasl.trash.purge.done': '"{title}" was deleted permanently.',
  'kasl.trash.purge.held':
    '"{title}" or a comment on it has a report being handled, so its content was kept. It is deleted permanently once the reports are closed.',
  'kasl.trash.retention.REASON_REQUIRED': 'On hold (Other)',
  'kasl.trash.retention.link': 'View legal holds',
  'kasl.trash.retention.reasonBody':
    '"{title}" has a hold based on "Other". It may be needed for an ongoing dispute or inquiry. To delete it anyway, give a reason. It is kept in the audit log and cannot be undone.',
  'kasl.trash.purgeHeld': 'Kept while deletion is on hold',
  'kasl.trash.gone':
    '"{title}" has already been restored or deleted and is no longer in the trash. The list was reloaded.',
  // Tags field
  'kasl.content.tags.help':
    'Type a tag and press Enter or [Add tag], or pick one from the list. Separate several tags with commas to add them at once. Up to {max} tags, {length} characters each.',
  'kasl.content.tags.add': 'Add tag',
  'kasl.content.tags.none': 'No tags yet.',
  'kasl.content.tags.listLabel': '{count} {label}',
  'kasl.content.tags.remove': 'Remove {tag}',
  'kasl.content.tags.added': 'Tags added: {tags}',
  'kasl.content.tags.removed': 'Tag {tag} removed.',
  'kasl.content.tags.already': 'That tag is already added.',
  'kasl.content.tags.tooLong': 'A tag can be up to {max} characters. Shorten it and add it again.',
  'kasl.content.tags.tooMany': 'A post can have up to {max} tags. Remove another tag first.',
  'kasl.content.tags.invalidChar':
    'Tags cannot contain / \\ ? # %. Remove them and add the tag again.',
};
