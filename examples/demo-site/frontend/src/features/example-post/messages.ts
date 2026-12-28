import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 견본 게시물(게시물형) 기능의 문구. 키는 `site.example-post.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * 메뉴 이름(`site.example-post.menu`)은 백엔드의 기능 문구 파일(`messages/site/example-post.properties`)과 같은 글로 둔다
 * (메뉴는 서버가 준 이름으로 보인다).
 */
export const koExamplePost = defineMessages({
  // 견본 게시물의 공개 화면
  'site.example-post.public.search': '행사 안내 검색',
  'site.example-post.public.searchLabel': '제목으로 검색',
  'site.example-post.public.searchSubmit': '검색',
  'site.example-post.public.searchTooLong':
    '검색어는 {max}자까지 입력할 수 있습니다. {over}자를 줄여 주세요.',
  'site.example-post.public.total': '모두 {count}건',
  'site.example-post.public.searchTotal': '"{q}" 검색 결과 {count}건',
  'site.example-post.public.summary': '행사 안내 {count}건 가운데 {page}페이지입니다.',
  'site.example-post.public.searchSummary': '"{q}" 검색 결과 {count}건 가운데 {page}페이지입니다.',
  'site.example-post.public.empty': '아직 글이 없습니다.',
  'site.example-post.public.emptySearch': '검색 결과가 없습니다. 다른 검색어로 검색해 보세요.',
  // 마지막 페이지를 넘는 주소(`?page=99`)
  'site.example-post.public.noSuchPage': '없는 페이지입니다.',
  'site.example-post.public.firstPage': '첫 페이지로',
  'site.example-post.public.unpublished': '아직 게시하지 않은 글입니다.',
  'site.example-post.public.views': '조회 {count}',
  'site.example-post.public.backToList': '행사 안내 목록으로',
  'site.example-post.public.publishedAt': '게시일',
  // 행사 날짜와 장소(공개 화면, 미리 보기, 관리자 목록)
  'site.example-post.event.dates': '행사 날짜',
  'site.example-post.event.until': '~',
  'site.example-post.event.venue': '장소',
  'site.example-post.event.datesAndVenue': '행사 날짜와 장소',
  'site.example-post.tags.title': '행사 안내 태그',
  'site.example-post.tags.lead':
    '공개한 글에 붙은 태그입니다. 태그를 선택하면 해당 태그가 붙은 글을 볼 수 있습니다.',
  'site.example-post.tags.empty': '아직 태그가 붙은 글이 없습니다.',
  'site.example-post.tags.count': '{tag} (글 {count}건)',
  'site.example-post.tags.all': '모든 태그 보기',
  'site.example-post.tag.title': '태그: {tag}',
  'site.example-post.tag.total': '"{tag}" 태그가 붙은 글 {count}건',
  'site.example-post.tag.summary': '"{tag}" 태그가 붙은 글 {count}건 가운데 {page}페이지입니다.',

  // 견본 게시물 (게시물형)
  'site.example-post.menu': '행사 안내',
  'site.example-post.kind': '행사 안내',
  'site.example-post.title': '행사 안내',
  // 관리자 화면 머리말: 개발자가 아니라 이 화면을 쓰는 관리자에게 하는 설명이다
  'site.example-post.description':
    '행사 안내를 작성하고 방문자에게 공개하는 곳입니다. 공개한 글은 사이트의 행사 안내 화면에 보입니다.',
  'site.example-post.new': '새 글',
  'site.example-post.new.description':
    '[저장]을 누르면 임시 저장 상태로 저장됩니다. 공개는 저장한 뒤 게시 설정에서 하거나 [저장하고 공개]로 한 번에 합니다.',
  'site.example-post.edit': '행사 안내 편집',
  'site.example-post.preview': '행사 안내 미리 보기',
  'site.example-post.previewOf': '미리 보기: {title}',
  'site.example-post.search': '제목 검색',
  'site.example-post.filter.form': '행사 안내 검색 조건',
  'site.example-post.list.caption': '행사 안내 목록',
  'site.example-post.list.summary': '모두 {total}건. 최근에 만든 글부터 보입니다.',
  'site.example-post.column.status': '공개 상태',
  'site.example-post.column.updatedAt': '수정 일시',
  'site.example-post.field.title': '제목',
  'site.example-post.field.title.required': '제목을 입력해 주세요.',
  'site.example-post.field.startsOn': '행사 시작일',
  'site.example-post.field.startsOn.required': '행사 시작일을 입력해 주세요.',
  'site.example-post.field.endsOn': '행사 종료일',
  'site.example-post.field.endsOn.help': '하루만 여는 행사이면 비워 두세요.',
  'site.example-post.field.endsOn.beforeStart':
    '종료일은 시작일과 같거나 시작일보다 뒤여야 합니다. 종료일을 다시 입력해 주세요.',
  'site.example-post.field.venue': '행사 장소',
  'site.example-post.field.venue.required': '행사 장소를 입력해 주세요.',
  'site.example-post.field.locale': '언어',
  'site.example-post.field.locale.help': '글을 만든 뒤에는 언어를 변경할 수 없습니다.',
  'site.example-post.field.body': '본문',
  'site.example-post.field.attachments': '첨부 파일',
  'site.example-post.field.tags': '태그',
  'site.example-post.action.edit': '편집',
  'site.example-post.action.preview': '미리 보기',
  'site.example-post.action.trash': '휴지통으로',
  'site.example-post.backToList': '목록으로',
  'site.example-post.empty': '아직 글이 없습니다. [새 글]로 첫 글을 작성할 수 있습니다.',
  'site.example-post.emptySearch': '"{q}"에 맞는 글이 없습니다. 검색어를 변경해 주세요.',
  'site.example-post.created':
    '글을 만들었습니다. 아직 임시 저장 상태입니다. 게시 설정의 공개 상태에서 공개할 수 있습니다.',
  'site.example-post.createdPublished': '글을 만들고 공개했습니다. 방문자에게 보입니다.',
  'site.example-post.trashed': '"{title}"을(를) 휴지통으로 옮겼습니다.',
});

export const enExamplePost: Dictionary<typeof koExamplePost> = {
  'site.example-post.public.search': 'Search events',
  'site.example-post.public.searchLabel': 'Search by title',
  'site.example-post.public.searchTooLong':
    'The search can be up to {max} characters. Remove {over}.',
  'site.example-post.public.searchSubmit': 'Search',
  'site.example-post.public.total': { one: '{count} post', other: '{count} posts' },
  'site.example-post.public.searchTotal': {
    one: '{count} result for "{q}"',
    other: '{count} results for "{q}"',
  },
  'site.example-post.public.summary': {
    one: 'Page {page}, {count} event in total.',
    other: 'Page {page}, {count} events in total.',
  },
  'site.example-post.public.searchSummary': {
    one: 'Page {page}, {count} result for "{q}" in total.',
    other: 'Page {page}, {count} results for "{q}" in total.',
  },
  'site.example-post.public.empty': 'There are no posts yet.',
  'site.example-post.public.emptySearch': 'No posts match. Try a different word.',
  'site.example-post.public.noSuchPage': 'There is no such page.',
  'site.example-post.public.firstPage': 'Go to the first page',
  'site.example-post.public.unpublished': 'This post has not been published yet.',
  'site.example-post.public.views': '{count} views',
  'site.example-post.public.backToList': 'Back to events',
  'site.example-post.public.publishedAt': 'Posted',
  'site.example-post.event.dates': 'Event dates',
  'site.example-post.event.until': 'to',
  'site.example-post.event.venue': 'Venue',
  'site.example-post.event.datesAndVenue': 'Event dates and venue',
  'site.example-post.tags.title': 'Event tags',
  'site.example-post.tags.lead': 'Tags on published posts. Choose a tag to see the posts with it.',
  'site.example-post.tags.empty': 'No posts have tags yet.',
  'site.example-post.tags.count': {
    one: '{tag} ({count} post)',
    other: '{tag} ({count} posts)',
  },
  'site.example-post.tags.all': 'See all tags',
  'site.example-post.tag.title': 'Tag: {tag}',
  'site.example-post.tag.total': {
    one: '{count} post tagged "{tag}"',
    other: '{count} posts tagged "{tag}"',
  },
  'site.example-post.tag.summary': {
    one: 'Page {page}, {count} post tagged "{tag}" in total.',
    other: 'Page {page}, {count} posts tagged "{tag}" in total.',
  },

  'site.example-post.menu': 'Events',
  'site.example-post.kind': 'Events',
  'site.example-post.title': 'Events',
  'site.example-post.description':
    'Write event posts here and publish them to visitors. Published posts appear on the events page of the site.',
  'site.example-post.new': 'New post',
  'site.example-post.new.description':
    '[Save] stores a draft. Publish it later under Publishing, or use [Save and publish] to do both at once.',
  'site.example-post.edit': 'Edit event',
  'site.example-post.preview': 'Event preview',
  'site.example-post.previewOf': 'Preview: {title}',
  'site.example-post.search': 'Search by title',
  'site.example-post.filter.form': 'Event filter',
  'site.example-post.list.caption': 'Events',
  'site.example-post.list.summary': {
    one: 'Newest first. {total} post in total.',
    other: 'Newest first. {total} posts in total.',
  },
  'site.example-post.column.status': 'Status',
  'site.example-post.column.updatedAt': 'Last updated',
  'site.example-post.field.title': 'Title',
  'site.example-post.field.title.required': 'Enter a title.',
  'site.example-post.field.startsOn': 'Event start date',
  'site.example-post.field.startsOn.required': 'Enter the start date of the event.',
  'site.example-post.field.endsOn': 'Event end date',
  'site.example-post.field.endsOn.help': 'Leave this empty for a one-day event.',
  'site.example-post.field.endsOn.beforeStart':
    'The end date must be the same as or after the start date. Enter the end date again.',
  'site.example-post.field.venue': 'Event venue',
  'site.example-post.field.venue.required': 'Enter the venue of the event.',
  'site.example-post.field.locale': 'Language',
  'site.example-post.field.locale.help':
    'The language cannot be changed after the post is created.',
  'site.example-post.field.body': 'Body',
  'site.example-post.field.attachments': 'Attachments',
  'site.example-post.field.tags': 'Tags',
  'site.example-post.action.edit': 'Edit',
  'site.example-post.action.preview': 'Preview',
  'site.example-post.action.trash': 'Move to trash',
  'site.example-post.backToList': 'Back to list',
  'site.example-post.empty': 'There are no posts yet. Use [New post] to write the first one.',
  'site.example-post.emptySearch': 'No posts match "{q}". Try a different search.',
  'site.example-post.created':
    'The post was created as a draft. You can publish it under Publishing.',
  'site.example-post.createdPublished':
    'The post was created and published. Visitors can see it now.',
  'site.example-post.trashed': '"{title}" was moved to the trash.',
};
