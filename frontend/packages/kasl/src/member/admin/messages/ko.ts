/** 회원 모듈(선택 모듈 `kasl-member`)의 관리자 화면 문구: 회원 관리, 초대, 유출 통지, 이용·제공 내역 통지 */
export const koMemberAdmin = {
  'kasl.members.title': '회원 관리',
  'kasl.members.description':
    '가입한 회원과 가입 신청을 봅니다. 이메일은 가려서 표시되고, 다운로드는 제공하지 않습니다.',
  'kasl.members.stats.title': '회원 수',
  'kasl.members.stats.total': '전체',
  'kasl.members.stats.signups': '최근 30일 가입 신청',
  'kasl.members.stats.invites': '기한이 남은 초대',
  'kasl.members.stats.count': '{count}명',
  'kasl.members.status.APPROVAL_PENDING': '승인 대기',
  'kasl.members.status.ACTIVE': '활성',
  'kasl.members.status.SUSPENDED': '정지',
  'kasl.members.filter.form': '회원 검색 조건',
  'kasl.members.filter.all': '모든 상태',
  'kasl.members.filter.q': '검색어',
  'kasl.members.filter.q.help': '닉네임의 일부나 이메일 주소 전체를 입력합니다.',
  'kasl.members.field.status': '상태',
  'kasl.members.field.nickname': '닉네임',
  'kasl.members.field.maskedEmail': '이메일(가림)',
  'kasl.members.field.email': '이메일',
  'kasl.members.field.locale': '이메일 언어',
  'kasl.members.field.createdAt': '가입 신청',
  'kasl.members.field.lastLoginAt': '마지막 로그인',
  'kasl.members.field.statusChangedAt': '상태 변경 일시',
  'kasl.members.field.approvalExpiresAt': '신청 자동 삭제',
  'kasl.members.approval.expires':
    '{until}까지 승인이나 거절을 하지 않으면 가입 신청 정보가 자동으로 삭제됩니다.',
  'kasl.members.field.policyVersion': '확인한 개인정보 처리방침',
  'kasl.members.field.terms': '이용약관 동의',
  'kasl.members.field.dormantNoticeAt': '장기 미이용 안내',
  'kasl.members.field.guardian': '법정대리인 동의',
  'kasl.members.guardianRequests.title': '보호자(법정대리인)가 요청하거나 이의를 제기하면',
  'kasl.members.guardianRequests.lead':
    '만 14세 미만 회원의 법정대리인은 그 아동의 개인정보 열람·정정·삭제나 처리정지를 요구할 수 있습니다. 받은 날부터 10일 안에 처리하고, 요구한 법정대리인에게 결과를 알려야 합니다.',
  'kasl.members.guardianRequests.lead.basis.article': '제38조 ②',
  'kasl.members.guardianRequests.lead.basis.summary':
    '만 14세 미만 아동의 법정대리인은 개인정보처리자에게 그 아동의 개인정보 열람등요구를 할 수 있습니다.',
  'kasl.members.guardianRequests.lead.more':
    '10일의 기한은 개인정보 보호법 시행령 제41조 ④(열람), 제43조 ③(정정·삭제), 제44조 ②(처리정지)가 정합니다.',
  'kasl.members.guardianRequests.verify':
    '먼저 요청한 사람이 이 회원의 보호자인지 확인합니다. 위 "법정대리인 동의" 항목의 동의 일시·본인인증 업체와 비교하고, 필요하면 전화 등 사이트가 정한 방법으로 확인합니다. 회원의 이메일로 회신받은 것만으로는 확인한 것이 아닙니다.',
  'kasl.members.guardianRequests.handle':
    '열람을 요구하면 이 화면의 정보를 법정대리인에게 알려 줍니다. 정정은 아동이 내 정보에서 직접 수정하도록 안내하거나 사이트가 정한 방법으로 처리합니다. 처리정지·동의 철회·삭제는 "회원 조치" 탭의 [강제 탈퇴]로 삭제하고, 글을 남길지는 보호자의 뜻에 따릅니다.',
  'kasl.members.guardianRequests.objection':
    '"동의한 적이 없다"는 이의는 "회원 조치" 탭의 [이용 정지]로 바로 중지하고, 확인한 뒤 [강제 탈퇴]로 삭제합니다. 사유 입력란에 보호자의 이의라는 것과 받은 날을 입력합니다. 사유는 감사 로그에 남습니다.',
  'kasl.members.guardian.consented':
    '아동 가입: {at}에 보호자가 휴대폰 본인인증({provider})으로 동의했습니다(확인 문구 버전 {version}).',
  'kasl.members.list.caption': '회원 목록',
  'kasl.members.list.summary': '모두 {total}명. 최근에 가입을 신청한 순서입니다.',
  'kasl.members.list.note': '회원 상세 화면은 본인 확인(재인증)을 한 번 더 거친 뒤에 열립니다.',
  'kasl.members.locked': '비밀번호 로그인 잠김',
  'kasl.members.lockedUntil': '{time}까지 비밀번호 로그인 잠김',
  'kasl.members.never': '로그인한 적 없음',
  'kasl.members.none': '없음',
  'kasl.members.empty': '아직 회원이 없습니다.',
  'kasl.members.emptyFiltered': '조건에 맞는 회원이 없습니다. 상태나 검색어를 변경해 주세요.',
  'kasl.members.notFound.title': '회원을 찾을 수 없습니다',
  'kasl.members.notFound.body': '탈퇴했거나 가입 신청이 삭제된 회원일 수 있습니다.',
  'kasl.members.detail.title': '회원 상세',
  'kasl.members.detail.heading': '회원: {name}',
  'kasl.members.detail.audit.sensitive':
    '민감정보가 있는 회원이라, 어느 민감정보 항목을 봤는지도 따로 기록됩니다.',
  'kasl.members.tabs': '회원 상세 내용',
  'kasl.members.tab.info': '회원 정보',
  'kasl.members.tab.consents': '동의 내역',
  'kasl.members.tab.actions': '회원 조치',
  'kasl.members.tab.actionsApproval': '회원 조치, 가입 승인 대기',
  'kasl.members.section.basic': '기본 정보',
  'kasl.members.section.consents': '선택 항목 동의',
  'kasl.members.section.extensions': '부가 정보',
  'kasl.members.extension.yes': '예',
  'kasl.members.extension.no': '아니요',
  'kasl.members.extension.unreadable': '저장된 값을 불러오지 못했습니다. 삭제되지는 않았습니다.',
  'kasl.members.section.site.failed':
    '이 항목을 표시하지 못했습니다. 새로 고침해 다시 시도하고, 계속되면 사이트를 만든 개발자에게 알려 주세요.',
  'kasl.members.section.site.unregistered':
    '이 항목은 개인정보를 다루는 메뉴로 등록되어 있지 않아 표시하지 않습니다. 관리자가 열람한 기록이 남지 않기 때문입니다. 사이트를 만든 개발자에게 알려 주세요.',
  'kasl.members.section.actions': '조치',
  'kasl.members.section.usageNotice': '개인정보 이용·제공 내역 통지',
  'kasl.members.usageNotice.lead':
    '개인정보 이용·제공 내역 통지 화면에서 정보주체에게 알릴 의무가 있다고 답했습니다. 통지를 거부한 정보주체는 통지에서 제외됩니다. 거부의 방법은 정해져 있지 않으므로 전화·서면·이메일 답장·방문으로 받은 거부도 여기에 기록하고 따릅니다.',
  'kasl.members.usageNotice.lead.basis.article': '제15조의3 ② 제1호',
  'kasl.members.usageNotice.lead.basis.summary':
    '통지에 대한 거부의사를 표시한 정보주체는 통지 대상에서 제외합니다.',
  'kasl.members.usageNotice.status': '통지',
  'kasl.members.usageNotice.receiving': '받는 중',
  'kasl.members.usageNotice.refused': '받지 않음({how}, {at}에 기록함)',
  'kasl.members.usageNotice.via.SELF': '회원이 내 정보에서 선택함',
  'kasl.members.usageNotice.via.MAIL_LINK': '회원이 통지 이메일의 링크로 선택함',
  'kasl.members.usageNotice.via.proxy': '{date}에 {method}(으)로 받아 관리자가 기록함',
  'kasl.members.usageNotice.refuse.title': '받은 거부 기록',
  'kasl.members.usageNotice.accept.title': '다시 받겠다는 뜻 기록',
  'kasl.members.usageNotice.refuse.done':
    '통지 거부를 기록했습니다. 다음 통지부터 이 회원은 제외됩니다.',
  'kasl.members.usageNotice.accept.done':
    '다시 받겠다는 뜻을 기록했습니다. 다음 통지부터 이 회원도 받습니다.',
  'kasl.members.usageNotice.dialog.why':
    '정보주체가 거부 의사를 표시한 방법과 날을 기록해 둡니다. 나중에 통지에서 제외한 근거를 확인할 때 사용합니다. 입력한 내용은 감사 로그에 남습니다.',
  'kasl.members.usageNotice.method': '받은 방법',
  'kasl.members.usageNotice.method.required': '받은 방법을 선택해 주세요.',
  'kasl.members.usageNotice.method.PHONE': '전화',
  'kasl.members.usageNotice.method.PAPER': '서면',
  'kasl.members.usageNotice.method.EMAIL_REPLY': '이메일 답장',
  'kasl.members.usageNotice.method.VISIT': '방문',
  'kasl.members.usageNotice.method.OTHER': '기타',
  'kasl.members.usageNotice.method.SELF': '내 정보',
  'kasl.members.usageNotice.method.MAIL_LINK': '이메일 링크',
  'kasl.members.usageNotice.methodNote': '방법 설명',
  'kasl.members.usageNotice.methodNote.help':
    '받은 방법이 기타이면 꼭 입력합니다(예: 문자 메시지). 감사 로그에 남으므로 주민등록번호 등 신분증이나 증명서의 번호와 이름, 연락처는 입력하지 않습니다. 200자까지 입력할 수 있습니다.',
  'kasl.members.usageNotice.methodNote.required': '기타를 선택했으면 어떤 방법인지 입력해 주세요.',
  'kasl.members.usageNotice.receivedOn': '받은 날',
  'kasl.members.usageNotice.receivedOn.help':
    '정보주체가 뜻을 밝힌 날입니다. 가입한 날부터 오늘까지.',
  'kasl.members.usageNotice.receivedOn.invalid':
    '받은 날은 가입한 날부터 오늘까지 사이로 입력해 주세요.',
  'kasl.members.emailVerified': '{date} 확인',
  'kasl.members.policyVersion': '버전 {version}',
  'kasl.members.terms': '버전 {version}, {date}',
  'kasl.members.termsRequired': '버전 {version}에 아직 동의하지 않았습니다(회원 기능 이용 불가).',
  'kasl.members.termsPrevious': '변경된 약관에 다시 동의하기 전: {versions}',
  'kasl.members.termsRecord': '버전 {version}({date})',
  'kasl.members.termsCancel.title': '약관 재동의 취소',
  'kasl.members.termsCancel.hint':
    '미성년 회원이 보호자(법정대리인)의 동의 없이 변경된 이용약관에 동의했고, 본인이나 보호자가 그 동의를 취소하겠다고 알려 오면 전에 동의한 버전으로 되돌립니다. 가입 자체를 취소하겠다는 요청은 [강제 탈퇴]로 처리합니다.',
  'kasl.members.termsCancel.hint.more':
    '성년이 된 뒤에 한 동의이거나 보호자가 동의했거나 나중에 인정(추인)한 것이면 취소의 대상이 아닙니다. 변경된 약관을 원하지 않는 성년 회원에게는 탈퇴를 안내합니다. 취소는 추인할 수 있는 날(회원 본인은 성년이 된 날)부터 3년 안에, 동의한 날부터 10년 안에 해야 합니다(민법 제146조).',
  'kasl.members.termsCancel.hint.basis.article': '제5조',
  'kasl.members.termsCancel.hint.basis.summary':
    '미성년자가 법률행위를 할 때에는 법정대리인의 동의를 얻어야 하고, 이를 어긴 행위는 취소할 수 있습니다.',
  'kasl.members.termsCancel.body':
    '{name} 님이 이용약관 버전 {version}에 한 동의를 취소하고, 전에 동의한 버전 {previous}({date} 동의)로 되돌립니다.',
  'kasl.members.termsCancel.body.many':
    '{name} 님은 변경된 이용약관에 여러 번 다시 동의했습니다. 취소할 재동의를 선택하면 그보다 앞서 동의한 버전으로 되돌립니다. 가입할 때 한 동의(버전 {signup})는 여기서 취소하지 않습니다. 가입 자체의 취소는 [강제 탈퇴]로 처리합니다.',
  'kasl.members.termsCancel.effect':
    '되돌린 버전 뒤에 시행된 약관에 회원에게 불리한 변경이 있으면 다시 동의할 때까지 회원 기능을 사용할 수 없습니다. 그동안에도 내 정보, 자기 글과 댓글의 확인과 삭제, 탈퇴는 할 수 있습니다. 다시 동의하는 것은 회원이 내 정보에서 직접 해야 합니다.',
  'kasl.members.termsCancel.mail':
    '취소한 사실과 되돌린 버전은 회원의 이메일로 전달됩니다. 아래에 입력한 내용은 이메일에 싣지 않습니다.',
  'kasl.members.termsCancel.noMail':
    '이메일 주소가 이전 값으로 돌아간 계정이라 이메일을 보내지 않습니다. 본인을 확인한 연락처로 취소한 사실을 직접 알려 주세요.',
  'kasl.members.termsCancel.termsVersion': '취소할 재동의',
  'kasl.members.termsCancel.termsVersion.help':
    '앞의 재동의를 취소하면, 그 변경을 담고 있는 뒤 약관의 재동의도 함께 취소됩니다. 함께 취소되는 것 가운데 성년이 된 뒤에 했거나 보호자가 동의한 것이 있으면 선택하지 않습니다.',
  'kasl.members.termsCancel.termsVersion.required': '취소할 재동의를 선택해 주세요.',
  'kasl.members.termsCancel.termsVersion.option': '버전 {version}({date} 동의)',
  'kasl.members.termsCancel.termsVersion.restores': '버전 {version}({date} 동의)로 되돌립니다.',
  'kasl.members.termsCancel.termsVersion.together':
    '버전 {versions}에 한 동의도 함께 취소하고, 버전 {version}({date} 동의)로 되돌립니다.',
  'kasl.members.termsCancel.requestedBy': '취소를 요청한 사람',
  'kasl.members.termsCancel.requestedBy.help':
    '본인과 보호자 모두 취소할 수 있습니다. 누구의 요청이었는지 나중에 확인할 수 있게 감사 로그에 남깁니다.',
  'kasl.members.termsCancel.requestedBy.required': '취소를 요청한 사람을 선택해 주세요.',
  'kasl.members.termsCancel.requestedBy.MEMBER': '회원 본인',
  'kasl.members.termsCancel.requestedBy.GUARDIAN': '보호자(법정대리인)',
  'kasl.members.termsCancel.requestedBy.GUARDIAN.help':
    '이 회원의 보호자인지 전화 등 사이트가 정한 방법으로 먼저 확인합니다. 회원의 이메일로 회신받은 것만으로는 확인한 것이 아닙니다.',
  'kasl.members.termsCancel.verification': '확인한 방법',
  'kasl.members.termsCancel.verification.help':
    '어떻게 확인했는지 입력합니다. 다툼이 생겼을 때 확인하려고 감사 로그에 남깁니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다. 예: 가입한 이메일 주소로 받은 요청에 답장해 본인임을 확인함',
  'kasl.members.termsCancel.verification.required': '확인한 방법을 입력해 주세요.',
  'kasl.members.termsCancel.done':
    '{name} 님의 약관 재동의를 취소하고 전에 동의한 버전 {version}(으)로 되돌렸습니다.',
  'kasl.members.field.twoStep': '2단계 로그인',
  'kasl.members.twoStep.on': '사용 중(회원이 {date}에 켬)',
  'kasl.members.twoStep.off': '사용 안 함',
  'kasl.members.twoStep.title': '2단계 로그인 비활성화',
  'kasl.members.twoStep.hint':
    '회원이 이메일도 패스키도 사용할 수 없어 로그인하지 못하는 경우에만 관리자가 비활성화합니다. 다시 활성화하는 것은 회원이 내 정보에서 직접 합니다.',
  'kasl.members.twoStep.body':
    '{name} 님의 2단계 로그인을 비활성화합니다. 이 회원은 비밀번호만 입력하면 로그인됩니다.',
  'kasl.members.twoStep.risk':
    '먼저 요청한 사람이 회원 본인인지 관리자가 확인해 주세요. 다른 사람의 요청을 받고 비활성화하면 그 사람이 회원의 계정에 들어갈 수 있습니다.',
  'kasl.members.twoStep.mail':
    '관리자가 2단계 로그인을 비활성화했다는 사실은 회원의 이메일로 전달됩니다. 아래에 입력한 내용은 이메일에 싣지 않습니다.',
  'kasl.members.twoStep.noMail':
    '이메일 주소가 이전 값으로 돌아간 계정이라 회원에게 이메일을 보내지 않습니다. 본인을 확인한 연락처로 2단계 로그인을 비활성화했다고 직접 알려 주세요.',
  'kasl.members.twoStep.verification': '관리자가 회원 본인을 확인한 방법',
  'kasl.members.twoStep.verification.help':
    '감사 로그에 남습니다. 신분증으로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호는 입력하지 않습니다. 예: 방문한 회원의 신분증을 보고 가입 정보와 같은지 확인함',
  'kasl.members.twoStep.verification.required':
    '관리자가 회원 본인을 어떻게 확인했는지 입력해 주세요.',
  'kasl.members.twoStep.reason': '비활성화하는 사유',
  'kasl.members.twoStep.reason.help':
    '감사 로그에 남습니다. 예: 회원이 가입한 이메일 계정을 해지해 인증 코드를 받을 수 없음',
  'kasl.members.twoStep.reason.required': '2단계 로그인을 비활성화하는 사유를 입력해 주세요.',
  'kasl.members.twoStep.done':
    '{name} 님의 2단계 로그인을 비활성화했습니다. 회원에게 이메일로 알렸습니다.',
  'kasl.members.twoStep.done.noMail':
    '{name} 님의 2단계 로그인을 비활성화했습니다. 회원에게 이메일을 보내지 않았으니 직접 알려 주세요.',
  'kasl.members.consents.none': '이 사이트는 선택 수집 항목이 없습니다.',
  'kasl.members.consents.agreed': '동의함 ({date})',
  'kasl.members.consents.notAgreed': '동의하지 않음',
  'kasl.members.sensitive': '민감정보',
  'kasl.members.reason.optional':
    '입력하면 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.members.reject.reasonExample': '예: 이미 가입한 사람이 다시 신청함',
  'kasl.members.resume.reasonExample': '예: 이의를 받아 다시 확인하니 규칙을 어긴 글이 아니었음',
  'kasl.members.under14.reasonHelp':
    '어떻게 알게 됐는지 입력합니다. 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호와 필요하지 않은 개인정보는 입력하지 않습니다. 예: 보호자가 전화로 알려 와 확인함',
  'kasl.members.under14Revert.reasonExample': '예: 다른 회원과 혼동해 잘못 표시함',
  'kasl.members.withdraw.reasonExample':
    '예: 이용 정지 뒤에도 광고 글을 되풀이해 등록해 이용약관을 어김',
  'kasl.members.approve.title': '가입 승인',
  'kasl.members.approve.body':
    '{name} 님의 가입을 승인합니다. 승인한 사실을 신청한 사람에게 이메일로 알립니다.',
  'kasl.members.approve.done': '{name} 님의 가입을 승인했습니다.',
  'kasl.members.reject.title': '가입 거절',
  'kasl.members.reject.body':
    '{name} 님의 가입을 거절합니다. 신청 정보는 바로 삭제되고 되돌릴 수 없습니다. 거절한 사실을 신청한 사람에게 이메일로 알립니다.',
  'kasl.members.reject.done': '{name} 님의 가입을 거절하고 신청 정보를 삭제했습니다.',
  'kasl.members.suspend.title': '이용 정지',
  'kasl.members.suspend.body':
    '{name} 님의 이용을 정지합니다. 로그인할 수 없게 되고 현재 로그인된 기기에서도 로그아웃됩니다. 정지된 동안에는 장기 미이용 안내와 자동 파기 대상에서 제외됩니다.',
  'kasl.members.suspend.done': '{name} 님의 이용을 정지했습니다.',
  'kasl.members.suspend.reasonHelp':
    '사실(언제, 무엇을 했는지)과 근거가 된 이용약관·운영 규칙을 입력합니다. 사유는 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.members.suspend.reasonHelp.more':
    '회원이 정지에 이의를 제기하거나 다툼이 생겼을 때, 그리고 나중에 정지 해제를 결정할 때 이 사유를 확인합니다.',
  'kasl.members.memberNotice.label': '회원에게 알릴 사유',
  'kasl.members.memberNotice.required': '회원에게 알릴 사유를 입력해 주세요.',
  'kasl.members.suspend.memberNotice.help':
    '어떤 행위가 이용약관의 어느 조항에 해당하는지 입력합니다. 이 내용은 이의를 제기하는 방법과 함께 회원의 이메일로 전달됩니다. 신고한 사람 등 다른 사람의 개인정보는 입력하지 않습니다.',
  'kasl.members.suspend.memberNotice.example':
    '예: 2026-12-20 가입 직후 1분 동안 댓글 40건을 등록했습니다. 이용약관 제10조(AI·자동 프로그램에 의한 가입과 이용)에 따라 이용을 정지합니다.',
  'kasl.members.withdraw.memberNotice.help':
    '해지하는 사유를 입력합니다. 이 내용은 회원의 이메일로 전달됩니다. 회원의 요청으로 탈퇴 처리하는 경우에는 그 사실을 입력합니다.',
  'kasl.members.terms.link': '시행 중인 이용약관 보기',
  'kasl.members.withdraw.period.passed': '{date}에 정지했습니다. {days}일이 지났습니다.',
  'kasl.members.withdraw.period.early':
    '{date}에 정지했습니다. {days}일이 지났습니다. 초안 작성 도우미로 만든 이용약관은 사유를 알린 날부터 {period}일 동안 회원의 의견을 받은 뒤에 해지한다고 정합니다.',
  'kasl.members.withdraw.notSuspended':
    '이 회원은 정지된 상태가 아닙니다. 초안 작성 도우미로 만든 이용약관은 먼저 이용을 정지해 사유를 알리고 {period}일 동안 회원의 의견을 받은 뒤에 해지한다고 정합니다.',
  'kasl.members.withdraw.earlyReason': '기간이 지나기 전에 처리하는 사유',
  'kasl.members.withdraw.earlyReason.help':
    '약관에 정한 기간을 기다리지 않는 사유를 입력합니다. 예: 회원이 탈퇴를 요청함, 법정대리인이 가입을 취소함. 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.members.withdraw.earlyReason.required': '기간이 지나기 전에 처리하는 사유를 입력해 주세요.',
  'kasl.members.resume.title': '정지 해제',
  'kasl.members.resume.body':
    '{name} 님의 정지를 해제합니다. 다시 로그인할 수 있게 됩니다. 마지막 로그인부터 장기 미이용 기간이 지났으면 해제한 뒤 장기 미이용 안내를 다시 보내고, 안내한 기간이 지나야 자동 파기됩니다.',
  'kasl.members.resume.mail':
    '해제하면 이용 정지를 해제했고 다시 로그인할 수 있다는 이메일이 회원에게 전달됩니다. 여기에 입력한 사유는 이메일에 싣지 않습니다.',
  'kasl.members.resume.noMail':
    '이메일 주소가 이전 값으로 돌아간 계정이라 이메일을 보내지 않습니다. 본인을 확인한 연락처로 해제한 사실을 직접 알려 주세요.',
  'kasl.members.suspended.objection':
    '정지할 때 회원에게 보낸 이메일에서, 이의가 있어 연락하면 확인한 뒤 결과를 알려 드린다고 안내했습니다. 이의를 받아들이면 정지를 해제해 주세요. 해제한 사실은 회원에게 이메일로 전송됩니다. 이의를 받아들이지 않으면 그 결과를 회원의 이메일로 직접 알려 주세요.',
  'kasl.members.suspended.reasonLink': '감사 로그에서 정지한 사유 보기',
  'kasl.members.suspended.reasonAsk':
    '정지한 사유는 감사 로그에 있습니다. 감사 로그를 볼 수 있는 최고관리자에게 확인을 요청해 주세요.',
  'kasl.members.resume.done': '{name} 님의 정지를 해제했습니다.',
  'kasl.members.withdraw.title': '강제 탈퇴',
  'kasl.members.withdraw.body':
    '{name} 님을 탈퇴시킵니다. 계정과 딸린 정보가 바로 삭제되고 되돌릴 수 없습니다.',
  'kasl.members.withdraw.done': '{name} 님을 탈퇴시키고 계정 정보를 삭제했습니다.',
  'kasl.members.retention.REASON_REQUIRED':
    '이 회원에게 근거가 "기타"인 보류가 걸려 있습니다. 진행 중인 분쟁이나 조사에 필요한 정보일 수 있습니다. 가입 거절이나 강제 탈퇴를 하려면 사유를 반드시 입력해야 하며, 사유는 감사 로그에 남습니다.',
  'kasl.members.retention.link': '법적 보류 보기',
  'kasl.members.retention.new': '이 회원에게 법적 보류 걸기',
  'kasl.members.withdraw.warning':
    '강제 탈퇴는 되돌릴 수 없습니다. 계정, 본인인증 정보, 부가 정보가 바로 삭제됩니다.',
  'kasl.members.withdraw.byRequest':
    '본인이 전화나 이메일로 탈퇴(삭제)를 요구했을 때도 이 버튼으로 탈퇴시킵니다. 먼저 정보주체 요구에 접수해 두면 처리 기한과 결과 통지를 함께 관리할 수 있습니다.',
  'kasl.members.withdraw.choice.label': '이 회원이 작성한 글과 댓글',
  'kasl.members.withdraw.choice.help':
    '회원이 게시물을 삭제해 달라고 알려 왔으면 "삭제"를, 뜻을 밝히지 않았으면 "남김"을 선택합니다. 이용약관을 어긴 게시물은 그 게시물의 관리 화면에서 따로 삭제합니다.',
  'kasl.members.identityCheck':
    '장애 복구 뒤 이메일 주소가 이전 값으로 돌아가 자동으로 정지된 계정입니다. 본인임을 확인한 뒤 정지를 해제해 주세요. 이 계정에는 로그인 화면의 탈퇴·삭제가 열리지 않습니다.',
  'kasl.members.withdraw.choice.keep': '남깁니다 (작성자만 "탈퇴한 회원"으로 표시됩니다)',
  'kasl.members.withdraw.choice.keepNotice':
    '남긴 글과 댓글은 이 회원과 이어지는 기록이 남지 않습니다. 나중에 이 사람이 글 삭제를 요청해도 본인이 작성한 글인지 확인할 수 없어, 정보주체 요구 화면에서 관리자가 판단해 처리해야 합니다. 삭제해야 할 글이 있으면 "모두 삭제합니다"를 선택합니다.',
  'kasl.members.withdraw.choice.delete': '모두 삭제합니다 (바로 비공개되고 야간에 삭제됩니다)',
  'kasl.members.withdraw.choice.required':
    '이 회원이 작성한 글과 댓글을 남길지 삭제할지 선택해 주세요.',
  'kasl.members.invites.title': '회원 초대',
  'kasl.members.invites.view': '초대 목록',
  'kasl.members.invites.description':
    '가입 방식이 "초대"인 사이트에서 초대 이메일을 보내고, 기한이 남은 초대를 봅니다.',
  'kasl.members.invites.send.title': '초대 보내기',
  'kasl.members.invites.send.help':
    '이 주소로 가입 링크가 담긴 이메일을 보냅니다. 보내려면 본인 확인(재인증)이 필요합니다.',
  'kasl.members.mailLimit.title': '이메일 발송 한도 초기화',
  'kasl.members.mailLimit.description':
    '가입·이메일 변경의 인증 코드와 비밀번호 재설정 이메일은 한 주소에 한 시간 5통, 하루 30통까지 보냅니다. 2단계 로그인의 인증 코드는 따로 한 시간 10통, 하루 50통까지 보냅니다. 코드를 받지 못했다는 연락을 받고 본인을 확인했다면 해당 주소의 두 한도를 함께 초기화할 수 있습니다. 회원이 아닌(가입을 시도한) 주소도 됩니다.',
  'kasl.members.mailLimit.emailHelp': '한도를 초기화할 이메일 주소 전체를 입력합니다.',
  'kasl.members.mailLimit.emailHelp.more': '감사 로그에는 주소 대신 주소 해시의 앞부분이 남습니다.',
  'kasl.members.mailLimit.reason': '사유',
  'kasl.members.mailLimit.reasonHelp':
    '누가 어떻게 연락했고 무엇을 확인했는지 입력합니다. 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.members.mailLimit.reasonRequired': '사유를 입력해 주세요.',
  'kasl.members.mailLimit.action': '이 주소의 발송 한도 초기화',
  'kasl.members.mailLimit.done': '{email}의 이메일 발송 한도를 초기화했습니다.',
  'kasl.members.invites.send.action': '초대 이메일 보내기',
  'kasl.members.invites.locale': '이메일 언어',
  'kasl.members.invites.sent': '{email}(으)로 초대 이메일을 보냈습니다.',
  'kasl.members.invites.off':
    '이 사이트의 가입 방식은 초대가 아니어서 초대 이메일을 보낼 수 없습니다. 가입 방식은 사이트를 만들 때 정한 값이라 운영 담당자가 변경합니다.',
  'kasl.members.invites.notInviteMode':
    '이 사이트의 가입 방식이 "초대"가 아니라서 초대를 보낼 수 없습니다.',
  'kasl.members.invites.cancelled': '{email}의 초대를 취소했습니다.',
  'kasl.members.invites.caption': '기한이 남은 초대',
  'kasl.members.invites.summary': '모두 {total}건. 이메일은 가려서 표시됩니다.',
  'kasl.members.invites.empty': '기한이 남은 초대가 없습니다.',
  'kasl.members.invites.sentAt': '보낸 일시',
  'kasl.members.invites.expiresAt': '링크 기한',
  'kasl.members.invites.cancel': '초대 취소',
  'kasl.members.invites.cancel.body':
    '{at}에 {email}에게 보낸 초대를 취소합니다. 이메일의 링크를 더는 사용할 수 없게 됩니다.',

  'kasl.usageNotice.title': '회원에게 이용·제공 내역 통지',
  'kasl.usageNotice.description':
    '개인정보 이용·제공 내역을 회원에게 연 1회 이상 이메일로 알립니다. 처리방침에서 미리 채운 내용을 확인하고 수정한 뒤 보냅니다. 보낸 통지는 개인정보 이용·제공 내역 통지 화면의 통지 기록에 자동으로 남습니다.',
  'kasl.usageNotice.description.basis.article': '제20조의2 ①',
  'kasl.usageNotice.description.basis.summary':
    '대통령령으로 정하는 기준에 해당하는 개인정보처리자는 수집한 개인정보의 이용·제공 내역이나 이를 확인할 수 있는 정보시스템에 접속하는 방법을 주기적으로 정보주체에게 통지해야 합니다.',
  'kasl.usageNotice.description.more':
    '통지는 연 1회 이상 합니다(개인정보 보호법 시행령 제15조의3 ④).',
  'kasl.usageNotice.back': '개인정보 이용·제공 내역 통지로',
  'kasl.usageNotice.notTarget.title': '통지 대상으로 답하지 않았습니다',
  'kasl.usageNotice.notTarget.body':
    '정보주체에게 알릴 의무가 있다고 답했을 때만 보낼 수 있습니다. 개인정보 이용·제공 내역 통지 화면에서 기준을 확인하고 먼저 선택해 주세요.',
  'kasl.usageNotice.preview.title': '보낼 대상',
  'kasl.usageNotice.preview.recipients':
    '모든 회원 {people}에게 보냅니다(확인·승인을 기다리는 가입 신청 포함).',
  'kasl.usageNotice.preview.refused': '통지를 거부한 회원 {people}은 제외됩니다.',
  'kasl.usageNotice.preview.last':
    '마지막 통지는 {at}에 관리자 {name} 님이 회원 {people}에게 이메일로 보냈습니다.',
  'kasl.usageNotice.preview.never': '회원에게 이메일로 통지를 보낸 적이 없습니다.',
  'kasl.usageNotice.preview.policy':
    '아래 내용은 시행 중인 개인정보 처리방침(버전 {version})에서 채웠습니다.',
  'kasl.usageNotice.preview.policyNotFound':
    '시행 중인 개인정보 처리방침(버전 {version})에서 통지에 포함할 항목을 찾지 못해 내용을 채우지 못했습니다. 처리방침을 확인해 직접 입력해 주세요.',
  'kasl.usageNotice.preview.noPolicy':
    '시행 중인 개인정보 처리방침이 없어 내용을 채우지 못했습니다. 직접 입력해 주세요.',
  'kasl.usageNotice.purposes': '개인정보의 수집·이용 목적과 수집한 개인정보의 항목',
  'kasl.usageNotice.purposes.help':
    '처리방침의 "처리 목적, 처리하는 개인정보의 항목" 항목에서 채웠습니다. 실제와 다른 곳이 없는지 확인합니다.',
  'kasl.usageNotice.purposes.help.empty':
    '처리방침에 기재한 처리 목적과 처리하는 개인정보의 항목을 입력합니다.',
  'kasl.usageNotice.purposes.help.basis.article': '제15조의3 ③',
  'kasl.usageNotice.purposes.help.basis.summary':
    '통지에는 개인정보의 수집·이용 목적과 수집한 항목(제1호), 제공받은 제3자와 그 제공 목적·항목(제2호)이 들어갑니다. 「통신비밀보호법」 제13조 등에 따라 제공한 정보는 제외합니다.',
  'kasl.usageNotice.provisions': '개인정보를 제공받은 제3자, 제공 목적과 제공한 항목',
  'kasl.usageNotice.provisions.help':
    '지난 1년 동안 실제로 제공한 곳을 입력하고, 제공하지 않았으면 그렇다고 입력합니다. 위 점검 표에서 통지에 포함하기로 한 것을 입력합니다.',
  'kasl.usageNotice.provisions.help.more': '처리방침의 "제3자 제공" 항목에서 채웠습니다.',
  'kasl.usageNotice.provisions.help.basis.article': '제15조의3 ③',
  'kasl.usageNotice.provisions.help.basis.summary':
    '통지에는 개인정보의 수집·이용 목적과 수집한 항목(제1호), 제공받은 제3자와 그 제공 목적·항목(제2호)이 들어갑니다. 「통신비밀보호법」 제13조 등에 따라 제공한 정보는 제외합니다.',
  'kasl.usageNotice.more': '더 알릴 것',
  'kasl.usageNotice.more.help':
    '처리방침을 볼 수 있는 곳, 문의처 등 덧붙일 내용이 있으면 입력합니다. 다른 링크는 입력하지 마세요.',
  'kasl.usageNotice.more.help.more':
    '이메일의 링크는 "이 통지를 받지 않기"와, 추가하기로 선택한 경우의 내 정보 링크만 자동으로 들어갑니다. 피싱 이메일과 구별되게 하기 위해서입니다.',
  'kasl.usageNotice.myPageLink': '이메일에 내 정보 링크 추가',
  'kasl.usageNotice.myPageLink.help':
    '통지 이메일에 이용·제공 내역을 확인할 수 있는 내 정보 화면의 링크를 추가할지 선택합니다.',
  'kasl.usageNotice.myPageLink.help.more':
    '링크를 추가하면 회원이 로그인해 내역을 직접 확인할 수 있습니다. 링크가 많은 이메일은 피싱과 헷갈리기 쉬워, 추가할지는 사이트가 정합니다.',
  'kasl.usageNotice.myPageLink.help.basis.article': '제20조의2 ①',
  'kasl.usageNotice.myPageLink.help.basis.summary':
    '이용·제공 내역이나 그 내역을 확인할 수 있는 정보시스템에 접속하는 방법을 주기적으로 정보주체에게 통지해야 합니다.',
  'kasl.usageNotice.myPageLink.YES': '추가함',
  'kasl.usageNotice.myPageLink.YES.help': '내 정보 화면으로 가는 링크가 이메일 본문에 들어갑니다.',
  'kasl.usageNotice.myPageLink.NO': '추가하지 않음',
  'kasl.usageNotice.myPageLink.required': '내 정보 링크를 추가할지 선택해 주세요.',
  'kasl.usageNotice.fixed':
    '이메일에는 이 내용과 함께 "이 통지를 받지 않기" 링크(누르면 받지 않기만 선택하는 화면이 열립니다)와 내 정보·전화·서면으로도 변경할 수 있다는 안내가 자동으로 들어갑니다.',
  'kasl.usageNotice.item.required': '내용을 입력해 주세요.',
  'kasl.usageNotice.send': '통지 보내기',
  'kasl.usageNotice.sent':
    '회원 {people}에게 개인정보 이용·제공 내역 통지 이메일의 전송을 시작했습니다. 전송된 수와 실패한 수는 지난 통지 기록에서 확인해 주세요.',
  'kasl.usageNotice.confirm.title': '통지 보내기',
  'kasl.usageNotice.confirm.body':
    '회원 {people}에게 개인정보 이용·제공 내역 통지를 이메일로 보냅니다. 회원마다 그 회원이 사용하는 언어의 이메일을 받습니다.',
  'kasl.usageNotice.confirm.irreversible': '전송한 이메일은 되돌릴 수 없습니다.',
  'kasl.usageNotice.confirm.agree': '이메일의 내용을 확인했고 회원 {people}에게 보냅니다.',
  'kasl.usageNotice.confirm.last':
    '이 통지는 {at}에 관리자 {name} 님이 회원 {people}에게 이미 보냈습니다. 지금 보내면 그때 이미 전송된 회원에게도 통지가 한 번 더 전송됩니다.',
  'kasl.usageNotice.confirm.agree.again':
    '앞서 보낸 통지와 이메일의 내용을 확인했고 회원 {people}에게 보냅니다.',
  'kasl.usageNotice.confirm.agree.required': '이메일의 내용을 확인했다고 표시해 주세요.',
  'kasl.usageNotice.mail.incomplete':
    '위의 두 항목을 입력하고 내 정보 링크를 추가할지 선택하면 회원이 받을 이메일이 여기에 표시됩니다.',
  'kasl.usageNotice.mail.help':
    '실제로 전송되는 이메일의 제목과 본문입니다. "이 통지를 받지 않기" 링크의 주소만 회원마다 다르며, 여기에는 그 자리를 안내로 표시했습니다.',
  'kasl.usageNotice.confirm.action': '{people}에게 보내기',
  'kasl.breach.title': '회원에게 이메일 통지',
  'kasl.breach.description':
    '유출 사고를 회원에게 이메일로 알립니다. 대상을 선택하고 미리 본 뒤 전송합니다. 보낸 통지는 사고의 통지 목록에 기록됩니다. 최고관리자만 사용할 수 있습니다.',
  'kasl.breach.period.hours': '{count}시간',
  'kasl.breach.period.days': '{count}일',
  'kasl.breach.people': '{count}명',
  'kasl.breach.scope.ALL': '모든 회원',
  'kasl.breach.scope.ALL.help': '이메일 확인이나 승인을 기다리는 가입 신청도 포함됩니다.',
  'kasl.breach.scope.FILTER': '조건으로 선택',
  'kasl.breach.scope.FILTER.help': '상태와 가입을 신청한 날짜로 선택합니다.',
  'kasl.breach.scope.MEMBERS': '회원을 찾아 선택',
  'kasl.breach.scope.MEMBERS.help':
    '닉네임의 일부(두 글자 이상)나 이메일 전체로 찾아 한 명씩 선택합니다.',
  'kasl.breach.field.target': '대상',
  'kasl.breach.error.scope': '누구에게 보낼지 선택해 주세요.',
  'kasl.breach.error.filter': '상태를 하나 이상 선택하거나 가입 신청 날짜를 입력해 주세요.',
  'kasl.breach.error.range': '시작 날짜가 끝 날짜보다 늦습니다. 날짜를 변경해 주세요.',
  'kasl.breach.error.memberIds': '보낼 회원을 한 명 이상 찾아서 선택해 주세요.',
  'kasl.breach.error.noRecipients':
    '선택한 조건에 맞는 받는 사람이 없습니다. 조건을 변경해 주세요.',
  'kasl.breach.filter.legend': '조건',
  'kasl.breach.filter.help': '선택한 상태이면서 날짜 범위 안에 가입을 신청한 회원에게 보냅니다.',
  'kasl.breach.filter.from': '가입 신청 시작 날짜',
  'kasl.breach.filter.to': '가입 신청 끝 날짜',
  'kasl.breach.memberIds': '보낼 회원',
  'kasl.breach.memberIds.help':
    '찾아서 선택합니다. 최대 {max}명까지 선택할 수 있고, 더 많으면 모든 회원이나 조건으로 선택합니다.',
  'kasl.breach.preview.recipients': '받는 사람은 {people}입니다.',
  'kasl.breach.confirm.body': '회원 {people}에게 {kind}의 이메일을 전송합니다.',
  'kasl.members.status.GUARDIAN_REQUIRED': '보호자 동의 필요',
  'kasl.members.guardian.required':
    '만 14세 미만 확인됨: 이용을 중지하고 보호자의 동의를 기다립니다. {until}까지 동의가 없으면 자동으로 파기합니다.',
  'kasl.members.guardian.required.unavailable':
    '만 14세 미만 확인됨: 이용을 중지했습니다. 이 사이트는 보호자 동의를 받지 않아 {until}에 자동으로 파기합니다.',
  'kasl.members.guardian.restored':
    '아동 가입: 만 14세 미만 확인 뒤 {at}에 보호자가 휴대폰 본인인증({provider})으로 동의했습니다(확인 문구 버전 {version}).',
  'kasl.members.guardian.turned14': '{at}에 본인이 만 14세가 되었다고 알렸습니다.',
  'kasl.members.under14.title': '만 14세 미만 확인됨',
  'kasl.members.under14.hint':
    '[만 14세 미만 확인됨]은 나이를 속여 가입한 아동임을 알게 됐을 때 누릅니다. 누르면 계정 이용을 중지하고 보호자 동의를 기다리며, 누르기 전에 무엇이 변경되는지 한 번 더 표시합니다.',
  'kasl.members.under14.body':
    '{name} 님을 만 14세 미만으로 표시합니다. 계정 이용을 바로 중지하고(로그인 중이면 로그아웃시킵니다), 회원의 이메일로 보호자 동의의 기한과 방법을 알립니다. {deadline} 안에 보호자가 동의하지 않으면 계정과 정보, 그 회원이 작성한 글을 파기합니다. 잘못 표시했으면 기한 안에만 되돌릴 수 있습니다.',
  'kasl.members.under14.body.unavailable':
    '{name} 님을 만 14세 미만으로 표시합니다. 계정 이용을 바로 중지합니다. 이 사이트는 만 14세 미만 회원을 받지 않아 보호자 동의를 받을 수 없으므로, {deadline} 뒤 계정과 정보, 그 회원이 작성한 글을 파기한다고 회원의 이메일로 알립니다. 잘못 표시했으면 기한 안에만 되돌릴 수 있습니다.',
  'kasl.members.under14.body.more':
    '기한은 법이 직접 정한 값이 아닙니다. 법정대리인의 동의 의사가 확인되지 않으면 법정대리인의 정보를 수집일부터 5일 안에 파기하게 한 표준 개인정보 보호지침 제13조 ②에 맞춰 정했습니다. 사이트 개발자가 시스템 설정에서 줄일 수만 있습니다.',
  'kasl.members.deadline.days': '{count}일',
  'kasl.members.deadline.hours': '{count}시간',
  'kasl.members.deadline.minutes': '{count}분',
  'kasl.members.under14.subject': '보호자 동의',
  'kasl.members.under14.body.basis.article': '제22조의2 ①',
  'kasl.members.under14.body.basis.summary':
    '만 14세 미만 아동의 개인정보를 처리하기 위해 동의를 받아야 할 때에는 그 법정대리인의 동의를 받고, 법정대리인이 동의했는지 확인해야 합니다.',
  'kasl.members.under14.done': '{name} 님을 만 14세 미만으로 표시하고 이용을 중지했습니다.',
  'kasl.members.under14Revert.title': '만 14세 미만 표시 되돌리기',
  'kasl.members.under14Revert.body':
    '{name} 님의 만 14세 미만 표시를 되돌립니다. 계정은 다시 사용할 수 있게 되고 회원에게 알립니다. 기한({until})이 지나면 계정이 파기되어 되돌릴 수 없습니다.',
  'kasl.members.under14Revert.done': '{name} 님의 만 14세 미만 표시를 되돌렸습니다.',
  'kasl.breach.preview.posting':
    '이메일을 받지 못하는 사람이 있다면: 회원이 아니거나(비회원 문의자 등), 이 조건에 해당하지 않아 알릴 방법이 없는 사람이 있을 수 있습니다. 그런 사람을 위해 같은 내용을 사이트 홈페이지(공지 게시판이나 팝업존)에 {period} 이상 게시하고, 사고 화면의 [홈페이지 게시 기록]에 입력합니다.',
  'kasl.breach.preview.posting.basis.article': '제39조 ③',
  'kasl.breach.preview.posting.basis.summary':
    '정보주체의 연락처를 알 수 없는 등 정당한 사유가 있으면 통지할 사항을 홈페이지에 30일 이상 게시해 통지를 갈음할 수 있습니다.',
  'kasl.members.menuHint': '가입한 회원과 가입 신청을 봅니다.',
} as const;
