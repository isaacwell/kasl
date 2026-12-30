/** 대시보드의 사이트 공개 준비 문구. 단계의 이름·이유·근거·상태 글은 서버가 푼다(`messages/kasl/launch.properties`) */
export const koLaunch = {
  'kasl.launch.title': '사이트 공개 준비',
  'kasl.launch.description':
    '방문자에게 개인정보를 받기 전에 끝낼 일을 차례대로 모았습니다. 끝낸 일은 자동으로 완료로 변경됩니다.',
  'kasl.launch.progress': '{total}단계 가운데 {done}단계 완료',
  'kasl.launch.progressLabel': '사이트 공개 준비의 진행',
  'kasl.launch.deferredCount': '연기한 일 {count}건',
  'kasl.launch.stepNumber': '{number}단계',
  'kasl.launch.next': '다음 할 일',
  'kasl.launch.go': '하러 가기',
  'kasl.launch.goOf': '{label} 하러 가기',
  'kasl.launch.defer': '나중에 하기',
  'kasl.launch.deferOf': '{label} 나중에 하기',
  'kasl.launch.resume': '다시 할 일로',
  'kasl.launch.resumeOf': '{label} 다시 할 일로',
  'kasl.launch.deferredBy': '{date} {name} 님이 연기함',
  'kasl.launch.cannotDefer': '법이 정한 일이라 연기할 수 없습니다.',
  'kasl.launch.basis': '근거: {basis}',
  'kasl.launch.deferredTitle': '연기한 일',
  'kasl.launch.collapsed': '사이트 공개 준비: 연기한 일 {count}건',
  'kasl.launch.expand': '펴기',
  'kasl.launch.collapse': '접기',
  'kasl.launch.deferred': '{label}을(를) 연기했습니다. 아래 "연기한 일"에 남습니다.',
  'kasl.launch.resumed': '{label}을(를) 다시 할 일로 옮겼습니다.',
  'kasl.launch.failed': '사이트 공개 준비를 불러오지 못했습니다.',
  'kasl.launch.state.DONE': '완료',
  'kasl.launch.state.OPEN': '할 일',
  'kasl.launch.state.WAITING': '기다림',
  'kasl.launch.state.UNKNOWN': '확인하지 못함',
  'kasl.launch.duty.REQUIRED': '법정 의무',
  'kasl.launch.duty.REQUIRED_UNLESS_EXEMPT': '법정 의무, 생략할 수 있는 곳 있음',
  'kasl.launch.duty.RECOMMENDED': '권장',

  // 따라가기 막대: 준비 목록의 [하러 가기]로 들어간 화면 위에 두고, 그 단계를 마치면 다음 할 일로 잇는다
  'kasl.launch.trail.region': '사이트 공개 준비 따라가기',
  'kasl.launch.trail.title': '사이트 공개 준비 {number}/{total}단계',
  'kasl.launch.trail.current': '지금 하는 일: {label}',
  'kasl.launch.trail.remaining': '남은 일: {label}(으)로 가기',
  'kasl.launch.trail.finished': '{label}을(를) 마쳤습니다.',
  'kasl.launch.trail.next': '다음 할 일: {label}(으)로 가기',
  'kasl.launch.trail.allDone': '사이트 공개 준비를 모두 마쳤습니다.',
  'kasl.launch.trail.onlyDeferred': '남은 할 일이 없습니다. 연기한 일 {count}건이 남았습니다.',
  'kasl.launch.trail.noNext':
    '지금 바로 할 수 있는 준비가 없습니다. 기다리는 단계는 준비 목록에서 확인합니다.',
  'kasl.launch.trail.toList': '준비 목록으로',
  'kasl.launch.trail.toDashboard': '대시보드로',
  'kasl.launch.trail.close': '이 안내 닫기',

  // 내부 관리계획의 생략 기록 (안전성 확보조치 기준 제4조 ① 단서)
  'kasl.launch.omission.open': '생략함으로 기록',
  'kasl.launch.omission.openOf': '내부 관리계획 생략함으로 기록',
  'kasl.launch.omission.title': '내부 관리계획을 생략함으로 기록',
  'kasl.launch.omission.help':
    '1만 명 미만의 정보주체의 개인정보를 처리하는 소상공인·개인·단체는 내부 관리계획을 생략할 수 있습니다. 해당하는지는 직접 판단하고, 선택한 사람과 날짜를 기록해 두면 나중에 생략한 근거를 제시할 수 있습니다.',
  'kasl.launch.omission.help.basis.article': '제4조 ① 단서',
  'kasl.launch.omission.help.basis.summary':
    '1만명 미만의 정보주체에 관하여 개인정보를 처리하는 소상공인ㆍ개인ㆍ단체의 경우에는 내부 관리계획의 수립ㆍ시행을 생략할 수 있습니다.',
  'kasl.launch.omission.smallBusiness':
    '소상공인은 소상공인기본법 제2조와 같은 법 시행령 제3조의 소기업으로, 상시 근로자가 5명 미만(광업·제조업·건설업·운수업은 10명 미만)인 곳입니다. 개인정보의 안전성 확보조치 기준 안내서는 소상공인·개인·단체가 아닌 곳(중소기업 등)은 처리하는 정보주체의 수와 관계없이 내부 관리계획을 세워야 한다고 합니다.',
  'kasl.launch.omission.mustWrite':
    '소상공인이 아닌 기업(중소기업·중견기업·대기업)은 정보주체 수와 관계없이 내부 관리계획을 세워야 합니다(안내서 143페이지).',
  'kasl.launch.omission.recommend':
    '생략할 수 있어도 내부 관리계획을 세우기를 권장합니다. 지켜야 할 안전조치와 교육을 한 문서로 정리해 두면 담당자가 변경되거나 점검할 때 누락하지 않습니다.',
  'kasl.launch.omission.panel.title': '내부 관리계획을 생략할 수 있는 곳',
  'kasl.launch.omission.badge': '생략함',
  'kasl.launch.omission.recordedBy': '{date} {name} 님이 기록했습니다(구분: {entity}).',
  'kasl.launch.omission.entity': '운영 주체의 구분',
  'kasl.launch.omission.entity.SMALL_BUSINESS': '소상공인',
  'kasl.launch.omission.entity.INDIVIDUAL': '개인',
  'kasl.launch.omission.entity.ORGANIZATION': '단체',
  'kasl.launch.omission.entity.SMALL_BUSINESS.help':
    '「소상공인기본법」 제2조 ①의 소상공인입니다. 「중소기업기본법」의 소기업 가운데 상시 근로자가 5명 미만(광업·제조업·건설업·운수업은 10명 미만)인 곳입니다(「소상공인기본법 시행령」 제3조 ①). 소기업은 주된 업종의 평균매출액 등이 기준에 맞는 중소기업입니다(「중소기업기본법 시행령」 제8조 ①, 별표 3).',
  'kasl.launch.omission.entity.INDIVIDUAL.help':
    '법령과 안내서에 따로 정한 뜻이 없습니다. 해당하는지는 직접 판단합니다.',
  'kasl.launch.omission.entity.ORGANIZATION.help':
    '법령과 안내서에 따로 정한 뜻이 없습니다. 해당하는지는 직접 판단합니다.',
  'kasl.launch.omission.notice.nonprofitSmallBusiness':
    "소상공인은 영리 기업과 「중소기업기본법」 제2조 ① 제2호~제5호의 사회적기업·협동조합 등 가운데 소기업인 곳입니다. 그 밖의 비영리 법인·단체는 근로자가 적어도 소상공인이 아닙니다. '단체'에 해당하는지 확인해 주세요.",
  'kasl.launch.omission.notice.commercialOther':
    '영리를 목적으로 사업을 하는 곳은 규모에 따라 소상공인, 중소기업, 중견기업, 대기업 가운데 하나입니다. 소상공인이 아닌 기업은 생략할 수 없습니다(안내서 143페이지). 그래도 이 구분에 해당한다고 판단하면 그대로 기록합니다.',
  'kasl.launch.omission.entity.required': '소상공인, 개인, 단체 가운데 하나를 선택해 주세요.',
  'kasl.launch.omission.underTenThousand': '개인정보를 처리하는 정보주체가 1만 명 미만입니다',
  'kasl.launch.omission.underTenThousand.required':
    '처리하는 정보주체가 1만 명 미만일 때만 생략할 수 있습니다.',
  'kasl.launch.omission.remains':
    '생략해도 안전조치(접근 권한 관리, 접속기록 보관·점검 등)와 개인정보취급자 교육의 의무는 그대로입니다.',
  'kasl.launch.omission.submit': '생략함으로 기록',
  'kasl.launch.omission.recorded': '내부 관리계획을 생략함으로 기록했습니다.',
  'kasl.launch.omission.planExists':
    '시행 중이거나 시행을 예약한 내부 관리계획이 있어 생략함으로 기록할 수 없습니다. 그 계획이 적용되며, 이행 점검과 갱신 알림도 계속됩니다.',
  'kasl.launch.omission.planExists.recorded':
    '그 뒤 내부 관리계획을 시행하거나 시행을 예약해, 지금은 생략 기록이 아니라 그 계획이 적용됩니다. 생략 기록은 취소해도 됩니다.',
  'kasl.launch.omission.cancelled.planExists':
    '생략 기록을 취소했습니다. 시행 중이거나 시행을 예약한 내부 관리계획이 그대로 적용됩니다.',
  'kasl.launch.omission.cancel': '생략 기록 취소',
  'kasl.launch.omission.cancelled':
    '생략 기록을 취소했습니다. 내부 관리계획 단계가 다시 할 일이 됩니다.',
} as const;
