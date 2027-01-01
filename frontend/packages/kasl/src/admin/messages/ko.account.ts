import { defineMessages } from '../../i18n/dictionary.ts';

/** 내 계정의 기기 추가·복구 코드·이메일·로그인 기록, 복구, 이메일 확인 화면 문구(한국어). `ko.ts`가 합친다. */
export const koAccount = defineMessages({
  // 링크로 설정: 링크 종류별 안내
  'kasl.setup.guide.invite':
    '관리자 계정에 초대받았습니다. 이 계정으로 로그인할 때 사용할 패스키를 등록합니다.',
  'kasl.setup.guide.reset':
    '계정을 다시 설정합니다. 이전에 등록한 패스키와 복구 코드는 이미 사용할 수 없습니다. 새 패스키를 등록하면 새 복구 코드가 표시됩니다.',
  'kasl.setup.guide.device':
    '이 기기에 패스키를 하나 더 등록합니다. 링크는 만든 뒤 10분 동안, 한 번만 사용할 수 있습니다.',
  'kasl.setup.guide.recovery':
    '복구 코드를 확인했습니다. 새 패스키를 등록한 뒤 해당 패스키로 다시 로그인합니다.',
  // 첫 관리자의 첫 설정(서버 명령으로 만든 링크, 계정에 이메일이 아직 없다). 초대·재설정과 문구를 나눈다
  'kasl.setup.first.title': '사이트 첫 설정',
  'kasl.setup.guide.first':
    '이 사이트를 관리할 첫 관리자 계정을 만듭니다. 이 계정은 모든 메뉴와 설정을 변경할 수 있는 최고관리자입니다.',
  'kasl.setup.done.firstBody': '첫 설정을 마쳤습니다. 이제 등록한 패스키로 로그인할 수 있습니다.',
  'kasl.setup.invalid.deviceBody':
    '링크가 만료되었거나 이미 사용되었습니다. 로그인한 기기의 내 계정에서 링크를 다시 만들어 주세요.',
  'kasl.setup.done.deviceBody':
    '이제 이 기기의 패스키로 로그인할 수 있습니다. 링크를 만든 기기에서는 내 계정의 패스키 목록에 새 패스키가 표시됩니다.',
  'kasl.setup.codes.usage':
    '코드는 하나에 한 번만 사용할 수 있습니다. 로그인 화면의 "복구 코드로 로그인"에서 아이디와 함께 입력합니다.',

  // 다른 기기 추가
  'kasl.account.device.action': '다른 기기 추가',
  'kasl.account.device.linkTitle': '새 기기에서 이 주소를 여세요',
  'kasl.account.device.step1':
    '휴대폰 카메라로 이 QR 코드를 찍으면 휴대폰 브라우저에서 등록 화면이 열립니다. QR 코드를 찍을 수 없으면 추가할 기기에서 아래 주소를 엽니다.',
  'kasl.account.device.step2': '열린 화면에서 패스키 이름을 입력하고 패스키를 등록합니다.',
  'kasl.account.device.step3':
    '등록을 마치면 이 화면에서 [닫기]를 누릅니다. 패스키 목록에 새 기기가 표시됩니다.',
  'kasl.account.device.bluetooth':
    '지금 등록할 때는 블루투스가 필요 없습니다. 다만 이 휴대폰의 패스키로 PC에서 로그인하려면 해당 PC에 블루투스가 있어야 합니다(로그인 화면의 QR 코드를 휴대폰으로 찍을 때 PC와 휴대폰이 블루투스로 연결됩니다). 블루투스가 없는 PC에서는 USB 블루투스 동글을 꽂아 사용하거나, 보안 키(유비키 같은, USB에 꽂거나 휴대폰에 대어 사용하는 작은 인증 장치)를 패스키로 등록해 두고 사용합니다.',
  'kasl.account.device.qrLabel': '기기 추가 주소의 QR 코드. 같은 주소가 옆에 글자로 있습니다.',
  'kasl.account.device.linkLabel': '기기 추가 주소',
  'kasl.account.device.until': '이 주소는 {time}까지, 한 번만 사용할 수 있습니다.',
  'kasl.account.device.expiring': '기기 추가 주소를 사용할 수 있는 시간이 1분 남았습니다.',
  'kasl.account.device.expired':
    '기기 추가 주소의 시간이 지났습니다. 새 주소 만들기를 눌러 다시 만들어 주세요.',
  'kasl.account.device.close': '닫기',
  'kasl.account.device.again': '새 주소 만들기',

  // 복구 코드
  'kasl.account.codes.low':
    '남은 복구 코드가 3개 이하입니다. 다시 발급해 새 코드 10개를 받아 두어 주세요.',
  'kasl.account.codes.regenerate': '복구 코드 다시 발급',
  'kasl.account.codes.regenerateBody':
    '새 복구 코드 10개를 발급합니다. 이전에 받은 코드는 남은 것까지 모두 사용할 수 없게 됩니다. 새 코드는 한 번만 표시합니다.',
  'kasl.account.codes.newTitle': '새 복구 코드',
  'kasl.account.codes.newBody':
    '복구 코드를 다시 발급했습니다. 이전 코드는 모두 사용할 수 없습니다.',
  'kasl.account.codes.newDone': '보관했습니다. 내 계정으로 돌아가기',

  // 이메일 변경
  'kasl.account.emailChange.action': '이메일 변경',
  'kasl.account.emailChange.dialogBody':
    '새 주소로 확인 이메일을 보냅니다. 이메일의 링크를 눌러야 주소가 변경되고, 변경되면 그 사실을 이전 주소에도 알립니다.',
  'kasl.account.emailChange.newEmail': '새 이메일 주소',
  'kasl.account.emailChange.submit': '확인 이메일 보내기',
  'kasl.account.emailChange.format': '이메일 주소를 확인해 주세요. 예: name@example.org',
  'kasl.account.emailChange.pending':
    '{email} 주소의 확인을 기다리고 있습니다. 해당 주소로 보낸 이메일의 링크를 누르면 주소가 변경됩니다.',
  'kasl.account.emailChange.resend': '확인 이메일 다시 보내기',
  'kasl.account.emailChange.resendHint':
    '다시 보내면 앞서 받은 이메일의 링크는 사용할 수 없습니다.',
  'kasl.account.emailChange.sent':
    '{email} 주소로 확인 이메일을 보냈습니다. 이메일의 링크를 눌러 주세요.',

  // 내 로그인 기록
  'kasl.account.history.action': '로그인 기록 보기',
  'kasl.account.history.reauth':
    '로그인 기록을 보려면 본인 확인이 필요합니다. 다시 시도를 눌러 주세요.',
  'kasl.account.history.caption': '내 로그인 기록',
  'kasl.account.history.summary': '모두 {total}건. 최근 기록부터 표시됩니다.',
  'kasl.account.history.at': '일시',
  'kasl.account.history.result': '결과',
  'kasl.account.history.success': '성공',
  'kasl.account.history.failure': '실패',
  'kasl.account.history.ip': 'IP 주소',
  'kasl.account.history.none': '없음',
  'kasl.account.history.reason': '실패 사유',
  'kasl.account.history.empty': '로그인 기록이 없습니다.',
  'kasl.account.history.reason.unknownKey': '등록되지 않은 패스키',
  'kasl.account.history.reason.signature': '패스키 서명이 맞지 않음',
  'kasl.account.history.reason.userVerification': '기기의 본인 확인(지문·얼굴·PIN)이 없음',
  'kasl.account.history.reason.signCount': '패스키 사용 횟수가 맞지 않음(복제 의심)',
  'kasl.account.history.reason.origin': '허용하지 않은 주소에서 시도',
  'kasl.account.history.reason.challenge': '시간이 지났거나 다시 보낸 요청',
  'kasl.account.history.reason.suspended': '일시 중지한 패스키',
  'kasl.account.history.reason.locked': '잠긴 계정',
  'kasl.account.history.reason.disabled': '정지된 계정',
  'kasl.account.history.reason.expired': '사용 기한이 지난 계정',
  'kasl.account.history.reason.malformed': '형식이 맞지 않는 요청',
  'kasl.account.history.reason.otherAccount': '이 계정의 것이 아닌 패스키',
  'kasl.account.history.reason.pending': '아직 설정을 마치지 않은 계정',
  'kasl.account.history.reason.other': '그 밖의 사유',

  // 복구 코드로 로그인
  'kasl.recovery.guide':
    '패스키를 모두 분실했을 때만 사용합니다. 패스키가 하나라도 남아 있으면 그 패스키로 로그인해 주세요. 복구하면 남아 있는 패스키도 모두 무효가 됩니다. 아이디와 복구 코드를 입력하면 등록된 이메일로 확인 링크를 보냅니다.',
  'kasl.recovery.username.required': '아이디를 입력해 주세요.',
  'kasl.recovery.code.label': '복구 코드',
  'kasl.recovery.code.help':
    'XXXX-XXXX-XXXX 형식의 12자리입니다. 하이픈, 공백, 대소문자는 구분하지 않습니다. 붙여 넣어도 됩니다.',
  'kasl.recovery.code.required': '복구 코드를 입력해 주세요.',
  'kasl.recovery.code.format':
    '복구 코드는 12자리입니다(XXXX-XXXX-XXXX). 누락된 글자가 없는지 확인해 주세요.',
  'kasl.recovery.request.action': '확인 이메일 받기',
  'kasl.recovery.request.pending': '확인하는 중입니다.',
  'kasl.recovery.mailUnavailable':
    '지금은 복구 이메일을 보낼 수 없습니다. 다른 최고관리자나 운영 담당자에게 재설정 링크를 요청해 주세요.',
  'kasl.recovery.noCode.title': '복구 코드가 없을 때',
  'kasl.recovery.noCode.body':
    '다른 최고관리자에게 재설정 링크를 요청합니다. 최고관리자가 한 명뿐이면 운영 담당자에게 요청합니다.',
  'kasl.recovery.sent.title': '이메일을 확인하세요',
  'kasl.recovery.sent.body':
    '입력한 아이디와 복구 코드가 맞으면, 등록된 이메일로 10분 동안 사용할 수 있는 확인 링크를 보냈습니다.',
  'kasl.recovery.sent.sameBrowser':
    '새 패스키를 등록할 기기에서 이메일의 링크를 열어 주세요. 링크를 연 브라우저에서 등록을 이어 갑니다.',
  'kasl.recovery.sent.noMail':
    '몇 분이 지나도 이메일이 오지 않으면 아이디와 복구 코드를 확인해 다시 요청해 주세요. 여러 번 틀리면 30분 동안 요청할 수 없습니다.',
  'kasl.recovery.sent.again': '다시 입력',
  'kasl.recovery.confirm.body':
    '복구 확인 링크를 열었습니다. 계속하면 입력한 복구 코드가 사용 처리되고, 15분 안에 새 패스키를 등록해야 합니다. 시간이 모자라면 [시간 연장]으로 15분씩 10번까지 늘릴 수 있습니다.',
  'kasl.recovery.confirm.device':
    '새 패스키는 이 브라우저에서 등록하고, 이 PC나 휴대폰, 보안 키(유비키 같은, USB에 꽂거나 휴대폰에 대어 사용하는 작은 인증 장치)에 저장할 수 있습니다. 휴대폰 브라우저에서 등록하려면 휴대폰에서 이메일의 링크를 열어 주세요.',
  'kasl.recovery.confirm.revoke':
    '새 패스키를 등록하면 이 계정의 기존 패스키는 모두 무효가 되고, 로그인해 있던 기기는 모두 로그아웃됩니다.',
  'kasl.recovery.confirm.action': '복구 계속',
  'kasl.recovery.invalid.body':
    '링크가 만료되었거나 이미 사용되었습니다. 복구 코드 입력부터 다시 해 주세요.',
  'kasl.recovery.expired.title': '복구 시간이 지났습니다',
  'kasl.recovery.expired.body':
    '정해진 시간 안에 패스키를 등록하지 않아 복구가 끝났습니다. 사용한 복구 코드는 다시 사용할 수 없습니다. 다른 복구 코드로 입력부터 다시 해 주세요.',
  'kasl.recovery.register.title': '새 패스키 등록',
  'kasl.recovery.register.until':
    '{time}까지 등록해야 합니다(약 {minutes}분 남음). 시간이 지나면 처음부터 다시 해야 합니다.',
  'kasl.recovery.extend.action': '시간 연장',
  'kasl.recovery.extend.help':
    '시간이 모자라면 [시간 연장]을 눌러 지금부터 15분 동안 이어 갈 수 있습니다(남은 연장 {count}번).',
  'kasl.recovery.extend.none':
    '더 연장할 수 없습니다. 시간 안에 패스키를 등록하지 못하면 복구 코드 입력부터 다시 해야 합니다.',
  'kasl.recovery.extend.done': '시간을 연장했습니다. {time}까지 등록할 수 있습니다.',
  'kasl.recovery.extend.notice':
    '패스키를 등록할 수 있는 시간이 {minutes}분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
  'kasl.recovery.extend.noticeNone':
    '패스키를 등록할 수 있는 시간이 {minutes}분 남았습니다. 더 연장할 수 없습니다.',
  'kasl.recovery.extend.warningTitle': '복구 시간이 곧 끝납니다',
  'kasl.recovery.extend.warningBody':
    '{time}까지 패스키를 등록해야 합니다. [시간 연장]을 누르면 지금부터 15분 동안 이어 갈 수 있습니다(남은 연장 {count}번).',
  'kasl.recovery.extend.warningBodyNone':
    '{time}까지 패스키를 등록해야 합니다. 더 연장할 수 없으니 지금 등록해 주세요.',
  'kasl.recovery.extend.close': '닫기',
  'kasl.recovery.extend.limit':
    '복구 시간을 더 연장할 수 없습니다. 끝나기 전에 패스키를 등록해 주세요.',
  'kasl.recovery.done.title': '새 패스키를 등록했습니다',
  'kasl.recovery.done.body':
    '아직 로그인되지 않았습니다. 로그인 화면에서 새 패스키로 로그인해 주세요.',
  'kasl.recovery.done.revoked':
    '기존 패스키는 모두 무효가 되었습니다. 이전 복구 코드도 사용할 수 없습니다. 아래의 새 복구 코드를 보관해 주세요.',

  // 이메일 확인
  'kasl.verifyEmail.title': '이메일 확인',
  'kasl.verifyEmail.invalid':
    '링크가 만료되었거나 이미 사용되었습니다. 내 계정에서 확인 이메일을 다시 보내 주세요.',
  'kasl.verifyEmail.done.title': '이메일 주소를 확인했습니다',
  'kasl.verifyEmail.done.body': '이제 이 주소로 보안 알림을 받습니다.',
});
