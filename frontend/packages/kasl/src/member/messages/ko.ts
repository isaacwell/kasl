import { koMemberShell } from './ko.shell.ts';

/** 회원 모듈(선택 모듈 `kasl-member`)의 공개 화면 문구 */
export const koMember = {
  ...koMemberShell,
  'kasl.member.field.email': '이메일',
  'kasl.member.field.newEmail': '새 이메일',
  'kasl.member.field.password': '비밀번호',
  'kasl.member.field.newPassword': '새 비밀번호',
  'kasl.member.field.currentPassword': '현재 비밀번호',
  'kasl.member.field.passwordConfirm': '비밀번호 확인',
  'kasl.member.field.newPasswordConfirm': '새 비밀번호 확인',
  'kasl.member.field.nickname': '닉네임',
  'kasl.member.password.show': '{label} 보기',
  'kasl.member.password.rule':
    '{min}~{max}자. 영문 대문자, 영문 소문자, 숫자, 특수문자 가운데 두 종류 이상을 섞어 주세요. 한글은 사용할 수 없습니다. 붙여 넣을 수 있습니다.',
  'kasl.member.password.rule.more':
    '비밀번호가 길수록 다른 사람이 알아맞히기 어려워 길게 정했습니다. 외우기 쉬운 영어 단어 서너 개와 숫자를 이어서 입력하면 길어도 기억하기 쉽습니다. 예: sunny-garden-river-2026. 한글은 기기나 입력기에 따라 다른 글자로 입력되어, 같은 비밀번호를 입력해도 로그인하지 못할 수 있습니다.',
  'kasl.member.password.confirmHelp':
    '잘못 입력하지 않았는지 확인하기 위해 한 번 더 입력받습니다. 붙여 넣을 수 있습니다.',
  'kasl.member.error.emailRequired': '이메일을 입력해 주세요.',
  'kasl.member.error.emailFormat':
    '이메일 주소 형식이 올바르지 않습니다. name@example.com처럼 입력해 주세요.',
  'kasl.member.error.nicknameRequired': '닉네임을 입력해 주세요.',
  'kasl.member.error.password.required': '비밀번호를 입력해 주세요.',
  'kasl.member.error.password.characters':
    '비밀번호에는 영문, 숫자, 특수문자만 사용할 수 있습니다. 한글이나 그 밖의 글자를 삭제해 주세요.',
  'kasl.member.error.password.tooShort':
    '비밀번호는 {min}자 이상이어야 합니다. 현재 {length}자입니다.',
  'kasl.member.error.password.tooLong':
    '비밀번호는 {max}자 이하여야 합니다. 현재 {length}자입니다.',
  'kasl.member.error.password.kinds':
    '영문 대문자, 영문 소문자, 숫자, 특수문자 가운데 두 종류 이상을 섞어 주세요.',
  'kasl.member.error.passwordConfirm.required': '확인을 위해 비밀번호를 한 번 더 입력해 주세요.',
  'kasl.member.error.passwordConfirm.mismatch':
    '위에 입력한 비밀번호와 다릅니다. 같은 비밀번호를 입력해 주세요.',
  'kasl.member.error.currentPasswordRequired': '본인 확인을 위해 현재 비밀번호를 입력해 주세요.',
  'kasl.member.error.ageRequired': '만 14세 이상인지 선택해 주세요.',
  'kasl.member.error.under14': '만 14세 미만은 가입할 수 없습니다.',
  'kasl.member.error.fieldRequired': '{label}을(를) 입력해 주세요.',
  'kasl.member.error.fieldChoiceRequired': '{label}을(를) 선택해 주세요.',
  'kasl.member.error.sensitiveConsent':
    '민감정보를 입력하려면 이 동의가 필요합니다. 동의하거나 민감정보 입력란을 비워 주세요.',
  'kasl.member.error.contentChoice': '내가 작성한 글과 댓글을 남길지 삭제할지 선택해 주세요.',
  'kasl.member.error.rateLimited': '요청이 너무 잦습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.member.error.rateLimitedFor': '요청이 너무 잦습니다. {minutes}분 뒤에 다시 시도해 주세요.',
  'kasl.member.error.network': '서버에 연결하지 못했습니다. 연결을 확인하고 다시 시도해 주세요.',
  'kasl.member.error.unknown': '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.member.error.unknownTrace':
    '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요. 계속되면 사이트에 문의하면서 이 번호를 알려 주세요: {traceId}',
  'kasl.member.link.unusable':
    '사용할 수 없는 링크입니다. 기한이 지났거나 이미 사용한 링크입니다. 이메일을 다시 받아 주세요.',
  // 로그인한 채 로그인·가입 화면을 열었을 때. 로그인·가입 양식 대신 보인다
  'kasl.member.login.already': '이미 로그인했습니다.',
  'kasl.member.login.submit': '로그인',
  'kasl.member.login.newHere': '처음 오셨나요?',
  'kasl.member.login.failed':
    '로그인하지 못했습니다. 이메일과 비밀번호를 확인해 주세요. 여러 번 틀리면 {minutes}분 동안 비밀번호로 로그인할 수 없습니다.',
  'kasl.member.login.forgot': '비밀번호 찾기',
  'kasl.member.login.keepLogin': '로그인 유지',
  'kasl.member.login.keepLoginHelp':
    '이 기기에서 최대 {count}일 동안 다시 로그인하지 않아도 됩니다. 여러 사람이 사용하는 기기에서 활성화하면 다른 사람이 내 계정을 사용할 수 있으니 활성화하지 마세요.',
  'kasl.member.login.inactive.APPROVAL_PENDING':
    '관리자의 승인을 기다리고 있습니다. 승인되면 이메일로 알려 드립니다.',
  'kasl.member.login.inactive.SUSPENDED':
    '이용이 정지된 계정입니다. 사유는 이메일로 알려 드렸습니다. 이의가 있으면 이용약관에 기재된 문의처로 알려 주세요.',
  'kasl.member.login.inactive.SUSPENDED.selfService':
    '정지된 동안에도 내가 작성한 글과 댓글을 삭제하거나 탈퇴할 수 있습니다.',
  'kasl.member.login.inactive.SUSPENDED.selfServiceLink': '내가 작성한 글·댓글 삭제, 회원 탈퇴',
  'kasl.member.login.inactive.SUSPENDED.identity':
    '장애를 복구하는 과정에서 이 계정의 이메일 주소가 이전 값으로 돌아가, 본인 확인이 끝날 때까지 로그인할 수 없습니다. 이용약관에 기재된 문의처로 알려 주세요. 본인임이 확인되면 바로 풀어 드립니다.',
  'kasl.member.suspended.title': '이용이 정지된 계정',
  'kasl.member.suspended.lead':
    '이 화면에서는 내가 작성한 글과 댓글의 삭제, 회원 탈퇴만 할 수 있습니다. 15분이 지나면 다시 로그인해야 합니다.',
  'kasl.member.suspended.content.title': '내가 작성한 글과 댓글',
  'kasl.member.suspended.content.empty': '삭제할 수 있는 글이나 댓글이 없습니다.',
  'kasl.member.suspended.content.measured': '숨김 처리되어 있어 내용을 보여 드리지 않는 게시물',
  'kasl.member.suspended.content.delete': '삭제',
  'kasl.member.suspended.content.deleteLabel': '{summary} 삭제',
  'kasl.member.suspended.content.deleteTitle': '삭제할까요?',
  'kasl.member.suspended.content.deleteConfirm':
    '위의 내용을 삭제합니다. 삭제한 뒤에는 되돌릴 수 없습니다.',
  'kasl.member.suspended.content.deleted': '삭제했습니다.',
  'kasl.member.suspended.content.pages': '{name} 페이지',
  'kasl.member.suspended.content.page': '{page}페이지',
  'kasl.member.suspended.content.previous': '이전 페이지',
  'kasl.member.suspended.content.next': '다음 페이지',
  'kasl.member.suspended.withdraw.title': '회원 탈퇴',
  'kasl.member.suspended.withdraw.help':
    '탈퇴하면 계정과 개인정보를 바로 삭제합니다. 정지에 대한 이의 절차도 함께 끝납니다. 남긴 글과 댓글은 작성자가 "탈퇴한 회원"으로 표시되고, 탈퇴한 뒤에는 본인이 작성한 것인지 확인하기 어려워 삭제를 요청하기 어렵습니다.',
  'kasl.member.suspended.withdraw.jump': '회원 탈퇴로 바로 가기',
  'kasl.member.suspended.leave': '나가기',
  'kasl.member.suspended.left': '이용이 정지된 계정의 화면에서 나왔습니다.',
  'kasl.member.suspended.ended': '시간이 지났습니다. 다시 로그인해 주세요.',
  'kasl.member.signup.alreadyMember': '이미 회원이신가요?',
  'kasl.member.signup.submit': '가입하기',
  'kasl.member.signup.approvalLead':
    '이메일을 인증하고 가입한 뒤 관리자가 승인하면 이용할 수 있습니다.',
  'kasl.member.signup.emailHelp':
    '로그인할 때 사용하는 주소입니다. 이 주소로 6자리 인증 코드를 보냅니다.',
  'kasl.member.signup.nicknameHelp':
    '글과 댓글에서 다른 사람에게 표시되는 이름입니다. 다른 회원이 사용하고 있는 닉네임은 사용할 수 없습니다.',
  'kasl.member.signup.age.legend': '나이 확인',
  'kasl.member.signup.age.help':
    '만 14세 미만은 법에 따라 보호자의 동의가 있어야 가입할 수 있어 묻습니다. 생년월일은 받지 않습니다.',
  'kasl.member.signup.age.over': '만 14세 이상입니다',
  'kasl.member.signup.age.under': '만 14세 미만입니다',
  'kasl.member.signup.extension.required': '추가 정보',
  'kasl.member.signup.extension.optional': '추가 정보',
  'kasl.member.signup.extension.sensitiveField': '{label} (민감정보)',
  'kasl.member.extension.noChoice': '선택하지 않음',
  'kasl.member.extension.unknownChoice': '{value} (지금은 선택할 수 없는 항목)',
  'kasl.member.signup.sensitiveHelp':
    '민감정보는 이 동의가 있어야 받습니다. 동의하지 않아도 가입할 수 있고, 내 정보에서 언제든 철회할 수 있습니다.',
  'kasl.member.signup.consents.legend': '선택 동의',
  'kasl.member.signup.consents.help':
    '동의하지 않아도 가입할 수 있습니다. 내 정보에서 언제든 변경할 수 있습니다.',
  'kasl.member.signup.required.notice':
    '이메일, 비밀번호, 닉네임은 회원 서비스를 제공하는 데 꼭 필요해 동의 없이 처리합니다. 자세한 내용:',
  'kasl.member.signup.closed': '지금은 가입을 받지 않습니다.',
  // 처리방침과 이용약관을 시행하기 전에는 가입을 받지 않는다 (개인정보 보호법 제30조 ①·②, 가입은 이용약관에 동의하는 계약이다)
  'kasl.member.signup.pending':
    '가입을 준비하고 있습니다. 이용약관과 개인정보 처리방침을 공개한 뒤에 가입해 주세요.',
  'kasl.member.signup.terms.legend': '이용약관',
  'kasl.member.signup.terms.help':
    '회원 가입은 이 사이트와 이용 계약을 맺는 일입니다. 약관을 읽고 동의해 주세요.',
  'kasl.member.signup.terms.view': '이용약관 보기',
  'kasl.member.signup.terms.agree': '이용약관(버전 {version}, {date} 시행)에 동의합니다.',
  'kasl.member.error.termsAgreement': '이용약관에 동의해야 가입할 수 있습니다.',
  'kasl.member.error.termsChanged':
    '이용약관이 방금 변경되었습니다. 변경된 약관을 확인하고 다시 동의해 주세요.',
  'kasl.member.signup.inviteOnly':
    '이 사이트는 초대받은 사람만 가입할 수 있습니다. 초대 이메일의 링크로 가입해 주세요.',
  'kasl.member.signup.sendCode': '인증 코드 받기',
  'kasl.member.signup.steps': '{total}단계 가운데 {current}단계',
  // 적은 값은 이 기기에 저장하지 않는다(개인정보): 떠나기 전에 알린다
  'kasl.member.signup.keepOpen':
    '가입을 마칠 때까지 이 화면을 닫거나 새로 고치지 마세요. 입력한 내용은 이 기기에 저장하지 않아 처음부터 다시 해야 합니다.',
  'kasl.member.signup.leaveConfirm':
    '가입을 마치지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제되고 이메일 인증부터 다시 해야 합니다. 나가시겠습니까?',
  'kasl.member.signup.step.email': '이메일',
  'kasl.member.signup.step.code': '인증 코드 입력',
  'kasl.member.signup.step.details': '가입 정보 입력',
  'kasl.member.signup.registeredNotice':
    '이미 가입된 주소라면 인증 코드 대신 로그인 안내 이메일이 전송됩니다. 메일함을 확인해 주세요.',
  'kasl.member.signup.verifiedEmail': '인증한 이메일: {email}',
  // 확인된 상태의 시간 제한과 연장 (KWCAG 6.2.1). 인증 코드 단계(kasl.code.*)와 같은 방식이다
  'kasl.member.signup.timeLeft': '{time}까지 가입을 마쳐 주세요(약 {minutes}분 남음).',
  'kasl.member.signup.extend': '시간 연장',
  'kasl.member.signup.extendHelp':
    '시간이 모자라면 [시간 연장]을 눌러 지금부터 30분 더 사용할 수 있습니다(남은 연장 {count}번). 입력한 내용은 그대로 있습니다.',
  'kasl.member.signup.extendNone':
    '더 연장할 수 없습니다. {time}이 지나면 이메일 인증부터 다시 해야 합니다.',
  'kasl.member.signup.extended': '시간을 연장했습니다. {time}까지 가입을 마쳐 주세요.',
  'kasl.member.signup.notice':
    '가입을 마칠 시간이 {minutes}분 남았습니다. [시간 연장]으로 늘릴 수 있습니다.',
  'kasl.member.signup.noticeNoExtend':
    '가입을 마칠 시간이 {minutes}분 남았습니다. 더 연장할 수 없으니 {time}까지 마쳐 주세요.',
  'kasl.member.signup.warningTitle': '가입을 마칠 시간이 곧 끝납니다',
  'kasl.member.signup.warningBody':
    '{time}까지 가입을 마쳐야 합니다. [시간 연장]을 누르면 지금부터 30분 더 사용할 수 있습니다(남은 연장 {count}번). 입력한 내용은 그대로 있습니다.',
  'kasl.member.signup.warningBodyNoExtend':
    '{time}까지 가입을 마쳐야 합니다. 더 연장할 수 없습니다.',
  'kasl.member.signup.error.extensionLimit':
    '더 연장할 수 없습니다. {time}까지 가입을 마쳐 주세요.',
  'kasl.member.signup.deadlineExpired':
    '가입을 마칠 시간이 지났습니다. 이메일 인증부터 다시 해 주세요. 입력한 닉네임과 선택 항목은 남겨 두고, 비밀번호는 다시 입력해야 합니다.',
  'kasl.member.signup.draftKept':
    '앞서 입력한 닉네임과 선택 항목을 다시 채웠습니다. 비밀번호는 다시 입력해 주세요.',
  'kasl.member.signup.restartEmail': '이메일 인증 다시 하기',
  'kasl.member.signup.done': '가입했습니다. 이제 로그인할 수 있습니다.',
  'kasl.member.signup.doneNext': '가입했습니다. 로그인하면 보던 화면으로 돌아갑니다.',
  'kasl.member.signup.doneApproval':
    '가입 신청을 받았습니다. 관리자가 승인하면 이메일로 알려 드립니다.',
  'kasl.member.signup.verificationExpired':
    '이메일 인증을 마친 뒤 가입을 마칠 시간이 지났습니다. 이메일 인증부터 다시 해 주세요.',
  'kasl.member.reset.requestLead':
    '가입한 이메일을 입력하면 비밀번호를 다시 설정하는 링크를 보냅니다.',
  'kasl.member.reset.requestSubmit': '재설정 이메일 받기',
  'kasl.member.reset.sent':
    '가입된 주소라면 재설정 링크를 이메일로 보냈습니다. 링크는 30분 동안 한 번만 사용할 수 있습니다.',
  'kasl.member.reset.confirmLead':
    '새 비밀번호를 설정합니다. 변경하면 모든 기기에서 로그아웃됩니다. 이 링크는 보낸 때부터 30분 동안 한 번만 사용할 수 있습니다.',
  'kasl.member.reset.linkUntil': '이 링크는 {time}까지 사용할 수 있습니다.',
  'kasl.member.reset.confirmSubmit': '비밀번호 변경',
  'kasl.member.reset.done': '비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요.',
  'kasl.member.reset.again': '재설정 이메일 다시 받기',
  'kasl.member.reset.unlinkNotice.passkeys':
    '이메일의 링크로 비밀번호를 재설정하면 이 계정에 등록한 패스키가 모두 해제됩니다. 다시 사용하려면 로그인한 뒤 내 정보에서 새로 등록해 주세요.',
  'kasl.member.reset.unlinkNotice':
    '이메일의 링크로 비밀번호를 재설정하면 이 계정에 연결한 소셜 계정과 등록한 패스키가 모두 해제됩니다. 다시 사용하려면 로그인한 뒤 내 정보에서 새로 연결하거나 등록해 주세요.',
  'kasl.member.invite.lead': '초대는 {until}까지 사용할 수 있습니다.',
  'kasl.member.invite.leaveConfirm':
    '가입을 마치지 않았습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 다시 하려면 초대 이메일의 링크를 다시 눌러야 합니다. 나가시겠습니까?',
  'kasl.member.invite.email': '초대받은 이메일: {email}',
  'kasl.member.invite.submit': '가입하기',
  'kasl.member.invite.done': '가입했습니다. 이제 로그인할 수 있습니다.',
  'kasl.member.me.lead': '{nickname} 님의 회원 정보입니다.',
  'kasl.member.me.leaveConfirm':
    '저장하지 않았거나 마치지 않은 입력이 있습니다. 이 화면에서 나가면 입력한 내용이 삭제됩니다. 나가시겠습니까?',
  'kasl.member.me.loginNeeded': '내 정보를 보려면 로그인해 주세요.',
  'kasl.member.me.selfCheckLimit':
    '현재 비밀번호를 여러 번 틀려 이 기기에서 로그아웃되었습니다. 다시 로그인해 주세요.',
  'kasl.member.me.saved': '저장했습니다.',
  // 다른 탭이나 기기에서 먼저 바꾼 정보: 서버의 까닭 뒤에 붙는다
  'kasl.member.me.conflict.body':
    '입력한 내용은 저장되지 않았고 입력란에 그대로 있습니다. 최신 내용을 다시 불러오면 입력란의 내용이 최신 내용으로 변경되니, 필요한 내용은 먼저 복사해 주세요.',
  'kasl.member.me.conflict.reload': '최신 내용 다시 불러오기',
  'kasl.member.me.conflict.reloaded': '최신 내용을 불러왔습니다. 확인한 뒤 다시 수정해 주세요.',
  'kasl.member.me.conflict.reloadFailed':
    '최신 내용을 불러오지 못했습니다. 필요한 내용을 복사해 둔 뒤 화면을 새로 고쳐 주세요.',
  'kasl.member.me.policy.changed':
    '개인정보 처리방침이 변경되었습니다. 변경된 내용을 확인해 주세요.',
  'kasl.member.me.policy.acknowledge': '변경된 개인정보 처리방침을 확인했습니다',
  'kasl.member.me.policy.acknowledged': '개인정보 처리방침 확인을 기록했습니다.',
  'kasl.member.me.profile.title': '기본 정보',
  'kasl.member.me.profile.joined': '가입한 날',
  'kasl.member.me.profile.lastLogin': '마지막 로그인',
  'kasl.member.me.profile.never': '없음',
  'kasl.member.me.terms.title': '이용약관',
  'kasl.member.me.terms.agreed': '버전 {version}에 {date} 동의했습니다.',
  'kasl.member.me.terms.previous': '변경된 약관에 다시 동의하기 전에 동의한 약관: {versions}',
  'kasl.member.me.terms.record': '버전 {version}({date})',
  'kasl.member.me.terms.minorCancel':
    '미성년자가 보호자(법정대리인)의 동의 없이 다시 동의했으면 본인이나 보호자가 그 동의를 취소할 수 있습니다. 취소하면 전에 동의한 버전으로 돌아갑니다. 취소는 이용약관에 기재된 문의처로 요청합니다.',
  'kasl.member.me.terms.minorCancel.many':
    '앞의 재동의를 취소하면 그 뒤에 한 재동의도 함께 취소됩니다.',
  'kasl.member.me.terms.view': '지금 시행 중인 이용약관 보기',
  'kasl.member.me.terms.upcomingAdverse':
    '{date}부터 새 이용약관(버전 {version})이 시행됩니다. 회원에게 불리한 변경이 있어, 시행되면 다시 동의를 받습니다.',
  'kasl.member.me.terms.upcomingLink': '시행 예정인 약관 보기',
  'kasl.member.terms.reagree.title': '이용약관이 변경되었습니다',
  'kasl.member.terms.reagree.body':
    '{date}부터 새 이용약관(버전 {version})이 시행되었습니다. 회원에게 불리할 수 있는 변경이 있어 동의를 다시 받습니다.',
  'kasl.member.terms.reagree.viewNew': '변경된 이용약관(버전 {version}) 보기',
  'kasl.member.terms.reagree.viewAgreed': '전에 동의한 이용약관(버전 {version}) 보기',
  'kasl.member.terms.reagree.minor':
    '미성년자는 보호자(법정대리인)와 함께 읽고 동의해 주세요. 보호자의 동의 없이 한 동의는 본인이나 보호자가 취소할 수 있습니다. 취소는 이용약관에 기재된 문의처로 요청합니다.',
  'kasl.member.terms.reagree.agree': '변경된 이용약관에 동의합니다',
  'kasl.member.terms.reagree.done': '이용약관(버전 {version})에 동의했습니다.',
  'kasl.member.terms.reagree.changed':
    '동의하기 전에 이용약관이 다시 변경되었습니다. 버전 {version}을(를) 확인하고 다시 동의해 주세요.',
  'kasl.member.terms.reagree.decline':
    '동의하지 않으면 회원 기능을 사용할 수 없습니다. 내 정보의 확인과 수정, 내가 작성한 글과 댓글의 확인과 삭제, 개인정보에 관한 권리의 행사, 탈퇴는 할 수 있습니다. 동의하지 않는다고 계정이 삭제되지는 않으며, 언제든지 동의하고 다시 이용할 수 있습니다. 탈퇴는 이 화면의 "회원 탈퇴" 탭에서 합니다.',
  'kasl.member.me.profile.save': '닉네임 저장',
  'kasl.member.me.consents.title': '동의 관리',
  'kasl.member.me.consents.none': '선택 동의 항목이 없습니다.',
  'kasl.member.me.consents.agreed': '{date}에 동의함',
  'kasl.member.me.consents.notAgreed': '동의하지 않음',
  'kasl.member.me.consents.agree': '{label} 동의',
  'kasl.member.me.consents.withdraw': '{label} 동의 철회',
  'kasl.member.me.consents.saved': '{label}에 동의했습니다.',
  'kasl.member.me.consents.withdrawn': '{label} 동의를 철회했습니다.',
  'kasl.member.me.consents.help': '민감정보 동의를 철회하면 입력해 둔 민감정보가 바로 삭제됩니다.',
  // 되돌릴 수 없는 변경 앞의 확인 단계 (WCAG 3.3.4)
  'kasl.member.confirm.cancel': '취소',
  'kasl.member.me.consents.withdrawConfirm.title': '{label} 동의를 철회할까요?',
  'kasl.member.me.consents.withdrawConfirm.body':
    '철회하면 이 동의로 입력해 둔 민감정보가 바로 삭제되고 복구할 수 없습니다. 다시 동의하면 정보를 새로 입력해야 합니다.',
  'kasl.member.me.extension.title': '추가 정보',
  'kasl.member.me.extension.needConsent':
    '민감정보 항목은 위의 동의 관리에서 동의한 뒤에 입력할 수 있습니다.',
  'kasl.member.me.section.failed':
    '이 부분을 표시하지 못했습니다. 화면을 새로 고쳐도 표시되지 않으면 사이트 운영자에게 알려 주세요.',
  'kasl.member.me.extension.unreadable':
    '저장된 추가 정보를 불러오지 못해 지금은 보거나 수정할 수 없습니다. 저장된 내용은 삭제되지 않았습니다. 계속되면 사이트에 문의해 주세요.',
  'kasl.member.me.extension.save': '추가 정보 저장',
  'kasl.member.me.email.title': '이메일 변경',
  'kasl.member.me.email.help':
    '현재 이메일: {email}. 새 주소로 보낸 6자리 인증 코드를 이 화면에 입력해야 변경됩니다.',
  'kasl.member.me.email.open': '새 이메일 주소로 변경',
  'kasl.member.me.email.submit': '인증 코드 받기',
  'kasl.member.me.email.resendHelp':
    '새 코드를 받으려면 현재 비밀번호를 다시 입력해 주세요. 새 코드를 받으면 앞서 받은 코드는 사용할 수 없습니다.',
  'kasl.member.me.email.codeStep': '새 이메일의 인증 코드 입력',
  'kasl.member.me.email.registeredNotice':
    '이미 가입된 주소라면 인증 코드 대신 "이미 가입된 주소"라는 안내 이메일이 전송됩니다.',
  'kasl.member.me.email.confirm': '이메일 변경',
  'kasl.member.me.email.changed':
    '이메일을 변경했습니다. 모든 기기에서 로그아웃되었으니 새 이메일로 다시 로그인해 주세요.',
  'kasl.member.me.email.same': '지금 사용하는 이메일과 같습니다. 새 이메일 주소를 입력해 주세요.',
  'kasl.member.me.email.checkStep': '지금 이메일의 인증 코드 입력',
  'kasl.member.me.email.checkSubmit': '확인하고 새 이메일로 코드 받기',
  'kasl.member.me.email.cancelled':
    '이메일 변경을 취소했습니다. 이메일 주소는 변경되지 않았습니다.',
  'kasl.member.me.password.title': '비밀번호 변경',
  'kasl.member.me.password.open': '새 비밀번호로 변경',
  'kasl.member.me.password.submit': '비밀번호 변경',
  'kasl.member.me.password.done': '비밀번호를 변경했습니다. 다른 기기에서는 로그아웃되었습니다.',
  'kasl.member.me.inquiries.title': '내 문의',
  'kasl.member.me.inquiries.empty':
    '로그인해서 보낸 문의가 없습니다. 로그인하지 않고 보낸 문의는 답변 알림 이메일의 링크로 확인할 수 있습니다.',
  'kasl.member.me.inquiries.answered': '답변 완료',
  'kasl.member.me.inquiries.waiting': '답변 대기',
  'kasl.member.me.inquiries.show': '{form} 문의와 답변 보기',
  'kasl.member.me.inquiries.hide': '{form} 문의와 답변 접기',
  'kasl.member.me.tab.profile': '기본 정보와 동의',
  'kasl.member.me.tab.records': '문의와 기록',
  'kasl.member.me.tab.security': '로그인과 보안',
  'kasl.member.me.tab.withdraw': '회원 탈퇴',
  'kasl.member.me.logout.action': '로그아웃',
  'kasl.member.me.withdraw.title': '회원 탈퇴',
  'kasl.member.me.withdraw.help':
    '탈퇴하면 회원 정보가 바로 삭제되고 되돌릴 수 없습니다. 로그인해서 보낸 문의는 계정과의 연결만 끊기고, 양식의 보유 기간까지 보관된 뒤 파기됩니다.',
  'kasl.member.me.withdraw.content.legend': '내가 작성한 글과 댓글',
  'kasl.member.me.withdraw.content.keep': '남깁니다 (작성자 정보는 삭제됩니다)',
  'kasl.member.me.withdraw.content.keepNotice':
    '남긴 글과 댓글은 작성자 정보가 삭제되어, 나중에 삭제를 요청하셔도 본인이 작성한 것인지 확인할 수 없습니다. 삭제하고 싶은 것이 있으면 탈퇴하기 전에 직접 삭제하거나 "모두 삭제합니다"를 선택해 주세요. 탈퇴한 뒤에 남긴 글이나 댓글의 삭제를 원하시면 개인정보 처리방침의 연락처로 요청해 주세요. 담당자가 내용을 보고 판단해 알려 드립니다.',
  'kasl.member.me.withdraw.content.delete': '모두 삭제합니다',
  'kasl.member.me.withdraw.content.deleteExcept': '아래에 안내한 것을 제외하고 모두 삭제합니다',
  'kasl.member.me.withdraw.kept.title':
    '아래의 내용은 위의 선택과 관계없이 남습니다. 작성자 정보는 삭제됩니다.',
  'kasl.member.me.withdraw.kept.item': '{name} {count}건: {text}',
  'kasl.member.me.withdraw.notices.failed':
    '탈퇴한 뒤에도 남는 내용이 있는지 확인하지 못했습니다. 다시 확인하거나 잠시 뒤에 탈퇴해 주세요.',
  'kasl.member.me.withdraw.notices.retry': '남는 내용 다시 확인',
  'kasl.member.me.withdraw.submit': '탈퇴하기',
  // 보류 중의 탈퇴도 같은 문구다
  'kasl.member.me.withdraw.confirm.title': '정말 탈퇴할까요?',
  'kasl.member.me.withdraw.confirm.body': '회원 정보가 바로 삭제되고 되돌릴 수 없습니다.',
  'kasl.member.me.withdraw.confirm.keep':
    '내가 작성한 글과 댓글은 남기고 작성자 정보만 삭제합니다.',
  'kasl.member.me.withdraw.confirm.delete': '내가 작성한 글과 댓글도 모두 삭제합니다.',
  'kasl.member.me.withdraw.confirm.deleteExcept':
    '내가 작성한 글과 댓글도 아래에 안내한 것을 제외하고 모두 삭제합니다.',
  'kasl.member.me.withdraw.confirm.code':
    '다음 단계에서 {email} 주소로 받은 인증 코드를 입력하면 탈퇴됩니다.',
  'kasl.member.me.withdraw.checkStep': '인증 코드를 입력하면 탈퇴됩니다',
  'kasl.member.me.withdraw.done':
    '탈퇴 처리가 끝났습니다. 법령에 따라 보존해야 하는 정보는 분리해 보관하고 그 기간이 끝나면 지체 없이 파기합니다.',
  'kasl.member.guardian.childNotice.who':
    '{site}(연락처: {contact})이에요. 만 14세가 안 된 어린이는 보호자(부모님 등 법정대리인)가 먼저 동의해야 가입할 수 있어요.',
  'kasl.member.guardian.childNotice.why':
    '다음 단계는 보호자와 함께 해 주세요. 보호자가 이 화면에서 가입과 개인정보 처리에 동의한다는 문구를 직접 체크하고 휴대폰으로 본인인증을 해요.',
  'kasl.member.guardian.childNotice.use':
    '보호자가 동의하기 전에는 여러분의 정보(이메일, 닉네임, 비밀번호)를 받지 않아요. 보호자의 이름이나 연락처도 받지 않아요.',
  'kasl.member.guardian.childNotice.guide': '내 정보를 어떻게 쓰고 지키는지 쉬운 말로 읽어 보기',
  'kasl.member.me.consents.reconsent':
    '동의 문구가 변경되었습니다. 다시 동의하시기 전까지 이 항목은 처리하지 않습니다.',
  'kasl.member.login.nextChosen': '로그인하면 보던 화면으로 돌아갑니다.',
  'kasl.member.login.next': '로그인이 필요한 화면입니다. 로그인하면 보던 화면으로 돌아갑니다.',
  'kasl.member.passkey.login': '패스키로 로그인',
  // 휴대폰 패스키로 PC에서 로그인할 때의 블루투스 안내
  'kasl.member.passkey.loginHelp.subject': '휴대폰의 패스키로 PC에서 로그인하기',
  'kasl.member.passkey.loginHelp.short': '휴대폰에 저장한 패스키로 PC에서도 로그인할 수 있습니다.',
  'kasl.member.passkey.loginHelp':
    '휴대폰에 저장한 패스키로 PC에서 로그인하려면 [패스키로 로그인]을 누른 뒤 휴대폰을 선택하고, 화면에 표시되는 QR 코드를 휴대폰 카메라로 찍습니다. 이때 PC와 휴대폰이 블루투스로 연결되므로 PC에 블루투스가 있어야 합니다. 블루투스가 없는 PC에서는 USB 블루투스 동글을 꽂아 사용하거나, 보안 키를 패스키로 등록해 두고 사용합니다.',
  'kasl.member.login.otherFailed':
    '로그인하지 못했습니다. 등록하거나 연결해 둔 수단인지 확인하고, 안 되면 이메일과 비밀번호로 로그인해 주세요.',
  'kasl.member.passkey.title': '패스키',
  'kasl.member.passkey.lead':
    '패스키를 등록하면 비밀번호 없이 로그인할 수 있습니다. 5개까지 등록할 수 있고, 삭제해도 비밀번호로 로그인할 수 있습니다.',
  'kasl.member.passkey.bluetooth':
    '휴대폰에 저장한 패스키로 PC에서 로그인하려면 해당 PC에 블루투스가 있어야 합니다. 로그인 화면에서 휴대폰을 선택하면 표시되는 QR 코드를 휴대폰으로 찍을 때 PC와 휴대폰이 블루투스로 연결되기 때문입니다. 블루투스가 없는 PC에서는 USB 블루투스 동글을 꽂아 사용하거나, 보안 키(유비키 같은, USB에 꽂거나 휴대폰에 대어 사용하는 작은 인증 장치)를 패스키로 등록해 두고 사용합니다.',
  'kasl.member.passkey.none': '등록한 패스키가 없습니다.',
  'kasl.member.passkey.item': '{name} ({date} 등록)',
  'kasl.member.passkey.delete': '{name} 삭제',
  'kasl.member.passkey.deleted': '{name} 패스키를 삭제했습니다.',
  'kasl.member.passkey.deleteConfirm.title': '{name} 패스키를 삭제할까요?',
  'kasl.member.passkey.deleteConfirm.body':
    '삭제한 패스키는 복구할 수 없습니다. 이 기기로 다시 패스키 로그인을 하려면 새로 등록해야 합니다.',
  'kasl.member.passkey.name': '패스키 이름',
  'kasl.member.passkey.name.help':
    '어느 기기인지 알아볼 이름입니다. 이 기기의 운영체제와 브라우저 이름을 채워 두었습니다. 알아보기 쉬운 이름(예: 집 노트북)으로 변경해도 됩니다.',
  'kasl.member.passkey.name.required':
    '패스키 이름을 입력해 주세요. 나중에 목록에서 어느 기기의 패스키인지 알아보는 데 사용합니다.',
  'kasl.member.passkey.name.fallback': '내 기기',
  'kasl.member.passkey.open': '패스키 추가',
  'kasl.member.passkey.register': '패스키 등록',
  'kasl.member.passkey.registered':
    '패스키를 등록했습니다. 다음부터 패스키로 로그인할 수 있습니다.',
  'kasl.member.passkey.checkStep': '패스키를 등록하기 전에 이메일의 인증 코드 입력',
  'kasl.member.passkey.checkSubmit': '확인하고 계속',
  'kasl.member.passkey.readyStep': '확인했습니다. 이제 패스키를 등록해 주세요',
  'kasl.member.passkey.readyLead':
    '[패스키 등록]을 누르면 브라우저의 패스키 창이 열립니다. "{name}" 이름으로 등록합니다.',
  'kasl.member.passkey.cancelled': '패스키를 등록하지 않았습니다.',
  'kasl.member.passkey.unsupported':
    '이 브라우저에서는 패스키를 등록할 수 없습니다. 패스키를 지원하는 브라우저와 보안 연결(https)에서 등록해 주세요.',
  // 2단계 로그인: 로그인 화면의 두 번째 확인
  'kasl.member.twoStep.login.title': '한 번 더 확인',
  'kasl.member.twoStep.login.lead.password':
    '이 계정은 2단계 로그인을 사용 중입니다. 비밀번호는 확인했습니다. 아래 방법으로 한 번 더 확인하면 로그인됩니다.',
  'kasl.member.twoStep.login.lead.social':
    '이 계정은 2단계 로그인을 사용 중입니다. 소셜 계정은 확인했습니다. 아래 방법으로 한 번 더 확인하면 로그인됩니다.',
  'kasl.member.twoStep.login.passkey': '패스키로 확인',
  'kasl.member.twoStep.login.emailCode': '이메일로 인증 코드 받기',
  'kasl.member.twoStep.login.emailCodeHelp':
    '이메일을 선택하면 이 계정에 등록된 이메일 주소로 6자리 인증 코드를 보냅니다.',
  'kasl.member.twoStep.login.sending': '이 계정의 이메일로 인증 코드를 보내고 있습니다.',
  'kasl.member.twoStep.login.codeHeading': '이메일 인증 코드 입력',
  'kasl.member.twoStep.login.codeNote':
    '인증 코드를 다시 받아도 이메일이 오지 않으면 사이트 운영자에게 문의해 주세요.',
  'kasl.member.twoStep.login.submit': '확인하고 로그인',
  'kasl.member.twoStep.login.restart': '처음부터 다시 로그인',
  'kasl.member.twoStep.login.passkeyFailed':
    '패스키로 확인하지 못했습니다. 이 계정에 등록한 패스키인지 확인하고 다시 시도하거나, 이메일 인증 코드로 확인해 주세요.',
  'kasl.member.twoStep.login.mailLimit':
    '이 계정의 주소로 보낼 수 있는 이메일 수를 넘어 인증 코드를 보내지 못했습니다. 한 시간 뒤에 다시 받아 주세요. 하루 한도까지 넘었다면 다음 날 받을 수 있습니다.',
  // 2단계 로그인: 내 정보의 구역
  'kasl.member.twoStep.title': '2단계 로그인',
  'kasl.member.twoStep.state.off': '상태: 사용 안 함',
  'kasl.member.twoStep.state.on': '상태: 사용 중({date}부터)',
  'kasl.member.twoStep.lead':
    '2단계 로그인을 활성화하면 비밀번호나 소셜 계정으로 로그인하는 경우, 등록한 패스키 또는 내 이메일({email})로 받은 인증 코드로 한 번 더 확인합니다. 비밀번호가 다른 사람에게 알려져도 그 사람은 비밀번호만으로 로그인할 수 없습니다.',
  'kasl.member.twoStep.lead.passwordOnly':
    '2단계 로그인을 활성화하면 비밀번호로 로그인하는 경우, 등록한 패스키 또는 내 이메일({email})로 받은 인증 코드로 한 번 더 확인합니다. 비밀번호가 다른 사람에게 알려져도 그 사람은 비밀번호만으로 로그인할 수 없습니다.',
  'kasl.member.twoStep.noExtra':
    '패스키로 로그인하는 경우에는 더 확인하지 않습니다. 패스키는 기기를 가지고 있는지와 기기의 잠금 해제(지문, 얼굴, PIN)를 함께 확인합니다. 로그인 유지를 선택한 기기도 유지 기간에는 다시 확인하지 않습니다.',
  'kasl.member.twoStep.limit':
    '2단계 로그인으로도 차단하지 못하는 경우가 있습니다. {email} 메일함을 사용할 수 있는 사람은 비밀번호 재설정 이메일과 인증 코드를 모두 받을 수 있습니다. 이메일 계정의 비밀번호와 보안 설정도 함께 관리해 주세요.',
  'kasl.member.twoStep.onEffect':
    '활성화하면 이 기기를 제외한 모든 기기에서 로그아웃되고, 로그인 유지는 이 기기를 포함해 모두 해제됩니다.',
  'kasl.member.twoStep.passkeys':
    '지금 등록된 패스키가 {count}개 있습니다. 2단계 로그인을 활성화해도 이 패스키로는 한 번 더 확인하지 않고 로그인할 수 있습니다. 회원님이 등록하지 않은 패스키가 있으면 아래 패스키 목록에서 삭제한 뒤에 활성화해 주세요.',
  'kasl.member.twoStep.lostMail':
    '이 이메일을 받을 수 없게 되기 전에 먼저 이메일을 변경해 주세요. 이메일을 받을 수 없고 등록한 패스키도 없으면 로그인할 수 없고, 로그인한 기기에서도 이메일을 변경하거나 2단계 로그인을 비활성화할 수 없습니다. 이때는 사이트 운영자에게 문의해 주세요. 운영자가 회원 본인인지 확인한 뒤 2단계 로그인을 비활성화합니다.',
  // 2단계 로그인을 켠 회원이 로그인 수단을 바꾸기 전의 확인
  'kasl.member.secondCheck.email': '이메일을 변경',
  'kasl.member.secondCheck.passkey': '패스키를 등록',
  'kasl.member.secondCheck.withdraw': '탈퇴',
  'kasl.member.secondCheck.why':
    '2단계 로그인을 사용 중이므로 {subject}하려면 현재 비밀번호를 입력한 뒤, 지금 이메일({email})로 받은 인증 코드나 이미 등록한 패스키로 한 번 더 확인합니다.',
  'kasl.member.secondCheck.lost':
    '지금 이메일을 받을 수 없고 등록한 패스키도 없으면 사이트 운영자에게 문의해 주세요. 운영자가 회원 본인인지 확인하고 2단계 로그인을 비활성화하면, 그 뒤에는 현재 비밀번호만 입력해 진행할 수 있습니다.',
  'kasl.member.secondCheck.passwordHelp':
    '본인 확인을 위해 현재 비밀번호를 입력하고, 등록한 패스키로 확인하거나 {email} 주소로 인증 코드를 받아 확인해 주세요.',
  'kasl.member.twoStep.turnOn': '2단계 로그인 활성화',
  'kasl.member.twoStep.turnOff': '2단계 로그인 비활성화',
  'kasl.member.twoStep.passwordHelp':
    '본인 확인을 위해 현재 비밀번호를 입력하면 {email} 주소로 인증 코드를 보냅니다.',
  'kasl.member.twoStep.sendCode': '인증 코드 받기',
  'kasl.member.twoStep.codeHeading.on': '인증 코드를 입력하면 2단계 로그인이 활성화됩니다',
  'kasl.member.twoStep.codeHeading.off': '인증 코드를 입력하면 2단계 로그인이 비활성화됩니다',
  'kasl.member.twoStep.cancel': '취소',
  'kasl.member.twoStep.cancelled': '2단계 로그인 설정을 변경하지 않았습니다.',
  'kasl.member.twoStep.done.on':
    '2단계 로그인을 활성화했습니다. 다른 기기는 모두 로그아웃되었습니다.',
  'kasl.member.twoStep.done.off':
    '2단계 로그인을 비활성화했습니다. 이제 비밀번호만 입력하면 로그인됩니다.',
  'kasl.member.usageNotice.title': '개인정보 이용·제공 내역 통지',
  'kasl.member.usageNotice.lead':
    '이 사이트는 개인정보를 어떻게 이용하고 다른 곳에 제공했는지 법에 따라 해마다 한 번 이상 이메일로 알려 드립니다. 받고 싶지 않으면 아래에서 받지 않도록 변경할 수 있고, 언제든 다시 받을 수 있습니다. 받지 않아도 처리방침과 이 화면의 기록에서 같은 내용을 볼 수 있습니다.',
  'kasl.member.usageNotice.receiving': '지금 통지를 받고 있습니다.',
  'kasl.member.usageNotice.refused': '{at}에 통지를 받지 않기로 했습니다.',
  'kasl.member.usageNotice.refuse': '통지 받지 않기',
  'kasl.member.usageNotice.accept': '통지 다시 받기',
  'kasl.member.usageNotice.refusedDone': '앞으로 개인정보 이용·제공 내역 통지를 보내지 않습니다.',
  'kasl.member.usageNotice.accepted': '앞으로 개인정보 이용·제공 내역 통지를 받습니다.',
  'kasl.member.usageNoticeLink.lead':
    '이 이메일 주소로 보낸 개인정보 이용·제공 내역 통지를 받을지 선택합니다. 아래 버튼을 눌러야 변경됩니다.',
  'kasl.member.usageNoticeLink.receiving': '지금 이 이메일 주소로 통지를 받고 있습니다.',
  'kasl.member.usageNoticeLink.refused': '지금 이 이메일 주소로는 통지를 받지 않습니다.',
  'kasl.member.usageNoticeLink.refuse': '받지 않기',
  'kasl.member.usageNoticeLink.accept': '다시 받기',
  'kasl.member.usageNoticeLink.alternative':
    '로그인한 뒤 내 정보의 "개인정보 이용·제공 내역 통지"에서도 변경할 수 있습니다.',
  'kasl.member.usageNoticeLink.me': '내 정보로 가기',
  'kasl.member.usageNoticeLink.unusable':
    '사용할 수 없는 링크입니다. 기한이 지났거나 링크가 잘렸을 수 있습니다. 로그인한 뒤 내 정보에서 통지를 받을지 선택할 수 있습니다.',
  'kasl.member.usageNoticeLink.notTarget':
    '이 사이트는 지금 개인정보 이용·제공 내역 통지를 보내지 않습니다.',
  'kasl.member.accessInfo.title': '내 개인정보를 다른 곳에 제공하거나 추가로 이용한 기록',
  'kasl.member.accessInfo.lead':
    '이 사이트가 법에 따라 회원님의 개인정보를 수사기관 등 다른 곳에 제공하거나 수집한 목적 외로 추가로 이용한 기록으로, 회원님이 법에 따라 열람할 수 있는 내용입니다. 더 자세한 열람을 원하시면 아래 요구 화면이나 개인정보 처리방침에 있는 방법으로 요구해 주세요.',
  'kasl.member.accessInfo.requestLink': '개인정보 열람·정정·삭제·처리정지 요구하기',
  'kasl.member.accessInfo.none': '알려 드릴 제공 기록이 없습니다.',
  'kasl.member.accessInfo.item': '{on}: {recipient}에 {items} 제공(목적: {purpose}, {basis})',
  'kasl.member.accessInfo.thirdParty': '제3자 제공 현황',
  'kasl.member.accessInfo.additionalUses': '처음 알린 목적 외로 추가 이용한 내역',
  'kasl.member.accessInfo.additionalUses.lead':
    '이 사이트가 법에 따라 회원님의 개인정보를 처음 수집한 목적 외로 추가로 이용한 기록입니다.',
  'kasl.member.accessInfo.additionalUses.none': '알려 드릴 추가 이용 기록이 없습니다.',
  'kasl.member.accessInfo.additionalUse':
    '{on}: {recipient}이(가) {items}을(를) {purpose}에 이용({basis})',
  'kasl.member.accessInfo.dateUnknown': '날짜 기록 없음',
  'kasl.member.accessInfo.basis.WARRANT': '영장에 따라',
  'kasl.member.accessInfo.basis.A18_2.1': '본인의 별도 동의에 따라',
  'kasl.member.accessInfo.basis.A18_2.2': '다른 법률의 특별한 규정에 따라',
  'kasl.member.accessInfo.basis.A18_2.3': '급박한 생명·신체·재산의 이익을 위해',
  'kasl.member.accessInfo.basis.A18_2.5': '소관 업무를 위해(개인정보보호위원회 심의·의결)',
  'kasl.member.accessInfo.basis.A18_2.6': '조약·국제협정의 이행을 위해',
  'kasl.member.accessInfo.basis.A18_2.7': '범죄의 수사와 공소를 위해',
  'kasl.member.accessInfo.basis.A18_2.8': '법원의 재판업무를 위해',
  'kasl.member.accessInfo.basis.A18_2.9': '형·감호·보호처분의 집행을 위해',
  'kasl.member.accessInfo.basis.A18_2.10': '공중위생 등 공공의 안전을 위해',
  'kasl.member.accessInfo.basis.A18_2': '법에 따른 목적 외 제공으로',
  'kasl.member.accessInfo.basis.A17_1_1': '본인의 동의에 따라',
  'kasl.member.accessInfo.basis.A17_1_2': '수집한 목적의 범위에서 법에 따라',
  'kasl.member.accessInfo.basis.A17_4': '수집 목적과 합리적으로 관련된 범위에서',
  'kasl.member.accessInfo.continuous': '계속 제공하고 있거나 제공했던 곳',
  'kasl.member.accessInfo.continuous.lead':
    '정해진 곳에 계속 제공하는 경우는 날짜별 기록 대신 제공한 기간으로 알려 드립니다.',
  'kasl.member.accessInfo.continuous.item':
    '{period}: {recipient}에 {items} 제공(목적: {purpose}, {basis})',
  'kasl.member.accessInfo.continuous.since': '{from}부터 지금까지',
  'kasl.member.accessInfo.continuous.between': '{from}부터 {to}까지',
  'kasl.member.accessInfo.consent.now': '{from}에 동의함',
  'kasl.member.accessInfo.consent.between': '{from}에 동의, {to}에 철회함',
  'kasl.member.provision.recipient': '제공받는 자',
  'kasl.member.provision.recipientWithContact': '{recipient}(연락처: {contact})',
  'kasl.member.provision.purpose': '제공받는 자의 이용 목적',
  'kasl.member.provision.items': '제공하는 항목',
  'kasl.member.provision.retention': '제공받는 자의 보유·이용 기간',
  'kasl.member.provision.refusal': '동의를 거부할 권리와 불이익',
  'kasl.member.provision.none': '정하지 않음',
  'kasl.member.devices.title': '로그인 유지 중인 기기',
  'kasl.member.devices.lead':
    '"로그인 유지"를 활성화하고 로그인한 기기입니다. 모르는 기기가 있으면 해당 기기를 로그아웃시키고 비밀번호를 변경해 주세요. 로그아웃된 기기에서는 다시 로그인해야 합니다.',
  'kasl.member.devices.none': '로그인 유지를 사용하는 기기가 없습니다.',
  'kasl.member.devices.unknown': '알 수 없는 기기',
  'kasl.member.devices.item': '{name} (설정한 시각 {created}, 마지막 사용 {used})',
  'kasl.member.devices.current': '- 이 기기',
  'kasl.member.devices.end': '{name} 로그아웃',
  'kasl.member.devices.ended': '{name}의 로그인 유지를 해제했습니다.',
  'kasl.member.devices.endAll': '모두 로그아웃',
  'kasl.member.devices.endedAll': '모든 기기의 로그인 유지를 해제했습니다.',
  'kasl.member.social.loginWith': '{provider}(으)로 로그인',
  'kasl.member.social.title': '소셜 계정 연결',
  'kasl.member.social.open': '다른 계정 연결',
  'kasl.member.social.lead':
    '소셜 계정을 연결하면 해당 계정으로 로그인할 수 있습니다. 같은 이메일이어도 자동으로 연결되지 않습니다.',
  'kasl.member.social.linked': '{provider}: {date} 연결',
  'kasl.member.social.notLinked': '{provider}: 연결 안 됨',
  'kasl.member.social.link': '{provider} 연결하기',
  'kasl.member.social.unlink': '{provider} 연결 해제',
  'kasl.member.social.unlinked': '{provider} 연결을 해제했습니다.',
  'kasl.member.social.unlinkConfirm.title': '{provider} 연결을 해제할까요?',
  'kasl.member.social.unlinkConfirm.body':
    '해제하면 {provider} 계정으로 로그인할 수 없습니다. 다시 사용하려면 현재 비밀번호를 입력하고 새로 연결해야 합니다.',
  'kasl.member.social.passwordHelp':
    '소셜 계정을 연결하려면 본인 확인을 위해 현재 비밀번호를 다시 입력해 주세요. 연결하거나 해제하면 이메일로 알려 드립니다.',
  'kasl.member.socialCallback.linked':
    '소셜 계정을 연결했습니다. 다음부터 해당 계정으로 로그인할 수 있습니다.',
  'kasl.member.socialCallback.notLinked':
    '이 소셜 계정에 연결된 회원이 없습니다. 이메일과 비밀번호로 로그인한 뒤 내 정보에서 소셜 계정을 연결해 주세요.',
  'kasl.member.socialCallback.alreadyLinked':
    '이미 다른 회원에 연결된 소셜 계정입니다. 다른 계정으로 다시 시도해 주세요.',
  'kasl.member.socialCallback.invalid':
    '소셜 로그인을 끝내지 못했습니다. 시간이 지났거나 이미 사용한 요청입니다. 로그인 화면에서 다시 시도해 주세요.',
  'kasl.member.identity.title': '본인인증',
  'kasl.member.identity.none': '아직 본인인증을 하지 않았습니다.',
  'kasl.member.identity.verified': '{date}에 본인인증했습니다.',
  'kasl.member.identity.adult': '성인으로 확인되었습니다.',
  'kasl.member.identity.name': '성명: {name}',
  'kasl.member.identity.verify': '{provider}(으)로 본인인증하기',
  'kasl.member.identity.again': '{provider}(으)로 다시 본인인증하기',
  'kasl.member.identity.done': '본인인증을 마쳤습니다.',
  'kasl.member.identity.cancelled': '본인인증을 취소했습니다. 다시 하려면 아래 버튼을 눌러 주세요.',
  'kasl.member.identity.duplicate':
    '같은 사람이 다른 계정으로 이미 본인인증했습니다. 해당 계정으로 로그인해 주세요.',
  'kasl.member.identity.failed': '본인인증 결과를 확인하지 못했습니다. 다시 인증해 주세요.',
  'kasl.member.identity.expired':
    '본인인증 요청의 기한(10분)이 지났거나 이미 사용한 요청입니다. 버튼을 눌러 처음부터 다시 인증해 주세요.',
  'kasl.member.body.loading': '편집기를 불러오는 중입니다.',
  'kasl.member.body.notReady':
    '편집기를 아직 불러오지 못했습니다. 편집기가 나타난 뒤 내용을 입력하고 다시 저장해 주세요.',
  'kasl.member.body.loadFailed': '편집기를 불러오지 못했습니다.',
  'kasl.member.body.loadFailed.help':
    '인터넷 연결을 확인하고 [편집기 다시 불러오기]를 눌러 주세요. 계속되면 다른 입력란의 내용을 복사해 둔 뒤 이 화면을 새로 고쳐 주세요.',
  'kasl.member.body.reload': '편집기 다시 불러오기',
  'kasl.member.image.loading': '이미지 입력란을 불러오는 중입니다.',
  'kasl.member.image.notReady':
    '이미지 입력란을 아직 불러오지 못했습니다. 입력란이 나타난 뒤 다시 저장해 주세요.',
  'kasl.member.image.loadFailed': '이미지 입력란을 불러오지 못했습니다.',
  'kasl.member.image.loadFailed.help':
    '인터넷 연결을 확인하고 [이미지 입력란 다시 불러오기]를 눌러 주세요.',
  'kasl.member.image.reload': '이미지 입력란 다시 불러오기',
  'kasl.member.image.unavailable': '지금은 이 사이트에 이미지를 업로드할 수 없습니다.',
  'kasl.member.image.required': '이미지를 선택해 업로드해 주세요.',
  'kasl.member.image.busy': '이미지를 업로드하는 중입니다. 업로드가 끝난 뒤 다시 저장해 주세요.',
  'kasl.member.document.loading': '업로드할 수 있는 문서의 형식과 용량을 확인하는 중입니다.',
  'kasl.member.document.loadFailed': '업로드할 수 있는 문서의 형식과 용량을 확인하지 못했습니다.',
  'kasl.member.document.reload': '다시 확인하기',
  'kasl.member.document.disabled': '이 사이트는 회원의 문서 업로드를 받지 않습니다.',
  'kasl.member.document.choose': '{label} 선택',
  'kasl.member.document.help':
    '한 번에 하나씩 업로드합니다. 형식은 {formats}, 문서 하나의 크기는 {limit} 이하입니다.',
  'kasl.member.document.remaining': '남은 용량: {remaining}(전체 {quota})',
  'kasl.member.document.personalData':
    '문서에 주민등록번호, 계좌번호, 연락처 같은 개인정보가 들어 있지 않은지 확인해 주세요. 업로드한 문서의 내용은 자동으로 검사하지 않습니다.',
  'kasl.member.document.metadata':
    '문서 파일의 속성에는 작성자 이름이나 회사 이름이 저장되어 있을 수 있고, 다운로드한 사람이 볼 수 있습니다. 문서에 남아 있는 수정 기록과 메모도 함께 확인해 주세요.',
  'kasl.member.document.accessible':
    '문서의 핵심 내용은 본문에도 입력해 주세요. 문서를 열 수 없는 사람도 내용을 알 수 있어야 합니다. 종이를 스캔한 PDF는 글자가 이미지로 저장되어 화면 낭독기로 읽을 수 없습니다.',
  'kasl.member.document.uploading': '{name}을(를) 업로드하고 보안 검사를 하는 중입니다.',
  'kasl.member.document.uploaded': '{name}을(를) 업로드했습니다.',
  'kasl.member.document.cancel': '업로드 취소',
  'kasl.member.document.cancelled': '업로드를 취소했습니다.',
  'kasl.member.document.list': '{label} 목록',
  'kasl.member.document.remove': '{name} 제외',
  'kasl.member.document.removed': '{name}을(를) 목록에서 제외했습니다. 저장하면 반영됩니다.',
  'kasl.member.document.full':
    '문서는 {max}개까지 첨부할 수 있습니다. 다른 문서를 첨부하려면 목록에서 하나를 제외해 주세요.',
  'kasl.member.document.error.empty':
    '{name}은(는) 내용이 없는 파일입니다. 다른 파일을 선택해 주세요.',
  'kasl.member.document.error.unsupported':
    '{name}은(는) 받지 않는 형식이거나 확장자와 내용이 다른 파일입니다. {formats} 파일을 선택해 주세요.',
  'kasl.member.document.error.tooLarge':
    '{name}이(가) 너무 큽니다. {limit} 이하의 파일을 선택해 주세요.',
  'kasl.member.document.error.blocked':
    '{name}은(는) 보안 검사에서 차단되어 업로드하지 않았습니다.',
  'kasl.member.document.error.scanUnavailable':
    '보안 검사를 할 수 없어 {name}을(를) 업로드하지 않았습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.member.document.error.unscannable':
    '{name}은(는) 암호가 걸려 있거나 구조가 복잡해 보안 검사를 할 수 없습니다. 암호를 해제한 뒤 다시 업로드해 주세요.',
  'kasl.member.document.error.macro':
    '{name}에 매크로가 있어 업로드하지 않았습니다. 매크로를 삭제하고 저장한 뒤 다시 업로드해 주세요.',
  'kasl.member.document.error.quota':
    '업로드할 수 있는 총 용량을 넘어 {name}을(를) 업로드하지 않았습니다. 사용하지 않는 글의 파일을 삭제한 뒤 다시 업로드해 주세요.',
  'kasl.member.document.caution':
    '회원이 첨부한 파일입니다. 업로드할 때 보안 검사를 했지만 안전을 보장하지는 않습니다. 작성자를 신뢰할 수 있을 때만 다운로드하고, 파일이 개인정보나 비밀번호를 요구하면 입력하지 마세요.',
  'kasl.member.error.under14Unavailable': '이 사이트는 만 14세 미만의 가입을 받지 않습니다.',
  'kasl.member.error.under14Invite':
    '초대 가입으로는 만 14세 미만이 가입할 수 없습니다. 사이트 관리자에게 문의해 주세요.',
  'kasl.member.guardian.law':
    '만 14세 미만 아동의 개인정보를 처리하려면 법정대리인의 동의가 필요합니다(개인정보 보호법 제22조의2).',
  'kasl.member.guardian.method':
    '법정대리인 본인인지는 휴대폰 본인인증으로 확인합니다. 인증한 분이 성인이어야 동의로 받습니다.',
  'kasl.member.guardian.keep':
    '보호자의 이름과 연락처는 받지 않고, 동의한 일시와 확인 문구, 본인인증 결과의 식별값(알아볼 수 없게 바꾼 값)만 아동이 탈퇴할 때까지 보관합니다.',
  'kasl.member.guardian.consent': '{provider} 휴대폰 본인인증으로 동의하기',
  'kasl.member.guardian.unavailable':
    '이 사이트는 현재 휴대폰 본인인증을 제공하지 않아 보호자 동의를 받을 수 없습니다. 사이트에 문의해 주세요.',
  'kasl.member.guardian.expired': '본인인증 시간이 지났습니다. 동의하기 버튼을 다시 눌러 주세요.',
  'kasl.member.guardian.failed': '본인인증 결과를 확인하지 못했습니다. 다시 해 주세요.',
  'kasl.member.signup.step.age': '나이 확인',
  'kasl.member.signup.step.guardian': '보호자(법정대리인) 동의',
  'kasl.member.signup.next': '다음',
  'kasl.member.signup.backToAge': '나이 확인으로 돌아가기',
  'kasl.member.signup.guardianExpired':
    '보호자 동의가 끝나지 않았거나 동의한 지 30분이 지났습니다. 보호자 동의부터 다시 해 주세요.',
  'kasl.member.guardian.childNotice.later':
    '보호자가 동의했다는 기록(동의한 일시와 본인인증 결과를 알아볼 수 없게 바꾼 값)은 여러분이 탈퇴할 때까지 보관해요.',
  'kasl.member.login.inactive.GUARDIAN_REQUIRED':
    '만 14세 미만으로 확인되어 계정 이용이 중지되었습니다. 보호자(법정대리인)가 함께 동의해야 다시 사용할 수 있습니다.',
  'kasl.member.login.guardianRequired.how':
    '{until}까지 보호자가 아래에서 동의하면 다시 사용할 수 있습니다. 그때까지 동의가 없으면 계정과 작성한 글, 정보를 모두 삭제합니다. 그동안 작성한 글은 다른 사람에게 표시되지 않고, 보호자가 동의하면 다시 표시됩니다.',
  'kasl.member.login.guardianRequired.unavailable':
    '이 사이트는 만 14세 미만 회원을 받지 않아 보호자 동의를 받을 수 없습니다. 계정과 작성한 글, 정보는 {until}에 모두 삭제합니다. 만 14세 이상이라면 사이트 관리자에게 연락해 주세요.',
  'kasl.member.login.guardianRequired.done': '보호자의 동의를 받았습니다. 다시 로그인해 주세요.',
  'kasl.member.guardian.forGuardian': '이 단계는 보호자(법정대리인)가 직접 해 주세요.',
  'kasl.member.guardian.subject.signup':
    '동의하시면 아동이 이어서 이메일, 닉네임, 비밀번호를 입력해 회원으로 가입합니다. 회원 정보는 개인정보 처리방침에 따라 처리합니다.',
  'kasl.member.guardian.subject.restore':
    '이 계정은 만 14세 미만으로 확인되어 이용이 중지되어 있습니다. 동의하시면 아동의 회원 정보를 개인정보 처리방침에 따라 다시 처리하고 계정을 다시 사용할 수 있습니다.',
  'kasl.member.guardian.subject.consent':
    '아동이 선택 항목 "{label}"에 동의하려고 합니다. 만 14세가 되기 전에는 보호자가 함께 동의해야 합니다.',
  'kasl.member.guardian.statement': '아동의 법정대리인으로서 동의합니다',
  'kasl.member.guardian.statement.contract':
    '아동의 법정대리인으로서 아동이 이용약관에 따라 회원으로 가입해 이용하는 것에 동의합니다',
  'kasl.member.guardian.statement.privacy':
    '아동의 법정대리인으로서 아동의 개인정보 처리에 동의합니다',
  'kasl.member.guardian.terms': '이용약관 보기',
  'kasl.member.guardian.statementRequired': '보호자께서 확인 문구에 직접 체크해 주세요.',
  'kasl.member.me.child.mark': '아동 가입: {date}에 보호자(법정대리인)가 동의했습니다.',
  'kasl.member.me.child.help':
    '만 14세가 되면 아래 버튼을 눌러 사이트에 알려 주세요. 그다음부터는 선택 항목의 동의를 직접 하고 내 정보에 관한 권리도 직접 행사합니다. 보호자가 전에 한 동의는 그대로 유효합니다.',
  'kasl.member.me.child.turned14': '만 14세가 되었습니다',
  'kasl.member.me.child.confirm.title': '만 14세가 되었나요?',
  'kasl.member.me.child.confirm':
    '변경하면 되돌릴 수 없고, 변경한 시각이 기록됩니다. 그다음부터는 선택 항목의 동의를 직접 합니다. 보호자가 전에 한 동의는 그대로 유효합니다.',
  'kasl.member.me.child.confirmYes': '네, 만 14세가 되었습니다',
  'kasl.member.me.child.done': '만 14세가 되었다고 기록했습니다. 이제 동의는 직접 합니다.',
  'kasl.member.me.child.turnedAt': '{date}에 만 14세가 되었다고 알렸습니다.',
  'kasl.member.me.consents.withGuardian':
    '만 14세가 되기 전에는 선택 항목에 동의할 때 보호자가 함께 휴대폰 본인인증으로 동의합니다.',
  'kasl.member.me.consents.guardianTitle': '"{label}"에 보호자와 함께 동의하기',
  'kasl.member.me.consents.guardianCancel': '보호자 동의 취소',
  'kasl.member.login.guardianRequired.howMailed':
    '기한 안에 보호자가 아래에서 동의하면 다시 사용할 수 있습니다. 기한은 이메일로 알려 드렸습니다. 그때까지 동의가 없으면 계정과 작성한 글, 정보를 모두 삭제합니다. 그동안 작성한 글은 다른 사람에게 표시되지 않고, 보호자가 동의하면 다시 표시됩니다.',
  'kasl.member.login.guardianRequired.unavailableMailed':
    '이 사이트는 만 14세 미만 회원을 받지 않아 보호자 동의를 받을 수 없습니다. 계정과 작성한 글, 정보는 이메일로 알려 드린 기한에 모두 삭제합니다. 만 14세 이상이라면 사이트 관리자에게 연락해 주세요.',
  'kasl.member.signup.sensitiveMembership.legend': '민감정보 처리에 대한 별도 동의',
  'kasl.member.signup.sensitiveMembership.notice':
    '이 사이트의 회원이라는 사실만으로 건강, 신념, 정치적 견해 같은 민감정보가 드러날 수 있습니다. 회원 목록은 공개하지 않지만, 공개 글과 댓글에는 닉네임이 표시됩니다. 드러나지 않게 하려면 실명이나 알아볼 수 있는 이름이 아닌 닉네임을 사용하고, 공개 글을 작성하지 않으면 됩니다.',
  'kasl.member.error.sensitiveMembershipConsent':
    '민감정보 처리에 대한 별도 동의가 있어야 가입할 수 있습니다.',
  'kasl.member.me.consents.sensitiveMembership':
    '회원으로 남기 위한 필수 동의입니다. 철회하려면 탈퇴해 주세요.',
} as const;
