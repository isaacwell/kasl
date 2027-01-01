/** 정보주체 찾기 부품의 문구. 회원 번호 같은 내부 번호 대신 이름표로 찾아 고른다 */
export const koDataSubjects = {
  'kasl.dataSubjects.open': '{kind} 찾기',
  'kasl.dataSubjects.open.any': '정보주체 찾기',
  'kasl.dataSubjects.kinds.failed':
    '선택할 수 있는 종류를 불러오지 못했습니다. 화면을 새로 고쳐 주세요.',
  'kasl.dataSubjects.kinds.none': '이 사이트에는 여기서 선택할 수 있는 정보주체 종류가 없습니다.',
  'kasl.dataSubjects.query.short': '검색어를 두 글자 이상 입력해 주세요.',
  'kasl.dataSubjects.column.member': '닉네임',
  'kasl.dataSubjects.column.name': '이름',
  'kasl.dataSubjects.column.email': '이메일',
  'kasl.dataSubjects.column.content': '댓글 내용',
  'kasl.dataSubjects.column.joined': '가입일',
  'kasl.dataSubjects.column.submitted': '제출일',
  'kasl.dataSubjects.column.written': '작성일',
  'kasl.dataSubjects.query.help':
    '닉네임은 일부만 입력해도 찾습니다. 이메일과 전화번호, 문의를 보낸 사람의 이름은 전체를 정확히 입력해 주세요.',
  'kasl.dataSubjects.query.help.more':
    '두 글자 이상 입력합니다. 회원은 숫자만 입력하면 회원 번호로도 찾습니다. 전화번호의 하이픈은 있어도 없어도 됩니다. 비회원 댓글은 닉네임과 결과에 표시되는 본문 앞부분에서 찾고, 문의 내용에서는 찾지 않습니다. 결과에는 이메일 일부만 표시됩니다. 검색 결과를 확인할 때마다 개인정보 열람으로 기록되고, 검색어는 기록하지 않습니다.',
  'kasl.dataSubjects.status.empty': '검색 결과가 없습니다.',
  'kasl.dataSubjects.status.withdrawn': '탈퇴해 파기된 회원은 찾을 수 없습니다.',
  'kasl.dataSubjects.status.withdrawn.held':
    '탈퇴한 회원에게 넘긴 자료가 보류와 관련 있으면 법적 보류 화면에서 그 보류의 "수사기관에 제공한 자료"에 기록합니다.',
  'kasl.dataSubjects.status.otherKind':
    '지금은 "{kind}"에서만 찾았습니다. 찾는 사람이 없으면 [찾을 종류]를 변경해 다시 검색해 주세요.',
  'kasl.dataSubjects.picked': '선택한 사람',
  'kasl.dataSubjects.picked.count': '선택한 사람 {count}명',
  'kasl.dataSubjects.missing': '파기됨',
  // 종류의 이름을 받기 전에 이름 자리에 쓴다
  'kasl.dataSubjects.kind.loading': '정보주체',
  'kasl.dataSubjects.memberNumber': '회원 {id}번',
  'kasl.dataSubjects.missing.name': '{kind} {id}번',
  'kasl.dataSubjects.loading.name': '{kind} {id}번(이름을 불러오는 중)',
  'kasl.dataSubjects.failed.name': '{kind} {id}번(이름을 불러오지 못함)',
  'kasl.dataSubjects.limit':
    '한 번에 {max}명까지 선택할 수 있습니다. 더 많으면 전체나 조건으로 선택하는 방법을 사용합니다.',
  'kasl.dataSubjects.limit.type':
    '{kind}은(는) {max}명까지 선택할 수 있습니다. 변경하려면 선택한 사람에서 먼저 제외합니다.',

  'kasl.dataSubjects.group.legend': '{kind} 묶음 조건',
  'kasl.dataSubjects.group.help': '조건을 비워 두면 이 종류의 전체입니다.',
  'kasl.dataSubjects.group.any': '전체',
  'kasl.dataSubjects.group.asOf': '명단 기준일',
  'kasl.dataSubjects.group.asOf.help': '이날까지 가입하거나 폼을 제출한 사람으로 명단을 만듭니다.',
  'kasl.dataSubjects.group.asOf.help.more':
    '지난 날을 기준일로 하면 지금 남아 있는 사람 가운데 그날까지 가입하거나 폼을 제출한 사람으로 만듭니다. 그 사이에 탈퇴한 사람은 제외되고, 그 사이에 변경된 상태는 반영되지 않습니다.',
  'kasl.dataSubjects.group.asOf.required': '명단 기준일을 입력해 주세요.',
  'kasl.dataSubjects.group.preview': '인원 미리 보기',
  'kasl.dataSubjects.group.previewing': '인원을 집계하는 중입니다.',
  'kasl.dataSubjects.group.result': '{summary}: {count}명',
  'kasl.dataSubjects.group.failed': '인원을 세지 못했습니다. 잠시 뒤 다시 눌러 주세요.',
} as const;
