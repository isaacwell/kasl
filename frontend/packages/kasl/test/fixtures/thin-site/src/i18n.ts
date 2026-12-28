import { createI18n, defineMessages } from '@isaacwell/kasl/headless';

const ko = defineMessages({
  'site.name': '얇은 사이트',
  'site.footer': '주소: 데모시 중앙로 1',
  'about.title': '회사 소개',
  'about.menu': '소개',
  'about.body': '데모문화재단입니다.',
  'notice.title': '공지사항',
  'notice.menu': '공지',
  'notice.manage': '공지 관리',
});

export const i18n = createI18n('ko', ko);
