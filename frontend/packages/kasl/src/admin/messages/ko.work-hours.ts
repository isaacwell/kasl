/** 근무 시간 외 판정의 기준(근무 시간, 계정별 제외) 화면과 접속기록 점검의 기준 요약 문구 */
export const koWorkHours = {
  'kasl.workHours.title': '근무 시간 외 판정의 기준',
  'kasl.workHours.description':
    '접속기록 점검과 감사 로그의 "근무 시간 외"를 가르는 근무 시간입니다. 요일마다 시작과 끝을 정하고, 근무하지 않는 요일은 쉬는 요일로 둡니다. 공휴일과 자체 휴무일은 휴일 관리에서 정합니다.',
  'kasl.workHours.basis.title': '근무 시간 외 판정이란',
  'kasl.workHours.basis.body':
    '근무 시간 외 판정은 법이 정한 위반 기준이 아니라, 접속기록 점검에서 먼저 확인할 기록을 선택하는 방법입니다. 근무 시간 밖에 접속했다고 해서 위반은 아닙니다. 확인해 보고 유연 근무나 야근처럼 정당한 업무였다면 감사 로그에서 그 기록의 확인 결과에 "정당한 업무"로 남기면 됩니다. 사정을 모르면 그 작업을 한 관리자에게 소명을 요청합니다.',
  'kasl.workHours.basis.law':
    '근무 시간 외의 접속과 다운로드는 접속기록 점검에서 이상 징후로 봅니다. 몇 시부터 몇 시까지인지는 법령이 정하지 않았으므로 실제 근무 시간에 맞게 직접 정합니다.',
  'kasl.workHours.basis.law.basis.article': '제8조 ②',
  'kasl.workHours.basis.law.basis.summary':
    '개인정보취급자의 접속기록과 개인정보 다운로드 상황을 확인·점검하는 주기·방법·사후조치절차 등을 내부 관리계획으로 정하고 이행해야 합니다.',
  'kasl.workHours.basis.law.more':
    '개인정보의 안전성 확보조치 기준 안내서(2026. 11.)는 점검기준의 예로 "업무시간 외 조회 및 다운로드"를 들고, 접속기록 내 비정상 행위의 예로 "출근시간 전, 퇴근시간 후, 새벽시간, 휴무일 등 업무시간 외에 접속한 행위"를 듭니다.',
  'kasl.workHours.basis.noRoster':
    '날마다의 개인별 근무표는 받지 않습니다. 점검만을 위해 직원의 근무 기록이라는 개인정보를 쌓지 않으려는 것입니다. 정해 둔 근무 시간과 다르게 일하는 계정(교대 근무자 등)은 아래의 "판정에서 제외한 계정"에서 추가합니다.',
  'kasl.workHours.otherChecks':
    '근무 시간 외 판정을 비활성화해도 반복 실패, 대량 조회, 새 IP, 해외 IP, 개인정보 다운로드, 패스키 이상은 그대로 봅니다.',

  'kasl.workHours.current.title': '지금 기준',
  'kasl.workHours.current.since': '{at}부터 적용 중입니다.',
  'kasl.workHours.current.initial': '기본값을 적용 중입니다.',
  'kasl.workHours.current.disabled':
    '모든 계정의 근무 시간 외 판정이 비활성화되어 있습니다. 사유: {reason}',
  'kasl.workHours.current.caption': '지금 기준의 요일별 근무 시간',
  'kasl.workHours.column.day': '요일',
  'kasl.workHours.column.time': '근무 시간',
  'kasl.workHours.time': '{start}~{end}',
  'kasl.workHours.dayOff': '쉬는 요일(종일 근무 시간 외)',
  'kasl.workHours.holidays.on': '휴일 관리의 휴일(공휴일·자체 휴무일)은 종일 근무 시간 외입니다.',
  'kasl.workHours.holidays.off': '휴일은 따로 보지 않습니다.',

  'kasl.workHours.form.open': '새 기준 추가',
  'kasl.workHours.form.title': '새 기준 추가',
  'kasl.workHours.form.help':
    '지금 기준을 수정하지 않고 적용 시작일과 함께 새 기준을 추가합니다. 지난 기록은 그때의 기준으로 판정합니다. 오늘을 선택하면 저장하는 즉시, 앞날을 선택하면 그날 0시부터 적용합니다. 판정이 변경되므로 저장할 때 본인 확인을 한 번 더 하고 감사 로그에 남깁니다.',
  'kasl.workHours.effectiveOn': '적용 시작일',
  'kasl.workHours.effectiveOn.help': '오늘부터 1년 안에서 선택합니다.',
  'kasl.workHours.effectiveOn.required': '적용 시작일을 선택해 주세요.',
  'kasl.workHours.neighbors.previous': '이 날짜 직전의 기준: {summary} ({which})',
  'kasl.workHours.neighbors.current': '지금 기준',
  'kasl.workHours.neighbors.currentDefault': '지금 기준, 기본값',
  'kasl.workHours.neighbors.scheduled': '{date}부터 적용 예정',
  'kasl.workHours.neighbors.next':
    '이 기준은 {date}에 적용 예정인 기준이 시작되기 전까지만 적용됩니다.',
  'kasl.workHours.neighbors.duplicate':
    '이 날짜부터 적용하는 기준이 이미 있어 저장할 수 없습니다. 다른 날짜를 선택하거나 이력에서 그 기준을 삭제해 주세요.',
  'kasl.workHours.neighbors.fill': '직전 기준의 값으로 채우기',
  'kasl.workHours.mode': '판정',
  'kasl.workHours.mode.on': '근무 시간 외를 판정합니다',
  'kasl.workHours.mode.off': '모든 계정을 판정하지 않습니다',
  'kasl.workHours.mode.off.help':
    '24시간 운영하는 곳처럼 근무 시간 외라는 구분이 없을 때 선택합니다. 다른 이상 징후는 그대로 봅니다.',
  'kasl.workHours.reason': '판정하지 않는 사유',
  'kasl.workHours.reason.help': '예: 24시간 상담 센터 운영',
  'kasl.workHours.reason.required': '사유를 입력해 주세요.',
  'kasl.workHours.holidaysOff': '휴일(공휴일·자체 휴무일)은 종일 근무 시간 외로 봅니다',
  'kasl.workHours.days': '요일별 근무 시간',
  'kasl.workHours.days.help':
    '하루에 시간대 하나입니다. 시각은 09:00처럼 입력하고, 자정까지 근무하면 끝을 24:00으로 입력합니다. 근무하지 않는 요일은 "근무함"을 해제합니다.',
  'kasl.workHours.day.works': '{day} 근무함',
  'kasl.workHours.day.start': '{day} 시작',
  'kasl.workHours.day.end': '{day} 끝',
  'kasl.workHours.day.invalid': '시각을 09:00처럼 입력해 주세요.',
  'kasl.workHours.day.order': '시작은 끝보다 앞이어야 합니다.',
  'kasl.workHours.save': '새 기준 저장',
  'kasl.workHours.saved': '{date}부터 적용할 기준을 저장했습니다.',

  'kasl.workHours.history.title': '기준 변경 이력',
  'kasl.workHours.history.help':
    '이미 적용된 기준은 삭제할 수 없습니다. 지난 기록의 근무 시간 외 판정이 변경되지 않게 하기 위해서입니다. 아직 적용되지 않은 기준만 삭제할 수 있습니다.',
  'kasl.workHours.history.caption': '근무 시간 기준 변경 이력',
  'kasl.workHours.history.from': '적용 시작',
  'kasl.workHours.history.from.initial': '처음부터',
  'kasl.workHours.history.rule': '기준',
  'kasl.workHours.history.source': '추가한 사람',
  'kasl.workHours.history.source.CONFIG': '시스템(기본값)',
  'kasl.workHours.history.source.ADMIN': '{name}, {at}',
  'kasl.workHours.history.status': '상태',
  'kasl.workHours.history.status.current': '지금 적용 중',
  'kasl.workHours.history.status.scheduled': '적용 예정',
  'kasl.workHours.history.status.past': '지난 기준',
  'kasl.workHours.history.disabled': '판정하지 않음(사유: {reason})',
  'kasl.workHours.history.copy': '이 기준으로 새 기준 추가',
  'kasl.workHours.history.remove': '삭제',
  'kasl.workHours.history.remove.title': '기준 삭제',
  'kasl.workHours.history.remove.body':
    '{at}부터 적용할 기준을 삭제합니다. 다시 사용하려면 새로 추가해야 합니다.',
  'kasl.workHours.history.removed': '{time}에 {at}부터 적용할 기준을 삭제했습니다.',

  'kasl.workHours.summary.time': '{days} {start}~{end}',
  'kasl.workHours.summary.off': '{days} 쉼',
  'kasl.workHours.summary.separator': ', ',
  'kasl.workHours.summary.holidays': '휴일 쉼',
  'kasl.workHours.dayShort.MONDAY': '월',
  'kasl.workHours.dayShort.TUESDAY': '화',
  'kasl.workHours.dayShort.WEDNESDAY': '수',
  'kasl.workHours.dayShort.THURSDAY': '목',
  'kasl.workHours.dayShort.FRIDAY': '금',
  'kasl.workHours.dayShort.SATURDAY': '토',
  'kasl.workHours.dayShort.SUNDAY': '일',
  'kasl.workHours.dayLong.MONDAY': '월요일',
  'kasl.workHours.dayLong.TUESDAY': '화요일',
  'kasl.workHours.dayLong.WEDNESDAY': '수요일',
  'kasl.workHours.dayLong.THURSDAY': '목요일',
  'kasl.workHours.dayLong.FRIDAY': '금요일',
  'kasl.workHours.dayLong.SATURDAY': '토요일',
  'kasl.workHours.dayLong.SUNDAY': '일요일',

  'kasl.workHours.exemptions.title': '판정에서 제외한 계정',
  'kasl.workHours.exemptions.help':
    '정해 둔 근무 시간과 다르게 일하는 계정(교대 근무자, 야간 상담원 등)은 근무 시간 외 판정에서 제외합니다. 저장하면 바로 제외하고, [다시 판정]을 누르면 끝납니다. 지난 기간은 그때 제외했는지로 판정합니다. 제외한 계정도 다른 이상 징후는 그대로 봅니다. 제외와 다시 판정은 본인 확인을 한 번 더 하고 감사 로그에 남깁니다.',
  'kasl.workHours.exemptions.account': '계정',
  'kasl.workHours.exemptions.account.option': '{name}({role})',
  'kasl.workHours.exemptions.account.choose': '선택',
  'kasl.workHours.exemptions.account.required': '계정을 선택해 주세요.',
  'kasl.workHours.exemptions.account.none': '제외할 수 있는 계정이 없습니다.',
  'kasl.workHours.exemptions.reason': '제외 사유',
  'kasl.workHours.exemptions.reason.help': '예: 야간 교대 근무(22:00~07:00)',
  'kasl.workHours.exemptions.reason.required': '제외 사유를 입력해 주세요.',
  'kasl.workHours.exemptions.add': '판정에서 제외',
  'kasl.workHours.exemptions.added': '{time}에 {name} 계정을 근무 시간 외 판정에서 제외했습니다.',
  'kasl.workHours.exemptions.caption': '판정에서 제외한 계정',
  'kasl.workHours.exemptions.empty': '판정에서 제외한 계정이 없습니다.',
  'kasl.workHours.exemptions.open': '판정에서 제외할 계정 추가',
  'kasl.workHours.exemptions.startedAt': '제외한 일시',
  'kasl.workHours.exemptions.endedAt': '다시 판정한 일시',
  'kasl.workHours.exemptions.by': '{at}({name})',
  'kasl.workHours.exemptions.ongoing': '제외 중',
  'kasl.workHours.exemptions.end': '다시 판정',
  'kasl.workHours.exemptions.ended':
    '{time}에 {name} 계정의 제외를 끝냈습니다. 지금부터 다시 판정합니다.',

  'kasl.workHours.link': '근무 시간 기준',
  'kasl.workHours.link.help': '요일별 근무 시간과 판정에서 제외한 계정을 정합니다.',
  'kasl.review.access.workHours': '근무 시간: {summary}.',
  'kasl.review.access.workHours.disabled':
    '모든 계정의 근무 시간 외 판정이 비활성화되어 있습니다(사유: {reason}).',
  'kasl.review.access.workHours.disabledInPeriod':
    '이 기간에 모든 계정의 근무 시간 외 판정을 사용하지 않은 적이 있습니다.',
  'kasl.review.access.workHours.exempted':
    '이 기간에 근무 시간 외 판정에서 제외한 계정이 {count}개 있습니다.',
  'kasl.review.access.workHours.changed':
    '이 기간에 근무 시간 기준이 변경되었습니다. 변경되기 전의 기록은 그때의 기준으로 판정했습니다.',
} as const;
