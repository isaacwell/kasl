/**
 * 개발 안내(`DevHomeGuide`)의 한국어 문구. 배포하는 빌드에 들어가지 않도록 기본 화면 레이아웃의 사전(`ko.ts`)과 나눈다.
 * 명령과 파일 경로는 언어와 관계없어 부품에 있다.
 */
export const koDevGuide = {
  'kasl.shell.devGuide.title': '개발 안내',
  'kasl.shell.devGuide.intro':
    '이 안내는 개발용으로 실행할 때만 표시됩니다. 운영 사이트에는 표시되지 않습니다.',

  'kasl.shell.devGuide.admin.title': '관리자 화면 열기',
  'kasl.shell.devGuide.admin.first':
    '처음이면 첫 관리자 설정 링크를 먼저 열어 패스키를 등록합니다. 링크가 담긴 파일은 사이트 프로젝트 폴더에서 아래 명령으로 봅니다.',
  'kasl.shell.devGuide.admin.after': '패스키를 등록했으면 관리자 화면에서 로그인합니다.',
  'kasl.shell.devGuide.admin.link': '관리자 화면 열기({path})',

  'kasl.shell.devGuide.feature.title': '기능 만들기',
  'kasl.shell.devGuide.feature.body':
    '사이트 프로젝트 폴더에서 아래 명령을 실행하면 샘플을 복사해 새 기능을 생성합니다. --type에는 세 유형 중 하나만 입력합니다.',
  'kasl.shell.devGuide.feature.command': './kasl new feature <이름> --type post|ordered|page',
  'kasl.shell.devGuide.feature.windows':
    'Windows에서는 ./kasl 대신 PowerShell은 .\\kasl.cmd, 명령 프롬프트는 kasl로 실행합니다.',
  'kasl.shell.devGuide.feature.post':
    '게시물형. 목록과 상세 화면이 있고 글마다 공개 상태가 있습니다.',
  'kasl.shell.devGuide.feature.ordered':
    '정렬 목록형. 개수가 적은 항목을 관리자가 정한 순서로 표시합니다.',
  'kasl.shell.devGuide.feature.page': '단일 페이지형. 언어마다 내용이 하나입니다.',
  'kasl.shell.devGuide.feature.register':
    '만든 뒤에는 명령이 알려 주는 줄을 아래 세 파일에 추가합니다.',

  'kasl.shell.devGuide.change.title': '첫 화면·메뉴·푸터 변경하기',
  'kasl.shell.devGuide.change.site':
    '메뉴와 푸터를 정합니다. routes에 / 주소의 화면을 지정하면 이 기본 첫 화면을 대신합니다.',
  'kasl.shell.devGuide.change.i18n': '사이트의 메뉴, 푸터, 고정 페이지에 사용하는 문구가 있습니다.',

  'kasl.shell.devGuide.more.title': '더 읽을 문서',
  'kasl.shell.devGuide.more.develop': '기능을 만들고 수정하는 순서와 지켜야 할 규칙이 있습니다.',
  'kasl.shell.devGuide.more.styleguide': '스타일 가이드에서 화면 부품과 색 보기',
} as const;
