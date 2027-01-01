import {
  type Dictionary,
  createI18n,
  defineMessages,
  mergeMessages,
} from '@isaacwell/kasl/headless';
import { enEstimateSheet, koEstimateSheet } from './features/estimate-sheet/messages.ts';
import { enHelpfulVote, koHelpfulVote } from './features/helpful-vote/messages.ts';
import { enExamplePost, koExamplePost } from './features/example-post/messages.ts';
import { enExampleOrdered, koExampleOrdered } from './features/example-ordered/messages.ts';
import { enClubGrade, koClubGrade } from './features/club-grade/messages.ts';
import { enExamplePage, koExamplePage } from './features/example-page/messages.ts';
import { enMemberPost, koMemberPost } from './features/member-post/messages.ts';
import { enOpenPost, koOpenPost } from './features/open-post/messages.ts';

/*
 * 사이트 사전. 화면에 보일 글은 모두 사전에 두고 `t('site.<기능>.<이름>')`으로 읽는다.
 * 기준 언어는 한국어다. 다른 언어의 사전은 키가 하나라도 빠지거나 남으면 타입 오류가 난다.
 *
 * 사전은 기능마다 나눈다: `src/features/<기능>/`의 문구(키 `site.<기능>.`)는 그 폴더의 `messages.ts`에 두고, 여기에는
 * 기능 폴더에 속하지 않는 사이트 공통 문구(사이트 이름, 주 메뉴, 푸터, 첫 화면, 고정 페이지(`src/pages/`), 배치, 개발용 창)만 둔다.
 * 아래 `mergeMessages`가 공통 사전과 기능 사전을 언어마다 합친다. 기능을 더하면 그 기능의 사전을 두 목록(언어마다)에 더하고,
 * 지우면 뺀다. 같은 키가 두 사전에 있으면 타입 오류가 나고 실행할 때도 실패한다(객체 펼치기처럼 말없이 덮어쓰지 않는다).
 *
 * 코어와 선택 모듈의 문구는 여기에 넣지 않는다. 각자 자기 사전을 갖고, 그 화면을 가져오면 사전도 함께 들어온다:
 * 코어는 `useKaslT()`(`@isaacwell/kasl/headless`), 선택 모듈은 `useMemberT()`(`/member`)·`useBoardT()`(`/board`)·
 * `useCommentT()`(`/comment`)·`useAiT()`(`/ai`)로 읽는다. 쓰지 않는 모듈의 문구는 번들에 들어가지 않는다.
 */
const ko = defineMessages({
  // 사이트 공통 (사이트 이름, 주 메뉴, 푸터). 주 메뉴의 이름은 기능의 메뉴 이름과 같은 글로 둔다. 배치·404·스타일 가이드의 문구는 KASL의 기본 화면 레이아웃이 갖는다
  'site.name': 'KASL 데모',
  'site.nav.about': '사이트 소개',
  'site.nav.history': '연혁',
  'site.nav.examplePosts': '행사 안내',
  'site.nav.exampleOrdered': '사업 분야',
  'site.nav.examplePage': '인사말',
  'site.nav.memberPosts': '동호회 게시판',
  'site.nav.contact': '문의하기',
  'site.footer.address': '주소: 데모시 중앙로 1 (우편번호 00000)',
  'site.footer.phone': '전화: 02-0000-0000 (평일 9시~18시)',
  'site.footer.contact': '온라인 문의하기',

  // 첫 화면 (고정 내용 + 팝업존)
  'site.home.title': '홈',
  'site.home.description':
    'KASL로 만든 데모 사이트입니다. 게시물형, 정렬 목록형, 단일 페이지형 기능과 고정 페이지, 팝업존, 공개 폼을 보여 줍니다.',
  'site.home.lead': 'KASL로 만든 데모 사이트입니다. 기능 유형별 예시를 둘러보세요.',
  'site.home.welcome.title': '어서 오세요',
  'site.home.welcome.body': '아래에서 예시 화면을 둘러보세요.',
  'site.home.sections': '둘러보기',
  'site.home.section.about': '빌드할 때 미리 만드는 고정 페이지의 예시입니다.',
  'site.home.section.examplePosts':
    '게시판에 없는 행사 날짜와 장소를 추가한 게시물형 기능의 예시입니다.',
  'site.home.section.exampleOrdered': '관리자가 순서를 정하는 정렬 목록형 기능의 예시입니다.',
  'site.home.section.examplePage': '관리자가 고치는 페이지 하나, 단일 페이지형 기능의 예시입니다.',
  'site.home.section.contact': '개인정보 안내와 동의가 들어간 공개 폼의 예시입니다.',
  'site.home.notices': '공지사항',
  'site.home.notices.all': '공지사항 모두 보기',
  'site.home.notices.empty': '등록된 공지사항이 없습니다.',
  'site.home.notices.failed': '공지사항을 불러오지 못했습니다. 아래 링크에서 확인해 주세요.',

  // 소개 (고정 페이지 견본)
  'site.about.title': '사이트 소개',
  'site.about.description': 'KASL 데모 사이트가 무엇을 보여 주는지 소개합니다.',
  'site.about.lead': '이 페이지는 내용이 코드에 있는 고정 페이지의 예시입니다.',
  'site.about.what.title': '이 사이트는',
  'site.about.what.body':
    'KASL은 국내 기업·단체의 웹사이트를 위한 코어와 사이트 템플릿입니다. 이 데모 사이트는 템플릿으로 만든 빈 사이트에 기능 유형별 예시를 얹은 것입니다.',
  'site.about.how.title': '화면이 만들어지는 방식',
  'site.about.how.prerender':
    '이 페이지와 첫 화면은 빌드할 때 언어마다 HTML로 미리 만듭니다. 문구를 변경하려면 다시 배포해야 합니다.',
  'site.about.how.server':
    '행사 안내처럼 관리자가 쓰는 글은 요청할 때 서버가 데이터로 첫 HTML을 채웁니다.',
  'site.about.how.popupZone':
    '공지는 자동으로 표시되는 팝업 대신 첫 화면의 알림 영역(팝업존)에 표시됩니다.',
  'site.about.try.title': '직접 해 보기',
  'site.about.try.estimateSheet':
    '로그인하지 않은 방문자가 보낸 내용으로 파일을 만드는 예시입니다.',
  'site.about.try.openPost':
    '회원이 작성한 글을 로그인하지 않은 방문자에게도 공개하는 예시입니다. 신고에 따라 숨긴 글을 작성자가 확인하고 의견을 제출할 수 있습니다.',
  'site.about.form.title': '정원을 확인하는 신청',
  'site.about.form.body':
    '날짜와 인원을 받는 공개 폼의 예시입니다. 신청을 받을 때 남은 자리를 확인합니다.',

  // 연혁 (한국어로만 제공하는 고정 페이지 견본)
  'site.history.title': '연혁',
  'site.history.description': 'KASL 데모 사이트의 연혁입니다. 한국어로만 제공합니다.',
  'site.history.lead':
    '이 페이지는 한국어로만 제공하는 고정 페이지의 예시입니다. 영어 주소로 오면 이 화면으로 옮겨 오고 영어로 안내합니다.',
  'site.history.item.start': '2026년 11월: 데모 사이트를 만들었습니다.',
  'site.history.item.locales': '2026년 11월: 라우트마다 제공하는 언어를 정할 수 있게 했습니다.',

  // 방문자 AI 견본 (선택 모듈 `kasl-ai`). AI의 이름과 안내 문구는 서버가 준다
  'site.assistant.title': 'AI 안내',
  'site.assistant.description': '방문자용 AI의 운영 여부와 이용 방법을 안내합니다.',
  'site.assistant.lead':
    '이 사이트가 방문자용 AI를 운영하는 동안에는 모든 페이지의 본문 아래에 물어보기 버튼이 보이고, 사이트에 공개된 내용을 AI에게 물어볼 수 있습니다. 버튼이 보이지 않으면 지금은 방문자용 AI를 운영하지 않습니다.',
  'site.assistant.other': '사람의 답변이 필요하면 문의를 남겨 주세요.',

  // 문의하기 (고정 안내 + 공개 폼)
  'site.contact.title': '문의하기',
  'site.contact.description': '궁금한 점을 남겨 주세요. 확인한 뒤 답변드립니다.',
  // 필수 칸을 알아보는 방법은 폼(`PublicForm`)이 칸 위에 적는다
  'site.contact.lead': '궁금한 점을 남겨 주세요. 확인한 뒤 답변드립니다.',

  // 세미나 참가 신청 (고정 안내 + 날짜·수 항목이 있는 공개 폼)
  'site.seminar.title': '세미나 참가 신청',
  'site.seminar.description': '참가할 날짜와 인원을 입력해 세미나에 신청합니다.',
  'site.seminar.lead': '참가할 날짜와 인원을 알려 주세요. 하루에 30명까지 참가할 수 있습니다.',

  // 개발 환경 전용 테스트용 본인인증 창 (실제 업체의 인증 창을 대신한다)
  // 업체(dev-test)의 화면 이름(`identityLabels`): "시험용 휴대폰 본인인증으로 동의하기"
  'site.devIdentity.provider': '시험용',
  'site.devIdentity.title': '시험용 휴대폰 본인인증',
  'site.devIdentity.notice':
    '개발 환경에서만 사용하는 가짜 인증 창입니다. 실제 본인인증을 하지 않고, 선택한 사람으로 인증한 것처럼 결과를 돌려줍니다.',
  'site.devIdentity.person': '인증할 사람',
  'site.devIdentity.guardian': '성인 보호자',
  'site.devIdentity.minor': '미성년자(동의가 거절됩니다)',
  'site.devIdentity.submit': '인증 완료',
  'site.devIdentity.cancel': '인증 취소',
});

const en: Dictionary<typeof ko> = {
  'site.name': 'KASL Demo',
  'site.nav.about': 'About this site',
  'site.nav.history': 'History',
  'site.nav.examplePosts': 'Events',
  'site.nav.exampleOrdered': 'Business areas',
  'site.nav.examplePage': 'Greeting',
  'site.nav.memberPosts': 'Club board',
  'site.nav.contact': 'Contact',
  'site.footer.address': 'Address: 1 Jungang-ro, Demo City (postal code 00000)',
  'site.footer.phone': 'Phone: 02-0000-0000 (weekdays 9:00-18:00)',
  'site.footer.contact': 'Contact us online',

  'site.home.title': 'Home',
  'site.home.description':
    'A sample site built with KASL. It shows post, ordered-list and single-page features, fixed pages, the notice zone and a public form.',
  'site.home.lead': 'A sample site built with KASL. Have a look at a sample of each feature type.',
  'site.home.welcome.title': 'Welcome',
  'site.home.welcome.body': 'Have a look at the sample pages below.',
  'site.home.sections': 'Explore',
  'site.home.section.about': 'A sample of a fixed page rendered at build time.',
  'site.home.section.examplePosts':
    'A sample of a post feature with event dates and a venue, which boards do not have.',
  'site.home.section.exampleOrdered':
    'A sample of an ordered list whose order is set by an administrator.',
  'site.home.section.examplePage': 'A sample of a single page edited by an administrator.',
  'site.home.section.contact': 'A sample of a public form with a privacy notice and consent.',
  'site.home.notices': 'Notices',
  'site.home.notices.all': 'See all notices',
  'site.home.notices.empty': 'There are no notices yet.',
  'site.home.notices.failed': 'The notices could not be loaded. Please use the link below.',

  'site.about.title': 'About this site',
  'site.about.description': 'What the KASL demo site shows.',
  'site.about.lead': 'This page is a sample of a fixed page whose content lives in the code.',
  'site.about.what.title': 'What this site is',
  'site.about.what.body':
    'KASL is a core and a site template for the websites of Korean companies and organisations. This demo site is an empty site made from the template with a sample of each feature type on top.',
  'site.about.how.title': 'How the pages are made',
  'site.about.how.prerender':
    'This page and the home page are rendered to HTML for each language at build time. Changing the text needs a new deployment.',
  'site.about.how.server':
    'Content written by administrators, such as the event posts, is filled into the first HTML by the server on each request.',
  'site.about.how.popupZone':
    'Notices appear in the notice zone on the home page instead of pop-ups that open by themselves.',
  'site.about.try.title': 'Try it',
  'site.about.try.estimateSheet':
    'A sample that turns what a visitor sends, without logging in, into a file.',
  'site.about.try.openPost':
    'A sample that shows posts written by members to visitors who are not signed in. When a post is hidden following a report, its author can see the measure and submit comments.',
  'site.about.form.title': 'Registration with a limit',
  'site.about.form.body':
    'A sample of a public form that takes a date and a number of people. It checks the seats left when you register.',

  // 연혁은 한국어로만 제공한다(`locales: ['ko']`). 사전은 키가 같아야 하므로 영어 문구도 둔다(쓰이지 않는다)
  'site.history.title': 'History',
  'site.history.description': 'The history of the KASL demo site. Available in Korean only.',
  'site.history.lead': 'This page is a sample of a fixed page available in Korean only.',
  'site.history.item.start': 'November 2026: the demo site was created.',
  'site.history.item.locales': 'November 2026: each route can declare its languages.',

  'site.assistant.title': 'AI guide',
  'site.assistant.description':
    'Whether the AI guide for visitors is in service and how to use it.',
  'site.assistant.lead':
    'While the AI guide for visitors is in service, an ask button appears below the content of every page and you can ask AI about what is published on this site. If you do not see the button, the AI guide is not in service now.',
  'site.assistant.other': 'If you need an answer from a person, send us a message.',

  'site.contact.title': 'Contact us',
  'site.contact.description': 'Send us your question and we will get back to you.',
  'site.contact.lead': 'Send us your question and we will get back to you.',

  'site.seminar.title': 'Seminar registration',
  'site.seminar.description': 'Register for the seminar with your date and number of people.',
  'site.seminar.lead':
    'Tell us the date and how many people will attend. Up to 30 people can attend each day.',

  'site.devIdentity.provider': 'test',
  'site.devIdentity.title': 'Test mobile identity verification',
  'site.devIdentity.notice':
    'This is a fake verification window for the development environment only. It does not verify anyone and returns a result as if the selected person had verified.',
  'site.devIdentity.person': 'Person to verify',
  'site.devIdentity.guardian': 'Adult guardian',
  'site.devIdentity.minor': 'Minor (consent will be refused)',
  'site.devIdentity.submit': 'Complete verification',
  'site.devIdentity.cancel': 'Cancel verification',
};

export const i18n = createI18n(
  'ko',
  mergeMessages(
    ko,
    koExamplePost,
    koExampleOrdered,
    koExamplePage,
    koMemberPost,
    koOpenPost,
    koEstimateSheet,
    koHelpfulVote,
    koClubGrade,
  ),
  {
    en: mergeMessages(
      en,
      enExamplePost,
      enExampleOrdered,
      enExamplePage,
      enMemberPost,
      enOpenPost,
      enEstimateSheet,
      enHelpfulVote,
      enClubGrade,
    ),
  },
);
