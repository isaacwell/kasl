/** 폼 접수 관리, 감사 로그, 정기 점검, IP 접근 제어 화면의 문구 */
export const koReview = {
  'kasl.forms.title': '폼 접수',
  'kasl.forms.description':
    '방문자가 공개 폼으로 보낸 내용을 폼별로 확인하고 처리 상태를 기록합니다. 볼 수 있는 폼만 표시됩니다.',
  'kasl.forms.caption': '공개 폼',
  'kasl.forms.summary':
    '폼 이름을 누르면 접수 목록으로 이동합니다. 상태별 접수 수와 보유 기간을 표시합니다.',
  'kasl.forms.empty': '볼 수 있는 폼이 없습니다',
  'kasl.forms.empty.body':
    '사이트에 공개 폼이 없거나 폼의 조회 권한이 없습니다. 권한은 최고관리자가 역할 편집에서 부여합니다.',
  'kasl.forms.column.form': '폼',
  'kasl.forms.column.retention': '보유 기간',
  'kasl.forms.column.submission': '접수',
  'kasl.forms.column.status': '처리 상태',
  'kasl.forms.column.receivedAt': '접수 시각',
  'kasl.forms.column.handledAt': '처리 시각',
  'kasl.forms.column.purgeAt': '파기 예정일',
  'kasl.forms.count': '{count}건',
  'kasl.forms.personalData': '개인정보 처리',
  'kasl.forms.personalItem': '개인정보',
  'kasl.forms.preContract': '계약 체결 과정',
  'kasl.forms.status.received': '접수',
  'kasl.forms.status.inProgress': '처리 중',
  'kasl.forms.status.closed': '종료',
  'kasl.forms.status.answered': '답변 완료',
  'kasl.forms.answered.none': '해당 없음',
  'kasl.forms.section.reply': '답변',
  'kasl.forms.reply.toMember':
    '로그인한 회원이 보낸 문의입니다. 답변하면 회원의 계정 이메일 주소로 알림이 전송되고, 회원은 내 정보의 「내 문의」에서 답변을 봅니다.',
  'kasl.forms.reply.toVisitor':
    '답변하면 문의에 입력된 이메일로 알림이 전송됩니다. 이메일에는 답변 내용 없이 7일 동안 열 수 있는 링크만 들어갑니다.',
  'kasl.forms.reply.repliedAt': '답변한 시각',
  'kasl.forms.reply.updatedAt': '마지막으로 수정한 시각',
  'kasl.forms.reply.body': '답변 내용',
  'kasl.forms.reply.body.help': '서식 없이 텍스트만 입력할 수 있습니다(최대 {max}자).',
  'kasl.forms.reply.body.help.more':
    '답변은 문의와 함께 보유 기간이 지나면 파기됩니다. 답변하고 수정한 기록(누가, 언제)은 감사 로그에 남습니다.',
  'kasl.forms.reply.notifyAgain': '문의자에게 다시 알리기',
  'kasl.forms.reply.notifyAgain.help':
    '내용이 크게 변경되었을 때만 선택합니다. 선택하지 않으면 알림 없이 수정한 답변이 표시됩니다.',
  'kasl.forms.reply.save': '답변 등록',
  'kasl.forms.reply.update': '답변 수정',
  'kasl.forms.reply.none': '아직 답변이 없습니다.',
  'kasl.forms.reply.required': '답변 내용을 입력해 주세요.',
  'kasl.forms.reply.tooLong': '답변은 {max}자까지 입력할 수 있습니다.',
  'kasl.forms.reply.saved': '{name}에 답변을 등록하고 문의자에게 알렸습니다.',
  'kasl.forms.reply.updated': '{name}의 답변을 수정했습니다. 문의자에게 다시 알리지 않았습니다.',
  'kasl.forms.reply.updatedNotified': '{name}의 답변을 수정하고 문의자에게 다시 알렸습니다.',
  'kasl.forms.status.change': '상태 변경',
  'kasl.forms.status.changed': '{name}의 처리 상태를 "{status}"(으)로 변경했습니다.',
  'kasl.forms.notFound.title': '폼을 찾을 수 없습니다',
  'kasl.forms.notFound.body':
    '없는 폼이거나 사이트에서 제거된 폼입니다. 폼 목록에서 다시 찾아 주세요.',
  'kasl.forms.submissions.heading': '{form} 접수',
  'kasl.forms.submissions.caption': '접수 목록',
  'kasl.forms.submissions.summary':
    '모두 {total}건. 최근에 받은 것부터 표시됩니다. 접수 번호를 누르면 내용을 봅니다.',
  'kasl.forms.submissions.empty': '아직 접수된 내용이 없습니다',
  'kasl.forms.submissions.empty.body': '방문자가 이 폼으로 보내면 여기에 표시됩니다.',
  'kasl.forms.submissions.emptyStatus': '이 상태의 접수가 없습니다',
  'kasl.forms.retention':
    '보유 기간: {retention}. 기간이 지나면 처리 상태와 관계없이 자동으로 파기됩니다. 답변하지 않은 접수도 파기되므로 기간 안에 처리합니다.',
  'kasl.forms.filter.label': '처리 상태',
  'kasl.forms.filter.all': '전체',
  'kasl.forms.filter.showAll': '전체 상태 보기',
  'kasl.forms.notHandled': '아직 처리하지 않음',
  'kasl.forms.submission.title': '접수 상세',
  'kasl.forms.submission.name': '접수 {id}번',
  'kasl.forms.submission.heading': '{form} 접수 {id}번',
  'kasl.forms.submission.notFound.title': '접수를 찾을 수 없습니다',
  'kasl.forms.submission.notFound.body':
    '이미 파기됐거나 없는 접수입니다. 접수 목록에서 다시 찾아 주세요.',
  'kasl.forms.section.values': '제출 내용',
  'kasl.forms.section.record': '접수 기록',
  'kasl.forms.section.status': '처리 상태 변경',
  'kasl.forms.section.purge': '파기',
  'kasl.forms.value.yes': '예',
  'kasl.forms.value.no': '아니요',
  'kasl.forms.value.empty': '입력하지 않음',
  'kasl.forms.list.hidden.ADMIN': '가린 {label} (관리자가 가림)',
  'kasl.forms.list.hidden.PERSONAL_DATA': '가린 {label} (개인정보로 보이는 내용이 있음)',
  'kasl.forms.list.note':
    '목록에는 접수를 구분하는 데 필요한 항목만 표시됩니다. 개인정보로 보이는 내용(전화번호, 이메일 등)이 있거나 관리자가 가린 값은 가리고, 원문은 접수 상세에서 봅니다.',
  'kasl.forms.section.list': '목록에서 가리기',
  'kasl.forms.list.state.shown': '지금 접수 목록에 {columns}이(가) 표시됩니다.',
  'kasl.forms.list.state.hidden': '지금 접수 목록에서 {columns}을(를) 가리고 있습니다.',
  'kasl.forms.list.state.auto':
    '{columns}에 개인정보로 보이는 내용이 있어 접수 목록에서 자동으로 가립니다.',
  'kasl.forms.list.hint':
    '목록에서만 가립니다. 내용은 보유 기간까지 그대로 보관되고 이 화면에서는 그대로 표시됩니다. 주민등록번호처럼 보관하면 안 되는 내용이 들어 있으면 가리지 말고 파기합니다.',
  'kasl.forms.list.hide': '목록에서 {columns} 가리기',
  'kasl.forms.list.show': '목록에 {columns} 다시 표시',
  'kasl.forms.list.hidden.done': '{name}의 {columns}을(를) 목록에서 가렸습니다.',
  'kasl.forms.list.shown.done': '{name}의 {columns}을(를) 목록에 다시 표시하도록 변경했습니다.',
  'kasl.forms.field.locale': '제출한 화면의 언어',
  'kasl.forms.field.consentedAt': '동의한 시각',
  'kasl.forms.field.policyVersion': '개인정보 처리방침 버전 번호',
  'kasl.forms.consentText.show': '동의 문구 보기',
  'kasl.forms.field.consentText': '동의 당시 표시한 동의 문구',
  'kasl.forms.field.status': '처리 상태',
  'kasl.forms.field.status.help':
    '상태를 선택한 뒤 [상태 변경]을 눌러야 변경됩니다. 변경한 사실이 감사 로그에 남습니다.',
  'kasl.forms.consent.none': '동의를 받지 않는 폼',
  'kasl.forms.policyVersion.unknown': '알 수 없음 (동의 당시 시행 중인 처리방침이 없었습니다)',
  'kasl.forms.purge.retention.REASON_REQUIRED':
    '근거가 "기타"인 보류가 걸려 있습니다. 진행 중인 분쟁이나 조사에 필요한 자료일 수 있습니다. 그래도 파기하려면 사유를 입력해야 하고, 감사 로그에 남습니다.',
  'kasl.forms.purge.hint':
    '계약 없이 끝난 상담이나 정보주체의 삭제 요구가 있을 때 사용합니다. 바로 삭제되고 되돌릴 수 없습니다.',
  'kasl.forms.retention.new': '이 제출에 법적 보류 걸기',
  'kasl.forms.purge.cause': '파기 사유',
  'kasl.forms.purge.cause.more':
    '정보주체의 삭제 요구는 「개인정보 보호법」 제36조 ①·②, 목적 달성은 같은 법 제21조 ①에 따라 파기합니다.',
  'kasl.forms.purge.cause.required': '파기 사유를 선택해 주세요.',
  'kasl.forms.purge.cause.DATA_SUBJECT_REQUEST': '정보주체의 삭제 요구',
  'kasl.forms.purge.cause.DATA_SUBJECT_REQUEST.help':
    '제출한 사람이 삭제를 요구했습니다. 지체 없이 파기하고, 그 사람에게 결과를 직접 알려야 합니다.',
  'kasl.forms.purge.cause.PURPOSE_ACHIEVED': '처리 목적 달성',
  'kasl.forms.purge.cause.PURPOSE_ACHIEVED.help':
    '답변이나 상담이 끝나(계약 없이 끝난 상담 등) 더 보관할 이유가 없습니다.',
  'kasl.forms.purge.cause.OTHER': '기타',
  'kasl.forms.purge.cause.OTHER.help': '사유를 아래 입력란에 꼭 입력합니다.',
  'kasl.forms.purge.reason': '사유',
  'kasl.forms.purge.reason.help':
    '보관 기간 전에 파기하는 이유를 입력합니다. 감사 로그와 파기 기록에 남습니다. 제출한 사람의 개인정보는 입력하지 않습니다. 예: 시험 삼아 제출한 내용이라 보관할 이유가 없음',
  'kasl.forms.purge.reason.required': '사유를 입력해 주세요.',
  'kasl.forms.purge.recorded':
    '파기한 사실은 감사 로그에 남고, 파기 기록(정기 점검의 다운로드)에 "관리자가 직접 파기"와 선택한 사유로 들어갑니다.',
  'kasl.forms.purge.action': '파기',
  'kasl.forms.purge.body': '{name}을(를) 파기합니다. 제출 내용이 바로 삭제되며 되돌릴 수 없습니다.',
  'kasl.forms.purge.done': '{name}을(를) 파기했습니다.',
  'kasl.audit.title': '감사 로그',
  'kasl.audit.description':
    '관리자 화면에서 한 작업과 접속의 기록입니다. 최근 것부터 표시됩니다. 위·변조를 방지하기 위해 기록은 수정하거나 삭제할 수 없습니다. 이 화면에서 조회한 것도 기록에 남습니다.',
  'kasl.audit.caption': '감사 로그 기록',
  'kasl.audit.summary':
    '모두 {total}건. 같은 관리자가 같은 목록의 페이지를 5분 안에 여러 번 넘겨 본 기록은 한 행으로 묶어 표시합니다.',
  'kasl.audit.summary.grouped': '이 페이지의 기록 {count}건은 {rows}행으로 묶였습니다.',
  'kasl.audit.empty': '기록이 없습니다',
  'kasl.audit.emptyFiltered': '조건에 맞는 기록이 없습니다',
  'kasl.audit.emptyFiltered.body': '기간을 넓히거나 조건을 줄여 다시 조회해 주세요.',
  'kasl.audit.emptyFiltered.q':
    '이름 검색으로는 회원의 닉네임과 회원이 작성한 글의 제목을 찾을 수 없습니다. 회원에 관한 기록을 찾으려면 이름 검색을 비우고, 자세한 조건의 [정보주체 찾기]에서 회원을 선택해 다시 조회해 주세요.',
  'kasl.audit.none': '없음',
  'kasl.audit.column.at': '일시',
  'kasl.audit.column.action': '작업',
  'kasl.audit.column.actor': '행위자',
  'kasl.audit.column.target': '대상',
  'kasl.audit.column.subjects': '정보주체',
  'kasl.audit.column.reason': '사유',
  'kasl.audit.column.ip': 'IP 주소',
  'kasl.audit.checkResult': '확인 결과: {verdict}',
  'kasl.audit.actor.admin': '관리자',
  'kasl.audit.actor.member': '회원',
  'kasl.audit.actor.system': '자동 처리',
  'kasl.audit.actor.admin.named': '{name} · 관리자',
  'kasl.audit.actor.member.named': '회원 · {name}',
  'kasl.audit.actor.member.numbered': '회원 {id}번',
  'kasl.audit.actor.system.named': '자동 처리({name})',
  'kasl.audit.actor.unknown': '알 수 없음',
  'kasl.audit.target.self': '본인',
  'kasl.audit.target.named': '{typeName} · {name}',
  'kasl.audit.target.numbered': '{typeName} {id}번',
  'kasl.audit.grouped.count': '({count}회)',
  'kasl.audit.grouped.items': '{count}건',
  // 봉인 검증 기록의 결과: 매일 검증·[전체 검증]은 실행마다 한 행이다
  'kasl.audit.sealRun.range': '{typeName} {from} ~ {to}번',
  'kasl.audit.sealRun.result': '검증 결과',
  'kasl.audit.sealRun.allOk': '{count}개 모두 이상 없음',
  'kasl.audit.sealRun.mismatch': '일일 기록 {count}개가 변경됨({seqs}번)',
  'kasl.audit.sealRun.none': '검증한 일일 기록 없음',
  'kasl.audit.subjects.count': '{typeName} {count}명',
  'kasl.audit.subjects.named': '{typeName} {count}명({names})',
  'kasl.audit.subjects.namedMore': '{typeName} {count}명({names} 외)',
  'kasl.audit.subjects.records': '{typeName} {count}건',
  'kasl.audit.subjects.records.named': '{typeName} {count}건({names})',
  'kasl.audit.subjects.records.namedMore': '{typeName} {count}건({names} 외)',
  'kasl.audit.filter.title': '조회 조건',
  'kasl.audit.filter.from': '시작 날짜',
  'kasl.audit.filter.to': '끝 날짜',
  'kasl.audit.filter.period.help': '끝 날짜의 기록까지 포함합니다.',
  'kasl.audit.filter.period.order':
    '끝 날짜는 시작 날짜와 같거나 뒤여야 합니다. 날짜를 확인해 주세요.',
  'kasl.audit.filter.actorType': '행위자 종류',
  'kasl.audit.filter.any': '전체',
  'kasl.audit.filter.ip': 'IP 주소',
  'kasl.audit.filter.ip.help':
    '관리자가 한 일, 관리자 로그인·복구 시도, IP 접근 제어로 차단된 접속, 의심스러운 요청의 기록에서만 찾습니다. 회원과 비회원이 한 일의 기록에는 IP 주소를 남기지 않습니다.',
  'kasl.audit.filter.options.failed':
    '종류 목록을 불러오지 못해 "전체"만 선택할 수 있습니다. 화면을 새로 고치면 다시 불러옵니다.',
  'kasl.audit.filter.targetType': '대상 종류',
  'kasl.audit.filter.actionKind': '작업 종류',
  'kasl.audit.filter.subjectPicker': '정보주체',
  'kasl.audit.filter.subjectPicker.help':
    '이 사람의 정보를 처리한 기록만 봅니다. 찾아서 한 사람을 선택합니다.',
  'kasl.audit.filter.q': '이름 검색',
  'kasl.audit.filter.q.help':
    '기록에 저장된 관리자 아이디와 자동 처리의 이름, 대상의 이름·제목(관리자가 작성한 글의 제목, 파일 이름 등)에서 찾습니다. 회원의 닉네임과 회원이 작성한 글의 제목은 기록에 저장하지 않으므로 여기서 찾을 수 없습니다. 회원의 기록은 자세한 조건의 [정보주체 찾기]에서 찾습니다.',
  'kasl.audit.filter.more': '자세한 조건',
  'kasl.audit.filter.actor': '행위자 이름',
  'kasl.audit.filter.actor.help':
    '관리자 이름, 회원의 닉네임·이메일, 자동 처리의 이름으로 찾습니다.',
  'kasl.audit.filter.actor.help.system': '자동 처리의 이름으로 찾습니다.',
  'kasl.audit.filter.actorAdmin': '관리자',
  'kasl.audit.filter.actorAdmin.unknown': '관리자 {id}번',
  'kasl.audit.filter.actorAdmin.failed':
    '관리자 목록을 받지 못했습니다. 화면을 새로 고치면 다시 받습니다.',
  'kasl.audit.filter.actorMember': '회원',
  'kasl.audit.filter.actorMember.help': '닉네임의 일부나 이메일 전체로 찾아 한 사람을 선택합니다.',
  'kasl.audit.filter.targetPicker': '대상({typeName})',
  'kasl.audit.filter.targetPicker.help': '이름이나 제목으로 찾아 하나를 선택합니다.',
  'kasl.audit.filter.targetFixed': '선택한 대상: {name}',
  'kasl.audit.filter.targetFixed.remove': '대상 조건 제거',
  'kasl.audit.filter.target': '대상 이름·제목',
  'kasl.audit.filter.target.help':
    '대상 종류를 선택하면 해당 종류에서만 찾습니다. 숫자만 입력하면 해당 번호의 대상도 찾습니다.',
  'kasl.audit.filter.subject': '정보주체 이름·이메일',
  'kasl.audit.filter.subject.help': '회원의 닉네임 일부나 이메일 전체로 찾습니다.',
  'kasl.audit.filter.clear': '조건 초기화',
  'kasl.audit.detail.action': '자세히',
  'kasl.audit.detail.title': '기록 자세히 보기',
  'kasl.audit.detail.channel': '경로',
  'kasl.audit.detail.userAgent': '접속 프로그램',
  'kasl.audit.detail.ip.notKept':
    '남기지 않음(회원과 비회원이 한 일, 자동 처리의 기록에는 IP 주소와 접속 프로그램을 남기지 않습니다)',
  'kasl.audit.detail.userAgent.notKept': '남기지 않음',
  'kasl.audit.detail.values': '상세 값',
  'kasl.audit.detail.number': '번호 {id}',
  'kasl.audit.seals.title': '감사 로그 위·변조 검증',
  'kasl.audit.seals.description':
    '하루치 감사 로그를 일일 기록 하나로 묶고, 내용이 변경되었는지 비교할 검증값을 저장합니다. 서버가 매일 파기하지 않은 일일 기록의 검증값을 모두 다시 계산해, 저장한 뒤로 기록이 변경되지 않았는지 확인합니다. 검증 결과 열에는 일일 기록마다 마지막 검증의 결과와 날짜가 표시됩니다.',
  'kasl.audit.seals.retention': '기록은 {years}년 동안 보관한 뒤 일일 기록 단위로 파기합니다.',
  'kasl.audit.seals.caption': '일일 기록 목록',
  'kasl.audit.seals.summary':
    '최근 일일 기록부터 표시됩니다. 검증 결과 열에는 마지막 검증의 결과와 날짜가 글자로 표시됩니다.',
  'kasl.audit.seals.empty': '아직 일일 기록이 없습니다',
  'kasl.audit.seals.empty.body': '첫 일일 기록은 다음 날 0시 10분에 만들어집니다.',
  'kasl.audit.seals.mismatch.title.short': '위·변조 의심',
  'kasl.audit.seals.mismatch.title': '감사 로그의 위·변조가 의심됩니다',
  'kasl.audit.seals.mismatch.body':
    '일일 기록 {seqs}번의 내용이 저장할 때와 다릅니다. 누군가 기록을 수정하거나 삭제했을 수 있습니다. 기록을 더 수정하거나 삭제하지 말고, 바로 운영 담당자와 개인정보 보호책임자에게 알려 원인을 확인합니다.',
  'kasl.audit.seals.mismatch.body.basis.article': '제8조 ③',
  'kasl.audit.seals.mismatch.body.basis.summary':
    '접속기록이 위·변조되거나 도난·분실되지 않도록 안전하게 보관하는 조치를 해야 합니다.',
  'kasl.audit.seals.column.seq': '일일 기록',
  'kasl.audit.seals.column.range': '기록 범위',
  'kasl.audit.seals.column.sealedAt': '일일 기록 저장 일시',
  'kasl.audit.seals.column.purgedAt': '파기 시각',
  'kasl.audit.seals.column.verify': '검증',
  'kasl.audit.seals.column.result': '검증 결과',
  'kasl.audit.seals.result.notYet': '아직 검증하지 않음',
  'kasl.audit.seals.verifyAll': '전체 검증',
  'kasl.audit.seals.verifyAll.help':
    '파기하지 않은 모든 일일 기록의 검증값을 오래된 것부터 차례로 다시 계산해 기록이 변경되지 않았는지 확인합니다. 서버가 진행하므로 이 화면에서 나가도 계속되고, 검증한 사실은 실행 한 번에 한 행으로 감사 로그에 남습니다. 서버는 매일 0시 10분에 일일 기록을 저장한 뒤에도 같은 검증을 합니다.',
  'kasl.audit.seals.verifyAll.progress': '일일 기록 {total}개 가운데 {done}개를 검증했습니다.',
  'kasl.audit.seals.verifyAll.started':
    '전체 검증을 시작했습니다. 일일 기록 {total}개를 차례로 검증합니다.',
  'kasl.audit.seals.verifyAll.running': '전체 검증이 진행 중입니다. 끝나면 결과가 표에 표시됩니다.',
  'kasl.audit.seals.verifyAll.busy':
    '진행 중인 검증이 끝나면 다시 시작할 수 있습니다. 같은 일일 기록을 겹쳐 검증하지 않기 위해서입니다.',
  'kasl.audit.seals.verifyAll.done':
    '전체 검증을 마쳤습니다. 결과는 검증 결과 열에서 확인해 주세요.',
  'kasl.audit.seals.verifyAll.progressLabel': '전체 검증 진행',
  'kasl.audit.seals.checkedAt': '{at} 검증',
  'kasl.audit.sealBox.lastCheck': '마지막 검증: {at}',
  'kasl.audit.sealBox.neverChecked': '아직 검증한 기록이 없습니다.',
  'kasl.audit.seals.mismatch.checkedAt': '일일 기록 {seq}번: {at}에 검증',
  'kasl.audit.sealBox.title': '감사 로그 위·변조 검증',
  'kasl.audit.sealBox.body':
    '감사 로그가 나중에 수정되거나 삭제되지 않았는지 확인할 수 있도록, 하루치 기록을 매일 0시 10분에 검증값과 함께 저장합니다.',
  'kasl.audit.sealBox.last': '마지막 일일 기록: {at} · 일일 기록 {count}개',
  'kasl.audit.sealBox.none':
    '아직 일일 기록이 없습니다. 첫 일일 기록은 다음 날 0시 10분에 만들어집니다.',
  'kasl.audit.sealBox.open': '위·변조 검증 결과 보기',
  'kasl.audit.seals.name': '일일 기록 {seq}번',
  'kasl.audit.seals.range': '#{from} ~ #{to} ({count}건)',
  'kasl.audit.seals.verify': '검증',
  'kasl.audit.seals.verifyOf': '일일 기록 {seq}번 검증',
  'kasl.audit.seals.verified': '일일 기록 {seq}번을 검증했습니다. 결과: {result}',
  'kasl.audit.seals.result.ok': '이상 없음',
  'kasl.audit.seals.result.mismatch': '기록이 변경됨',
  'kasl.audit.seals.result.purged': '파기됨',
  'kasl.audit.seals.result.notFound': '일일 기록 없음',
  'kasl.review.title': '정기 점검',
  'kasl.review.description': '개인정보 보호를 위해 정기적으로 하는 점검입니다.',
  'kasl.review.retention.title': '점검 기록 보관 기간',
  'kasl.review.retention.change':
    '이 기간은 시스템 설정에서 정합니다. 변경하려면 사이트 개발자에게 요청해 주세요.',
  'kasl.review.retention.change.more':
    '관리자 계정을 다른 사람이 사용하게 되더라도 보관 기간을 줄여 기록을 삭제할 수 없게 하려는 것입니다. 설정 이름: kasl.legal.review-records-retention-years(햇수), kasl.legal.review-records-retention-reason(이유).',
  'kasl.review.retention.records.label': '점검 기록',
  'kasl.review.retention.records': '{years}년',
  'kasl.review.retention.records.floored':
    '선택한 값 {years}년, 정기 권한 점검은 법에 따라 {floor}년',
  'kasl.review.retention.reason': '선택한 이유: {reason}',
  'kasl.review.retention.floor': '권한 내역은 최소 {floor}년 보관해야 합니다.',
  'kasl.review.retention.floor.basis.article': '제5조 ③',
  'kasl.review.retention.floor.basis.summary':
    '권한 부여, 변경 또는 말소에 대한 내역을 기록하고, 그 기록을 최소 3년간 보관하여야 합니다.',
  'kasl.review.retention.shortest':
    '다음 점검 기한이 되는 날 직전 기록이 삭제됩니다. 기한 안에 점검하지 않으면 지난 답변과 미흡 항목·조치 기한을 이어 볼 수 없습니다. 해야 할 점검의 알림은 계속 표시됩니다.',
  'kasl.review.retention.auditFollow.label':
    '감사 기록의 확인 결과·소명, 장기 미사용 계정 유지 사유',
  'kasl.review.retention.auditFollow':
    '{years}년. 내용이 감사 로그에도 남아 감사 로그와 같이 삭제합니다.',
  'kasl.review.retention.auditLog.label': '감사 로그',
  'kasl.review.retention.auditLog': '{years}년',
  'kasl.review.retention.auditLog.note':
    '감사 로그와 감사 기록의 확인 결과는 {years}년이 지나면 삭제됩니다. 점검 기록의 기간을 {years}년보다 길게 선택해도 감사 로그는 {years}년에 삭제됩니다.',
  'kasl.review.retention.lastChange': '마지막 변경: {time}. 이전 값 {before}, 새 값 {after}',
  'kasl.review.retention.lastChange.empty': '없음',
  'kasl.review.retention.lastChange.none': '처음 정한 뒤로 변경된 적이 없습니다.',
  'kasl.review.retention.basis.subject': '점검 기록 보관 기간의 근거',
  'kasl.review.retention.basis':
    '법령에 정해진 기간이 없어 사이트를 만들 때 직접 정한 기간입니다. 점검 기록은 안전조치를 했다는 증빙입니다.',
  'kasl.review.retention.basis.article': '제39조 ① 후문, 제39조의2 ① 후문, 제64조의2 ① 제9호 단서',
  'kasl.review.retention.basis.summary':
    '손해배상에서 개인정보처리자는 고의 또는 과실이 없음을 입증하지 않으면 책임을 면할 수 없습니다. 유출 시 과징금은 안전조치(제29조)를 다한 경우에는 부과하지 않습니다.',
  'kasl.review.retention.basis.more':
    '이 기록에는 대부분 점검한 관리자의 이름이 들어 있어 필요한 기간이 지나면 삭제합니다. 한편 너무 짧으면 나중에 이행을 입증할 수 없습니다. 기간을 정할 때 참고한 기한: 3년(정기 권한 점검의 권한 내역 하한, 개인정보의 안전성 확보조치 기준 제5조 ③. 손해배상 청구권은 손해와 가해자를 안 날부터 3년, 민법 제766조 ①), 5년(과태료 제척기간, 질서위반행위규제법 제19조 ①), 10년(불법행위를 한 날부터, 민법 제766조 ②).',
  'kasl.review.retention.note': '점검 기록은 {years}년 보관한 뒤 자동으로 삭제합니다.',
  'kasl.review.retention.note.floored':
    '점검 기록은 {years}년(정기 권한 점검은 법에 따라 {floor}년) 보관한 뒤 자동으로 삭제합니다.',
  'kasl.review.retention.note.link': '보관 기간 보기',
  'kasl.review.home.access':
    '이상 징후(근무 시간 외 로그인, 반복 실패, 새 IP 등)를 확인하고 의견을 남깁니다. 달마다 한 번 합니다.',
  'kasl.review.home.accounts':
    '모든 계정의 역할을 확인하고 계정마다 유지, 권한 변경, 정지를 정합니다. 점검 날짜도 여기서 변경합니다.',
  'kasl.review.home.dormant':
    '오래 사용하지 않은 계정과 설정을 마치지 않은 계정을 정지하거나 유지 사유를 입력합니다.',
  'kasl.review.home.plan': '내부 관리계획대로 하고 있는지 한 해에 한 번 점검해 기록합니다.',
  'kasl.review.home.training':
    '개인정보를 다루는 관리자를 언제, 어떻게 교육할지 정하고, 교육한 날짜와 교육받은 관리자를 기록합니다.',
  'kasl.review.home.records': '점검 결과 기록을 표 파일(zip)로 다운로드합니다.',
  'kasl.review.home.last': '마지막 점검: {date}',
  'kasl.review.home.last.never': '마지막 점검: 아직 없음',
  'kasl.review.home.todo': '할 일 {count}건',
  'kasl.review.home.todo.due': '할 일 {count}건 · 기한 {date}',
  'kasl.review.home.todo.none': '지금 할 일 없음',
  'kasl.review.home.plan.omitted': '내부 관리계획을 생략해 이행 점검은 하지 않습니다.',
  'kasl.review.home.plan.noPlan': '시행 중인 내부 관리계획이 없습니다',
  'kasl.review.alerts.title': '할 일',
  'kasl.review.alerts.failed': '할 일을 불러오지 못했습니다',
  'kasl.review.alerts.labelCount': '{label} ({count}건)',
  'kasl.review.alerts.dueOn': '기한: {date}',
  'kasl.review.alerts.go': '지금 처리',
  'kasl.review.alerts.goOf': '{label} 지금 처리',
  'kasl.review.alerts.later': '나중에',
  'kasl.review.alerts.laterOf': '{label} 나중에',
  'kasl.review.alerts.postponed': '{label} 알림을 이번 로그인 동안 숨겼습니다.',
  'kasl.review.alerts.hidden':
    '나중에 하기로 한 알림이 {count}개 있습니다. 다음에 로그인하면 다시 표시됩니다.',
  'kasl.review.alerts.showAgain': '지금 다시 보기',
  'kasl.review.alerts.restored': '숨긴 알림을 다시 표시합니다.',
  'kasl.review.alerts.dueSoon': '기한 임박',
  'kasl.review.alerts.progress':
    '이번 로그인에서 본 할 일 {total}종류 가운데 {done}종류가 끝났습니다.',
  'kasl.review.alerts.progressLabel': '할 일 처리 정도',
  'kasl.review.alerts.allDone': '이번 로그인에서 본 할 일이 모두 끝났습니다.',
  'kasl.review.alerts.showAll': '모두 보기({count}건)',
  'kasl.review.alerts.showLess': '앞의 {count}건만 보기',
  'kasl.dashboard.summary.title': '요약',
  'kasl.imageRequests.title': '설명을 기다리는 이미지',
  'kasl.imageRequests.description':
    '이미지를 볼 수 없는 방문자는 이미지 설명으로 내용을 압니다. 다른 관리자가 이미지 설명 입력을 요청한 글입니다. 이미지를 볼 수 있는 관리자가 글을 열어 설명을 입력하고 저장하면 목록에서 사라집니다.',
  'kasl.imageRequests.summary': '모두 {total}건.',
  'kasl.imageRequests.empty': '설명을 기다리는 이미지가 없습니다.',
  'kasl.imageRequests.untitled': '{typeName} {id}번',
  'kasl.imageRequests.column.type': '종류',
  'kasl.imageRequests.column.title': '제목',
  'kasl.imageRequests.column.images': '기다리는 이미지',
  'kasl.imageRequests.images': '{count}개',
  'kasl.dashboard.summary.todo': '처리할 일',
  'kasl.dashboard.summary.todo.help': '아래 할 일 목록의 건수',
  'kasl.dashboard.summary.todo.none': '처리할 일이 없습니다',
  'kasl.dashboard.summary.todo.split': '할 일 {alerts}건 + 사이트 공개 준비 {steps}건',
  'kasl.dashboard.summary.dueSoon': '기한 임박',
  'kasl.dashboard.summary.dueSoon.help': '기한이 7일 안이거나 지난 것',
  'kasl.dashboard.summary.week': '이번 주',
  'kasl.dashboard.summary.week.help':
    '{since}부터 들어온 것입니다. 숫자를 누르면 그 화면의 전체 목록이 열립니다.',
  'kasl.dashboard.summary.week.none': '볼 수 있는 새 접수가 없습니다',
  'kasl.dashboard.summary.count': '{count}건',
  'kasl.dashboard.summary.failed': '불러오지 못했습니다',
  'kasl.dashboard.summary.toTodo': '할 일 목록으로',
  'kasl.dashboard.recent.title': '최근 활동',
  'kasl.dashboard.recent.help':
    '감사 로그의 최근 기록입니다. 누가 무엇을 변경했는지 자세히 보려면 감사 로그를 엽니다.',
  'kasl.dashboard.recent.empty': '아직 기록이 없습니다.',
  'kasl.dashboard.recent.all': '감사 로그 전체 보기',
  'kasl.dashboard.recent.system': '시스템',
  'kasl.dashboard.recent.item': '{actor} · {action}',
  'kasl.dashboard.recent.target': '대상: {target}',
  'kasl.dashboard.account.title': '계정 안전',
  'kasl.dashboard.account.passkeys': '등록한 패스키: {count}개',
  'kasl.dashboard.account.email': '복구용 이메일: {state}',
  'kasl.dashboard.account.email.verified': '확인됨',
  'kasl.dashboard.account.email.unverified': '확인하지 않음',
  'kasl.dashboard.account.email.none': '없음',
  'kasl.dashboard.account.email.pending': '{email} (확인 전)',
  'kasl.dashboard.account.ok': '패스키를 2개 이상 등록했고 복구용 이메일을 확인했습니다.',
  'kasl.dashboard.account.manage': '내 계정에서 관리',
  'kasl.review.operatorTasks.status.ok': '모든 작업이 기한 안에 있습니다.',
  'kasl.review.operatorTasks.status.problem': '{count}건을 운영 담당자에게 확인해야 합니다.',
  'kasl.review.operatorTasks.details': '작업별 마지막 실시일과 다음 기한',
  'kasl.review.blocked.title': '예약 공개 실패',
  'kasl.review.blocked.body':
    '예약 시각이 됐지만 설명이 없는 이미지가 있어 공개하지 못한 글입니다. 이미지 설명을 채운 뒤 해당 글의 편집 화면에서 다시 공개해 주세요.',
  'kasl.review.blocked.item':
    '{typeName} {id}번: {at}에 공개 실패, 설명이 필요한 이미지 {images}개',
  'kasl.review.blocked.itemTitled':
    '{typeName} "{title}" ({id}번): {at}에 공개 실패, 설명이 필요한 이미지 {images}개',
  'kasl.review.slots.title': '이미지 슬롯 변경',
  'kasl.review.slots.body':
    '정의가 변경된 이미지 슬롯입니다. 운영 담당자가 서버에서 이미지 사본을 다시 만들어야 새 크기로 표시됩니다.',
  'kasl.review.slots.item': '{slot}: {at}에 변경됨',
  'kasl.review.anomaly.offHoursLogin': '근무 시간 외 로그인',
  'kasl.review.anomaly.repeatedFailure': '반복 실패',
  'kasl.review.anomaly.bulkView': '대량 조회',
  'kasl.review.anomaly.newIp': '새 IP',
  'kasl.review.anomaly.foreignIp': '해외 IP',
  'kasl.review.anomaly.personalDataExport': '개인정보 다운로드',
  'kasl.review.anomaly.passkeyAnomaly': '패스키 이상',
  'kasl.review.column.admin': '관리자',
  'kasl.review.column.account': '계정',
  'kasl.review.column.date': '날짜',
  'kasl.review.column.failures': '실패 수',
  'kasl.review.column.logins': '로그인 수',
  'kasl.review.column.accounts': '계정 수',
  'kasl.review.column.subjects': '정보주체 수',
  'kasl.review.column.requests': '요청 수',
  'kasl.review.column.firstSeenAt': '처음 표시된 시각',
  'kasl.review.column.lastSeenAt': '마지막 기록',
  'kasl.review.column.menu': '메뉴',
  'kasl.review.column.domestic': '국내 여부',
  'kasl.review.column.area': '차단된 영역',
  'kasl.review.column.reviewedAt': '점검 일시',
  'kasl.review.column.reviewer': '점검자',
  'kasl.review.column.period': '점검 기간',
  'kasl.review.column.serverChecked': '서버 접속기록 확인',
  'kasl.review.column.decision': '결정',
  'kasl.review.domestic.yes': '국내',
  'kasl.review.domestic.no': '해외',
  'kasl.review.domestic.unknown': '국내인지 확인할 수 없음',
  'kasl.review.access.emptyLists': '해당하는 기록이 없는 목록',
  'kasl.review.access.tabs': '접속기록 점검 내용',
  'kasl.review.access.tab.summary': '요약과 점검 저장',
  'kasl.review.access.tab.logins': '로그인 이상 징후',
  'kasl.review.access.tab.personalData': '개인정보 처리 이상 징후',
  'kasl.review.access.tab.ips': 'IP별 로그인과 접속 차단',
  'kasl.review.access.tab.records': '지난 점검',
  'kasl.review.access.tab.count': '{tab}, {count}',
  'kasl.review.access.title': '접속기록 점검',
  'kasl.review.access.description':
    '점검 기간의 이상 징후를 확인한 뒤 [요약과 점검 저장] 탭에서 의견을 입력해 저장합니다. 이 화면을 조회한 것도 감사 로그에 남습니다.',
  'kasl.review.access.description.basis.article': '제8조 ②',
  'kasl.review.access.description.basis.summary':
    '개인정보취급자의 접속기록과 개인정보 다운로드 상황을 확인·점검하는 주기·방법·사후조치절차 등을 내부 관리계획으로 정하고 이행해야 합니다.',
  'kasl.review.access.period': '점검 기간: {from}부터 {to}까지',
  'kasl.review.access.previous': '지난 점검: {at}',
  'kasl.review.access.previous.none': '지난 점검: 아직 점검한 적이 없습니다.',
  'kasl.review.access.upToDate.title': '지금 점검할 접속기록이 없습니다',
  'kasl.review.access.upToDate.next':
    '지난달까지의 접속기록을 모두 점검했습니다. 이번 달의 접속기록은 {date}부터 점검합니다.',
  'kasl.review.access.upToDate.period':
    '이번 달이 끝나기 전에 점검하려면 기간을 선택하고 [적용]을 누릅니다. 선택한 기간의 이상 징후와 점검을 저장하는 입력란이 표시됩니다.',
  'kasl.review.access.count.people': '{count}명',
  'kasl.review.access.count.accounts': '{count}개',
  'kasl.review.access.unreviewed': '접속기록을 아직 점검하지 않은 달: {months}',
  'kasl.review.access.unreviewed.show': '점검하지 않은 첫 달부터 보기',
  'kasl.review.access.period.title': '점검 기간 변경',
  'kasl.review.access.period.help':
    '끝난 달의 접속기록을 다음 달에 점검합니다. 처음에는 아직 점검하지 않은 달부터 지난달 말일까지 입력되어 있습니다. 날짜를 변경하고 [적용]을 누르면 해당 기간을 점검합니다.',
  'kasl.review.access.period.reset': '기본 기간으로',
  'kasl.review.access.anomalies': '이상 징후 종류별 건수',
  'kasl.review.access.thresholds':
    '그 밖의 기준: 같은 IP의 하루 인증 실패 {failures}번 이상, 한 관리자의 하루 열람 {subjects}건 이상.',
  'kasl.review.access.column.kind': '종류',
  'kasl.review.access.column.count': '건수',
  'kasl.review.access.foreignUnchecked':
    '국내 IP 목록이 없어 해외 IP를 판정하지 못했습니다. 운영 담당자에게 확인해 주세요.',
  'kasl.review.access.limited': '최근 {limit}건까지만 표시됩니다. 건수는 전체를 집계한 값입니다.',
  'kasl.review.access.blocked.help':
    '같은 IP가 차단된 기록은 한 시간에 한 건만 남깁니다. 실제로 차단된 횟수는 이보다 많을 수 있습니다.',
  'kasl.review.access.bulkView.subjects': '열람 건수(같은 사람을 다시 본 것 포함)',
  'kasl.review.access.loginsByIp': 'IP별 로그인 현황',
  'kasl.review.access.blocked': 'IP 접근 제어의 차단 기록 ({count}건)',
  'kasl.review.access.actions':
    '이 기간의 조치: IP 차단 {ipBlocks}건, 권한 변경 {roleChanges}건, 계정 정지 {suspensions}건',
  'kasl.review.access.block.column': '차단',
  'kasl.review.access.block.action': '이 IP 차단',
  'kasl.review.access.block.of': '이 IP 차단: {ip}',
  'kasl.review.access.block.title': 'IP 차단',
  'kasl.review.access.block.body':
    '{ip}을(를) 차단 목록에 추가합니다. 패스키로 다시 인증해야 할 수 있습니다.',
  'kasl.review.access.block.done': '{ip}을(를) 차단했습니다.',
  'kasl.review.access.save.title': '점검 저장',
  'kasl.review.access.opinion': '의견',
  'kasl.review.access.opinion.help':
    '확인한 내용과 조치를 입력합니다. 이상이 없으면 없다고 입력합니다.',
  'kasl.review.access.opinion.help.more':
    '운영 담당자의 서버 접속기록을 확인한 내용도 여기에 입력합니다.',
  'kasl.review.access.opinion.required':
    '의견을 입력해 주세요. 이상이 없으면 "이상 없음"이라고 입력합니다.',
  'kasl.review.access.serverChecked': '서버 접속기록을 운영 보고로 확인했습니다',
  'kasl.review.access.serverChecked.help':
    '운영 담당자의 서버 접속기록(SSH 등)은 이 화면에 표시되지 않습니다. 운영 보고로 확인했을 때 표시합니다.',
  'kasl.review.access.save.action': '점검 저장',
  'kasl.review.access.saved': '접속기록 점검을 저장했습니다.',
  'kasl.review.access.records': '최근 접속기록 점검',
  'kasl.review.records.none': '보관 중인 기록이 없습니다.',
  'kasl.review.records.failed': '{name}을(를) 불러오지 못했습니다',
  'kasl.review.records.recent':
    '최근 {count}건까지 표시됩니다. 전체는 점검 기록 내보내기로 받습니다.',
  'kasl.review.accounts.title': '정기 권한 점검',
  'kasl.review.accounts.description':
    '정지되지 않은 모든 계정에 유지, 권한 변경, 정지 가운데 하나와 사유를 입력해 저장합니다. 권한 변경과 정지는 저장과 함께 적용됩니다.',
  'kasl.review.accounts.description.basis.article': '제5조 ①·②',
  'kasl.review.accounts.description.basis.summary':
    '접근 권한은 업무 수행에 필요한 최소한의 범위로 차등 부여하고, 개인정보취급자나 그 업무가 변경되면 지체 없이 변경하거나 말소해야 합니다.',
  'kasl.review.accounts.due.datePassed':
    '정기 권한 점검일({date})이 되었습니다. 모든 계정의 권한을 점검해 주세요.',
  'kasl.review.accounts.due.maxInterval':
    '마지막 점검 뒤로 정한 간격이 지났습니다({date}까지였습니다). 모든 계정의 권한을 점검해 주세요.',
  'kasl.review.accounts.notDue': '지금은 점검할 때가 아닙니다. 필요하면 언제든 점검할 수 있습니다.',
  'kasl.review.accounts.last': '마지막 점검: {at}',
  'kasl.review.accounts.last.none': '마지막 점검: 아직 점검한 적이 없습니다.',
  'kasl.review.accounts.form.title': '계정별 결정',
  'kasl.review.accounts.form.help': '결정할 계정은 {count}개입니다.',
  'kasl.review.accounts.form.suspended': '이미 정지된 계정 {count}개는 대상이 아닙니다.',
  'kasl.review.accounts.roles.title': '역할별 권한',
  'kasl.review.accounts.roles.help':
    '점검 대상 계정이 가진 역할의 메뉴별 권한입니다. 역할을 펼쳐 확인합니다.',
  'kasl.review.accounts.roles.summary': '{role} (계정 {count}개)',
  'kasl.review.accounts.roles.caption': '{role} 역할의 메뉴와 동작별 권한',
  'kasl.review.accounts.rolesLink': '역할과 권한 화면에서 수정',
  'kasl.review.accounts.group': '{name} 계정의 결정',
  'kasl.review.accounts.pending': '설정 전',
  'kasl.review.accounts.facts':
    '마지막 로그인: {lastLogin} · 만든 날: {created} · 사용 기한: {expires} · 패스키 {passkeys}개',
  'kasl.review.accounts.self':
    '스스로 권한을 변경하는 것을 방지하기 위해 자기 계정의 역할을 변경하거나 자기 계정을 정지할 수는 없습니다.',
  'kasl.review.accounts.decision.keep': '유지',
  'kasl.review.accounts.decision.changeRole': '권한 변경',
  'kasl.review.accounts.decision.suspend': '정지',
  'kasl.review.accounts.decision.changedTo': '권한 변경 → {role}',
  'kasl.review.accounts.decision.required': '유지, 권한 변경, 정지 가운데 하나를 선택해 주세요.',
  'kasl.review.accounts.role': '변경할 역할',
  'kasl.review.accounts.role.choose': '선택',
  'kasl.review.accounts.role.required': '변경할 역할을 선택해 주세요.',
  'kasl.review.accounts.opinion': '점검 의견',
  'kasl.review.accounts.reason.help':
    '그렇게 정한 이유를 입력합니다. 점검 기록에 남습니다. 예: 문의 답변을 계속 담당함, 퇴사함',
  'kasl.review.accounts.opinion.help': '전체에 대한 의견이 있으면 입력합니다. 비워도 됩니다.',
  'kasl.review.accounts.save': '점검 저장',
  'kasl.review.accounts.saved':
    '정기 권한 점검을 저장했습니다. 유지 {kept}개, 권한 변경 {changed}개, 정지 {suspended}개.',
  'kasl.review.accounts.rejected':
    '저장하지 않았습니다. {detail} 결정을 수정한 뒤 다시 저장해 주세요.',
  'kasl.review.accounts.done.title': '저장한 점검 결과',
  'kasl.review.accounts.done.caption': '{at}에 저장한 계정별 결정',
  'kasl.review.schedule.title': '점검 날짜',
  'kasl.review.schedule.current': '해마다 {dates}에 점검 알림이 표시됩니다.',
  'kasl.review.schedule.default': '기본 날짜를 사용하고 있습니다.',
  'kasl.review.schedule.customized': '직접 정한 날짜입니다. 기본 날짜는 {dates}입니다.',
  'kasl.review.schedule.edit': '점검 날짜 변경',
  'kasl.review.schedule.dates': '점검 날짜',
  'kasl.review.schedule.dates.help':
    '날짜를 모두 삭제하면 기본 날짜로 돌아갑니다. 해마다 반복하는 날짜라 2월은 28일까지 선택할 수 있습니다.',
  'kasl.review.schedule.save': '날짜 저장',
  'kasl.review.schedule.saved': '점검 날짜를 저장했습니다.',
  'kasl.review.schedule.cancelled': '점검 날짜 변경을 취소했습니다.',
  'kasl.review.dormant.title': '장기 미사용 계정',
  'kasl.review.dormant.description':
    '{days}일 넘게 로그인하지 않은 계정과, 초대 링크가 만료됐는데 설정을 마치지 않은 계정입니다. 계정마다 정지하거나 유지하는 사유를 입력해 주세요. 고시는 기간을 정하지 않으며, 기본 90일은 이 사이트의 권장값입니다.',
  'kasl.review.dormant.description.basis.article': '제5조 ②',
  'kasl.review.dormant.description.basis.summary':
    '개인정보취급자나 그 업무가 변경되면 지체 없이 개인정보처리시스템의 접근 권한을 변경하거나 말소해야 합니다.',
  'kasl.review.dormant.autoSuspend':
    '자동 정지가 활성화되어 있습니다. 유지 사유를 입력하지 않은 장기 미사용 계정은 밤사이 자동으로 정지됩니다.',
  'kasl.review.dormant.caption': '안내 대상 계정',
  'kasl.review.dormant.summary': '모두 {total}명. 관리 메뉴에서 유지나 정지를 선택합니다.',
  'kasl.review.dormant.empty': '안내할 계정이 없습니다',
  'kasl.review.dormant.empty.body':
    '오래 사용하지 않은 계정이나 설정을 마치지 않은 계정이 생기면 여기에 표시됩니다.',
  'kasl.review.dormant.column.kind': '구분',
  'kasl.review.dormant.column.since': '기준 시각',
  'kasl.review.dormant.kind.dormant': '장기 미사용',
  'kasl.review.dormant.kind.setupExpired': '설정 미완료',
  'kasl.review.dormant.keep': '유지',
  'kasl.review.dormant.keep.body':
    '{name} 계정을 유지합니다. 사유를 남기면 다시 {days}일이 지날 때까지 안내하지 않습니다.',
  'kasl.review.dormant.keep.done': '{name} 계정을 유지합니다. {next}까지 다시 안내하지 않습니다.',
  'kasl.review.plan.title': '내부 관리계획 이행 점검',
  'kasl.review.plan.description':
    '내부 관리계획대로 하고 있는지 한 해에 한 번 이상 확인해 기록합니다. 개인정보 보호책임자가 하거나 보호책임자의 책임 아래 합니다. 저장한 기록은 수정하거나 삭제할 수 없습니다.',
  'kasl.review.plan.description.basis.article': '제4조 ④',
  'kasl.review.plan.description.basis.summary':
    '개인정보 보호책임자는 접근 권한 관리, 접속기록 보관·점검, 암호화 조치 등 내부 관리계획의 이행 실태를 연 1회 이상 점검·관리해야 합니다.',
  'kasl.review.plan.reviewedOn': '점검일',
  'kasl.review.plan.reviewedOn.help':
    '실제로 점검한 날짜입니다. 오늘보다 뒤의 날짜는 선택할 수 없습니다.',
  'kasl.review.plan.reviewedOn.future':
    '점검일은 오늘이거나 그 앞이어야 합니다. 날짜를 확인해 주세요.',
  'kasl.review.plan.item.organization.basis.article': '제4조 ① 제1호',
  'kasl.review.plan.item.organization.basis.summary':
    '내부 관리계획에 "개인정보 보호 조직의 구성 및 운영에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.officer.basis.article': '제4조 ① 제2호',
  'kasl.review.plan.item.officer.basis.summary':
    '내부 관리계획에 "개인정보 보호책임자의 자격요건 및 지정에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.roles.basis.article': '제4조 ① 제3호',
  'kasl.review.plan.item.roles.basis.summary':
    '내부 관리계획에 "개인정보 보호책임자와 개인정보취급자의 역할 및 책임에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.supervision-training.basis.article': '제4조 ① 제4호, ②',
  'kasl.review.plan.item.supervision-training.basis.summary':
    '내부 관리계획에 "개인정보취급자에 대한 관리·감독 및 교육에 관한 사항"을 추가하고, 교육 목적·대상, 내용, 일정·방법을 정해 정기적으로 교육해야 합니다.',
  'kasl.review.plan.item.access-rights.basis.article': '제4조 ① 제5호, 제5조',
  'kasl.review.plan.item.access-rights.basis.summary':
    '내부 관리계획에 접근 권한의 관리를 추가해야 합니다. 권한은 업무에 필요한 만큼만 부여하고, 업무가 변경되면 지체 없이 변경하거나 없애며, 부여하고 변경한 내역을 3년 이상 보관합니다.',
  'kasl.review.plan.item.access-control.basis.article': '제4조 ① 제6호, 제6조',
  'kasl.review.plan.item.access-control.basis.summary':
    '내부 관리계획에 접근통제를 추가해야 합니다. 허가받지 않은 접근을 차단하고, 개인정보가 유출되는 시도를 탐지·대응하는 조치를 합니다.',
  'kasl.review.plan.item.encryption.basis.article': '제4조 ① 제7호, 제7조',
  'kasl.review.plan.item.encryption.basis.summary':
    '내부 관리계획에 개인정보의 암호화 조치를 추가해야 합니다. 비밀번호, 고유식별정보 등은 안전한 방법으로 암호화해 저장·전송합니다.',
  'kasl.review.plan.item.access-logs.basis.article': '제4조 ① 제8호, 제8조',
  'kasl.review.plan.item.access-logs.basis.summary':
    '내부 관리계획에 접속기록 보관 및 점검을 추가해야 합니다. 접속기록을 보관하고, 계획에 정한 주기로 점검하며, 이상이 있으면 확인하고 조치합니다.',
  'kasl.review.plan.item.malware.basis.article': '제4조 ① 제9호, 제9조',
  'kasl.review.plan.item.malware.basis.summary':
    '내부 관리계획에 악성프로그램 등 방지를 추가해야 합니다. 백신을 설치하고 하루 1회 이상 갱신하며, 보안 업데이트 공지가 있으면 바로 적용합니다.',
  'kasl.review.plan.item.vulnerability.basis.article': '제4조 ① 제10호',
  'kasl.review.plan.item.vulnerability.basis.summary':
    '내부 관리계획에 "개인정보의 유출, 도난 방지 등을 위한 취약점 점검에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.physical.basis.article': '제4조 ① 제11호, 제10조',
  'kasl.review.plan.item.physical.basis.summary':
    '내부 관리계획에 물리적 안전조치를 추가해야 합니다. 개인정보가 들어 있는 서류와 보조저장매체는 잠금장치가 있는 곳에 보관하고, 반출·입을 통제합니다.',
  'kasl.review.plan.item.output-copy.basis.article': '제4조 ① 제12호, 제12조',
  'kasl.review.plan.item.output-copy.basis.summary':
    '내부 관리계획에 출력·복사 시 안전조치를 추가해야 합니다. 개인정보를 출력할 때 용도를 정하고, 용도에 맞게 항목을 최소화합니다.',
  'kasl.review.plan.item.destruction.basis.article': '제4조 ① 제13호, 제13조',
  'kasl.review.plan.item.destruction.basis.summary':
    '내부 관리계획에 개인정보의 파기를 추가해야 합니다. 파기할 때는 복구·재생할 수 없게 합니다.',
  'kasl.review.plan.item.breach-response.basis.article': '제4조 ① 제14호',
  'kasl.review.plan.item.breach-response.basis.summary':
    '내부 관리계획에 "개인정보 유출사고 대응 계획 수립·시행에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.risk.basis.article': '제4조 ① 제15호',
  'kasl.review.plan.item.risk.basis.summary':
    '내부 관리계획에 "위험 분석 및 관리에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.trustees.basis.article': '제4조 ① 제16호',
  'kasl.review.plan.item.trustees.basis.summary':
    '내부 관리계획에 "개인정보 처리업무를 위탁하는 경우 수탁자에 대한 관리 및 감독에 관한 사항"을 추가해야 합니다.',
  'kasl.review.plan.item.plan-upkeep.basis.article': '제4조 ① 제17호, ③',
  'kasl.review.plan.item.plan-upkeep.basis.summary':
    '내부 관리계획에 "개인정보 내부 관리계획의 수립, 변경 및 승인에 관한 사항"을 추가해야 합니다. 중요한 변경이 있으면 즉시 반영하여 수정해 시행하고 수정 이력을 관리합니다.',
  'kasl.review.plan.item.others.basis.article': '제4조 ① 제18호',
  'kasl.review.plan.item.others.basis.summary':
    '내부 관리계획에 "그 밖에 개인정보 보호를 위하여 필요한 사항"을 추가할 수 있습니다.',
  'kasl.review.plan.checklist.lead':
    '법이 내부 관리계획에 포함하도록 정한 18가지를 다섯 묶음으로 나누어 묻습니다. 묶음마다 지금 값과 확인할 것을 보고 답합니다. 기록에는 18가지가 하나씩 남습니다.',
  'kasl.review.plan.checklist.lead.basis.article': '제4조 ①·④',
  'kasl.review.plan.checklist.lead.basis.summary':
    '내부 관리계획에는 제4조 제1항 제1호부터 제18호까지의 사항을 추가해야 하고, 개인정보 보호책임자는 그 이행 실태를 연 1회 이상 점검·관리해야 합니다. 묶어서 묻고 답하는 이 화면의 모양은 법이 정한 양식이 아니라 이 사이트의 기록 방식입니다.',
  'kasl.review.plan.checklist.viewPlan': '시행 중인 내부 관리계획 보기',
  'kasl.review.plan.noPlan.title': '시행 중인 내부 관리계획이 없습니다',
  'kasl.review.plan.noPlan.body':
    '점검할 계획이 없어 이행 점검을 기록할 수 없습니다. 내부 관리계획을 만들어 시행해 주세요. 정보주체가 1만 명 미만인 소상공인·개인·단체는 생략할 수 있고, 생략하면 그 화면에서 기록합니다.',
  'kasl.review.plan.revisionChanged':
    '지난 점검 뒤 내부 관리계획에 추가할 항목이 법 개정으로 변경되었습니다. 지금 항목으로 묻습니다.',
  'kasl.review.plan.item.status.label': '{number}. {title} 점검 결과',
  'kasl.review.plan.status.COMPLIANT': '지키고 있음',
  'kasl.review.plan.status.INSUFFICIENT': '미흡',
  'kasl.review.plan.status.NOT_APPLICABLE': '해당 없음',
  'kasl.review.plan.insufficient.title': '조치할 것이 있습니다',
  'kasl.review.plan.insufficient.body':
    '정한 기한까지 조치하고, 피해가 클 수 있는 문제는 개인정보 보호책임자가 대표자에게 점검 결과를 보고해 대책을 정해 주세요.',
  'kasl.review.plan.insufficient.source':
    '개인정보의 안전성 확보조치 기준 안내서(2026.11.) 58페이지: 개인정보 보호책임자는 이행 실태 점검·관리 결과에 따라 적절한 조치를 취해야 하며, 중대한 영향을 초래하거나 해를 끼칠 수 있는 사안 등에 대해서는 사업주 또는 대표자에게 점검결과를 보고하고 의사결정 절차를 거쳐 적절한 대책을 마련해야 합니다. 법령의 문장이 아니라 안내서의 해설입니다.',
  'kasl.review.plan.summary': '종합 의견',
  'kasl.review.plan.summary.help':
    '점검에 참여한 사람, 점검 방법, 대표자에게 보고했는지처럼 위의 답변에 담기지 않는 것을 입력합니다. 비워도 됩니다.',
  'kasl.review.plan.answer.clear': '답변 삭제',
  'kasl.review.plan.answer.clearOf': '{label}: 답변 삭제',
  'kasl.review.plan.answer.cleared': '답변을 삭제했습니다. 저장하려면 다시 답해야 합니다.',
  'kasl.review.plan.errors.summary': '확인할 입력란이 {count}개 있습니다',
  'kasl.review.plan.errors.other': '그 밖의 항목',
  'kasl.review.plan.save.note':
    '이 버튼은 위의 다섯 묶음의 답변과 종합 의견을 함께 저장합니다. 저장한 뒤에는 수정하거나 삭제할 수 없습니다.',
  'kasl.review.plan.column.result': '결과 요약',
  'kasl.review.plan.result.counts':
    '지키고 있음 {compliant} · 미흡 {insufficient} · 해당 없음 {notApplicable}',
  'kasl.review.plan.column.manage': '관리',
  'kasl.review.plan.detail.link': '자세히',
  'kasl.review.plan.detail.linkName': '{date} 이행 점검 자세히',
  'kasl.review.plan.detail.title': '이행 점검 기록 ({date})',
  'kasl.review.plan.detail.description': '저장한 점검 기록입니다. 수정하거나 삭제할 수 없습니다.',
  'kasl.review.plan.detail.back': '내부 관리계획 이행 점검',
  'kasl.review.plan.detail.notFound': '없는 점검 기록입니다.',
  'kasl.review.plan.detail.meta':
    '점검자 {reviewer} · 점검한 내부 관리계획 버전 {version} · 항목 목록 고시 제{revision}호',
  'kasl.review.plan.detail.items': '항목별 결과',
  'kasl.review.plan.detail.items.summary':
    '호 순서입니다. 바로 앞 점검과 달라진 항목은 "지난 점검과 비교" 열에 표시합니다.',
  'kasl.review.plan.column.item': '항목',
  'kasl.review.plan.column.status': '상태',
  'kasl.review.plan.column.memo': '메모',
  'kasl.review.plan.column.action': '다음 조치',
  'kasl.review.plan.column.due': '기한',
  'kasl.review.plan.column.change': '지난 점검과 비교',
  'kasl.review.plan.change.same': '같음',
  'kasl.review.plan.change.changed': '지난 점검: {before} → 이번: {after}',
  'kasl.review.plan.change.new': '새 항목',
  'kasl.review.plan.change.none': '지난 점검 없음',
  'kasl.review.plan.followUp.title': '지난 이행 점검에서 조치하기로 한 것',
  'kasl.review.plan.followUp.lead':
    '{date} 이행 점검에서 그렇지 않다고 답한 것입니다. 조치를 마치면 조치 완료를 기록해 주세요. 기한 14일 전부터 대시보드에 알림이 표시됩니다. 기한과 조치 완료 기록은 점검·관리를 놓치지 않게 돕는 이 사이트의 기록 방식이고, 법이 정한 양식은 아닙니다.',
  'kasl.review.plan.followUp.none':
    '{date} 이행 점검에서 그렇지 않다고 답한 것이 없습니다. 남은 조치가 없습니다.',
  'kasl.review.plan.followUp.currentDue': '지금 기한',
  'kasl.review.plan.followUp.dueChanged': '{due}(처음 {original})',
  'kasl.review.plan.followUp.DONE': '조치 완료',
  'kasl.review.plan.followUp.DONE.on': '조치 완료({date})',
  'kasl.review.plan.followUp.IN_PROGRESS': '조치 중(기한 {due})',
  'kasl.review.plan.followUp.OVERDUE': '기한 지남(기한 {due}, {days}일 지남)',
  'kasl.review.plan.followUp.CARRIED': '다음 점검에서 다시 판단함',
  'kasl.review.plan.followUpCounts.overdue': '기한 지남 {count}',
  'kasl.review.plan.followUpCounts.inProgress': '조치 중 {count}',
  'kasl.review.plan.followUpCounts.done': '조치 완료 {count}',
  'kasl.review.plan.followUpCounts.carried': '다음 점검에서 다시 판단 {count}',
  'kasl.review.plan.followUpCounts.none': '없음',
  'kasl.review.plan.column.followUp': '조치 상태',
  'kasl.review.plan.column.followUpCounts': '조치하기로 한 것',
  'kasl.review.plan.actionKind.DONE': '조치 완료',
  'kasl.review.plan.actionKind.DUE_CHANGED': '기한 변경',
  'kasl.review.plan.actionKind.REOPENED': '완료 취소',
  'kasl.review.plan.actionKind.DONE.button': '조치 완료 기록',
  'kasl.review.plan.actionKind.DUE_CHANGED.button': '기한 변경',
  'kasl.review.plan.actionKind.REOPENED.button': '완료 취소',
  'kasl.review.plan.actionKind.DONE.open': '{item}: 조치 완료 기록',
  'kasl.review.plan.actionKind.DUE_CHANGED.open': '{item}: 기한 변경',
  'kasl.review.plan.actionKind.REOPENED.open': '{item}: 완료 취소',
  'kasl.review.plan.actionKind.DONE.title': '조치 완료 기록',
  'kasl.review.plan.actionKind.DUE_CHANGED.title': '조치 기한 변경',
  'kasl.review.plan.actionKind.REOPENED.title': '조치 완료 취소',
  'kasl.review.plan.actionKind.DONE.confirm': '조치 완료 기록',
  'kasl.review.plan.actionKind.DUE_CHANGED.confirm': '기한 변경 기록',
  'kasl.review.plan.actionKind.REOPENED.confirm': '완료 취소 기록',
  'kasl.review.plan.actionKind.DONE.saved': '{item}의 조치 완료를 기록했습니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.saved': '{item}의 조치 기한을 변경했습니다.',
  'kasl.review.plan.actionKind.REOPENED.saved': '{item}의 조치 완료를 취소했습니다.',
  'kasl.review.plan.actionKind.DONE.note': '한 일',
  'kasl.review.plan.actionKind.DONE.note.help':
    '어떻게 조치했는지 입력합니다. 다음 점검 때 무엇을 조치했는지 알 수 있게 묻습니다. 개인의 이름·연락처 같은 개인정보는 입력하지 마세요.',
  'kasl.review.plan.actionKind.DONE.note.required': '한 일을 입력해 주세요.',
  'kasl.review.plan.actionKind.DUE_CHANGED.note': '사유',
  'kasl.review.plan.actionKind.DUE_CHANGED.note.help':
    '기한 안에 마치지 못한 이유를 입력합니다. 나중에 점검 자료로 볼 때 왜 변경되었는지 알 수 있게 묻습니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.note.required': '사유를 입력해 주세요.',
  'kasl.review.plan.actionKind.REOPENED.note': '사유',
  'kasl.review.plan.actionKind.REOPENED.note.help':
    '완료로 기록한 것이 잘못됐거나 다시 모자라게 된 이유를 입력합니다. 나중에 점검 자료로 볼 때 왜 변경되었는지 알 수 있게 묻습니다.',
  'kasl.review.plan.actionKind.REOPENED.note.required': '사유를 입력해 주세요.',
  'kasl.review.plan.actionKind.DONE.doneOn': '완료일',
  'kasl.review.plan.actionKind.DONE.doneOn.help':
    '조치를 실제로 마친 날입니다. 점검일부터 오늘까지에서 선택합니다.',
  'kasl.review.plan.actionKind.DONE.doneOn.required': '완료일을 입력해 주세요.',
  'kasl.review.plan.actionKind.DONE.doneOn.future': '완료일은 오늘이거나 그 전이어야 합니다.',
  'kasl.review.plan.actionKind.DONE.doneOn.before': '완료일은 점검일이거나 그 뒤여야 합니다.',
  'kasl.review.plan.actionKind.DONE.doneBy': '조치한 사람이나 부서',
  'kasl.review.plan.actionKind.DONE.doneBy.help':
    '비우면 이 기록을 입력하는 관리자가 한 것으로 봅니다. 이름 대신 부서나 직책으로 입력해도 됩니다.',
  'kasl.review.plan.actionKind.DONE.evidence': '증빙이 있는 곳',
  'kasl.review.plan.actionKind.DONE.evidence.help':
    '결재 문서 번호처럼 증빙이 어디에 있는지만 입력합니다. 파일은 업로드하지 않습니다(증빙에 개인정보가 들어 있을 수 있어 이 사이트에 쌓지 않습니다). 비워도 됩니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.newDueOn': '새 기한',
  'kasl.review.plan.actionKind.DUE_CHANGED.newDueOn.help':
    '오늘부터 점검일 뒤 1년 안에서 선택합니다. 더 걸리는 조치는 다음 점검에서 다시 판단합니다. 기한 14일 전부터 대시보드에 알림이 표시됩니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.past': '새 기한은 오늘이거나 그 뒤여야 합니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.same': '지금 기한과 다른 날짜를 선택해 주세요.',
  'kasl.review.plan.actionKind.DONE.saveNote':
    '저장한 뒤에는 수정하거나 삭제할 수 없습니다. 잘못 입력했으면 완료 취소를 기록합니다.',
  'kasl.review.plan.actionKind.DUE_CHANGED.saveNote':
    '저장한 뒤에는 수정하거나 삭제할 수 없습니다. 잘못 입력했으면 기한을 다시 변경합니다.',
  'kasl.review.plan.actionKind.REOPENED.saveNote':
    '저장한 뒤에는 수정하거나 삭제할 수 없습니다. 잘못 취소했으면 조치 완료를 다시 기록합니다.',
  'kasl.review.plan.history.title': '조치하기로 한 것의 조치 기록',
  'kasl.review.plan.history.none': '아직 조치 기록이 없습니다.',
  'kasl.review.plan.history.by': '{at}, {name}',
  'kasl.review.plan.history.doneOn': '완료일: {date}',
  'kasl.review.plan.history.newDueOn': '새 기한: {date}',
  'kasl.review.plan.history.note.DONE': '한 일: {note}',
  'kasl.review.plan.history.note.DUE_CHANGED': '사유: {note}',
  'kasl.review.plan.history.note.REOPENED': '사유: {note}',
  'kasl.review.plan.history.doneBy': '조치한 사람이나 부서: {doneBy}',
  'kasl.review.plan.history.evidence': '증빙이 있는 곳: {evidence}',
  'kasl.review.plan.reviewedOn.beforeLast':
    '이 날짜보다 뒤의 점검 기록({date})이 있습니다. 이 점검에서 조치하기로 한 것은 알림 대상이 아닙니다.',
  'kasl.review.plan.detail.summary': '종합 의견',
  'kasl.review.plan.detail.summary.none': '종합 의견이 없습니다.',
  'kasl.review.plan.detail.pageTitle': '이행 점검 기록',
  'kasl.review.plan.start': '이행 점검 시작',
  'kasl.review.plan.form.title': '내부 관리계획 이행 점검하기',
  'kasl.review.plan.state.never':
    '보관 중인 이행 점검 기록이 없습니다. 내부 관리계획을 시행한 뒤 한 해에 한 번 이상 합니다.',
  'kasl.review.plan.state.last': '마지막 점검일은 {date}입니다. 한 해에 한 번 이상 합니다.',
  'kasl.review.plan.save': '이행 점검 답변 저장',
  'kasl.review.plan.saved': '내부 관리계획 이행 점검을 저장했습니다.',
  'kasl.review.plan.records': '지난 이행 점검',
  'kasl.review.plan.column.version': '점검한 버전',
  'kasl.review.plan.version': '버전 {version}',
  'kasl.review.plan.formError':
    '점검 항목을 불러오지 못해 점검을 기록할 수 없습니다. 다시 시도해 주세요.',
  'kasl.review.plan.reload': '값 다시 불러오기',
  'kasl.review.plan.reload.help':
    '다른 화면에서 값을 수정한 뒤 누르면 아래의 값과 확인할 것이 새로 갱신됩니다. 이미 선택하거나 입력한 답변은 그대로 있습니다.',
  'kasl.review.plan.reload.done':
    '{time}에 값을 다시 불러왔습니다. 선택하거나 입력한 답변은 그대로 있습니다.',
  'kasl.review.plan.reload.failed':
    '값을 다시 불러오지 못했습니다. 아래의 값은 앞서 불러온 것입니다.',
  'kasl.review.plan.group.values': '지금 값',
  'kasl.review.plan.group.checks': '확인할 것',
  'kasl.review.plan.group.notices': '답하기 전에 확인할 사실',
  'kasl.review.plan.group.question': '위의 확인할 것이 모두 사실인가요?',
  'kasl.review.plan.group.name': '{group}: 위의 확인할 것이 모두 사실인가요?',
  'kasl.review.plan.group.ALL_TRUE': '모두 그렇습니다',
  'kasl.review.plan.group.SOME_NOT': '그렇지 않은 것이 있습니다',
  'kasl.review.plan.group.SOME_NOT.help': '확인하지 못한 것이 있어도 이 답변을 선택합니다.',
  'kasl.review.plan.group.required':
    '"모두 그렇습니다"와 "그렇지 않은 것이 있습니다" 가운데 하나를 선택해 주세요.',
  'kasl.review.plan.group.which': '그렇지 않은 것',
  'kasl.review.plan.group.which.lead':
    '그렇지 않거나 확인하지 못한 것을 모두 선택하고, 어떻게 조치할지와 기한을 입력합니다. 확인하지 못한 것에는 누구에게 어떻게 확인할지와 기한을 입력합니다. 선택하지 않은 것은 사실이라고 답한 것으로 기록합니다.',
  'kasl.review.plan.group.which.required': '그렇지 않은 것을 하나 이상 선택해 주세요.',
  'kasl.review.plan.accounts': '관리자 계정을 가진 사람(정지한 계정은 제외)',
  'kasl.review.plan.accounts.name': '이름',
  'kasl.review.plan.accounts.role': '역할',
  'kasl.review.plan.accounts.personalData': '개인정보를 다루는 메뉴',
  'kasl.review.plan.accounts.personalData.yes': '사용할 수 있음',
  'kasl.review.plan.accounts.personalData.no': '사용할 수 없음',
  'kasl.review.plan.accounts.lastLogin': '마지막 로그인',
  'kasl.review.plan.accounts.lastLogin.never': '로그인한 적 없음',
  'kasl.review.plan.check.memo': '무엇이 다른가요',
  'kasl.review.plan.check.memo.help':
    '지금 실제가 어떻게 다른지 입력합니다. 개인의 이름·연락처 같은 개인정보는 입력하지 마세요.',
  'kasl.review.plan.check.memo.required': '무엇이 다른지 입력해 주세요.',
  'kasl.review.plan.check.action': '어떻게 조치할까요',
  'kasl.review.plan.check.action.help':
    '누가 무엇을 할지 입력합니다. 이름 대신 부서나 직책으로 입력해도 됩니다.',
  'kasl.review.plan.check.action.required': '어떻게 조치할지 입력해 주세요.',
  'kasl.review.plan.check.dueOn': '언제까지 조치할까요',
  'kasl.review.plan.check.dueOn.help':
    '점검일부터 1년 안으로 정합니다. 기한 14일 전부터 대시보드에 알림이 표시됩니다.',
  'kasl.review.plan.check.dueOn.required': '언제까지 조치할지 선택해 주세요.',
  'kasl.review.plan.check.dueOn.before': '기한은 점검일이거나 그 뒤여야 합니다.',
  'kasl.review.plan.check.dueOn.tooLate':
    '기한은 점검일부터 1년 안으로 정해 주세요. 더 걸리는 조치는 다음 점검에서 다시 입력합니다.',
  'kasl.review.plan.check.fixed': '어떻게 조치했나요',
  'kasl.review.plan.check.fixed.help':
    '지난 점검에서 조치하기로 했는데 조치 완료를 기록하지 않은 것입니다. 무엇을 해서 조치했는지 입력합니다. 개인의 이름·연락처 같은 개인정보는 입력하지 마세요.',
  'kasl.review.plan.check.fixed.required': '어떻게 조치했는지 입력해 주세요.',
  'kasl.review.plan.check.last': '지난 점검({date})에서 조치하기로 한 것: {action} (기한 {due})',
  'kasl.review.plan.check.last.state': '조치 상태',
  'kasl.review.plan.check.name': '{numbers}호 {title}',
  'kasl.review.plan.sections.summary': '계획에 기재한 문장 보기',
  'kasl.review.plan.sections.name': '내부 관리계획 {number}번. {title}',
  'kasl.review.plan.sections.missing':
    '시행 중인 내부 관리계획에서 {number}번 제목을 찾지 못했습니다. 내부 관리계획 화면에서 확인해 주세요.',
  'kasl.review.plan.link.policy-contacts': '개인정보 처리방침에 기재하는 정보 열기',
  'kasl.review.plan.link.accounts': '계정 관리 열기',
  'kasl.review.plan.link.account-review': '정기 권한 점검 열기',
  'kasl.review.plan.link.privacy-training': '개인정보취급자 교육 열기',
  'kasl.review.plan.link.dormant-accounts': '장기 미사용 계정 열기',
  'kasl.review.plan.link.access-rules': 'IP 접근 제어 열기',
  'kasl.review.plan.link.access-review': '접속기록 점검 열기',
  'kasl.review.plan.link.audit': '감사 로그 열기',
  'kasl.review.plan.link.retention-holds': '자동 삭제 보류 열기',
  'kasl.review.plan.link.privacy-incidents': '유출 사고 기록 열기',
  'kasl.review.plan.link.internal-plan': '내부 관리계획 열기',
  'kasl.review.plan.link.policy-questions': '초안 작성 도우미의 답변 열기',
  'kasl.review.plan.omitted.title': '내부 관리계획을 생략해 이행 점검은 하지 않습니다',
  'kasl.review.plan.omitted.body':
    '{date}에 {name}이(가) 내부 관리계획을 생략한다고 기록했습니다(정보주체 1만 명 미만인 소상공인·개인·단체). 점검할 계획이 없어 이 점검은 묻지 않습니다. 생략해도 아래 일은 그대로 해야 합니다.',
  'kasl.review.plan.omitted.training': '개인정보취급자 교육: 정기적으로 하고 기록합니다.',
  'kasl.review.plan.omitted.access': '접속기록 점검: 달마다 합니다.',
  'kasl.review.plan.omitted.accounts': '정기 권한 점검: 대시보드에 알림이 표시되면 합니다.',
  'kasl.review.plan.omitted.dormant': '장기 미사용 계정 정리: 대시보드에 알림이 표시되면 합니다.',
  'kasl.review.plan.omitted.link': '생략 기록 보기·취소',
  'kasl.review.plan.noPlan.link': '내부 관리계획으로',
  'kasl.review.plan.column.checkText': '확인한 문장',
  'kasl.review.plan.followUp.memo': '다른 점',
  'kasl.review.plan.followUp.action': '조치 방법',
  'kasl.review.usageNotice.title': '개인정보 이용·제공 내역 통지',
  'kasl.review.usageNotice.description':
    '아주 많은 사람의 개인정보를 다루면, 그 개인정보를 어디에 이용했고 누구에게 제공했는지를 한 해에 한 번 이상 개인정보의 주인(정보주체)에게 알려야 합니다. 규모가 작으면 대부분 해당하지 않습니다. 해당하는지를 해마다 여기서 선택하고, 해당하면 정보주체에게 알린 뒤 기록합니다.',
  'kasl.review.usageNotice.description.subject': '통지 대상',
  'kasl.review.usageNotice.description.basis.article': '제20조의2 ①',
  'kasl.review.usageNotice.description.basis.summary':
    '대통령령으로 정하는 기준에 해당하는 개인정보처리자는 개인정보의 이용·제공 내역이나 그 내역을 확인할 수 있는 정보시스템에 접속하는 방법을 주기적으로 정보주체에게 통지해야 합니다. 대상 기준과 주기는 같은 법 시행령 제15조의3에 있습니다.',
  'kasl.review.usageNotice.guide.summary': '알릴 것, 방법, 알리지 않아도 되는 사람 보기',
  'kasl.review.usageNotice.guide.items':
    '알릴 것: 개인정보의 수집·이용 목적과 수집한 항목, 개인정보를 제공받은 제3자와 그 제공 목적·제공한 항목. 통신비밀보호법·전기통신사업법에 따라 수사기관 등에 제공한 정보는 알리지 않습니다.',
  'kasl.review.usageNotice.guide.items.basis.article': '제15조의3 ③',
  'kasl.review.usageNotice.guide.items.basis.summary':
    '통지할 정보는 개인정보의 수집·이용 목적과 수집한 항목, 개인정보를 제공받은 제3자와 그 제공 목적·제공한 항목입니다. 통신비밀보호법 제13조·제13조의2·제13조의4와 전기통신사업법 제83조 ③에 따라 제공한 정보는 제외합니다.',
  'kasl.review.usageNotice.guide.method':
    '방법(제4항): 서면·전자우편·전화·문자 등 정보주체가 쉽게 확인할 수 있는 방법. 알림창은 이용·제공 내역을 확인할 수 있는 화면에 접속하는 방법을 알릴 때만 사용할 수 있습니다.',
  'kasl.review.usageNotice.guide.excluded':
    '제외하는 사람(제2항): 통지를 거부한 사람(회원은 내 정보에서 거부할 수 있습니다), 업무 때문에 처리한 소속 임직원의 개인정보와 다른 공공기관·법인·단체의 임직원이나 개인의 연락처, 법률의 특별한 규정이나 법령상 의무를 지키려고 이용·제공한 개인정보의 정보주체, 공공기관이 소관 업무를 수행하려고 이용·제공한 개인정보의 정보주체.',
  'kasl.review.usageNotice.guide.noContact':
    '연락처를 받지 않은 정보주체(예: 이메일을 받지 않는 폼의 제출자)에게는 알리지 않아도 됩니다. 회원이 아닌 정보주체의 연락처를 받았다면(폼 제출자, 비회원 댓글 작성자 등) 사이트 밖에서 알리고 아래에 기록합니다.',
  'kasl.review.usageNotice.guide.noContact.basis.article': '제20조의2 ① 단서',
  'kasl.review.usageNotice.guide.noContact.basis.summary':
    '연락처 등 정보주체에게 통지할 수 있는 개인정보를 수집·보유하지 않은 경우에는 통지하지 않을 수 있습니다.',
  'kasl.review.usageNotice.channel': '{channel}(으)로 통지 보내기',
  'kasl.review.usageNotice.manual.title': '직접 한 통지 기록',
  'kasl.review.usageNotice.manual.description':
    '사이트 밖에서 한 통지(서면, 문자, 직접 보낸 이메일 등)를 기록합니다. 회원 이메일로 보낸 통지는 보낼 때 자동으로 기록됩니다. 통지의 증빙이므로 기록은 수정하거나 삭제할 수 없습니다.',
  'kasl.review.usageNotice.noticedOn': '통지한 날',
  'kasl.review.usageNotice.noticedOn.help':
    '실제로 알린 날입니다. 다음 통지 기한(1년 뒤)을 이 날부터 셉니다. 오늘이거나 그 전이어야 합니다.',
  'kasl.review.usageNotice.noticedOn.required': '통지한 날을 입력해 주세요.',
  'kasl.review.usageNotice.noticedOn.future': '통지한 날은 오늘이거나 그 전이어야 합니다.',
  'kasl.review.usageNotice.method': '통지 방법',
  'kasl.review.usageNotice.method.help': '법이 정한 방법으로 알렸는지 기록에 남기려고 묻습니다.',
  'kasl.review.usageNotice.method.help.basis.article': '제15조의3 ④',
  'kasl.review.usageNotice.method.help.basis.summary':
    '이용·제공 내역 통지는 서면·전자우편·전화·문자전송 등 정보주체가 쉽게 확인할 수 있는 방법이나 알림창으로 연 1회 이상 해야 합니다.',
  'kasl.review.usageNotice.method.required': '통지 방법을 선택해 주세요.',
  'kasl.review.usageNotice.method.EMAIL': '이메일',
  'kasl.review.usageNotice.method.WRITTEN': '서면',
  'kasl.review.usageNotice.method.SMS': '문자',
  'kasl.review.usageNotice.method.PHONE': '전화',
  'kasl.review.usageNotice.method.POPUP': '알림창(내역 확인 화면의 접속 방법을 알릴 때만)',
  'kasl.review.usageNotice.method.OTHER': '그 밖의 방법(내용 요약에 방법을 입력합니다)',
  'kasl.review.usageNotice.method.channel': '{method}(사이트가 보냄)',
  'kasl.review.usageNotice.recipientCount': '알린 사람 수',
  'kasl.review.usageNotice.recipientCount.help':
    '통지를 보낸 정보주체의 수입니다. 대상 전원에게 알렸는지 나중에 확인할 수 있게 묻습니다.',
  'kasl.review.usageNotice.recipientCount.invalid': '알린 사람 수를 숫자로 입력해 주세요.',
  'kasl.review.usageNotice.summary': '내용 요약',
  'kasl.review.usageNotice.summary.help':
    '누구에게 무엇을 알렸는지 짧게 입력합니다. 연락처 같은 개인정보는 입력하지 않습니다.',
  'kasl.review.usageNotice.summary.help.more': '예: 행사 신청자 중 연락처를 받은 사람',
  'kasl.review.usageNotice.summary.required': '알린 내용을 짧게 입력해 주세요.',
  'kasl.review.usageNotice.add': '통지 기록 추가',
  'kasl.review.usageNotice.add.title': '직접 한 통지 기록 추가',
  'kasl.review.usageNotice.save': '이용·제공 내역 통지 기록 저장',
  'kasl.review.usageNotice.saved': '{time}에 개인정보 이용·제공 내역 통지 기록을 저장했습니다.',
  'kasl.review.usageNotice.mail.pending': '이메일 전송 중 {count}통',
  'kasl.review.usageNotice.mail.sent': '이메일 전송됨 {count}통',
  'kasl.review.usageNotice.mail.failed': '이메일 전송 실패 {count}통',
  'kasl.review.usageNotice.people': '통지 대상 수',
  'kasl.review.usageNotice.mailPending':
    '정보주체에게 보낼 통지 이메일 가운데 아직 전송 중인 것이 {count}통 있습니다. 전송하지 못한 이메일은 최대 5일 동안 다시 시도합니다.',
  'kasl.review.usageNotice.mailFailed':
    '가장 최근에 이메일로 보낸 통지 가운데 {count}통을 정보주체에게 끝내 전송하지 못했습니다. 누구에게 전송하지 못했는지는 이 화면에 표시되지 않습니다. 실패한 수가 많으면 이메일 발송 설정을 확인한 뒤 다시 보내 주세요. 다시 보내면 이미 전송된 사람에게도 한 번 더 전송됩니다. 문자·전화·서면으로 알렸으면 [통지 기록 추가]로 기록해 주세요.',
  'kasl.review.usageNotice.records': '지난 통지 기록',
  'kasl.review.usageNotice.omitted':
    '내부 관리계획 생략 기록에서 다루는 정보주체가 1만 명 미만이라고 답했습니다. 그 답변이 맞으면 이 의무에 해당하지 않습니다.',
  'kasl.review.usageNotice.target.title': '{year}년에 정보주체에게 알릴 의무가 있는지',
  'kasl.review.usageNotice.target.question':
    '{year}년 10월부터 12월까지 하루 평균으로, 개인정보를 다룬 사람이 100만 명 이상이었거나, 주민등록번호 같은 고유식별정보나 건강 정보 같은 민감정보를 다룬 사람이 5만 명 이상이었나요?',
  'kasl.review.usageNotice.target.subject': '알릴 의무가 있는지',
  'kasl.review.usageNotice.target.lead':
    '이 사이트에 있는 것만이 아니라 다루는 모든 개인정보(다른 시스템과 종이 명부 포함)를 합쳐 셉니다. 해당하면 {year}년 안에 한 번 이상 정보주체에게 알려야 합니다.',
  'kasl.review.usageNotice.target.more':
    '고유식별정보는 주민등록번호, 여권번호, 운전면허번호, 외국인등록번호입니다. 민감정보는 사상·신념, 노동조합·정당의 가입·탈퇴, 정치적 견해, 건강, 성생활에 관한 정보와 유전정보, 범죄경력자료, 얼굴·지문처럼 사람을 알아보려고 만든 생체인식정보, 인종·민족 정보입니다. 교인·당원 명부, 노동조합 조합원 명부, 환자 기록은 민감정보가 들어 있는 명부입니다. 수는 해마다 달라지므로 해마다 다시 선택합니다. 알리지 않으면 3천만 원 이하의 과태료 대상입니다(개인정보 보호법 제75조 ② 제3호).',
  'kasl.review.usageNotice.target.NOT_TARGET': '아닙니다',
  'kasl.review.usageNotice.target.NOT_TARGET.help':
    '둘 다 해당하지 않습니다. {year}년에는 알릴 의무가 없습니다.',
  'kasl.review.usageNotice.target.TARGET': '그렇습니다',
  'kasl.review.usageNotice.target.TARGET.help':
    '하나 이상 해당합니다. {year}년 안에 한 번 이상 정보주체에게 알리고 이 화면에 기록합니다.',
  'kasl.review.usageNotice.target.required':
    '"아닙니다"와 "그렇습니다" 가운데 하나를 선택해 주세요.',
  'kasl.review.usageNotice.target.current':
    '{year}년의 답변은 "{answer}"입니다. 달라졌으면 다시 선택해 저장합니다. 앞의 답변도 기록에 남습니다.',
  'kasl.review.usageNotice.target.save': '{year}년의 답변 저장',
  'kasl.review.usageNotice.target.saved': '{time}에 {year}년의 답변을 저장했습니다.',
  'kasl.review.usageNotice.target.answers': '지난 답변',
  'kasl.review.usageNotice.target.year': '연도',
  'kasl.review.usageNotice.target.answer': '답변',
  'kasl.review.usageNotice.target.answeredBy': '답한 관리자',
  'kasl.review.usageNotice.target.answeredAt': '답한 날',
  'kasl.review.usageNotice.counts.title': '이 사이트가 개인정보를 보관하는 사람',
  'kasl.review.usageNotice.counts.kind': '종류',
  'kasl.review.usageNotice.counts.count': '수',
  'kasl.review.usageNotice.counts.PEOPLE': '{count}명',
  'kasl.review.usageNotice.counts.RECORDS': '{count}건',
  'kasl.review.usageNotice.counts.total': '합계',
  'kasl.review.usageNotice.counts.total.value': '최대 {count}명',
  'kasl.review.usageNotice.counts.note':
    '같은 사람이 여러 곳에 있으면 여러 번 셉니다. 이 사이트 밖에서 다루는 개인정보(다른 시스템, 종이 명부)는 들어 있지 않습니다. 지금의 수이고, 기준은 지난해 10월부터 12월까지의 하루 평균입니다.',
  'kasl.review.usageNotice.counts.none':
    '이 사이트에는 방문자의 개인정보를 보관하는 기능이 없습니다(관리자 계정은 세지 않습니다).',
  'kasl.review.usageNotice.tell.title': '정보주체에게 알리기',
  'kasl.review.usageNotice.tell.notTarget':
    '알릴 의무가 있다고 답한 해에 사용합니다. 의무가 없어도 알린 적이 있으면 아래의 지난 통지 기록에 추가할 수 있습니다.',
  'kasl.review.usageNotice.tell.open': '알리는 방법 보기',
  'kasl.review.usageNotice.tell.noChannel':
    '이 화면에서 바로 보낼 수 있는 방법이 없습니다. 따로 가지고 있는 연락처로 직접 이메일·문자·우편·전화로 정보주체에게 알린 뒤, 아래에 알린 날과 방법, 받은 사람 수를 기록해 주세요. 알림을 받지 않겠다고 한 사람은 제외하고 보냅니다. 연락처가 없는 사람에게는 알리지 않아도 됩니다.',
  'kasl.review.usageNotice.tell.noChannel.basis.article': '제15조의3 ②·④',
  'kasl.review.usageNotice.tell.noChannel.basis.summary':
    '통지를 거부한 정보주체 등은 통지에서 제외하고, 통지는 서면·전자우편·전화·문자전송 등 정보주체가 통지 내용을 쉽게 확인할 수 있는 방법으로 연 1회 이상 합니다.',
  'kasl.review.usageNotice.target.lead.basis.article': '제15조의3 ①',
  'kasl.review.usageNotice.target.lead.basis.summary':
    '이용·제공 내역 통지 대상은 전년도 말 기준 직전 3개월간 일일평균으로 5만명 이상의 민감정보·고유식별정보를 처리하거나 100만명 이상의 개인정보를 처리하는 개인정보처리자입니다.',
  'kasl.review.training.title': '개인정보취급자 교육',
  'kasl.review.training.description':
    '회원과 신청자의 개인정보를 다루는 관리자(개인정보취급자)를 언제, 어떻게 교육할지 정하고, 교육한 날짜와 교육받은 관리자를 기록하는 화면입니다.',
  'kasl.review.training.description.basis.article': '제28조 ②',
  'kasl.review.training.description.basis.summary':
    '개인정보처리자는 개인정보의 적정한 취급을 보장하기 위해 개인정보취급자에게 정기적으로 필요한 교육을 해야 합니다.',
  'kasl.review.training.duty.REQUIRED.title': '법이 정한 의무입니다',
  'kasl.review.training.duty.REQUIRED':
    '규모와 관계없이 개인정보를 다루는 관리자를 정기적으로 교육해야 합니다. 내부 관리계획을 생략할 수 있어도 교육은 생략할 수 없습니다.',
  'kasl.review.training.duty.DEPENDS.title':
    '직원이나 함께 운영하는 사람이 있으면 법이 정한 의무입니다',
  'kasl.review.training.duty.DEPENDS':
    '규모와 관계없이 개인정보를 다루는 직원을 정기적으로 교육해야 합니다. 직원 없이 대표자 혼자 운영하면 의무는 아니지만 대표자도 교육을 받기를 권합니다.',
  'kasl.review.training.duty.RECOMMENDED.title': '대표자 혼자 운영하면 의무는 아니지만 권장합니다',
  'kasl.review.training.duty.RECOMMENDED':
    '교육할 직원이 없어도 대표자가 개인정보를 다루는 방법을 익혀 두면 사고를 줄일 수 있습니다. 직원이나 다른 관리자가 생기면 그 사람을 꼭 교육해야 합니다.',
  'kasl.review.training.how.title': '진행 순서',
  'kasl.review.training.how.check':
    '아래 "관리자별 교육 현황"에서 교육을 받아야 하는 관리자와 기한을 확인합니다.',
  'kasl.review.training.how.train':
    '그 관리자가 교육을 받게 합니다. 온라인 강의는 개인정보보호위원회의 개인정보배움터에서 들을 수 있습니다.',
  'kasl.review.training.how.train.link': '개인정보배움터',
  'kasl.review.training.how.record':
    '교육이 끝나면 [교육 기록 추가]를 눌러 교육한 날짜와 교육받은 관리자를 기록합니다. 기록하면 할 일 알림이 사라지고 다음 교육의 기한이 정해집니다.',
  'kasl.review.training.people.title': '관리자별 교육 현황',
  'kasl.review.training.people.description':
    '개인정보를 다루는 메뉴의 권한이 있는 관리자가 교육 대상입니다. 초대했지만 아직 로그인하지 않은 관리자도 들어 있습니다.',
  'kasl.review.training.people.excluded':
    '개인정보를 다루는 권한이 없는 관리자 {count}명은 교육 대상이 아니어서 이 표에 없습니다.',
  'kasl.review.training.people.none': '개인정보를 다루는 권한이 있는 관리자가 없습니다.',
  'kasl.review.training.people.column.name': '관리자',
  'kasl.review.training.people.column.role': '역할',
  'kasl.review.training.people.column.last': '마지막으로 교육받은 날짜',
  'kasl.review.training.people.column.due': '다음 교육 기한',
  'kasl.review.training.people.column.state': '상태',
  'kasl.review.training.people.last.none': '기록 없음',
  'kasl.review.training.people.due.beforeAccess': '개인정보를 다루기 전',
  // 교육한 기록이 보관 기간이 지나 파기되었거나 한 번도 교육받지 않은 관리자: 앞선 교육일을 몰라 기한을 셀 수 없다
  'kasl.review.training.people.due.unknown': '바로 교육 필요',
  'kasl.review.training.state.FIRST_OVERDUE': '첫 교육 기한 지남',
  'kasl.review.training.state.OVERDUE': '정기 교육 기한 지남',
  'kasl.review.training.state.NO_RECORD': '보관 중인 교육 기록 없음',
  'kasl.review.training.state.FIRST_NEEDED': '첫 교육 필요',
  'kasl.review.training.state.FIRST_SOON': '첫 교육 필요(기한 남음)',
  'kasl.review.training.state.SOON': '정기 교육 한 달 안',
  'kasl.review.training.state.DONE': '교육받음',
  'kasl.review.training.add': '교육 기록 추가',
  'kasl.review.training.add.description':
    '교육이 끝난 뒤 추가합니다. 교육했다는 증빙이므로 저장한 기록은 수정하거나 삭제할 수 없습니다. 잘못 저장했으면 올바른 내용으로 새로 추가해 주세요.',
  'kasl.review.training.waiting': '교육을 받아야 하는 관리자가 {count}명 있습니다',
  'kasl.review.training.waiting.body':
    '{names}. 아직 교육을 받지 않았으면 먼저 교육을 받게 한 뒤 이 화면에서 기록해 주세요. 온라인 강의는 개인정보배움터에서 들을 수 있습니다.',
  'kasl.review.training.saved': '교육 기록을 저장했습니다.',
  'kasl.review.training.schedule.edit': '교육 일정 변경',
  'kasl.review.training.trainedOn': '교육한 날짜',
  'kasl.review.training.trainedOn.help':
    '교육받은 관리자의 다음 교육 기한을 이 날짜부터 계산합니다. 지난 교육도 기록할 수 있고, 오늘보다 뒤의 날짜는 선택할 수 없습니다.',
  'kasl.review.training.trainedOn.required': '교육한 날짜를 입력해 주세요.',
  'kasl.review.training.trainedOn.future':
    '교육한 날짜는 오늘이거나 그 앞이어야 합니다. 날짜를 확인해 주세요.',
  'kasl.review.training.attendees': '교육받은 관리자',
  'kasl.review.training.attendees.help':
    '선택한 관리자마다 마지막 교육 날짜가 변경되고, 그 관리자의 교육 알림이 사라집니다. 관리자 계정이 없는 사람만 교육했으면 비워 둡니다.',
  'kasl.review.training.attendees.all': '교육 대상 관리자 모두 선택',
  'kasl.review.training.attendees.allDone': '교육 대상 관리자 {count}명을 모두 선택했습니다.',
  'kasl.review.training.attendees.notHandler': '개인정보를 다루는 권한 없음',
  'kasl.review.training.attendees.required':
    '교육받은 관리자를 선택하거나, 아래에 관리자 계정이 없는 대상을 입력해 주세요.',
  'kasl.review.training.otherAudience': '관리자 계정이 없는 대상',
  'kasl.review.training.otherAudience.help':
    '관리자 계정 없이 개인정보를 다루는 사람도 교육했으면 누구인지 입력합니다. 예: 행사 접수를 돕는 자원봉사자 3명',
  'kasl.review.training.summary': '교육 내용',
  'kasl.review.training.summary.help':
    '무엇을 어떤 방법으로 교육했는지 짧게 입력합니다. 예: 개인정보배움터의 개인정보취급자 과정, 온라인 강의',
  'kasl.review.training.summary.help.more':
    '내부 관리계획의 이행 점검이나 감독기관의 자료 요청이 있을 때 무엇을 교육했는지 증명하는 근거가 됩니다. 개인정보의 안전성 확보조치 기준 안내서는 교육 일시, 내용, 참석자를 기록하라고 합니다.',
  'kasl.review.training.summary.required': '교육 내용을 짧게 입력해 주세요.',
  'kasl.review.training.recorder': '기록한 관리자는 현재 로그인한 계정으로 기록에 함께 남습니다.',
  'kasl.review.training.save': '교육 기록 저장',
  'kasl.review.training.schedule.title': '교육 일정',
  'kasl.review.training.schedule.description':
    '관리자를 언제, 어떻게 교육할지 정합니다. 관리자별 교육 기한과 할 일 알림이 이 일정을 따릅니다.',
  'kasl.review.training.schedule.interval': '정기 교육 주기',
  'kasl.review.training.schedule.interval.help':
    '관리자마다 마지막 교육 날짜부터 이 기간이 지나기 한 달 전에 할 일로 알립니다. 법은 "정기적으로"라고만 정하고, 개인정보의 안전성 확보조치 기준 안내서는 연 1회 이상을 권합니다.',
  'kasl.review.training.schedule.interval.YEARLY': '1년마다(기본)',
  'kasl.review.training.schedule.interval.HALF_YEARLY': '6개월마다',
  'kasl.review.training.schedule.firstTraining': '새 관리자의 첫 교육 시기',
  'kasl.review.training.schedule.firstTraining.help':
    '새 관리자가 다루는 방법을 모른 채 개인정보를 열람하거나 다운로드하면 사고가 날 수 있어, 첫 교육을 언제까지 받게 할지 정합니다. 교육을 받지 않아도 이 사이트가 관리자의 권한을 차단하지는 않습니다.',
  'kasl.review.training.schedule.firstTraining.BEFORE_ACCESS': '개인정보를 다루기 전(기본)',
  'kasl.review.training.schedule.firstTraining.WITHIN_7_DAYS': '계정을 만든 날부터 7일 안',
  'kasl.review.training.schedule.firstTraining.WITHIN_30_DAYS': '계정을 만든 날부터 30일 안',
  'kasl.review.training.schedule.methods': '교육 방법',
  'kasl.review.training.schedule.methods.help':
    '주로 사용하는 방법을 모두 선택합니다. 교육 방법을 미리 정해 두어야 하고, 안내서는 사정에 맞는 방법을 선택할 수 있다고 합니다.',
  'kasl.review.training.schedule.methods.ONLINE': '개인정보배움터 온라인 강의(기본)',
  'kasl.review.training.schedule.methods.HANDOUT': '교육 자료 회람',
  'kasl.review.training.schedule.methods.IN_PERSON': '모여서 하는 교육',
  'kasl.review.training.schedule.methods.EXTERNAL': '외부 기관의 교육',
  'kasl.review.training.schedule.methods.required': '교육 방법을 하나 이상 선택해 주세요.',
  'kasl.review.training.schedule.save': '교육 일정 저장',
  'kasl.review.training.schedule.saved': '{time}에 교육 일정을 저장했습니다.',
  'kasl.review.training.records': '지난 교육 기록',
  'kasl.review.training.column.recorder': '기록한 관리자',
  'kasl.review.training.invite.title': '개인정보를 다루는 역할을 주면 교육도 해야 합니다',
  'kasl.review.training.invite.BEFORE_ACCESS':
    '교육 일정에 따라 새 관리자는 개인정보를 다루기 전에 첫 교육을 받아야 합니다. 최고관리자는 그때까지 새 관리자가 교육을 받게 하고, 교육이 끝나면 개인정보취급자 교육 화면에 교육받은 관리자로 기록해 주세요.',
  'kasl.review.training.invite.WITHIN_7_DAYS':
    '교육 일정에 따라 새 관리자는 계정을 만든 날부터 7일 안에 첫 교육을 받아야 합니다. 최고관리자는 그때까지 새 관리자가 교육을 받게 하고, 교육이 끝나면 개인정보취급자 교육 화면에 교육받은 관리자로 기록해 주세요.',
  'kasl.review.training.invite.WITHIN_30_DAYS':
    '교육 일정에 따라 새 관리자는 계정을 만든 날부터 30일 안에 첫 교육을 받아야 합니다. 최고관리자는 그때까지 새 관리자가 교육을 받게 하고, 교육이 끝나면 개인정보취급자 교육 화면에 교육받은 관리자로 기록해 주세요.',
  'kasl.review.training.invite.link': '개인정보취급자 교육 화면 열기',
  'kasl.review.operatorTasks.title': '운영 담당자 정기 작업',
  'kasl.review.operatorTasks.description':
    '서버 운영 담당자가 하는 정기 작업의 마지막 실시일입니다. 서버 접속기록 점검은 매월 지난달분을, 복원 연습은 매년 합니다. 운영 담당자가 작업한 뒤 서버에서 결과를 기록하면 여기에 표시됩니다. 기한이 지났거나 기록이 없으면 운영 담당자에게 알려 주세요.',
  'kasl.review.operatorTasks.description.basis.article': '제8조 ②',
  'kasl.review.operatorTasks.description.basis.summary':
    '개인정보취급자의 접속기록과 개인정보 다운로드 상황을 확인·점검하는 주기·방법·사후조치절차 등을 내부 관리계획으로 정하고 이행해야 합니다.',
  'kasl.review.operatorTasks.description.more':
    '주기는 이 사이트의 기본값입니다. 복원 연습은 재해·재난에 대비한 백업·복구 계획의 일부입니다. 「개인정보의 안전성 확보조치 기준」 제11조는 정보주체 10만명 이상의 대기업·중견기업과 100만명 이상의 중소기업·단체에 이 계획을 의무로 정합니다.',
  'kasl.review.operatorTasks.column.task': '작업',
  'kasl.review.operatorTasks.column.last': '마지막 실시',
  'kasl.review.operatorTasks.column.result': '결과',
  'kasl.review.operatorTasks.column.due': '다음 기한',
  'kasl.review.operatorTasks.column.note': '운영 담당자의 설명',
  'kasl.review.operatorTasks.firstDue': '{date}(첫 기한)',
  'kasl.review.operatorTasks.firstDue.help':
    '첫 기한: 아직 기록이 없는 작업은 기록이 없음을 처음 확인한 날부터 한 주기 뒤를 첫 기한으로 잡습니다.',
  'kasl.review.operatorTasks.result.ok': '이상 없음',
  'kasl.review.operatorTasks.result.failed': '문제 있음',
  'kasl.review.operatorTasks.result.none': '기록 없음',
  'kasl.review.operatorTasks.result.unreadable': '결과를 읽을 수 없음',
  'kasl.review.records.title': '점검 기록 내보내기',
  'kasl.review.records.description':
    '점검 결과 기록을 종류별 표 파일(CSV, 엑셀로 열 수 있음)로 묶은 zip 파일로 다운로드합니다. 개인정보 보호 노력을 설명하는 자료나 운영 보고에 사용합니다.',
  'kasl.review.records.contents':
    '점검 결과만 담깁니다. IP 주소, 접속기록 원문, 정보주체 참조, 이메일·전화번호는 담기지 않습니다. 다운로드한 사실은 감사 로그에 남습니다.',
  'kasl.review.records.period.help':
    '보관 중인 기록 안에서 한 번에 1년까지 선택하고, 더 긴 기간은 나눠 받습니다.',
  'kasl.review.records.period.tooLong':
    '한 번에 1년까지 다운로드할 수 있습니다. 서버가 큰 파일을 한꺼번에 만들지 않게 기간을 나눠 받아 주세요.',
  'kasl.review.records.from.required': '시작 날짜를 입력해 주세요.',
  'kasl.review.records.to.required': '끝 날짜를 입력해 주세요.',
  'kasl.review.records.kinds': '다운로드할 기록',
  'kasl.review.records.kinds.required': '다운로드할 기록을 하나 이상 선택해 주세요.',
  'kasl.review.records.kind.privacyTraining': '개인정보취급자 교육 기록',
  'kasl.review.records.kind.usageNotice': '개인정보 이용·제공 내역 통지 기록',
  'kasl.review.records.kind.dormantKeep': '장기 미사용 계정의 유지 사유',
  'kasl.review.records.kind.malwareScan': '악성프로그램 검사 요약',
  'kasl.review.records.kind.destructionRegister': '파기 기록',
  'kasl.review.records.kind.destructionRegister.help':
    '사이트가 자동으로 삭제한 개인정보, 관리자가 직접 파기한 폼 접수, 보류가 끝나 파기한 것을 날짜·종류·근거별 건수로 담습니다. 관리자가 그 밖에 직접 삭제한 것(회원 강제 탈퇴, 글 삭제 등)과 종이 문서·서버 밖의 파기는 담기지 않으니, 필요하면 다운로드한 뒤 더 적어 보관합니다.',
  'kasl.review.records.kind.scaleDuty': '손해배상책임 보장·정보보호 최고책임자 이행 기록',
  'kasl.review.records.download': '다운로드',
  'kasl.review.records.preparing': '파일을 만드는 중입니다.',
  'kasl.review.records.reason.body':
    '점검 기록을 다운로드하는 사유를 입력해 주세요. 패스키로 다시 인증해야 할 수 있습니다.',
  'kasl.review.records.done': '{name} 파일을 다운로드했습니다.',
  'kasl.access.title': 'IP 접근 제어',
  'kasl.access.description':
    '관리자 화면에 들어올 수 있는 곳을 사무실 등으로 제한하거나, 문제를 일으키는 접속을 차단할 때 사용합니다. 관리자 화면과 사이트에 접속할 수 있는 IP를 정합니다. 모든 변경은 사유와 함께 감사 로그에 남습니다. 현재 접속한 IP가 차단되는 변경은 관리자가 스스로 접속하지 못하게 되므로 저장되지 않습니다.',
  'kasl.access.status.title': '현재 상태',
  'kasl.access.status.currentIp': '현재 접속한 IP',
  'kasl.access.domestic.title': '관리자 접속은 국내 IP만',
  'kasl.access.domestic.on': '사용',
  'kasl.access.domestic.off': '사용하지 않음',
  'kasl.access.domestic.enable': '국내 IP만 허용',
  'kasl.access.domestic.disable': '국내 IP만 허용 해제',
  'kasl.access.domestic.enable.body':
    '관리자 화면을 국내 IP에서만 열 수 있게 합니다. 해외에서 접속해야 하는 사람은 예외 허용 규칙을 먼저 추가해 주세요. 국내에 있는 관리자도 iPhone이나 Mac의 iCloud 비공개 릴레이, VPN, 해외 통신사의 로밍을 사용하면 해외 IP로 인식되어 차단될 수 있습니다. 차단된 사람에게는 이유 없이 "페이지를 찾을 수 없습니다"만 표시되므로, 이런 기능을 비활성화하고 다시 접속하라고 관리자들에게 미리 알려 주세요.',
  'kasl.access.domestic.disable.body':
    '해외 IP에서도 관리자 화면을 열 수 있게 됩니다. 꼭 필요한 경우에만 비활성화하고 사유를 입력해 주세요.',
  'kasl.access.domestic.enabled': '"관리자 접속은 국내 IP만"을 활성화했습니다.',
  'kasl.access.domestic.disabled': '"관리자 접속은 국내 IP만"을 비활성화했습니다.',
  'kasl.access.domestic.notEnforced.title': '"국내만" 규칙이 적용되지 않고 있습니다',
  'kasl.access.domestic.notEnforced.body':
    '국내 IP 목록을 사용할 수 없어 해외 IP도 차단되지 않습니다. 차단과 전용 허용 규칙은 그대로 적용됩니다. 운영 담당자에게 확인해 주세요.',
  'kasl.access.allowOnly.none': '없음(다른 규칙에 차단되지 않으면 어느 IP에서나 접속할 수 있음)',
  'kasl.access.allowOnly.active': '{count}건 적용 중(만료되지 않는 규칙 있음)',
  'kasl.access.allowOnly.activeUntil':
    '{count}건 적용 중({at}까지 적용되고 모두 만료되면 다른 IP에서도 접속할 수 있음)',
  'kasl.access.allowOnly.untilNotice':
    '전용 허용이 모두 만료되면 제한이 풀려 다른 IP에서도 관리자 로그인 화면에 접속할 수 있습니다. 다른 전용 허용이 남아 있으면, 이 규칙으로 접속하던 관리자는 만료된 뒤 접속할 수 없습니다. 계속 사용할 규칙이면 만료일을 정하지 않습니다.',
  'kasl.access.krList.title': '국내 IP 목록',
  'kasl.access.krList.available': 'IPv4 대역 {ipv4}개, IPv6 대역 {ipv6}개 ({at}에 읽음)',
  'kasl.access.krList.unavailable': '사용할 수 있는 목록이 없습니다.',
  'kasl.access.krList.overdue': '목록 갱신이 늦어지고 있습니다.',
  'kasl.access.krList.problem.notConfigured':
    '이 서버에는 국내 IP 목록이 연결되어 있지 않습니다. 운영 담당자에게 확인해 주세요.',
  'kasl.access.krList.problem.missing': '목록 파일이 없습니다. 서버의 첫 갱신 전일 수 있습니다.',
  'kasl.access.krList.problem.empty': '목록 파일에 사용할 수 있는 대역이 없습니다.',
  'kasl.access.krList.problem.invalid': '목록 파일의 내용이 올바르지 않습니다.',
  'kasl.access.krList.problem.tooLarge': '목록 파일이 너무 큽니다.',
  'kasl.access.krList.problem.unreadable': '목록 파일을 읽을 수 없습니다.',
  'kasl.access.rules.title': '규칙 목록',
  'kasl.access.rules.caption': 'IP 규칙',
  'kasl.access.rules.summary':
    '모두 {total}건. 최근에 추가한 것부터 표시됩니다. 만료된 규칙은 매일 새벽에 자동으로 삭제되고, 추가하고 삭제한 이력은 감사 로그에 남습니다.',
  'kasl.access.rules.empty': '규칙이 없습니다. 위의 [규칙 추가]에서 추가할 수 있습니다.',
  'kasl.access.filter.all': '전체',
  'kasl.access.filter.includeExpired': '만료된 규칙도 보기',
  'kasl.access.kind.allowOnly': '전용 허용',
  'kasl.access.kind.allowException': '예외 허용',
  'kasl.access.kind.block': '차단',
  'kasl.access.scope.admin': '관리자 화면',
  'kasl.access.scope.site': '사이트 전체',
  'kasl.access.column.expiresAt': '만료',
  'kasl.access.column.createdAt': '추가한 시각',
  'kasl.access.until': '{at}까지',
  'kasl.access.noExpiry': '만료 없음',
  'kasl.access.expired': '만료됨',
  'kasl.access.remove.action': '규칙 삭제',
  'kasl.access.remove.body': '{kind} 규칙 {range}을(를) 삭제합니다.',
  'kasl.access.remove.lastAllowOnly':
    '적용 중인 전용 허용이 이 규칙뿐입니다. 삭제하면 제한이 풀려 다른 IP에서도 관리자 로그인 화면에 접속할 수 있습니다.',
  'kasl.access.remove.done': '{range} 규칙을 삭제했습니다.',
  'kasl.access.selfLockout':
    '현재 접속한 IP가 차단되는 변경이라 저장하지 않았습니다. 저장하면 이 관리자 화면에 다시 들어올 수 없게 됩니다.',
  'kasl.access.add.title': '규칙 추가',
  'kasl.access.add.action': '규칙 추가',
  'kasl.access.check.action': '저장 전 미리 보기',
  'kasl.access.check.allowed':
    '이 규칙을 추가해도 현재 접속한 IP({ip})에서는 관리자 화면에 들어올 수 있습니다.',
  'kasl.access.check.blocked':
    '이 규칙을 추가하면 현재 접속한 IP({ip})가 차단됩니다. 관리자 화면에 다시 들어올 수 없게 되므로 이런 규칙은 저장되지 않습니다. 범위를 변경해 주세요.',
  'kasl.access.add.done': '{time}에 {kind} 규칙 {range}을(를) 추가했습니다.',
  'kasl.access.field.kind': '종류',
  'kasl.access.field.kind.help':
    '전용 허용: 목록에 있는 IP만 관리자 화면에 들어옵니다. 예외 허용: "국내만"이어도 해당 IP는 들어옵니다(만료일 필수). 차단: 해당 IP를 차단합니다.',
  'kasl.access.field.range': 'IP 주소나 대역',
  'kasl.access.field.range.help':
    '예: 203.0.113.7, 203.0.113.0/24, 2001:db8::/32. 현재 접속한 IP는 {ip}입니다.',
  'kasl.access.field.range.required': 'IP 주소나 대역을 입력해 주세요. 예: 203.0.113.7',
  'kasl.access.field.scope': '적용 범위',
  'kasl.access.field.scope.help':
    '이 IP에서 관리자 화면만 열지 못하게 하거나, 사이트 전체를 열지 못하게 합니다.',
  'kasl.access.field.until': '만료일',
  'kasl.access.field.until.help': '그날 끝까지 적용하고, 그 뒤에는 자동으로 해제됩니다.',
  'kasl.access.field.until.mode': '적용 기간',
  'kasl.access.field.until.none': '삭제할 때까지 적용',
  'kasl.access.field.until.date': '만료일 정함',
  'kasl.access.field.until.missing': '만료일을 입력해 주세요.',
  'kasl.access.field.until.exception':
    '예외 허용에는 만료일이 꼭 있어야 합니다. 그날 끝까지 적용합니다.',
  'kasl.access.field.until.required': '예외 허용의 만료일을 입력해 주세요.',
  // 법적 보류
  'kasl.retention.title': '법적 보류',
  'kasl.retention.description':
    '수사기관의 보전 요청이나 분쟁처럼 자료를 삭제하면 안 되는 이유가 생겼을 때 대상을 등록합니다. 근거가 영장·법원 명령이나 법령상 보존 의무이면 등록하는 순간의 내용을 따로 보관하고, 근거가 "기타"이면 자동 삭제에서 일시적으로 제외합니다.',
  'kasl.retention.description.more':
    '영장·법원 명령이나 법령상 보존 의무의 보류는 등록할 때 대상(회원이면 그 회원이 작성한 것까지)을 그때 그대로 따로 보관합니다. 그 뒤 본인이 수정하거나 삭제하거나 탈퇴해도, 관리자가 삭제해도 평소대로 처리되고, 따로 보관한 내용은 보류 상세의 "보관한 사본"에 남습니다. 보류가 끝나면(해제·만료) 따로 보관한 내용을 바로 파기합니다. 근거가 "기타"인 보류는 따로 보관하지 않고 자동 삭제만 건너뛰며, 관리자가 삭제할 때 경고하고 사유를 입력받습니다.',
  'kasl.retention.list.title': '보류 목록',
  'kasl.retention.list.caption': '법적 보류',
  'kasl.retention.list.summary': '모두 {total}건. 만료일이 가까운 것부터 표시됩니다.',
  'kasl.retention.list.empty': '보류가 없습니다.',
  'kasl.retention.filter.form': '법적 보류 목록 검색 조건',
  'kasl.retention.includeEnded': '해제했거나 만료된 보류도 보기',
  'kasl.retention.ended.purge':
    '끝난 보류는 끝난 날부터 7일 뒤에 자동으로 삭제됩니다. 끝난 뒤에 기록을 수정했으면 마지막으로 수정한 날부터 7일입니다. 본인에게 알린 기록이 없거나 답하지 않은 열람 요구가 남아 있으면 그 일을 마칠 때까지 남습니다. 삭제한 뒤에도 등록·해제와 통지의 기록은 감사 로그에서 볼 수 있습니다.',
  'kasl.retention.target': '{typeName} {id}번',
  'kasl.retention.target.log': '{typeName}(보류 {id}번)',
  'kasl.retention.period': '기간: {from} ~ {to}',
  'kasl.retention.period.open': '제한 없음',
  'kasl.retention.column.target': '대상',
  'kasl.retention.column.createdBy': '등록',
  'kasl.retention.state.active': '보류 중',
  'kasl.retention.state.released': '해제됨',
  'kasl.retention.state.expired': '만료됨',
  'kasl.retention.field.type': '대상의 종류',
  'kasl.retention.field.type.help':
    '회원을 선택하면 그 회원의 정보와, 그 회원이 작성한 댓글·로그인해 제출한 폼·접수한 신고에 함께 적용합니다.',
  'kasl.retention.field.type.help.more':
    '자동 삭제 작업이 보류를 적용하는 종류만 선택할 수 있습니다.',
  'kasl.retention.search.query': '보류할 대상',
  'kasl.retention.search.choose': '보류할 대상을 찾아 하나를 선택해 주세요.',
  'kasl.retention.field.periodFrom': '기간 시작',
  'kasl.retention.field.periodTo': '기간 끝',
  'kasl.retention.field.period.help':
    '회원이 작성한 댓글·접수한 신고 가운데 어느 기간의 것을 함께 보류할지 선택합니다. 기간은 오늘까지만 정할 수 있습니다. 회원 정보 자체는 기간과 관계없이 보류합니다.',
  'kasl.retention.field.periodMode': '함께 보류할 기간',
  'kasl.retention.field.periodMode.all': '지금까지 작성한 것 전부',
  'kasl.retention.field.periodMode.range': '기간 정함',
  'kasl.retention.field.period.required': '기간의 시작과 끝 날짜를 입력해 주세요.',
  'kasl.retention.field.period.order': '기간의 끝은 시작과 같거나 그 뒤여야 합니다.',
  'kasl.retention.field.period.future':
    '기간의 끝은 오늘이거나 그 전이어야 합니다. 오늘 뒤에 생길 자료가 필요하면 그때 새 보류를 등록해 주세요.',
  'kasl.retention.field.basis': '근거',
  'kasl.retention.field.basis.help':
    '영장·법원 명령과 법령상 보존 의무는 등록하는 순간의 내용을 따로 보관합니다. 그 밖의 사유는 "기타"를 선택합니다.',
  'kasl.retention.field.basis.help.more':
    '보전 요청이면 만료일은 요청서의 보전 기간 끝으로 합니다.',
  'kasl.retention.field.basis.help.basis.article': '제21조 ① 단서',
  'kasl.retention.field.basis.help.basis.summary':
    '개인정보가 불필요하게 되면 지체 없이 파기해야 하지만, 다른 법령에 따라 보존해야 하는 경우에는 파기하지 않습니다.',
  'kasl.retention.field.basis.required': '보류의 근거를 선택해 주세요.',
  'kasl.retention.basis.COURT_ORDER': '영장·법원 명령',
  'kasl.retention.basis.COURT_ORDER.help':
    '압수·수색 영장, 법원의 제출 명령·증거보전 결정, 법원의 허가를 받은 통신사실확인자료 요청',
  'kasl.retention.basis.STATUTORY': '법령상 보존 의무',
  'kasl.retention.basis.STATUTORY.help':
    '법령이 보존하도록 정한 경우입니다. 예를 들어 형사소송법 제215조의2의 보전 요청이 해당합니다. 단, 이 사이트가 정보통신망법상 정보통신서비스 제공자가 아니면 "기타"를 선택합니다.',
  'kasl.retention.basis.OTHER': '기타',
  'kasl.retention.basis.OTHER.help':
    '영장 없는 수사기관의 협조 요청, 분쟁, 내부 조사가 해당합니다. 내용을 따로 보관하지 않고 자동 삭제만 건너뜁니다. 본인의 수정·삭제·탈퇴는 평소대로 처리합니다.',
  'kasl.retention.field.reason.help':
    '삭제하면 안 되는 이유를 입력합니다. 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호와 필요하지 않은 개인정보는 입력하지 않습니다.',
  'kasl.retention.field.reference': '근거 번호',
  'kasl.retention.field.reference.help':
    '공문 번호나 사건 번호처럼 근거를 찾을 수 있는 번호입니다.',
  'kasl.retention.field.expiresOn': '만료일',
  'kasl.retention.field.expiresOn.help':
    '그날 끝까지 보류합니다. 오늘부터 1년 안의 날이어야 하고, 더 필요하면 만료 전에 연장합니다. 만료 7일 전부터 관리자 화면의 대시보드와 운영 알림 이메일로 알립니다.',
  'kasl.retention.field.expiresOn.required': '만료일을 오늘이거나 그 뒤의 날로 입력해 주세요.',
  'kasl.retention.add.title': '보류 등록',
  'kasl.retention.add.action': '보류 등록',
  'kasl.retention.add.description':
    '자료를 삭제하면 안 되는 대상과 근거, 만료일을 입력합니다. 근거에 따라 입력할 항목이 달라집니다.',
  'kasl.retention.add.doneNotice': '{target}에 보류를 등록했습니다.',
  'kasl.retention.extend.action': '만료일 변경',
  'kasl.retention.extend.title': '{target} 보류의 만료일 변경',
  'kasl.retention.extend.body':
    '지금 만료일은 {date}입니다. 새 만료일과 변경하는 사유를 입력해 주세요.',
  'kasl.retention.extend.save': '만료일 저장',
  'kasl.retention.extend.done': '{target} 보류의 만료일을 변경했습니다.',
  'kasl.retention.release.action': '보류 해제',
  'kasl.retention.release.body':
    '{target}의 보류를 해제합니다. 따로 보관한 내용이 있으면 바로 파기하고, 보유 기간이 이미 지난 것은 다음 자동 삭제가 삭제합니다.',
  'kasl.retention.release.done': '{target}의 보류를 해제했습니다.',
  // 보류의 법적 확인
  'kasl.retention.noticeMissing': '통지 기록 없음',
  'kasl.retention.type.comment.note':
    '댓글에 설정한 보류는 해당 댓글에만 적용됩니다. 원글은 평소처럼 삭제될 수 있고, 원글이 삭제되면 댓글에는 원글의 번호·게시판·주소·삭제 시각만 남습니다. 원글도 보존해야 하면 원글에 보류를 따로 설정해 주세요.',
  'kasl.retention.type.access-log.note':
    '서버의 접속 로그에서 선택한 시각 사이의 기록을 따로 떼어 보존합니다. 대상의 번호는 받지 않습니다. 보존한 기록은 이 화면에서 보거나 다운로드할 수 없고, 수사기관에 제출할 때 운영 담당자가 서버에서 추출합니다.',
  'kasl.retention.type.access-log.unavailable':
    '이 사이트의 서버는 방문자 접속 로그를 남기지 않는 구성이라(따로 둔 프록시 등이 남깁니다) 여기서 접속 로그를 보존할 수 없습니다. 접속 로그의 보전이 필요하면 접속 로그를 남기는 곳의 담당자에게 기간·IP와 근거를 알려 보존을 요청해 주세요.',
  'kasl.retention.field.logFrom': '로그 시작 시각',
  'kasl.retention.field.logTo': '로그 끝 시각',
  'kasl.retention.field.log.help': '끝은 시작보다 뒤여야 합니다.',
  'kasl.retention.field.log.required':
    '로그의 시작과 끝 시각을 입력해 주세요. 끝은 시작보다 뒤여야 합니다.',
  'kasl.retention.field.logIp': 'IP 주소',
  'kasl.retention.field.logIp.help': '영장·요청서에 기재된 IP 하나를 입력합니다.',
  'kasl.retention.field.logIpMode': '보존할 접속 기록',
  'kasl.retention.field.logIpMode.help': '영장·요청서가 IP를 하나로 정했으면 해당 IP만 보존합니다.',
  'kasl.retention.field.logIpMode.all': '해당 시간의 모든 접속 기록',
  'kasl.retention.field.logIpMode.one': 'IP 하나만',
  'kasl.retention.field.logIp.required': '보존할 IP 주소를 입력해 주세요.',
  'kasl.retention.field.reasonType': '진행 중인 사유',
  'kasl.retention.field.reasonType.help':
    '"기타"는 현재 진행 중인 수사·조사·분쟁이 있을 때만 설정합니다.',
  'kasl.retention.field.reasonType.help.more':
    '"기타"는 개인정보처리자의 정당한 이익을 근거로 하는 보류입니다. 앞으로 생길지 모르는 일에 대비해 남겨 두는 것은 근거가 되지 않습니다.',
  'kasl.retention.field.reasonType.help.basis.article': '제15조 ① 제6호',
  'kasl.retention.field.reasonType.help.basis.summary':
    '개인정보처리자의 정당한 이익을 달성하기 위해 필요하고 명백하게 정보주체의 권리보다 우선하는 경우에만, 그 이익과 상당한 관련이 있고 합리적인 범위 안에서 처리할 수 있습니다.',
  'kasl.retention.field.reasonType.required': '진행 중인 사유를 선택해 주세요.',
  'kasl.retention.reasonType.INVESTIGATION': '수사·조사',
  'kasl.retention.reasonType.LITIGATION': '소송',
  'kasl.retention.reasonType.MEDIATION_COMPLAINT': '조정·민원',
  'kasl.retention.reasonType.RIGHTS_INFRINGEMENT': '권리침해 신고',
  'kasl.retention.field.legalBasis': '근거 법령',
  'kasl.retention.field.legalBasis.help':
    '보류를 허용하는 법령의 조항을 입력합니다(예: 형사소송법 제215조의2).',
  'kasl.retention.field.legalBasis.statutory':
    '보전요청의 근거 조항이나 요청서 번호 가운데 하나를 꼭 입력합니다.',
  'kasl.retention.other.period':
    '"기타"의 만료일은 90일 뒤로 채워 둡니다. 더 필요하면 그때 다시 확인하고 연장합니다(1년 안의 주기로 다시 확인).',
  'kasl.retention.courtOrder.help':
    '발부된 영장·명령만 이 근거로 등록합니다. 영장(명령) 번호나 발부일 가운데 하나가 꼭 있어야 합니다. 영장 없이 온 요청은 "법령상 보존 의무"(보전요청)나 "기타"입니다.',
  'kasl.retention.courtOrder.help.basis.article': '제215조 ②',
  'kasl.retention.courtOrder.help.basis.summary':
    '사법경찰관은 범죄수사에 필요하면 검사의 청구로 지방법원판사가 발부한 영장에 의해 압수·수색·검증을 할 수 있습니다.',
  'kasl.retention.field.reference.courtOrder': '영장(명령) 번호',
  'kasl.retention.field.issuedOn': '발부일',
  'kasl.retention.field.issuedOn.help': '번호를 모르면 발부일을 입력합니다.',
  'kasl.retention.field.courtOrder.required':
    '영장(명령) 번호나 발부일 가운데 하나를 입력해 주세요.',
  'kasl.retention.field.secrecy': '비밀유지 요청',
  'kasl.retention.field.secrecy.help':
    '수사기관·법원이 본인에게 알리지 말라고 했는지 선택합니다. "있음"이면 이 화면에서 본인 통지를 전송할 수 없습니다.',
  'kasl.retention.field.secrecy.required': '비밀유지 요청이 있는지 선택해 주세요.',
  'kasl.retention.secrecy.yes': '있음',
  'kasl.retention.secrecy.no': '없음',
  'kasl.retention.statutory.help':
    '보전요청은 60일 안에서 보전하고, 법원의 허가를 받아 한 번 30일 안에서 연장할 수 있습니다. 만료일은 요청서에 기재된 기간에 맞춥니다.',
  'kasl.retention.statutory.help.basis.article': '제215조의2 ①·③',
  'kasl.retention.statutory.help.basis.summary':
    '검사는 정보통신서비스 제공자에게 사건과 관계있는 전자정보를 60일 범위에서 보전하라고 서면으로 요청할 수 있고, 법원의 허가를 받아 30일 범위에서 한 차례 연장을 요청할 수 있습니다.',
  'kasl.retention.statutory.nonCommercial':
    '형사소송법의 보전요청은 영리 목적의 정보통신서비스 제공자에게 하는 것입니다. 이 사이트는 영리 목적이 아닌 곳으로 설정되어 있으니, 요청서의 근거 조항을 다시 확인합니다. 맞지 않으면 "기타"로 등록합니다.',
  'kasl.retention.statutory.nonCommercial.basis.article': '제215조의2 ①',
  'kasl.retention.statutory.nonCommercial.basis.summary':
    '보전요청의 대상은 정보통신망법 제2조 ① 제3호의 정보통신서비스 제공자(영리를 목적으로 정보를 제공하거나 매개하는 자)입니다.',
  'kasl.retention.investigation.title': '수사기관과 협의한 내용',
  'kasl.retention.investigation.help':
    '등록하기 전에 수사기관에 확인하여 입력합니다. 열람·탈퇴 요구를 받았을 때와 보류가 끝날 때 이 기록을 보고 처리합니다.',
  'kasl.retention.field.scope': '보전 범위',
  'kasl.retention.field.scope.help':
    '영장·요청서가 정한 "필요한 정보의 범위"를 그대로 입력합니다. 해당 범위 밖의 정보는 보류하지 않습니다.',
  'kasl.retention.field.accessHandling': '열람·탈퇴 요구의 처리',
  'kasl.retention.field.accessHandling.help':
    '보전 중에 본인이 열람하거나 탈퇴하려 할 때 수사기관이 어떻게 처리하기를 원하는지 입력합니다. 예: 열람을 요구하면 먼저 담당 부서에 알려 달라고 함',
  'kasl.retention.field.noticePlan': '수사기관의 통지 예정 시기',
  'kasl.retention.field.noticePlan.help':
    '수사기관이 본인에게 언제 알릴 예정인지 입력합니다. 모르면 "모름"과 그 이유를 입력합니다. 예: 수사가 끝난 뒤 알릴 예정이라고 함',
  'kasl.retention.field.releaseContact':
    '보전할 필요가 없어지면 우리에게 알려 달라고 수사기관에 요청했습니다',
  'kasl.retention.field.releaseContact.help':
    '이 사이트는 수사기관의 연락이 없으면 만료일에 해제합니다. 연락을 받으면 바로 해제하고, 따로 보관한 내용은 그 자리에서 파기합니다.',
  'kasl.retention.field.releaseContact.required':
    '보전할 필요가 없어지면 알려 달라고 수사기관에 요청한 뒤 표시해 주세요.',
  'kasl.retention.field.text.required': '이 항목을 입력해 주세요.',
  'kasl.retention.field.consentItems': '영장·요청서에 포함된 동의 항목',
  'kasl.retention.field.consentItems.help':
    '동의로 받은 항목은 영장·요청서의 "필요한 정보의 범위"에 들어 있을 때만 표시합니다. 표시한 항목만 따로 보관하는 내용에 포함합니다.',
  'kasl.retention.consentItem.SENSITIVE': '민감정보 동의와 그 값',
  'kasl.retention.consentItem.OPTIONAL': '그 밖의 선택 항목 동의와 그 값',
  'kasl.retention.consentItem.MARKETING': '광고성 정보 수신 동의와 그 연락처',
  'kasl.retention.choice.title': '법이 정하지 않은 자리의 선택',
  'kasl.retention.choice.intro':
    '아래는 법령과 판례가 답을 정하지 않은 사항입니다. 사이트가 대신 정하지 않습니다. 법조문과 두 해석, 선택에 따라 무엇이 달라지는지를 보고 사이트가 선택합니다. 선택한 내용과 사유는 감사 로그에 남습니다.',
  'kasl.retention.field.disclosure': '본인에게 드러낼지',
  'kasl.retention.disclosure.law':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.retention.disclosure.law.more':
    '형사소송법 제215조의2 제8항은 보전요청을 받은 자가 그 사실을 "외부에 공개하거나 누설하여서는 아니 된다"고 정하고 기한을 두지 않습니다. 정보주체 본인이 "외부"인지는 정해지지 않았습니다. 한 해석은 본인도 외부라서 알리면 안 된다고 보고(대법원은 통신비밀보호법 제11조 제2항을 정보주체에게도 적용했습니다: 2010다79206, 2011다76617), 다른 해석은 본인은 외부가 아니라 열람권(개인정보 보호법 제35조)대로 알려야 한다고 봅니다.',
  'kasl.retention.disclosure.HIDE_WHILE_HELD': '숨김(보전 중만)',
  'kasl.retention.disclosure.HIDE_WHILE_HELD.help':
    '보전 중에는 이 화면에서 본인 통지를 보낼 수 없고, 열람 요구에 보류를 드러내지 않습니다. 끝난 뒤의 열람 요구에는 사실대로 답합니다.',
  'kasl.retention.disclosure.HIDE_AFTER_RELEASE': '숨김(해제 뒤에도)',
  'kasl.retention.disclosure.HIDE_AFTER_RELEASE.help':
    '제8항에 기한이 없다고 보고 끝난 뒤에도 드러내지 않습니다. 본인 통지를 보낼 수 없습니다.',
  'kasl.retention.disclosure.NOTIFY': '본인에게 알림',
  'kasl.retention.disclosure.NOTIFY.help':
    '비밀이 아닌 보류로 다룹니다. 아래에 본인 통지를 기록하고 이 화면에서 보낼 수 있습니다.',
  'kasl.retention.field.disclosure.required': '본인에게 드러낼지 선택해 주세요.',
  'kasl.retention.field.consentNotice': '보관 중인 동의를 본인이 철회하면',
  'kasl.retention.consentNotice.law':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.retention.consentNotice.law.more':
    '개인정보 보호법 제37조 제4항은 처리를 정지하지 않을 때 그 사유를 알리라고 정합니다. 같은 법 제6조는 다른 법률에 특별한 규정이 있으면 그것을 따르게 하고, 형사소송법 제215조의2 제8항은 보전요청을 외부에 알리지 못하게 합니다. 어느 쪽이 앞서는지는 정해지지 않았습니다.',
  'kasl.retention.consentNotice.NONE':
    '알리지 않음(「개인정보 보호법」 제6조, 「형사소송법」 제215조의2 제8항)',
  'kasl.retention.consentNotice.NONE.help':
    '철회는 평소대로 처리하고, 따로 보관한 내용에 있는 그 항목은 보류가 끝날 때까지 남깁니다. 사유는 본인에게 알리지 않습니다.',
  'kasl.retention.consentNotice.GENERIC': '일반 문구로 알림',
  'kasl.retention.consentNotice.GENERIC.help':
    '"법률에 따라 일정 기간 보관해야 하는 정보가 있다"는 일반 문구로 본인에게 알리고, 보전요청은 드러내지 않습니다.',
  'kasl.retention.field.consentNotice.required':
    '본인이 동의를 철회할 때 보관 사유를 본인에게 알릴지 선택해 주세요.',
  'kasl.retention.field.choiceReason': '선택한 사유',
  'kasl.retention.field.choiceReason.help':
    '왜 그렇게 선택했는지 입력합니다(예: 수사기관의 요청, 법률 자문). 감사 로그에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.retention.agencyNotice.title': '수사기관에 보전조치 결과 통보',
  'kasl.retention.agencyNotice.help':
    '수사기관의 보전요청에 따른 보류라면 보전조치를 즉시 취한 뒤 그 결과를 검사나 사법경찰관에게 통보해야 합니다. 이 사이트는 보류를 등록할 때 요청 시점의 사본을 따로 보관하며, 원본은 작성자가 평소대로 수정·삭제할 수 있습니다. 수사기관에는 이렇게 보전했다고 알리고, 알린 날과 방법을 여기에 기록합니다.',
  'kasl.retention.agencyNotice.help.basis.article': '제215조의2 ⑤',
  'kasl.retention.agencyNotice.help.basis.summary':
    '보전요청을 받은 정보통신서비스 제공자는 보전대상 전자정보의 멸실 방지 등 보전에 필요한 조치(보전조치)를 즉시 취한 뒤 그 조치 결과를 검사 또는 사법경찰관에게 통보해야 합니다.',
  'kasl.retention.agencyNotice.recorded': '{date}에 통보했다고 기록되어 있습니다.',
  'kasl.retention.field.agencyNotifiedOn': '통보한 날',
  'kasl.retention.field.agencyNotifiedOn.help': '보전조치 결과를 수사기관에 알린 날을 입력합니다.',
  'kasl.retention.field.agencyNotifiedOn.required':
    '통보한 날을 오늘이거나 그 전의 날로 입력해 주세요.',
  'kasl.retention.field.agencyNote': '통보 메모',
  'kasl.retention.field.agencyNote.help':
    '통보한 방법과 받은 기관·부서를 입력합니다(예: 회신 공문으로 요청 부서에 통보). 담당자의 이름·연락처 같은 개인정보는 입력하지 않습니다.',
  'kasl.retention.agencyNotice.save': '통보 기록 저장',
  'kasl.retention.agencyNotice.saved': '{time}에 통보 기록을 저장했습니다.',
  'kasl.retention.notice.title': '본인 통지',
  'kasl.retention.notice.help':
    '비밀유지 요청이 없는 보류만 본인에게 알릴 수 있습니다. 통지는 자동으로 전송되지 않습니다. 본인에게 통지해도 되는지 수사기관에 확인하여 그 결과를 입력한 뒤, 이 화면에서 직접 전송합니다.',
  'kasl.retention.field.noticeAnswer': '수사기관의 답변',
  'kasl.retention.field.noticeAnswer.help':
    '본인에게 통지해도 되는지 물었을 때 수사기관이 한 답(누가 언제 답했는지)을 입력합니다.',
  'kasl.retention.field.noticePermitted': '수사기관이 통지해도 된다고 확인했습니다',
  'kasl.retention.field.noticeRecord': '통지 기록',
  'kasl.retention.field.noticeRecord.help':
    '전화나 서면으로 따로 알렸으면 그 방법과 날짜를 입력합니다.',
  'kasl.retention.notice.save': '통지 기록 저장',
  'kasl.retention.notice.saved': '{time}에 통지 기록을 저장했습니다.',
  'kasl.retention.notice.preview': '보낼 통지 미리 보기',
  'kasl.retention.notice.send': '통지 보내기',
  'kasl.retention.notice.send.body':
    '받는 사람({to})에게 아래 이메일을 보냅니다. 보낸 이메일은 취소할 수 없습니다.',
  'kasl.retention.notice.send.again':
    '{at}에 이미 보낸 통지입니다. 다시 보내면 같은 이메일이 한 번 더 갑니다.',
  'kasl.retention.notice.sent': '통지를 보냈습니다.',
  'kasl.retention.notice.sentAt': '{at}에 {name}이(가) 보냈습니다.',
  'kasl.retention.notice.secret':
    '비밀유지 요청이 있거나 숨김을 선택한 보류라서 본인 통지를 기록하거나 전송할 수 없습니다.',
  'kasl.retention.notice.endedNone':
    '보류가 끝났습니다. 이 보류는 본인에게 알리지 않기로 정했거나 비밀유지 요청이 있어 통지를 기록하지 않습니다.',
  'kasl.retention.notice.afterEnd.title': '본인에게 알릴 차례입니다',
  'kasl.retention.notice.afterEnd.body':
    '보류가 끝났고 본인에게 알리기로 정했습니다. 본인에게 알린 뒤 "통지 기록"에 방법과 날짜를 입력해 주세요. 입력할 때까지 대시보드에 알림이 표시됩니다.',
  'kasl.retention.field.answeredOn': '답한 날',
  'kasl.retention.field.answeredOn.help':
    '열람통지서를 보낸 날을 입력합니다. 입력하면 이 요구는 종결되고 대시보드의 열람 기한 알림이 사라집니다.',
  'kasl.retention.field.answeredOn.invalid': '답한 날은 받은 날과 오늘 사이여야 합니다.',
  'kasl.retention.access.answered': '{received}에 받아 {answered}에 답했습니다.',
  'kasl.retention.access.overdue':
    '{received}에 받았고 답할 기한({deadline})이 지났습니다. 바로 답하고 답한 날을 입력해 주세요.',
  'kasl.retention.access.ended':
    '보류가 끝나도 열린 열람 요구에 답할 의무는 남습니다. 끝난 보류에는 새 요구를 기록하지 않습니다. 받은 날은 답변 기한의 기준이라 변경할 수 없고, 답한 날과 메모만 입력합니다.',
  'kasl.retention.release.after.title': '해제한 뒤에 할 일',
  'kasl.retention.release.after.notice':
    '본인에게 알리기로 정한 보류입니다. 해제한 뒤 본인에게 알리고 이 보류의 상세에서 "통지 기록"을 입력해 주세요. 입력할 때까지 대시보드에 알림이 표시됩니다.',
  'kasl.retention.release.after.access':
    '답하지 않은 열람 요구가 있습니다. 보류를 해제해도 {deadline}까지 답해야 합니다. 답한 뒤 "답한 날"을 입력해 주세요.',
  'kasl.retention.access.title': '본인의 열람 요구',
  'kasl.retention.access.help':
    '보류 중에 본인이 개인정보 열람을 요구하면 [열람 요구 추가]에서 받은 날을 입력합니다. 10일 안에 답해야 합니다. 보류를 숨기는 경우에도 "정보가 없다"고 답하지 마세요. 숨기는 부분만 제외하고 열람통지서로 답하며, 일부를 제외한 사유는 일반 문구로 기재합니다.',
  'kasl.retention.access.help.basis.article': '제41조 ④',
  'kasl.retention.access.help.basis.summary':
    '열람을 요구받으면 10일 안에 정보주체가 열람할 수 있게 해야 합니다(개인정보 보호법 제35조 ③ 전단이 대통령령에 맡긴 기간).',
  'kasl.retention.access.help.more':
    '일부만 열람하게 할 때도 열람할 개인정보와 날짜·장소 등을 통지서로 알립니다(「개인정보 보호법 시행령」 제41조 ⑤). 열람을 연기하거나 거절하면 그 사유와 이의제기 방법을 알려야 합니다(같은 시행령 제42조 ②).',
  'kasl.retention.field.requestedOn': '받은 날',
  'kasl.retention.field.requestedOn.required': '받은 날을 오늘이거나 그 전의 날로 입력해 주세요.',
  'kasl.retention.field.accessNote': '처리 메모',
  'kasl.retention.field.accessNote.help':
    '어떻게 답했는지 입력합니다. 주민등록번호 등 신분증의 번호와 필요하지 않은 개인정보는 입력하지 않습니다.',
  'kasl.retention.access.save': '열람 요구 기록 저장',
  'kasl.retention.access.saved': '{time}에 열람 요구 기록을 저장했습니다.',
  'kasl.retention.access.deadline': '{received}에 받았습니다. {deadline}까지 답해야 합니다.',
  'kasl.retention.provision.title': '수사기관에 제공한 자료',
  'kasl.retention.provision.help':
    '영장이나 임의제출로 수사기관에 자료를 제공하면 [제공한 자료 추가]에서 기록합니다. 보류가 끝난 뒤에 제공한 자료도 추가할 수 있습니다.',
  'kasl.retention.provision.warrantNote': '영장에 따라 제공한 자료는 수사기관이 본인에게 알립니다.',
  'kasl.retention.provision.warrantNote.basis.article': '제219조, 제106조 ④',
  'kasl.retention.provision.warrantNote.basis.summary':
    '압수로 정보를 제공받으면 정보주체에게 그 사실을 지체 없이 알려야 하고(제106조 ④), 사법경찰관의 압수에도 이 규정을 준용합니다(제219조).',
  'kasl.retention.provision.caption': '제공한 자료',
  'kasl.retention.provision.empty': '제공한 자료의 기록이 없습니다.',
  'kasl.retention.field.providedOn': '제공한 날',
  'kasl.retention.field.recipient': '받은 곳',
  'kasl.retention.field.recipient.help': '수사기관과 부서를 입력합니다.',
  'kasl.retention.field.items': '제공한 항목과 범위',
  'kasl.retention.field.requestType': '요청의 종류',
  'kasl.retention.field.requestType.more':
    '임의제출에는 수사기관의 통지 의무(「형사소송법」 제219조, 제106조 ④)가 적용되지 않을 수 있습니다.',
  'kasl.retention.provisionType.WARRANT': '영장',
  'kasl.retention.provisionType.WARRANT.help':
    '압수·수색 영장 등 법원이 발부한 것에 따라 제공했습니다.',
  'kasl.retention.provisionType.VOLUNTARY': '임의제출',
  'kasl.retention.provisionType.VOLUNTARY.help':
    '영장 없이 요청을 받아 제공했습니다. 개인정보 보호법 제18조 제2항의 근거가 있어야 합니다.',
  'kasl.retention.field.voluntaryBasis': '근거 조문과 사유',
  'kasl.retention.field.voluntaryBasis.help':
    '영장 없이 제공한 사유와, 선택한 근거에 해당하는 법률의 조문을 입력합니다. 다른 법률의 특별한 규정이 근거이면 그 법률의 조문을 꼭 입력합니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.retention.field.visibility': '본인이 열람을 요구할 때 표시 여부',
  'kasl.retention.visibility.law':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.retention.visibility.law.more':
    '법은 수사기관에 제공한 사실을 본인의 열람에서 제외해도 되는지 정하지 않았습니다. 통신사의 사례에서 법원은, 비밀유지를 정한 규정이 없으면 공개를 거부한 것을 위법하다고 보았고, 비밀유지 규정이 있으면 거부를 허용했습니다.',
  'kasl.retention.visibility.SHOWN': '표시',
  'kasl.retention.visibility.SHOWN.help':
    '본인이 열람하면 "제3자 제공 현황"에 이 제공이 표시됩니다.',
  'kasl.retention.visibility.HIDDEN': '숨김',
  'kasl.retention.visibility.HIDDEN.help':
    '숨기는 법적 근거(비밀유지를 정한 규정)를 꼭 입력합니다.',
  'kasl.retention.field.hiddenBasis': '숨기는 법적 근거',
  'kasl.retention.field.choice.required': '하나를 선택해 주세요.',
  'kasl.retention.provision.scopes.target': '{typeName} {id}번',
  'kasl.retention.provision.scopes.auto':
    '보류 대상({target})은 대상 정보주체에 자동으로 들어갑니다. 함께 넘긴 다른 정보주체가 있으면 대상 정보주체에 추가합니다.',
  'kasl.retention.provision.scopes.content':
    '보류 대상이 글 같은 콘텐츠라 정보주체가 아닙니다. 넘긴 자료에 있는 정보주체를 대상 정보주체로 기록합니다.',
  'kasl.retention.provision.save': '제공한 자료 추가',
  'kasl.retention.provision.saved': '수사기관에 제공한 자료를 추가했습니다.',
  'kasl.retention.access.caption': '이 보류에 이어진 열람 요구',
  'kasl.retention.access.summary':
    '받은 날, 받은 경로, 처리 상태와 정보주체 요구 기록으로 가는 링크를 표시합니다.',
  'kasl.retention.access.empty': '이어진 열람 요구가 없습니다.',
  'kasl.retention.access.column.state': '처리 상태',
  'kasl.retention.access.column.record': '요구 기록',
  'kasl.retention.access.open': '정보주체 요구에서 보기',
  'kasl.retention.access.closedElsewhere': '정보주체 요구 화면에서 결과를 알리고 종결했습니다.',
  'kasl.retention.field.requestedOn.help':
    '10일 기한을 받은 날부터 셉니다. 늦게 입력하더라도 받은 날은 실제 날짜 그대로 입력합니다.',
  'kasl.retention.field.accessChannel': '받은 경로',
  'kasl.retention.field.accessChannel.help': '수집한 창구와 같은 방법으로도 요구를 받아야 합니다.',
  'kasl.retention.field.accessChannel.help.more': '경로별로 처리를 돌아볼 때 사용합니다.',
  'kasl.retention.field.accessChannel.help.basis.article': '제41조 ② 제2호',
  'kasl.retention.field.accessChannel.help.basis.summary':
    '정당한 사유가 없으면 최소한 개인정보를 수집한 창구나 방법과 같은 방법으로 열람을 요구할 수 있게 해야 합니다.',
  'kasl.retention.accessChannel.ONLINE': '홈페이지',
  'kasl.retention.accessChannel.EMAIL': '이메일',
  'kasl.retention.accessChannel.PHONE': '전화',
  'kasl.retention.accessChannel.LETTER': '우편·팩스',
  'kasl.retention.accessChannel.VISIT': '방문',
  'kasl.retention.accessChannel.OTHER': '그 밖의 경로',
  'kasl.retention.accessChannel.UNRECORDED': '기록하지 않음',
  'kasl.retention.provision.ledger':
    '여기서 기록한 제공은 제공 기록·대장에도 같은 행으로 남습니다. 대장에서 수정할 수 있습니다.',
  'kasl.retention.field.recipientContact': '받은 곳의 연락처',
  'kasl.retention.field.recipientContact.help':
    '선택 항목입니다. 담당자의 직통 번호 같은 업무 연락처를 입력해 두면 나중에 제공 사실을 확인할 때 사용합니다.',
  'kasl.retention.field.purpose': '제공 목적',
  'kasl.retention.field.purpose.help':
    '수사기관이 요청서에 밝힌 목적을 입력합니다. 대장에 꼭 기재하는 항목입니다. 예: 요청서에 기재된 ○○ 사건의 수사',
  'kasl.retention.field.items.help':
    '본인이 열람을 요구하면 이 항목이 표시될 수 있으니 개인정보 원문이 아니라 항목 이름과 기간을 입력합니다. 대장에 꼭 기재하는 항목입니다.',
  'kasl.retention.field.provisionBasis': '근거(개인정보 보호법 제18조 제2항)',
  'kasl.retention.field.provisionBasis.help':
    '영장 없이 목적 외로 제공할 수 있는 것은 「개인정보 보호법」 제18조 제2항의 경우뿐입니다. 5호부터 9호까지(7호 범죄 수사 포함)는 공공기관에만 적용되어 목록에 없습니다. 요청서가 7호를 들었더라도 2호 등 다른 근거가 있어야 합니다.',
  'kasl.retention.field.provisionBasis.help.basis.article': '제18조 ②',
  'kasl.retention.field.provisionBasis.help.basis.summary':
    '정보주체의 별도 동의, 다른 법률의 특별한 규정 등 각 호에 해당할 때만 목적 외로 이용하거나 제3자에게 제공할 수 있고, 제5호부터 제9호까지는 공공기관만 해당합니다.',
  'kasl.retention.field.limitationRequest': '받는 곳에 요청한 제한·조치',
  'kasl.retention.field.limitationRequest.help':
    '영장 없이 제공하면 받는 곳에 이용 목적·방법의 제한이나 안전성 확보에 필요한 조치를 요청해야 합니다. 요청한 내용과 문서 번호를 입력합니다.',
  'kasl.retention.field.limitationRequest.help.basis.article': '제18조 ⑤',
  'kasl.retention.field.limitationRequest.help.basis.summary':
    '목적 외로 제3자에게 제공하면 제공받는 자에게 이용 목적·방법 등을 제한하거나 안전성 확보에 필요한 조치를 마련하도록 요청해야 합니다.',
  'kasl.retention.detail.title': '{target} 보류',
  'kasl.retention.detail.pageTitle': '법적 보류 상세',
  'kasl.retention.detail.notFound':
    '없는 보류입니다. 주소가 맞는지 확인하거나 법적 보류 목록에서 찾아 주세요.',
  'kasl.retention.detail.period': '보류할 기록의 기간',
  'kasl.retention.access.add': '열람 요구 추가',
  'kasl.retention.access.edit': '열람 요구 기록 수정',
  'kasl.retention.access.dialog':
    '보류 대상 본인에게서 받은 개인정보 열람 요구를 기록합니다. 요구를 받은 날부터 10일 안에 본인에게 답해야 합니다.',
  'kasl.retention.access.oneAtATime':
    '아직 답하지 않은 열람 요구가 있습니다. 본인에게 답했으면 그 요구의 [열람 요구 기록 수정]에서 답한 날을 입력해 주세요. 답한 날을 저장하면 새 열람 요구를 추가할 수 있습니다.',
  'kasl.retention.provision.add': '제공한 자료 추가',
  'kasl.retention.provision.new': '수사기관에 제공한 자료 추가',
  'kasl.retention.provision.new.help':
    '영장이나 임의제출로 수사기관에 제공한 자료를 기록합니다. 본인이 개인정보 열람을 요구했을 때 "제3자 제공 현황"에 이 제공을 표시할지도 함께 선택합니다.',
  'kasl.retention.provision.notForOther':
    '근거가 "기타"인 보류에는 수사기관에 제공한 자료를 추가하지 않습니다.',
  'kasl.retention.detail.none': '없음',
  'kasl.retention.detail.logScope': '{from} ~ {to}',
  'kasl.retention.add.check': '보관할 내용 확인',
  'kasl.retention.preview.title': '등록하면 따로 보관할 내용',
  'kasl.retention.preview.lead':
    '이 보류를 등록하는 순간 아래 내용을 그때 그대로 따로 보관합니다. 확인한 뒤 [보류 등록]을 누릅니다.',
  'kasl.retention.preview.count': '{typeName} {count}건',
  'kasl.retention.preview.files': '함께 보관할 파일 {count}개({size})',
  'kasl.retention.preview.noFiles': '함께 보관할 파일 없음',
  'kasl.retention.preview.why':
    '영장·명령이나 법령이 보존하라고 한 정보가 나중에 수정되거나 삭제되어도 남도록 지금 내용을 따로 보관합니다. 등록한 뒤에 수정하거나 새로 작성한 것은 보관하지 않으니, 필요하면 그때 새 보류를 등록합니다.',
  'kasl.retention.preview.why.more':
    '따로 보관한 내용은 운영 데이터와 나눠 두고(파일은 암호화) 최고관리자만 보류 상세에서 열 수 있으며, 열 때마다 기록됩니다. 보류가 끝나면(해제·만료) 바로 파기합니다. 보류 중에 만든 백업에는 백업 보관 기간 동안 남았다가 삭제됩니다.',
  'kasl.retention.snapshot.title': '보관한 사본',
  'kasl.retention.snapshot.help':
    '보류를 등록한 {at}의 내용을 그대로 따로 보관했습니다. 그 뒤에 수정하거나 삭제한 것은 반영되지 않습니다. 열 때마다 감사 로그와 개인정보 열람 기록에 남습니다.',
  'kasl.retention.snapshot.help.more':
    '최고관리자만 볼 수 있습니다. 보류가 끝나면(해제·만료) 바로 파기하고 파기 기록에 남깁니다. 수사기관에 제출할 때는 아래 "수사기관 제출용 내보내기"를 사용합니다.',
  'kasl.retention.snapshot.loadFailed': '보관한 사본의 목록을 불러오지 못했습니다.',
  'kasl.retention.snapshot.empty': '보관한 사본이 없습니다.',
  'kasl.retention.snapshot.destroyed': '보류가 끝나 보관한 사본을 파기했습니다.',
  'kasl.retention.snapshot.caption': '보관한 사본',
  'kasl.retention.snapshot.summary': '모두 {count}건. 내용은 [열기]를 눌러야 표시됩니다.',
  'kasl.retention.snapshot.column.via': '보관한 이유',
  'kasl.retention.snapshot.via.DIRECT': '보류 대상',
  'kasl.retention.snapshot.via.MEMBER': '보류한 회원이 작성한 것',
  'kasl.retention.snapshot.column.capturedAt': '보관 일시',
  'kasl.retention.snapshot.column.size': '크기',
  'kasl.retention.snapshot.size': '항목 {fields}개, 파일 {files}개({bytes})',
  'kasl.retention.snapshot.column.access': '열람',
  'kasl.retention.snapshot.access.normal': '사유 없이 열람',
  'kasl.retention.snapshot.access.restricted': '열람 제한: 사유 필요',
  'kasl.retention.snapshot.column.open': '내용',
  'kasl.retention.snapshot.open': '열기',
  'kasl.retention.snapshot.open.named': '{target}의 보관한 내용 열기',
  'kasl.retention.snapshot.reason':
    '불법촬영물 등 신고로 열람을 제한한 내용입니다. 여는 사유를 입력해 주세요. 사유와 연 사람이 감사 로그에 남고, 그림은 처음에 흐리게 표시됩니다.',
  'kasl.retention.snapshot.restricted.title.short': '열람을 제한한 사본',
  'kasl.retention.snapshot.restricted.title': '열람을 제한한 사본이 있습니다',
  'kasl.retention.snapshot.restricted':
    '불법촬영물 등 신고로 삭제한 글의 사본입니다. 이런 촬영물은 가지고 있거나 보는 것만으로도 죄가 될 수 있습니다. 사유를 입력해야 열리고, 그림은 처음에 흐리게 표시됩니다. 수사기관에 제출할 때는 아래 "수사기관 제출용 내보내기"만 사용합니다.',
  'kasl.retention.snapshot.restricted.basis.article': '제14조 ④',
  'kasl.retention.snapshot.restricted.basis.summary':
    '불법으로 촬영한 촬영물이나 그 복제물을 소지·구입·저장하거나 시청한 사람은 3년 이하의 징역 또는 3천만원 이하의 벌금에 처합니다.',
  'kasl.retention.snapshot.opened.title': '{target}의 보관한 내용',
  'kasl.retention.snapshot.opened.help': '{at}에 보관한 그대로입니다.',
  'kasl.retention.snapshot.opened.close': '내용 닫기',
  'kasl.retention.snapshot.record.help':
    '시스템에 저장된 형식 그대로의 기록입니다. 항목 이름이 영문으로 기재되어 있고, 제출용 파일에도 이대로 들어갑니다.',
  'kasl.retention.snapshot.files': '보관한 파일',
  'kasl.retention.snapshot.file.open': '파일 열기',
  'kasl.retention.snapshot.file.open.named': '{name} 파일 열기',
  'kasl.retention.snapshot.file.imageAlt': '보관한 파일 {name}',
  'kasl.retention.snapshot.file.notImage':
    '그림이 아닌 파일이라 화면에 표시되지 않습니다. 다운로드해 확인해 주세요.',
  'kasl.retention.snapshot.file.drawFailed':
    '이 그림은 화면에 그리지 못했습니다. 원본을 꼭 확인해야 할 때만 다운로드해 주세요.',
  'kasl.retention.snapshot.file.save': '파일 다운로드',
  'kasl.retention.snapshot.file.blurred':
    '흐리게 표시하고 있습니다. 원본을 꼭 확인해야 할 때만 눌러 주세요.',
  'kasl.retention.snapshot.file.reveal': '원본 보기',
  'kasl.retention.snapshot.file.close': '파일 닫기',
  'kasl.retention.snapshot.export.title': '수사기관 제출용 내보내기',
  'kasl.retention.snapshot.export.description':
    '보관한 사본 전체(항목과 파일)를 목록(manifest.json: 보류 번호·근거 번호, 보관 일시, 파일마다의 SHA-256, 내보낸 일시와 관리자, 사유)과 함께 ZIP 하나로 다운로드합니다. 내보낸 기록이 감사 로그와 개인정보 다운로드 기록에 남습니다.',
  'kasl.retention.snapshot.export.download': 'ZIP 다운로드',
  'kasl.retention.snapshot.export.reason':
    '내보내는 사유를 입력해 주세요(예: ○○경찰서 공문 2026-123호에 따른 제출).',
  'kasl.retention.snapshot.export.done': '{name}을(를) 다운로드했습니다.',
  'kasl.retention.accessResponse.title': '개인정보 열람 요구에 답변할 때 추가하는 안내 문구',
  'kasl.retention.accessResponse.help.right':
    '개인정보 보호법 제35조에 따라 누구나 자신의 개인정보를 이 사이트가 어떻게 보관하고 있고 누구에게 제공했는지 보여 달라고 요구할 수 있습니다(개인정보 열람 요구). 요구하는 방법은 이 사이트의 개인정보 처리방침에서 안내합니다.',
  'kasl.retention.accessResponse.help.secrecy':
    '한편 수사기관은 수사를 위해 개인정보의 제공이나 보존을 요청할 수 있고, 법에 따라 그 사실을 외부에 알리면 안 되는 경우가 있습니다(예: 형사소송법 제215조의2 제8항).',
  'kasl.retention.accessResponse.help':
    '이 설정은 법에 따라 수사기관에 제공하거나 보존한 내역을 당사자에게 숨겨야 할 때를 대비해, 개인정보 열람 요구에 대한 답변과 개인정보 처리방침에 아래 안내 문구를 어떻게 표시할지 정합니다.',
  'kasl.retention.accessResponse.help.basis.article': '제42조 ②',
  'kasl.retention.accessResponse.help.basis.summary':
    '열람을 연기하거나 거절하려면 열람 요구를 받은 날부터 10일 안에 연기·거절의 사유와 이의제기 방법을 통지서로 알려야 합니다.',
  'kasl.retention.accessResponse.notice': '안내 문구',
  'kasl.retention.accessResponse.choice': '안내 문구를 표시하는 방법',
  'kasl.retention.accessResponse.INCLUDE': '위 안내 문구를 누구에게나 항상 안내합니다',
  'kasl.retention.accessResponse.INCLUDE.help':
    '개인정보 열람을 요구한 사람에게 답변할 때, 숨긴 내역이 있든 없든 항상 위 안내 문구를 표시합니다.\n개인정보 처리방침에도 같은 내용을 표시합니다.\n장점: 모두에게 같은 문구를 안내하므로, 당사자가 수사 사실을 알아채기 어렵습니다.\n단점: 숨긴 내역이 없는 사람도 숨겨진 내역이 있다고 오해할 수 있습니다.',
  'kasl.retention.accessResponse.OMIT': '위 안내 문구를 숨긴 내역이 있는 사람에게만 안내합니다',
  'kasl.retention.accessResponse.OMIT.help':
    '개인정보 열람을 요구한 사람에게 답변할 때, 숨긴 내역이 있는 경우에만 위 안내 문구를 표시합니다.\n장점: 숨긴 내역이 없는 사람은 안내 문구를 받지 않으므로 오해할 일이 없습니다.\n단점: 당사자만 안내 문구를 받으므로, 수사 사실을 알아챌 수 있습니다.',
  'kasl.retention.accessResponse.undecided':
    '아직 정하지 않았습니다. 정해야 초안 작성 도우미로 개인정보 처리방침 초안을 만들 수 있습니다.',
  'kasl.retention.accessResponse.places.auto':
    '자동으로 들어가는 곳: 새로 만드는 개인정보 처리방침 초안, 회원의 "내 정보" 화면(회원 기능이 있는 사이트)',
  'kasl.retention.accessResponse.places.manual':
    '직접 입력할 곳: 이메일이나 서면으로 보내는 답변(위 문구를 복사해 붙입니다)',
  'kasl.retention.accessResponse.text.edit': '안내 문구 수정',
  'kasl.retention.accessResponse.text.cancel': '수정 취소',
  'kasl.retention.accessResponse.text.help': '이의를 제기하는 방법을 함께 기재해 주세요.',
  'kasl.retention.accessResponse.text.reset': '기본 문구로 되돌리기',
  'kasl.retention.accessResponse.text.required':
    '문구를 입력해 주세요. 기본 문구를 사용하려면 [기본 문구로 되돌리기]를 눌러 주세요.',
  'kasl.retention.accessResponse.save': '안내 문구 설정 저장',
  'kasl.retention.accessResponse.saved': '{time}에 안내 문구 설정을 저장했습니다.',
  'kasl.retention.accessResponse.undecidedWarning':
    '개인정보 열람 요구에 답변할 때 추가하는 안내 문구를 어떻게 표시할지 아직 정하지 않았습니다. 보류를 본인에게 숨기는 경우에 대비해 미리 정해 주세요. 정해야 초안 작성 도우미로 개인정보 처리방침 초안을 만들 수 있습니다.',
  'kasl.retention.accessResponse.settingsLink': '사이트 설정의 개인정보 처리방침 탭에서 정하기',
} as const;
