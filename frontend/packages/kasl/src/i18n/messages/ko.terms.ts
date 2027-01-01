/** 이용약관의 공개 화면 (`createTermsRoutes`). 제목은 서버의 `kasl.terms.public.*`와 같은 글자다 */
export const koTerms = {
  'kasl.terms.title': '이용약관',
  'kasl.terms.titleOf': '{name} 이용약관',
  'kasl.terms.versionTitle': '이용약관 버전 {version}',
  'kasl.terms.upcomingTitle': '시행 예정인 이용약관(버전 {version})',
  'kasl.terms.versionName': '버전 {version}',
  'kasl.terms.comparisonTitle': '이용약관 버전 {version}과(와) 버전 {previous}의 비교',
  // 버전마다 공개하는 문서(처리방침, 이용약관)의 변경 전후 비교
  'kasl.policyVersion.compare': '이전 버전과 비교 ({version})',
  'kasl.policyVersion.full': '{version} 전체 보기',
  'kasl.terms.effective': '버전 {version} · {date}부터 시행',
  'kasl.terms.version.scheduledOn': '{date}부터 시행',
  'kasl.terms.upcoming.notice': '{date}부터 새 이용약관(버전 {version})이 시행됩니다.',
  'kasl.terms.upcoming.adverse':
    '불리한 변경이 있습니다. 시행되면 로그인한 회원에게 다시 동의를 받습니다.',
  'kasl.terms.upcoming.adverse.guest': '이 사이트를 이용하는 사람에게 불리한 변경이 있습니다.',
  'kasl.terms.upcoming.reason': '변경하는 이유: {reason}',
  'kasl.terms.upcoming.link': '시행 예정인 약관 보기',
  'kasl.terms.history': '이전 버전',
  'kasl.terms.previous.link': '버전 {version} ({from} ~ {to})',
  'kasl.terms.preparing': '이용약관을 준비하고 있습니다.',
  'kasl.terms.version.period': '적용 기간',
  'kasl.terms.version.scheduledNotice':
    '아직 시행 전인 이용약관입니다. 시행일까지는 지금 시행 중인 이용약관이 적용됩니다.',
  'kasl.terms.version.archivedNotice': '지금은 적용하지 않는 이전 버전입니다.',
  'kasl.terms.version.currentNotice': '지금 시행 중인 버전입니다.',
  'kasl.terms.version.toCurrent': '지금 시행 중인 이용약관 보기',
} as const;
