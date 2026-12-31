/** 감사 기록의 확인 결과·사유 확인(소명)과 근무 시간 외 판정의 휴일 화면의 문구 */
export const koAuditChecks = {
  'kasl.auditCheck.title': '확인 결과',
  'kasl.auditCheck.help':
    '이 기록을 확인한 결과를 남깁니다. 원래 기록은 변경되지 않고, 입력한 결과는 점검의 근거로 남겨야 하므로 수정하거나 삭제할 수 없습니다. 판단이 변경되면 새 결과를 추가합니다. 이 이력을 연 것도 감사 로그에 남습니다.',
  'kasl.auditCheck.none': '아직 확인 결과가 없습니다.',
  'kasl.auditCheck.history': '확인 이력',
  'kasl.auditCheck.entry.by': '{name}({role})',
  'kasl.auditCheck.entry.result': '{at} 확인 결과',
  'kasl.auditCheck.entry.request': '{at} {name}에게 소명 요청',
  'kasl.auditCheck.entry.explanation': '{at} 소명',
  'kasl.auditCheck.verdict': '판단',
  'kasl.auditCheck.verdict.LEGITIMATE': '정당한 업무',
  'kasl.auditCheck.verdict.MISTAKE': '실수로 열람',
  'kasl.auditCheck.verdict.IMPROPER': '부당한 열람',
  'kasl.auditCheck.verdict.INVESTIGATING': '확인 중',
  'kasl.auditCheck.verdict.required': '판단을 선택해 주세요.',
  'kasl.auditCheck.note': '확인한 내용',
  'kasl.auditCheck.note.help':
    '누구에게 어떻게 확인했는지 입력합니다. 예: 담당 팀장에게 전화로 확인함, 민원 접수 번호 123과 대조함',
  'kasl.auditCheck.note.required': '확인한 내용을 입력해 주세요.',
  'kasl.auditCheck.followUps': '후속 조치',
  'kasl.auditCheck.followUps.help':
    '여러 개 선택할 수 있습니다. 판단이 "확인 중"이면 비워 두고, 정해지면 결과를 새로 입력합니다.',
  'kasl.auditCheck.followUps.later': '아직 정하지 않음',
  'kasl.auditCheck.followUps.required':
    '후속 조치를 하나 이상 선택해 주세요. 아직 정하지 않았으면 판단을 "확인 중"으로 선택해 주세요.',
  'kasl.auditCheck.followUps.noneAlone': '"없음"은 다른 후속 조치와 함께 선택할 수 없습니다.',
  'kasl.auditCheck.followUp.NONE': '없음',
  'kasl.auditCheck.followUp.TRAINING': '교육',
  'kasl.auditCheck.followUp.REVOKE_PERMISSION': '권한 회수',
  'kasl.auditCheck.followUp.SUSPEND_ACCOUNT': '계정 정지',
  'kasl.auditCheck.followUp.REPORT': '신고',
  'kasl.auditCheck.followUp.OTHER': '기타',
  'kasl.auditCheck.followUpOther': '기타 후속 조치의 내용',
  'kasl.auditCheck.followUpOther.help':
    '목록에 없는 조치를 입력합니다. 확인 이력에 남고 수정할 수 없습니다. 예: 업무 분담을 변경해 회원 정보를 보는 사람을 줄임',
  'kasl.auditCheck.followUpOther.required': '"기타"를 선택했으면 그 내용을 입력해 주세요.',
  'kasl.auditCheck.record.title': '확인 결과 기록',
  'kasl.auditCheck.record.help':
    '권한 회수, 계정 정지는 여기서 바로 되지 않습니다. 계정 관리 화면에서 조치한 뒤 그 내역을 여기에 기록합니다.',
  'kasl.auditCheck.record.action': '확인 결과 기록',
  'kasl.auditCheck.saved': '{time}에 확인 결과를 기록했습니다.',
  'kasl.auditCheck.request.title': '소명 요청',
  'kasl.auditCheck.request.help':
    '{name}에게 이 작업을 한 이유를 입력해 달라고 요청합니다. 해당 관리자의 대시보드 "할 일"에 소명 입력이 표시되고, 입력한 소명은 이 이력에 붙습니다. 내부 관리계획의 처리 순서(보고, 사유 확인(소명), 후속 조치)의 사유 확인 단계입니다.',
  'kasl.auditCheck.request.note': '요청 내용',
  'kasl.auditCheck.request.note.help':
    '무엇을 확인하려는지 입력합니다. 예: 밤 11시에 회원 상세를 연 이유',
  'kasl.auditCheck.request.note.required': '요청 내용을 입력해 주세요.',
  'kasl.auditCheck.request.action': '소명 요청',
  'kasl.auditCheck.request.saved': '{time}에 {name}에게 소명을 요청했습니다.',
  'kasl.auditCheck.request.state': '상태',
  'kasl.auditCheck.request.waiting': '소명을 기다리는 중',
  'kasl.auditCheck.request.answered': '{at}에 소명함',
  'kasl.auditCheck.request.unavailable.notAdmin':
    '관리자가 한 일이 아니라서 소명을 요청할 수 없습니다.',
  'kasl.auditCheck.request.unavailable.self':
    '내가 한 일에는 소명을 요청할 수 없습니다. 다른 최고관리자가 확인해야 합니다.',
  'kasl.auditCheck.request.unavailable.selfAlone':
    '내가 한 일에는 소명을 요청할 수 없습니다. 확인할 다른 최고관리자가 없으므로, 직접 확인한 내용과 본인이 확인한 사유(예: 최고관리자가 한 명)를 확인 결과에 입력해 주세요.',
  'kasl.auditCheck.request.unavailable.accountMissing':
    '해당 작업을 한 관리자의 계정이 없어 소명을 요청할 수 없습니다. 직접 확인한 내용을 확인 결과에 입력해 주세요.',
  'kasl.auditCheck.request.unavailable.accountInactive':
    '해당 작업을 한 관리자의 계정이 정지 등으로 로그인할 수 없는 상태라 소명을 요청할 수 없습니다. 직접 확인한 내용을 확인 결과에 입력해 주세요.',
  'kasl.auditCheck.explanation': '소명',
  'kasl.auditCheck.column': '확인 결과',
  'kasl.auditCheck.column.waiting': '소명 대기 {count}건',
  'kasl.auditCheck.filter.offHours': '근무 시간',
  'kasl.auditCheck.filter.offHours.help':
    '근무 시간 밖, 주말, 공휴일과 자체 휴무일의 기록만 봅니다. 기준은 접속기록 점검과 같습니다.',
  'kasl.auditCheck.filter.offHours.only': '근무 시간 외만',
  'kasl.auditCheck.filter.checked': '확인 결과',
  'kasl.auditCheck.filter.checked.yes': '있음',
  'kasl.auditCheck.filter.checked.no': '없음',
  'kasl.auditCheck.filter.verdict': '판단',
  'kasl.auditCheck.filter.verdict.help': '가장 최근에 입력한 확인 결과의 판단으로 찾습니다.',
  'kasl.auditCheck.explanations.title': '소명 요청',
  'kasl.auditCheck.explanations.description':
    '최고관리자가 감사 로그를 확인하다가 내가 한 작업의 이유를 확인하려고 요청한 것입니다. 해당 작업을 한 이유를 입력해 주세요. 입력한 소명은 해당 감사 기록에 붙고, 감사 기록의 일부가 되므로 수정할 수 없습니다.',
  'kasl.auditCheck.explanations.empty': '받은 소명 요청이 없습니다',
  'kasl.auditCheck.explanations.item.open': '{at}에 받은 요청(소명 필요)',
  'kasl.auditCheck.explanations.item.answered': '{at}에 받은 요청(소명함)',
  'kasl.auditCheck.explanations.requestedBy': '요청한 사람',
  'kasl.auditCheck.explanations.what': '내가 한 일',
  'kasl.auditCheck.explanations.note.help':
    '해당 작업을 한 이유와 확인할 수 있는 근거를 입력합니다. 예: 민원 접수 번호 123의 연락처를 확인하려고 열었습니다.',
  'kasl.auditCheck.explanations.note.required': '소명을 입력해 주세요.',
  'kasl.auditCheck.explanations.action': '소명 저장',
  'kasl.auditCheck.explanations.saved': '소명을 저장했습니다.',

  'kasl.holidays.title': '근무 시간 외 판정의 휴일',
  'kasl.holidays.description':
    '접속기록 점검과 감사 로그의 "근무 시간 외"는 정해 둔 근무 시간 밖과 이 휴일입니다. 법정 공휴일과 대체공휴일은 자동으로 추가됩니다. 자체 휴무일, 정부가 정한 임시공휴일, 선거일은 여기서 추가합니다.',
  'kasl.holidays.disabled':
    '지금 근무 시간 기준은 휴일을 근무 시간 외로 보지 않습니다. 변경하려면 근무 시간 외 판정의 기준 화면에서 새 기준을 저장해 주세요.',
  'kasl.holidays.check.due':
    '{year}년 공휴일을 확인해 주세요. 법정 공휴일과 대체공휴일은 자동으로 추가되지만, 선거일과 정부가 정하는 임시공휴일은 자동으로 추가할 수 없습니다. 발표된 날을 [휴일 추가]에서 추가한 뒤 [확인함]을 눌러 주세요. 나중에 새로 정해진 날도 그때 추가합니다.',
  'kasl.holidays.check.action': '확인함',
  'kasl.holidays.check.saved': '{year}년 공휴일을 확인했다고 기록했습니다.',
  'kasl.holidays.check.done': '{year}년 공휴일을 확인했습니다({name}, {at}).',
  'kasl.holidays.add.title': '휴일 추가',
  'kasl.holidays.add.help':
    '추가하거나 삭제하면 근무 시간 외 판정이 변경되므로, 본인 확인을 한 번 더 하고 감사 로그에 남깁니다.',
  'kasl.holidays.date': '날짜',
  'kasl.holidays.date.required': '날짜를 선택해 주세요.',
  'kasl.holidays.date.past':
    '지난 날짜입니다. 그날의 접속기록이 근무 시간 외로 다시 판정됩니다. 오늘 안에만 삭제할 수 있습니다.',
  'kasl.holidays.kind': '종류',
  'kasl.holidays.kind.help':
    '임시공휴일은 정부가 국무회의를 거쳐 지정한 날, 선거일은 대통령·국회의원·지방선거의 선거일입니다.',
  'kasl.holidays.kind.PUBLIC': '법정 공휴일',
  'kasl.holidays.kind.SUBSTITUTE': '대체공휴일',
  'kasl.holidays.kind.ELECTION': '선거일',
  'kasl.holidays.kind.TEMPORARY': '임시공휴일',
  'kasl.holidays.kind.ORGANIZATION': '자체 휴무일',
  'kasl.holidays.name': '이름',
  'kasl.holidays.name.help': '예: 창립기념일, 임시공휴일(정부 지정), 제23대 국회의원 선거일',
  'kasl.holidays.name.required': '이름을 입력해 주세요.',
  'kasl.holidays.add': '휴일 추가',
  'kasl.holidays.added': '{time}에 {date} {name}을(를) 휴일로 추가했습니다.',
  'kasl.holidays.removed': '{time}에 {date} {name}을(를) 휴일에서 삭제했습니다.',
  'kasl.holidays.remove': '삭제',
  'kasl.holidays.remove.title': '휴일 삭제',
  'kasl.holidays.remove.body': '{date} {name}을(를) 휴일 목록에서 삭제합니다.',
  'kasl.holidays.list.title': '휴일 목록',
  'kasl.holidays.list.help':
    '법정 공휴일과 대체공휴일은 오늘부터 내년 말까지의 것을 매일 자동으로 추가합니다(현재 버전은 {last}년까지 계산합니다). 법이 정한 휴일이라 삭제할 수 없습니다. 오늘 이전의 휴일은 추가한 날에만 삭제할 수 있습니다.',
  'kasl.holidays.list.help.basis.article': '제2조, 제3조',
  'kasl.holidays.list.help.basis.summary':
    '관공서의 공휴일(제2조)과, 공휴일이 토요일·일요일이나 다른 공휴일과 겹칠 때 그다음 첫 번째 비공휴일로 정하는 대체공휴일(제3조)을 정합니다.',
  'kasl.holidays.list.help.more':
    '오늘 이전의 휴일을 추가한 날이 지나면 삭제할 수 없게 한 것은 지난 기록의 근무 시간 외 판정이 변경되지 않게 하기 위해서입니다.',
  'kasl.holidays.list.caption': '{year}년 휴일',
  'kasl.holidays.list.none': '{year}년에는 휴일이 없습니다.',
  'kasl.holidays.list.none.thisYear':
    '{year}년의 남은 날에는 휴일이 없습니다. 이 사이트를 시작하기 전에 지난 휴일은 추가하지 않습니다.',
  'kasl.holidays.filter.form': '휴일 목록 검색 조건',
  'kasl.holidays.year': '연도',
  'kasl.holidays.year.value': '{year}년',
  'kasl.holidays.source': '추가한 사람',
  'kasl.holidays.source.KASL': '시스템(자동 추가)',
  'kasl.holidays.source.ADMIN': '{name}, {at}',
  'kasl.holidays.link': '휴일 관리',
  'kasl.holidays.link.help': '공휴일과 자체 휴무일도 근무 시간 외로 셉니다.',

  'kasl.review.anomaly.offHoursPersonalData': '근무 시간 외 개인정보 열람·다운로드',
  'kasl.review.access.offHoursPersonalData.open': '감사 로그에서 확인 결과 입력: 기록 {id}번',
  'kasl.review.access.offHoursPersonalData.openShort': '감사 로그에서 확인',
  'kasl.review.personalData.list': '목록 열람',
  'kasl.review.personalData.view': '상세 열람',
  'kasl.review.personalData.export': '다운로드',
  'kasl.review.records.kind.auditCheck': '감사 기록의 확인 결과',
} as const;
