import { defineMessages } from '../../i18n/dictionary.ts';

/** 계정 관리, 역할과 권한 화면 문구(한국어). `ko.ts`가 합친다. */
export const koManage = defineMessages({
  // 관리 화면 공통
  'kasl.manage.reauthNeeded':
    '이 화면은 본인 확인을 해야 볼 수 있습니다. 다시 시도를 눌러 패스키로 인증해 주세요.',
  // 409: 이유는 서버의 글이고, 아래 둘은 화면이 한 일과 할 일이다. 첫째는 서버의 글이 없을 때의 이유다
  'kasl.manage.conflict': '현재 상태에서는 할 수 없는 작업입니다.',
  'kasl.manage.conflict.reloaded': '최신 내용을 다시 불러왔습니다. 확인한 뒤 다시 시도해 주세요.',
  'kasl.manage.conflict.refresh': '화면을 새로 고쳐 최신 내용을 확인한 뒤 다시 시도해 주세요.',

  // 계정 관리
  'kasl.accounts.title': '계정 관리',
  'kasl.accounts.description': '관리자 계정을 만들고 역할, 사용 기한, 상태를 관리합니다.',
  'kasl.accounts.singleSuperAdmin':
    '최고관리자가 1명입니다. 이 계정의 패스키와 복구 코드를 모두 분실하면 운영 담당자에게 요청해야 합니다. 최고관리자를 한 명 더 두기를 권합니다.',
  'kasl.accounts.create': '계정 만들기',
  'kasl.accounts.create.body':
    '계정을 만들면 입력한 이메일로 48시간 동안 사용할 수 있는 초대 링크를 보냅니다. 받은 사람이 해당 링크로 패스키를 등록합니다.',
  'kasl.accounts.create.submit': '계정 만들고 초대 이메일 보내기',
  'kasl.accounts.create.done': '{name} 계정을 만들고 {email} 주소로 초대 이메일을 보냈습니다.',
  'kasl.accounts.onePerson':
    '한 사람에게 한 계정만 만듭니다. 여러 사람이 한 계정을 함께 사용하지 않습니다.',
  'kasl.accounts.search.label': '계정 검색 (아이디, 이름, 이메일)',
  'kasl.accounts.search.action': '검색',
  'kasl.accounts.caption': '관리자 계정',
  'kasl.accounts.summary': '모두 {total}명. 아이디 순서입니다.',
  'kasl.accounts.empty': '계정이 없습니다.',
  'kasl.accounts.emptySearch': '"{q}"에 맞는 계정이 없습니다. 다른 검색어로 검색해 주세요.',
  'kasl.accounts.column.name': '이름과 아이디',
  'kasl.accounts.column.state': '상태',
  'kasl.accounts.column.role': '역할',
  'kasl.accounts.column.lastLogin': '마지막 로그인',
  'kasl.accounts.column.lastLoginKst': '마지막 로그인',
  'kasl.accounts.column.passkeys': '패스키',
  'kasl.accounts.column.mail': '초대 이메일',
  'kasl.accounts.state.pending': '초대 대기',
  'kasl.accounts.state.active': '활성',
  'kasl.accounts.state.disabled': '정지',
  'kasl.accounts.state.locked': '잠김',
  'kasl.accounts.state.expired': '사용 기한 지남',
  'kasl.accounts.mail.sending': '보내는 중',
  'kasl.accounts.mail.sent': '보냄',
  'kasl.accounts.mail.failed': '발송 실패',
  'kasl.accounts.mail.resend': '초대 이메일 다시 보내기',
  'kasl.accounts.mail.resendOf': '{name} 초대 이메일 다시 보내기',
  'kasl.accounts.mail.resendShort': '다시 보내기',
  'kasl.accounts.never': '없음',
  'kasl.accounts.noExpiry': '기간 제한 없음',
  'kasl.accounts.passkeyCount': '{count}개',
  'kasl.accounts.lockedUntil': '{time}에 잠금이 해제됩니다.',
  'kasl.accounts.action.detail': '상세·수정',
  'kasl.accounts.detail.title': '계정 상세',
  'kasl.accounts.detail.heading': '계정: {name}',
  'kasl.accounts.notFound.title': '계정을 찾을 수 없습니다',
  'kasl.accounts.notFound.body': '주소가 잘못되었거나 없는 계정입니다. 목록에서 다시 찾아 주세요.',
  'kasl.accounts.tabs': '계정 상세 내용',
  'kasl.accounts.tab.info': '계정 정보',
  'kasl.accounts.tab.access': '역할과 정지',
  'kasl.accounts.tab.login': '로그인 링크와 로그인 상태',
  'kasl.accounts.section.status': '계정 정보',
  'kasl.accounts.section.edit': '정보 수정',
  'kasl.accounts.section.role': '역할 변경',
  'kasl.accounts.section.access': '정지와 정지 해제',
  'kasl.accounts.section.links': '초대·재설정 링크와 로그인 상태',
  'kasl.accounts.field.username.help':
    '영문 소문자, 숫자, 점(.), 밑줄(_), 하이픈(-)으로 3~32자를 입력합니다. 이메일 주소와 다르게 정합니다.',
  'kasl.accounts.field.username.format':
    '아이디는 영문 소문자, 숫자, 점(.), 밑줄(_), 하이픈(-)으로 3~32자여야 합니다.',
  'kasl.accounts.field.displayName': '이름',
  'kasl.accounts.field.displayName.required': '이름을 입력해 주세요.',
  'kasl.accounts.field.email.help': '초대 링크와 보안 알림을 받을 주소입니다.',
  'kasl.accounts.field.email.editHelp':
    '주소를 변경하면 새 주소로 확인 이메일을 보내고 확인된 이전 주소에도 변경 사실을 알립니다. 확인할 때까지 "확인 전"으로 표시됩니다. 이 계정에 앞서 보낸 초대 링크와 재설정 링크는 무효가 됩니다. 초대를 기다리는 계정에는 확인 이메일 대신 초대 링크를 새 주소로 다시 보냅니다.',
  'kasl.accounts.field.role.choose': '선택',
  'kasl.accounts.field.role.can': '이 역할로 할 수 있는 일: {menus}',
  'kasl.accounts.field.role.none': '이 역할에는 아직 권한이 없습니다.',
  'kasl.accounts.field.role.required': '역할을 선택해 주세요.',
  'kasl.accounts.field.expiresOn': '사용 기한(마지막 날)',
  'kasl.accounts.field.expiresOn.help':
    '그날 끝까지 로그인할 수 있고, 다음 날부터는 로그인할 수 없습니다.',
  'kasl.accounts.field.expiry': '사용 기한',
  'kasl.accounts.field.expiry.help':
    '임시로 사용하는 계정(외부 협력자, 기간제 근무자 등)에만 기한을 정합니다.',
  'kasl.accounts.field.expiry.help.more':
    '기한이 지나면 로그인할 수 없어, 퇴사한 사람의 계정이 열린 채 남지 않습니다.',
  'kasl.accounts.field.expiry.none': '제한 없음',
  'kasl.accounts.field.expiry.date': '기한 정함',
  'kasl.accounts.field.expiresOn.required': '사용 기한(마지막 날)을 입력해 주세요.',
  'kasl.accounts.field.expiresOn.past':
    '사용 기한은 오늘이나 그 뒤 날짜로 입력해 주세요. 지금 바로 차단하려면 계정 정지를 사용합니다.',
  'kasl.accounts.superAdmin.noExpiry': '최고관리자 계정에는 사용 기한을 설정하지 않습니다.',
  'kasl.accounts.field.reason': '부여 사유',
  'kasl.accounts.field.reason.help':
    '이 사람에게 이 역할을 주는 사유를 입력합니다. 예: 홍보팀 입사. 감사 로그에 남습니다.',
  'kasl.accounts.update.action': '수정 내용 저장',
  'kasl.accounts.update.title': '계정 정보 수정',
  'kasl.accounts.update.body': '{name} 계정의 이름, 이메일, 사용 기한을 저장합니다.',
  'kasl.accounts.update.done': '{name} 계정의 정보를 저장했습니다.',
  'kasl.accounts.role.title': '역할 변경',
  'kasl.accounts.role.hint':
    '역할을 변경하면 해당 계정이 로그인한 모든 기기에서 바로 로그아웃됩니다.',
  'kasl.accounts.role.body':
    '{name} 계정의 역할을 변경합니다. 이 계정은 모든 기기에서 로그아웃되고, 다시 로그인하면 새 권한이 적용됩니다.',
  'kasl.accounts.role.done': '{name} 계정의 역할을 변경했습니다: {role}',
  'kasl.accounts.suspend.title': '계정 정지',
  'kasl.accounts.suspend.offboarding':
    '이 사람이 퇴직하거나 업무가 변경되었다면 그날 바로 정지하거나 역할을 변경합니다. 변경 내역은 감사 로그에 3년 동안 남습니다.',
  'kasl.accounts.suspend.offboarding.subject': '퇴직·업무 변경',
  'kasl.accounts.suspend.offboarding.basis.article': '제5조 ②',
  'kasl.accounts.suspend.offboarding.basis.summary':
    '개인정보취급자가 바뀌거나 그 업무가 바뀌면 지체 없이 개인정보처리시스템의 접근 권한을 변경하거나 말소해야 합니다.',
  'kasl.accounts.suspend.offboarding.more':
    '권한의 부여·변경·말소 내역은 기록해 최소 3년간 보관해야 합니다(「개인정보의 안전성 확보조치 기준」 제5조 ③).',
  'kasl.accounts.suspend.hint':
    '정지하면 로그인할 수 없고, 로그인한 기기에서 바로 로그아웃되며, 보낸 링크도 취소됩니다. 나중에 정지를 해제할 수 있습니다.',
  'kasl.accounts.suspend.body':
    '{name} 계정을 정지합니다. 이 계정은 모든 기기에서 로그아웃되고 다시 로그인할 수 없습니다.',
  'kasl.accounts.suspend.done': '{name} 계정을 정지했습니다.',
  'kasl.accounts.resume.title': '계정 정지 해제',
  'kasl.accounts.resume.hint':
    '정지된 계정입니다. 정지를 해제하면 등록한 패스키로 다시 로그인할 수 있습니다.',
  'kasl.accounts.resume.body': '{name} 계정을 다시 사용할 수 있게 합니다.',
  'kasl.accounts.resume.done': '{name} 계정의 정지를 해제했습니다.',
  'kasl.accounts.resend.body':
    '{name} 계정의 이메일로 초대 링크를 새로 보냅니다. 이전에 보낸 링크는 사용할 수 없게 됩니다.',
  'kasl.accounts.resend.done': '{name} 계정에 초대 이메일을 다시 보냈습니다.',
  'kasl.accounts.reset.title': '재설정 링크 발급',
  'kasl.accounts.reset.warning':
    '재설정 링크를 발급하면 즉시 이 계정의 패스키와 복구 코드가 모두 무효가 되고, 로그인한 기기에서 로그아웃됩니다. 패스키를 모두 분실했거나 계정을 빼앗긴 것으로 보일 때만 사용합니다.',
  'kasl.accounts.reset.body':
    '{name} 계정의 패스키와 복구 코드를 즉시 무효로 하고, 이 계정의 이메일로 재설정 링크를 보냅니다. 되돌릴 수 없습니다.',
  'kasl.accounts.reset.done':
    '{name} 계정의 패스키를 무효로 하고 재설정 링크를 이메일로 보냈습니다.',
  'kasl.accounts.revoke.title': '보낸 링크 취소',
  'kasl.accounts.revoke.body':
    '{name} 계정에 보낸 링크 가운데 아직 사용하지 않은 것을 모두 취소합니다.',
  'kasl.accounts.revoke.done': '링크 {count}개를 취소했습니다.',
  'kasl.accounts.terminate.title': '모든 기기에서 로그아웃',
  'kasl.accounts.terminate.body': '{name} 계정이 로그인한 모든 기기에서 로그아웃시킵니다.',
  'kasl.accounts.terminate.done': '{count}개 기기에서 로그아웃시켰습니다.',
  'kasl.accounts.self.role':
    '스스로 권한을 높이는 것을 방지하기 위해 자기 역할은 변경할 수 없습니다. 다른 최고관리자에게 요청해 주세요.',
  'kasl.accounts.self.suspend':
    '실수로 자기 계정을 잠그는 것을 방지하기 위해 자기 계정은 정지할 수 없습니다. 다른 최고관리자에게 요청해 주세요.',
  'kasl.accounts.self.reset': '자기 계정의 패스키와 복구 코드는 내 계정에서 관리합니다.',
  'kasl.accounts.lastSuperAdmin':
    '최고관리자가 한 명도 없으면 사이트를 관리할 수 없으므로 마지막 최고관리자는 정지하거나 다른 역할로 변경할 수 없습니다. 먼저 다른 최고관리자를 만들어 주세요.',

  // 역할과 권한
  'kasl.roles.title': '역할과 권한',
  'kasl.roles.description':
    '역할은 메뉴별·동작별 권한의 묶음입니다. 계정에는 역할 하나를 줍니다. 업무에 필요한 권한만 줍니다.',
  'kasl.roles.create': '역할 만들기',
  'kasl.roles.create.body': '새 역할은 아무 권한 없이 시작합니다. 필요한 권한만 활성화해 주세요.',
  'kasl.roles.create.submit': '역할 만들기',
  'kasl.roles.create.reasonBody': '새 역할을 만듭니다. 이 역할이 필요한 사유를 입력해 주세요.',
  'kasl.roles.create.done': '{name} 역할을 만들었습니다.',
  'kasl.roles.caption': '역할',
  'kasl.roles.summary': '최고관리자가 먼저이고 나머지는 이름 순서입니다.',
  'kasl.roles.column.name': '이름',
  'kasl.roles.column.description': '설명',
  'kasl.roles.column.permissions': '권한',
  'kasl.roles.column.accounts': '사용하는 계정',
  'kasl.roles.system': '고정 역할',
  'kasl.roles.allPermissions': '모든 권한',
  'kasl.roles.permissionCount': '{count}개',
  'kasl.roles.accountCount': '{count}개 계정',
  'kasl.roles.edit.title': '역할 편집',
  'kasl.roles.edit.body': '이름, 설명, 메뉴별 권한을 변경합니다.',
  'kasl.roles.heading': '역할: {name}',
  'kasl.roles.notFound.title': '역할을 찾을 수 없습니다',
  'kasl.roles.notFound.body': '주소가 잘못되었거나 삭제된 역할입니다. 목록에서 다시 찾아 주세요.',
  'kasl.roles.field.name': '역할 이름',
  'kasl.roles.field.name.required': '역할 이름을 입력해 주세요.',
  'kasl.roles.field.description': '설명',
  'kasl.roles.field.description.help':
    '어떤 일을 하는 사람에게 주는 역할인지 입력합니다. 예: 행사 신청 담당',
  'kasl.roles.section.permissions': '메뉴별 권한',
  'kasl.roles.section.exclusive': '최고관리자 전용 기능',
  'kasl.roles.section.delete': '역할 삭제',
  'kasl.roles.system.body': '최고관리자는 고정 역할이라 수정하거나 삭제할 수 없습니다.',
  'kasl.roles.system.all': '모든 메뉴의 모든 권한을 가집니다.',
  'kasl.roles.exclusive.body':
    '다음 기능은 최고관리자만 사용할 수 있고 다른 역할에 나눠 줄 수 없습니다.',
  'kasl.roles.grid.caption': '메뉴와 동작별 권한',
  'kasl.roles.grid.summary':
    '행은 메뉴, 열은 동작입니다. 셀을 활성화하면 해당 메뉴에서 해당 동작을 할 수 있습니다. 화살표 키로 셀 사이를 이동할 수 있습니다.',
  'kasl.roles.grid.help':
    '조회를 활성화해야 메뉴가 표시됩니다. 메뉴가 사용하지 않는 동작의 셀은 비어 있습니다.',
  'kasl.roles.grid.viewRequired': '등록·수정·삭제·다운로드 권한에는 조회가 함께 필요합니다.',
  'kasl.roles.grid.exposureView':
    '{menu}의 조회 권한이 있으면 점검에 걸린 회원 글 가운데 처리할 일이 남은 글의 내용을 열어 볼 수 있습니다. 글에 개인정보가 들어 있을 수 있어 열 때마다 접속기록에 남습니다. 이 업무를 담당하는 사람에게만 주세요.',
  'kasl.roles.grid.menu': '메뉴',
  'kasl.roles.grid.rowAll': '모든 동작',
  'kasl.roles.grid.rowAllOf': '{menu}의 모든 동작',
  'kasl.roles.grid.columnAll': '모든 메뉴의 {action}',
  'kasl.roles.grid.columnAllRow': '모든 메뉴',
  'kasl.roles.grid.cell': '{menu}, {action}',
  'kasl.roles.grid.personalData': '개인정보 처리',
  'kasl.roles.grid.personalData.help':
    '"개인정보 처리" 표시가 붙은 메뉴는 회원·신청자 같은 사람의 개인정보를 보거나 변경하는 메뉴입니다. 업무에 꼭 필요한 사람에게만, 필요한 동작만 최소한으로 줍니다.',
  'kasl.roles.grid.personalData.help.basis.article': '제5조 ①',
  'kasl.roles.grid.personalData.help.basis.summary':
    '개인정보처리시스템에 대한 접근 권한은 업무 수행에 필요한 최소한의 범위로 차등 부여해야 합니다.',
  'kasl.roles.grid.personalData.help.more':
    '이 메뉴의 권한을 받은 사람은 개인정보취급자이므로 교육 대상이 되고, 정기 권한 점검에서 계속 필요한지 다시 봅니다.',
  'kasl.roles.grid.summary.readOnly':
    '행은 메뉴, 열은 동작입니다. 셀의 "허용"은 해당 메뉴에서 해당 동작을 할 수 있다는 뜻입니다.',
  'kasl.roles.grid.granted': '허용',
  'kasl.roles.grid.denied': '없음',
  'kasl.roles.grid.unused': '사용 안 함',
  'kasl.roles.copy.field': '기존 역할의 권한으로 시작',
  'kasl.roles.copy.help':
    '선택한 역할의 권한을 아래 표에 채웁니다. 채운 뒤 필요 없는 권한은 비활성화하고 필요한 권한만 활성화해 주세요. 선택한 역할은 변경되지 않습니다.',
  'kasl.roles.copy.none': '선택하지 않음(권한 없이 시작)',
  'kasl.roles.grid.selected': '선택한 권한: {count}개',
  'kasl.roles.grid.empty': '등록된 메뉴가 없습니다.',
  'kasl.roles.action.view': '조회',
  'kasl.roles.action.create': '등록',
  'kasl.roles.action.update': '수정',
  'kasl.roles.action.delete': '삭제',
  'kasl.roles.action.export': '다운로드',
  'kasl.roles.save.action': '역할 저장',
  'kasl.roles.save.sessions':
    '권한을 변경하면 이 역할을 가진 계정 {count}개가 모든 기기에서 로그아웃됩니다. 다시 로그인하면 새 권한이 적용됩니다.',
  'kasl.roles.save.reasonBody':
    '역할을 저장합니다. 권한을 변경하면 이 역할을 가진 계정 {count}개가 모두 로그아웃됩니다. 변경 사유를 입력해 주세요.',
  'kasl.roles.save.done': '{name} 역할을 저장했습니다.',
  'kasl.roles.save.doneSessions':
    '{name} 역할을 저장했습니다. 이 역할을 가진 계정 {count}개가 로그아웃되었습니다.',
  'kasl.roles.delete.action': '역할 삭제',
  'kasl.roles.delete.body':
    '이 역할을 가진 계정이 없어 삭제할 수 있습니다. 삭제하면 되돌릴 수 없습니다.',
  'kasl.roles.delete.inUse':
    '이 역할을 가진 계정이 {count}개 있어 삭제할 수 없습니다. 먼저 계정 관리에서 해당 계정들의 역할을 변경해 주세요.',
  'kasl.roles.delete.reasonBody': '{name} 역할을 삭제합니다. 되돌릴 수 없습니다.',
  'kasl.roles.delete.done': '{name} 역할을 삭제했습니다.',
  'kasl.roles.unassigned.title': '역할에 배정되지 않은 메뉴',
  'kasl.roles.unassigned.body':
    '다음 메뉴는 아직 어느 역할에도 배정되지 않아 지금은 최고관리자만 사용할 수 있습니다: {menus}. 다른 관리자도 사용해야 하면 역할에 권한을 주고, 최고관리자만 사용할 메뉴면 "최고관리자 전용"으로 표시해 주세요.',
  'kasl.roles.superAdminOnly.title': '최고관리자 전용 메뉴',
  'kasl.roles.superAdminOnly.help':
    '"최고관리자 전용"으로 표시한 메뉴입니다. 역할에 배정되지 않아도 대시보드에 알리지 않습니다. 다른 관리자도 사용하게 되면 표시를 해제하고 역할에 권한을 줍니다.',
  'kasl.roles.superAdminOnly.mark': '{menu}: 최고관리자 전용으로 표시',
  'kasl.roles.superAdminOnly.markBody':
    '{menu} 메뉴를 최고관리자 전용 메뉴로 표시합니다. 대시보드의 "역할에 배정되지 않은 메뉴" 알림에서 제외되고, 권한은 변경되지 않습니다. 사유는 감사 로그에 남습니다.',
  'kasl.roles.superAdminOnly.markAction': '표시',
  'kasl.roles.superAdminOnly.unmark': '{menu}: 표시 해제',
  'kasl.roles.superAdminOnly.unmarkBody':
    '{menu} 메뉴의 "최고관리자 전용" 표시를 해제합니다. 어느 역할에도 권한이 없으면 다시 대시보드에 알립니다. 사유는 감사 로그에 남습니다.',
  'kasl.roles.superAdminOnly.unmarkAction': '표시 해제',
  'kasl.roles.superAdminOnly.marked': '{menu} 메뉴를 최고관리자 전용으로 표시했습니다.',
  'kasl.roles.superAdminOnly.unmarked': '{menu} 메뉴의 최고관리자 전용 표시를 해제했습니다.',
  'kasl.roles.orphaned.badge': '없어진 메뉴의 권한 있음',
  'kasl.roles.orphaned.title': '없어진 메뉴의 남은 권한',
  'kasl.roles.orphaned.body':
    '이 역할에는 현재 없는 메뉴나 동작의 권한이 남아 있습니다: {permissions}. 권한 판정에는 사용되지 않습니다. 정리하거나 역할을 저장하면 삭제됩니다.',
  'kasl.roles.orphaned.action': '남은 권한 정리',
  'kasl.roles.orphaned.reasonBody':
    '없어진 메뉴의 남은 권한을 삭제합니다. 현재 사용하는 권한은 변경되지 않습니다.',
  'kasl.roles.orphaned.done': '{name} 역할의 남은 권한을 정리했습니다.',
});
