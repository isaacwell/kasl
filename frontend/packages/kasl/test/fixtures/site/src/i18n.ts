import { type Dictionary, createI18n, defineMessages } from '@isaacwell/kasl/headless';

const ko = defineMessages({
  'site.name': '데모문화재단',
  'nav.main': '주 메뉴',
  'nav.home': '첫 화면',
  'nav.about': '소개',
  'nav.notices': '공지',
  'home.title': '첫 화면',
  'home.description': '데모문화재단의 첫 화면',
  'about.title': '회사 소개',
  'about.description': '데모문화재단 소개',
  'about.body': '빌드할 때 미리 만든 고정 페이지입니다.',
  'notice.title': '공지사항',
  'notice.count': '공지 {count}건',
  'notice.loading': '불러오는 중',
  'notice.manage': '공지 관리',
  'broken.title': '깨진 페이지',
  'notFound.title': '페이지를 찾을 수 없습니다',
});

const en: Dictionary<typeof ko> = {
  'site.name': 'KASL Sample',
  'nav.main': 'Main',
  'nav.home': 'Home',
  'nav.about': 'About',
  'nav.notices': 'Notices',
  'home.title': 'Home',
  'home.description': 'Home of the KASL sample site',
  'about.title': 'About us',
  'about.description': 'About the KASL sample site',
  'about.body': 'A fixed page rendered at build time.',
  'notice.title': 'Notices',
  'notice.count': { one: '{count} notice', other: '{count} notices' },
  'notice.loading': 'Loading',
  'notice.manage': 'Manage notices',
  'broken.title': 'Broken page',
  'notFound.title': 'Page not found',
};

export const i18n = createI18n('ko', ko, { en });
