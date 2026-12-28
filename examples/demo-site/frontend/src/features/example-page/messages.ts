import { type Dictionary, defineMessages } from '@isaacwell/kasl/headless';

/*
 * 견본 페이지(단일 페이지형) 기능의 문구. 키는 `site.example-page.`로 시작한다. `src/i18n.ts`가 사이트 공통 사전과 합친다.
 * 메뉴 이름(`site.example-page.menu`)은 백엔드의 기능 문구 파일(`messages/site/example-page.properties`)과 같은 글로 둔다
 * (메뉴는 서버가 준 이름으로 보인다).
 */
export const koExamplePage = defineMessages({
  // 견본 페이지 (단일 페이지형)
  'site.example-page.menu': '인사말',
  'site.example-page.title': '인사말',
  'site.example-page.description':
    '페이지 하나를 수정합니다. 언어마다 번역본이 하나씩 있고, 탭에서 수정할 번역본을 선택합니다.',
  'site.example-page.locales': '번역본',
  'site.example-page.field.title': '제목',
  'site.example-page.field.title.required': '제목을 입력해 주세요.',
  'site.example-page.field.body': '본문',
  'site.example-page.unsaved.title': '{language} 페이지는 아직 저장한 적이 없습니다.',
  'site.example-page.unsaved.body':
    "제목과 본문을 입력하고 저장하면 이 번역본이 만들어집니다. 그 전에는 방문자가 메뉴에서 이 페이지를 누르면 '준비 중인 페이지입니다'가 보입니다.",
  'site.example-page.updatedAt': '마지막 저장 일시: {at}',
  'site.example-page.publishNote':
    '공개 상태가 따로 없습니다. 저장하면 바로 방문자에게 공개됩니다.',
  'site.example-page.saved': '{time}에 {language} 페이지를 저장했습니다. 방문자에게 바로 보입니다.',
  'site.example-page.switch.title': '저장하지 않은 변경이 있습니다',
  'site.example-page.switch.body':
    '{language} 페이지에 저장하지 않은 변경이 있습니다. 다른 번역본으로 이동하면 입력한 내용이 사라집니다.',
  'site.example-page.switch.confirm': '저장하지 않고 이동',
  'site.example-page.switch.cancel': '계속 편집',
});

export const enExamplePage: Dictionary<typeof koExamplePage> = {
  'site.example-page.menu': 'Greeting',
  'site.example-page.title': 'Greeting',
  'site.example-page.description':
    'Edit a single page. Each language has its own version; pick the one to edit from the tabs.',
  'site.example-page.locales': 'Translations',
  'site.example-page.field.title': 'Title',
  'site.example-page.field.title.required': 'Enter a title.',
  'site.example-page.field.body': 'Body',
  'site.example-page.unsaved.title': 'The {language} version has not been saved yet.',
  'site.example-page.unsaved.body':
    "Write a title and a body and save to create this version. Until then visitors who choose this page in the menu see 'This page is not ready yet'.",
  'site.example-page.updatedAt': 'Last saved: {at}',
  'site.example-page.publishNote':
    'This feature has no publish status. Saving publishes the page to visitors right away.',
  'site.example-page.saved': 'The {language} version was saved at {time}. Visitors can see it now.',
  'site.example-page.switch.title': 'You have unsaved changes',
  'site.example-page.switch.body':
    'The {language} version has unsaved changes. If you switch to another version, what you entered will be lost.',
  'site.example-page.switch.confirm': 'Switch without saving',
  'site.example-page.switch.cancel': 'Keep editing',
};
