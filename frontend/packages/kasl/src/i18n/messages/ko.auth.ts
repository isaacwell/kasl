import { defineMessages } from '../dictionary.ts';

/** 관리자 인증 화면(로그인, 링크로 설정, 내 계정, 세션) 문구(한국어). `ko.ts`가 합친다. */
export const koAuth = defineMessages({
  // 패스키 호출
  'kasl.passkey.error.unsupported':
    '이 브라우저에서는 패스키를 사용할 수 없습니다. 최신 버전의 Chrome, Edge, Safari, Firefox로 다시 열어 주세요.',
  // 등록할 때: 브라우저는 취소, 기기의 거부, 시간 초과를 구분해 알려 주지 않는다
  'kasl.passkey.error.cancelled':
    '패스키를 등록하지 못했습니다. 등록을 취소했거나 시간이 지났을 수 있습니다. 다시 시도하려면 버튼을 한 번 더 눌러 주세요.',
  // 로그인할 때: 브라우저는 취소와 "고른 패스키에 이 사이트의 계정이 없음"을 구분해 알려 주지 않는다
  'kasl.passkey.error.cancelledOrUnregistered':
    '패스키로 로그인하지 못했습니다. 인증을 취소했거나, 선택한 패스키·보안 키에 이 사이트의 계정이 등록되어 있지 않을 수 있습니다. 등록한 패스키로 다시 시도해 주세요.',
  'kasl.passkey.error.timeout': '시간이 지나 패스키 인증이 끝났습니다. 버튼을 다시 눌러 주세요.',
  'kasl.passkey.error.alreadyRegistered':
    '이 기기에는 이미 이 계정의 패스키가 있습니다. 다른 기기나 보안 키로 등록해 주세요.',
  'kasl.passkey.error.notAllowedHere':
    '이 주소에서는 패스키를 사용할 수 없습니다. 안내받은 관리자 주소로 접속했는지 확인해 주세요.',
  'kasl.passkey.error.unknown':
    '패스키를 확인하지 못했습니다. 다시 시도해 주세요. 계속 안 되면 다른 기기의 패스키를 사용해 보세요.',

  // 로그인 실패가 "이 화면에 등록되지 않은 패스키"일 때의 안내. 관리자·회원 로그인 화면이 함께 쓴다.
  // 메뉴 경로는 각 회사의 공식 도움말과 대조했다
  'kasl.passkey.stale.title': '이 화면에 등록되지 않은 패스키입니다',
  'kasl.passkey.stale.otherOnAdmin':
    '회원용 패스키를 선택하셨다면 선택 창에서 관리자용 패스키를 선택해 다시 시도해 주세요.',
  'kasl.passkey.stale.otherOnMember':
    '관리자용 패스키를 선택하셨다면 선택 창에서 회원용 패스키를 선택해 다시 시도해 주세요.',
  'kasl.passkey.stale.removed':
    '사이트에서 삭제한 패스키라면 기기에 남아 있어 선택 창에 계속 표시될 수 있습니다. 다른 패스키를 선택해 다시 시도하고, 사용하지 않는 패스키는 기기에서 삭제해 주세요.',
  'kasl.passkey.stale.howTo': '삭제하는 법 보기',
  'kasl.passkey.stale.where':
    '패스키를 어디에 저장했는지 모르면 로그인할 때 표시되는 선택 창에 표시된 저장 위치를 확인하세요. 저장 위치마다 삭제하는 곳이 다릅니다.',
  'kasl.passkey.stale.place.apple':
    'Apple 기기의 암호(iPhone, iPad, Mac): 암호 앱에서 {host}을(를) 찾아 편집 → 삭제를 누릅니다. macOS 14 이하에서는 시스템 설정 → 암호에서 찾습니다. iCloud에 로그인한 Mac의 Chrome에서 만든 패스키도 여기에 저장됩니다.',
  'kasl.passkey.stale.place.google':
    'Google 비밀번호 관리자(Chrome, Android): Chrome 메뉴 → 비밀번호 및 자동 완성 → Google 비밀번호 관리자에서 {host}을(를) 찾아 패스키를 삭제합니다. Android의 Chrome에서는 메뉴 → 설정 → 자동 완성 및 비밀번호 → Google 비밀번호 관리자입니다.',
  'kasl.passkey.stale.place.windows':
    'Windows Hello(Windows PC): 설정 → 계정 → 패스키에서 {host}을(를) 찾아 옆의 메뉴 → 패스키 삭제를 누릅니다. Windows의 Chrome에서 이 PC에 저장한 패스키도 여기에 있습니다.',
  'kasl.passkey.stale.place.manager':
    '비밀번호 관리자 앱·확장 프로그램(1Password, Bitwarden 등): 그 앱에서 {host} 항목을 찾아 패스키를 삭제합니다.',
  'kasl.passkey.stale.place.securityKey':
    '보안 키: 제조사의 관리 앱에서 삭제하거나, Chrome 메뉴 → 설정 → 개인 정보 보호 및 보안 → 보안 → 보안 키 관리 → 로그인 데이터에서 {host}을(를) 찾아 삭제합니다.',
  'kasl.passkey.stale.firefox':
    'Firefox는 패스키를 Firefox 비밀번호 관리자에 저장하지 않습니다. Firefox에서 만든 패스키는 기기(운영체제), 보안 키, 비밀번호 관리자 확장 프로그램 가운데 한 곳에 있습니다.',
  'kasl.passkey.stale.versions': '버전에 따라 메뉴 이름이 다를 수 있습니다.',
});
