import { defineMessages } from '../../i18n/dictionary.ts';

/** 관리자 인증 화면(로그인, 링크로 설정, 내 계정, 세션) 문구(한국어). `ko.ts`가 합친다. */
export const koAuthAdmin = defineMessages({
  // 공통 오류
  'kasl.error.rateLimited': '요청이 너무 많습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.error.rateLimitedFor': '요청이 너무 많습니다. {minutes}분 뒤 다시 시도해 주세요.',
  'kasl.error.network': '서버에 연결하지 못했습니다. 인터넷 연결을 확인하고 다시 시도해 주세요.',
  'kasl.error.server':
    '서버에서 문제가 생겼습니다. 잠시 뒤 다시 시도해 주세요. 계속되면 운영 담당자에게 알려 주세요.',
  'kasl.error.serverTrace':
    '서버에서 문제가 생겼습니다. 잠시 뒤 다시 시도해 주세요. 계속되면 운영 담당자에게 이 번호를 알려 주세요: {traceId}',
  'kasl.error.unknown': '처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.passkey.name.label': '패스키 이름',
  'kasl.passkey.name.help':
    '나중에 패스키 목록에서 어느 것인지 알아보기 위한 이름입니다. 예: 내 휴대폰, 사무실 보안 키',
  'kasl.passkey.name.required': '패스키 이름을 입력해 주세요.',
  'kasl.passkey.name.tooLong': '패스키 이름은 50자까지 사용할 수 있습니다.',
  // 패스키 안내. 로그인·설정·복구 등록 화면이 함께 쓴다. 보안 키의 설명은 화면마다 처음 나오는 곳에만 붙인다
  'kasl.passkey.about':
    '관리자는 비밀번호 대신 패스키로 로그인합니다. 패스키는 휴대폰이나 보안 키(유비키 같은, USB에 꽂거나 휴대폰에 대어 사용하는 작은 인증 장치)에 저장해 두는 로그인 열쇠입니다. 로그인할 때는 지문·얼굴 인식이나 화면 잠금 PIN으로 본인인지 확인합니다. 외울 비밀번호가 없고, 사이트가 해킹되어도 열쇠가 새지 않습니다.',
  'kasl.passkey.preferPhone':
    '패스키는 휴대폰에 저장하기를 권합니다. 이 PC에만 저장하면 PC를 교체하거나 고장 났을 때 로그인할 수 없습니다.',
  'kasl.passkey.bluetooth':
    '블루투스가 없는 PC에서는 USB 블루투스 동글을 꽂아 사용하거나, 보안 키를 패스키로 등록해 두고 사용합니다.',

  // 로그인
  'kasl.login.title': '관리자 로그인',
  'kasl.login.guide':
    '휴대폰이나 보안 키(유비키 같은, USB에 꽂거나 휴대폰에 대어 사용하는 작은 인증 장치)에 저장한 패스키로 로그인합니다. 버튼을 누르면 브라우저가 어느 패스키를 사용할지 묻습니다.',
  'kasl.login.action': '패스키로 로그인',
  'kasl.login.failed':
    '로그인하지 못했습니다. 등록한 패스키인지 확인하고 다시 시도해 주세요. 계정이 정지되었거나 사용 기한이 지났으면 로그인할 수 없으니 최고관리자에게 문의해 주세요. 여러 번 실패하면 한동안 로그인할 수 없습니다.',
  'kasl.login.failed.locking':
    '로그인하지 못했습니다. 등록한 패스키인지 확인하고 다시 시도해 주세요. 계정이 정지되었거나 사용 기한이 지났으면 로그인할 수 없으니 최고관리자에게 문의해 주세요. 연속 {limit}번 실패하면 {minutes}분 동안 로그인할 수 없고, 그동안에는 맞는 패스키로도 로그인되지 않습니다. 복구 코드를 사용하기 전에 그 시간을 기다려 주세요.',
  'kasl.login.loggedOut': '로그아웃했습니다.',
  'kasl.login.phone.title': '휴대폰이나 보안 키로 로그인하려면',
  'kasl.login.phone.body':
    '[패스키로 로그인]을 누른 뒤 휴대폰을 선택하면 화면에 QR 코드가 표시됩니다. 휴대폰 카메라로 이 QR 코드를 찍습니다. 이때 PC와 휴대폰이 블루투스로 연결되므로 PC에 블루투스가 있어야 합니다.',
  'kasl.login.sharedPc.title': '여러 사람이 사용하는 PC라면',
  'kasl.login.sharedPc.windowsHello':
    '여럿이 함께 사용하는 Windows 계정에서는 Windows Hello에 패스키를 등록하지 않습니다. 해당 PC의 PIN을 아는 사람은 누구나 이 계정으로 로그인할 수 있기 때문입니다.',
  'kasl.login.sharedPc.public':
    'PC방, 도서관처럼 누구나 사용하는 PC에서는 관리자 로그인을 하지 않습니다. 누가 무엇을 설치했는지 알 수 없어 입력이나 화면을 엿보는 프로그램이 있을 수 있고, 로그아웃을 잊으면 다음 사람이 관리자 화면을 그대로 사용할 수 있기 때문입니다.',
  'kasl.login.lost.title': '패스키를 사용할 수 없을 때',
  'kasl.login.lost.body':
    '기기를 모두 분실했다면 복구 코드로 새 패스키를 등록할 수 있습니다. 복구 코드도 없으면 다른 최고관리자에게 재설정 링크를 요청해 주세요.',
  'kasl.recovery.title': '복구 코드로 로그인',

  // 세션, 로그아웃
  'kasl.auth.logout': '로그아웃',
  'kasl.auth.relogin.action': '패스키로 다시 로그인',
  'kasl.auth.relogin.done': '다시 로그인했습니다. 하던 작업을 이어서 할 수 있습니다.',
  'kasl.auth.ended.idle':
    '오랫동안 입력이 없어 로그아웃되었습니다. 다른 사람이 보지 못하게 화면의 내용을 숨겼습니다. 패스키로 다시 로그인하면 입력하던 내용 그대로 이어서 작업할 수 있습니다.',
  'kasl.auth.ended.max':
    '로그인한 지 오래되어 로그아웃되었습니다. 다른 사람이 보지 못하게 화면의 내용을 숨겼습니다. 패스키로 다시 로그인하면 입력하던 내용 그대로 이어서 작업할 수 있습니다.',
  'kasl.auth.ended.server':
    '로그인이 끝났습니다. 최고관리자가 이 계정을 정지하거나 로그아웃시켰거나 역할·권한이 변경되었거나, 다른 기기에서 "다른 기기에서 모두 로그아웃"을 눌렀거나 이 로그인에 사용한 패스키를 일시 중지하거나 삭제했을 수 있습니다. 다른 사람이 보지 못하게 화면의 내용을 숨겼습니다. 패스키로 다시 로그인하면 입력하던 내용 그대로 이어서 작업할 수 있습니다. 다시 로그인되지 않으면 최고관리자에게 문의해 주세요.',
  'kasl.auth.ended.otherTab':
    '다른 창에서 로그아웃했습니다. 다른 사람이 보지 못하게 화면의 내용을 숨겼습니다. 패스키로 다시 로그인하면 입력하던 내용 그대로 이어서 작업할 수 있습니다.',
  'kasl.auth.maxWarning.title': '곧 로그인 시간이 끝납니다',
  'kasl.auth.maxWarning.body':
    '로그인한 지 오래되어 {minutes}분 뒤 로그아웃됩니다. 지금 패스키로 다시 로그인하면 이 화면에서 이어서 작업할 수 있습니다.',
  'kasl.auth.maxWarning.later': '나중에',

  // 관리자 화면 공통
  'kasl.admin.toDashboard': '대시보드로',
  'kasl.admin.forbidden.title': '접근 권한이 없습니다',
  'kasl.admin.forbidden.body':
    '이 화면에 대한 열람 권한이 없습니다. 필요하면 최고관리자에게 권한을 요청해 주세요.',
  'kasl.admin.notFound.body': '주소가 변경되었거나 없는 화면입니다. 메뉴에서 다시 찾아 주세요.',

  // 링크로 설정
  'kasl.setup.title': '패스키 등록',
  'kasl.setup.checking': '링크를 확인하는 중',
  'kasl.setup.account': '계정',
  'kasl.setup.account.displayName': '이름',
  'kasl.setup.where':
    '[패스키 등록]을 누르면 브라우저가 어디에 저장할지 묻습니다. 휴대폰을 선택하면 화면에 QR 코드가 표시되고, 휴대폰 카메라로 찍어 휴대폰에 저장합니다. 이때 PC와 휴대폰이 블루투스로 연결되므로 PC에 블루투스가 있어야 합니다.',
  'kasl.setup.action': '패스키 등록',
  'kasl.setup.pending': '패스키 등록을 기다리는 중입니다.',
  'kasl.setup.invalid.title': '사용할 수 없는 링크입니다',
  'kasl.setup.invalid.body':
    '링크가 만료되었거나 이미 사용되었습니다. 링크를 보내 준 관리자에게 다시 요청해 주세요.',
  'kasl.setup.failed.title': '링크를 확인하지 못했습니다',
  'kasl.setup.email.required': '이메일 주소를 입력해 주세요.',
  'kasl.setup.email.format': '이메일 주소를 확인해 주세요. 예: name@example.org',
  'kasl.setup.email.help':
    '보안 알림을 받을 주소입니다. 등록한 뒤 이 주소로 가는 확인 이메일의 링크를 눌러야 알림이 시작됩니다.',
  'kasl.setup.email.help.more':
    '예를 들어 처음 보는 곳(IP 주소)에서 로그인했을 때, 패스키가 등록·삭제되었을 때, 복구 코드를 사용했을 때 이메일이 전송됩니다. 복구 코드로 다시 들어올 때도 이 주소로 확인 링크를 받습니다.',
  'kasl.setup.done.title': '패스키를 등록했습니다',
  'kasl.setup.done.body': '이제 등록한 패스키로 로그인할 수 있습니다.',
  'kasl.setup.done.emailSent':
    '입력한 주소로 확인 이메일을 보냈습니다. 이메일의 링크를 눌러야 보안 알림이 시작되고 복구 코드도 사용할 수 있게 됩니다(복구할 때 이 주소로 확인 링크를 받기 때문입니다). 지금 메일함을 확인해 주세요.',
  'kasl.setup.codes.title': '복구 코드를 지금 보관하세요',
  'kasl.setup.codes.body':
    '휴대폰을 분실하는 등 패스키를 모두 사용할 수 없게 되면 이 코드로 다시 들어올 수 있습니다. 이 화면에서 나가면 다시 볼 수 없습니다. 인쇄하거나 종이에 옮겨 적어 안전한 곳에 보관해 주세요. 관리자 화면에 로그인하는 PC에 파일로 저장하지 마세요. 코드와 아이디가 함께 유출되면 다른 사람이 새 패스키를 등록할 수 있습니다.',
  'kasl.setup.codes.saved': '복구 코드를 보관했습니다',
  'kasl.setup.codes.savedRequired':
    '복구 코드를 보관한 뒤 이 항목에 체크해 주세요. 이 화면에서 나가면 코드를 다시 볼 수 없습니다.',
  'kasl.setup.codes.print': '인쇄',
  'kasl.setup.codes.copy': '복사',
  'kasl.setup.codes.copied':
    '복구 코드 {count}개를 복사했습니다. 안전한 곳에 붙여 넣어 보관해 주세요.',
  'kasl.setup.codes.copyFailed':
    '복사하지 못했습니다. 위의 코드를 직접 선택해 복사하거나, 따로 옮겨 적거나 인쇄해 주세요.',
  'kasl.setup.next.title': '다음에 할 일',
  'kasl.setup.next.second':
    '로그인한 뒤 [내 계정]에서 패스키를 하나 더 등록하세요(예: 휴대폰에 저장했다면 보안 키나 다른 휴대폰). 하나를 잃어도 다른 것으로 로그인할 수 있습니다.',
  'kasl.setup.next.invite':
    '[계정 관리]에서 다른 관리자를 초대하고, 최고관리자를 한 명 더 지정해 주세요. 최고관리자가 한 명뿐이면 패스키와 복구 코드를 모두 분실했을 때 재설정 링크를 만들어 줄 사람이 없어 운영 담당자에게 요청해야 합니다.',
  'kasl.setup.next.launch':
    '로그인하면 대시보드의 "사이트 공개 준비"가 공개 전에 끝낼 일을 차례대로 안내합니다.',

  // 내 계정
  'kasl.account.title': '내 계정',
  'kasl.account.description': '내 정보와 로그인에 사용하는 패스키를 관리합니다.',
  'kasl.account.reminders': '계정 안내',
  'kasl.account.reminder.singlePasskey':
    '패스키가 1개뿐입니다. 기기를 분실하면 로그인할 수 없으니 하나 더 추가해 주세요.',
  'kasl.account.reminder.emailUnverified':
    '이메일 주소를 아직 확인하지 않았습니다. 확인하기 전에는 보안 알림을 받을 수 없고 복구 코드도 사용할 수 없습니다. 확인 이메일의 링크를 눌러 주세요.',
  'kasl.account.reminder.emailPending':
    '{email} 주소의 확인을 기다리고 있습니다. 확인하기 전에는 보안 알림을 받을 수 없고 복구 코드도 사용할 수 없습니다. 그 주소로 보낸 이메일의 링크를 눌러 주세요. 이메일이 오지 않았으면 내 계정의 [확인 이메일 다시 보내기]를 눌러 주세요.',
  'kasl.account.reminder.noEmail':
    '등록된 이메일 주소가 없습니다. 보안 알림을 받을 수 없고 복구 코드도 사용할 수 없습니다.',
  'kasl.account.reauthCancelled': '본인 확인을 하지 않아 작업을 취소했습니다.',
  'kasl.account.working': '처리하는 중입니다.',
  'kasl.account.tabs': '내 계정 내용',
  'kasl.account.tab.info': '내 정보',
  'kasl.account.tab.login': '로그인 수단',
  'kasl.account.tab.history': '로그인 기록',
  'kasl.account.info': '내 정보',
  'kasl.account.displayName': '이름',
  'kasl.account.username': '아이디',
  'kasl.account.email': '이메일',
  'kasl.account.emailNone': '없음',
  'kasl.account.emailVerified': '확인됨',
  'kasl.account.emailUnverified': '확인 전',
  'kasl.account.emailPending': '확인 중인 새 주소',
  'kasl.account.role': '역할',
  'kasl.account.role.help':
    '역할에 조회 권한이 있는 메뉴만 표시됩니다. 필요한 메뉴가 없으면 최고관리자에게 권한을 요청합니다.',
  'kasl.account.passkeys': '패스키',
  'kasl.account.passkeys.help':
    '패스키는 10개까지 등록할 수 있습니다. 패스키를 변경하는 작업은 본인 확인을 한 번 더 합니다.',
  'kasl.account.passkey.current': '현재 기기',
  'kasl.account.passkey.suspendedBadge': '일시 중지',
  'kasl.account.passkey.synced': '동기화',
  'kasl.account.passkey.dates': '등록 {created} · 마지막 사용 {used}',
  'kasl.account.passkey.never': '없음',
  'kasl.account.passkey.lastOne':
    '패스키가 하나도 없으면 로그인할 수 없으므로 마지막 패스키는 삭제하거나 일시 중지할 수 없습니다. 먼저 다른 패스키를 추가해 주세요.',
  'kasl.account.passkey.add': '이 기기에 패스키 추가',
  'kasl.account.passkey.addBody':
    '현재 사용하는 기기나 연결한 보안 키에 패스키를 하나 더 만듭니다. 본인 확인 뒤 브라우저가 패스키를 묻습니다.',
  'kasl.account.passkey.rename': '이름 변경',
  'kasl.account.passkey.renameOf': '{name} 이름 변경',
  'kasl.account.passkey.renameBody': '"{name}" 패스키의 새 이름을 입력합니다.',
  'kasl.account.passkey.suspend': '일시 중지',
  'kasl.account.passkey.suspendOf': '{name} 일시 중지',
  'kasl.account.passkey.suspendBody':
    '"{name}" 패스키로는 로그인할 수 없게 됩니다. 이 패스키로 로그인한 다른 기기는 로그아웃됩니다. 나중에 다시 사용할 수 있습니다.',
  'kasl.account.passkey.suspendCurrentBody':
    '"{name}" 패스키는 현재 로그인에 사용한 패스키입니다. 일시 중지하면 바로 로그아웃되고, 다른 패스키로 로그인해야 다시 사용할 수 있습니다.',
  'kasl.account.passkey.resume': '일시 중지 해제',
  'kasl.account.passkey.resumeOf': '{name} 일시 중지 해제',
  'kasl.account.passkey.delete': '패스키 삭제',
  'kasl.account.passkey.deleteShort': '삭제',
  'kasl.account.passkey.deleteOf': '{name} 삭제',
  'kasl.account.passkey.deleteBody':
    '"{name}" 패스키를 삭제합니다. 이 패스키로는 더 로그인할 수 없고, 이 패스키로 로그인한 다른 기기는 로그아웃됩니다. 되돌릴 수 없습니다.',
  'kasl.account.passkey.deleteCurrentBody':
    '"{name}" 패스키는 현재 로그인에 사용한 패스키입니다. 삭제하면 바로 로그아웃되고 다른 패스키로 로그인해야 합니다. 되돌릴 수 없습니다.',
  'kasl.account.passkey.added': '{time}에 패스키를 추가했습니다: {name}',
  'kasl.account.passkey.renamed': '{time}에 패스키 이름을 변경했습니다: {name}',
  'kasl.account.passkey.suspended': '{time}에 패스키를 일시 중지했습니다: {name}',
  'kasl.account.passkey.resumed': '{time}에 패스키의 일시 중지를 해제했습니다: {name}',
  'kasl.account.passkey.deleted': '{time}에 패스키를 삭제했습니다: {name}',
  'kasl.account.device.title': '다른 기기 추가',
  'kasl.account.device.body':
    '휴대폰 같은 다른 기기에 패스키를 만들 때 사용합니다. 10분 동안 사용할 수 있는 링크와 QR 코드를 표시합니다.',
  'kasl.account.codes.title': '복구 코드',
  'kasl.account.codes.body':
    '패스키를 모두 분실했을 때 새 패스키를 등록하는 데 사용하는 코드입니다.',
  'kasl.account.codes.remaining': '남은 복구 코드는 {count}개입니다.',
  'kasl.account.emailChange.title': '이메일 변경',
  'kasl.account.emailChange.body': '새 주소로 확인 이메일을 보내고, 확인되면 주소가 변경됩니다.',
  'kasl.account.sessions.title': '로그인한 기기',
  'kasl.account.sessions.body':
    '다른 기기나 브라우저에 남아 있는 내 로그인을 모두 로그아웃합니다. 이 화면의 로그인은 유지됩니다.',
  'kasl.account.sessions.action': '다른 기기에서 모두 로그아웃',
  'kasl.account.sessions.confirm':
    '현재 브라우저를 제외한 모든 기기에서 로그아웃합니다. 해당 기기에서 작성 중이던 내용은 저장되지 않을 수 있습니다.',
  'kasl.account.sessions.done': '다른 기기 {count}개에서 로그아웃했습니다.',
  'kasl.account.history.title': '내 로그인 기록',
  'kasl.account.history.body':
    '로그인에 성공하거나 실패한 시각과 접속한 IP 주소를 표시합니다. 모르는 기록이 있으면 다른 관리자에게 알려 주세요.',
});
