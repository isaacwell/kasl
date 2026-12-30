/** 침해사고 기록 화면의 문구. 신고할 곳과 의무의 설명은 유출 사고 화면의 문구(`kasl.privacyIncidents.*`)를 함께 사용한다 */
export const koIntrusionIncidents = {
  'kasl.intrusionIncidents.title': '침해사고 기록',
  'kasl.intrusionIncidents.new': '침해사고 등록',
  'kasl.intrusionIncidents.detail.title': '침해사고',
  'kasl.intrusionIncidents.description':
    '해킹, 악성코드 감염, 화면 변조, 서비스 거부 공격 같은 침해사고의 신고, 이용자 통지, 피해구제 사항 제출을 기한과 함께 기록합니다. 최고관리자만 사용할 수 있습니다.',
  'kasl.intrusionIncidents.scope.subject': '침해사고의 뜻',
  'kasl.intrusionIncidents.scope':
    '침해사고는 정보통신망이나 정보시스템을 공격해서 생긴 사고입니다. 설정 실수나 장비 고장처럼 공격 때문이 아닌 장애는 기록하지 않습니다.',
  'kasl.intrusionIncidents.scope.basis.article': '제2조 ① 제7호',
  'kasl.intrusionIncidents.scope.basis.summary':
    '침해사고는 해킹, 컴퓨터바이러스, 논리폭탄, 메일폭탄, 서비스 거부, 고출력 전자기파 등의 방법이나, 정상적인 보호·인증 절차를 우회해 접근할 수 있게 하는 프로그램이나 장치를 설치하는 방법으로 정보통신망이나 관련 정보시스템을 공격하는 행위로 생긴 사태입니다.',
  'kasl.intrusionIncidents.scope.privacy':
    '개인정보가 분실·도난·유출·위조·변조·훼손되었거나 그 가능성이 있으면 유출 사고 대응에도 기록합니다. 정보주체 통지와 개인정보보호위원회 신고를 따로 해야 합니다.',
  'kasl.intrusionIncidents.scope.privacy.link': '유출 사고 대응 보기',
  'kasl.intrusionIncidents.noPersonalData':
    '이 기록에는 이용자의 이름, 연락처 같은 개인정보를 입력하지 않습니다. 몇 명인지, 어떤 종류의 정보인지만 입력합니다.',
  'kasl.intrusionIncidents.retention':
    '종결한 침해사고의 기록은 {years}년이 지나면 자동으로 파기됩니다. 연결한 유출 사고의 기록이 남아 있는 동안에는 함께 보관합니다.',
  'kasl.intrusionIncidents.retention.more':
    '법에 보관 기간이 정해져 있지 않아 사이트를 만들 때 정한 기간을 사용합니다. 변경하려면 사이트 개발자에게 요청합니다.',
  'kasl.intrusionIncidents.list.caption': '침해사고 목록',
  'kasl.intrusionIncidents.list.summary':
    '모두 {total}건. 알게 된 일시가 최근인 것부터 표시됩니다.',
  'kasl.intrusionIncidents.list.empty': '기록한 침해사고가 없습니다.',
  'kasl.intrusionIncidents.list.report.pending': '{hours}시간 남음',
  'kasl.intrusionIncidents.list.report.soon': '1시간도 남지 않음',
  'kasl.intrusionIncidents.list.report.overdue': '신고 기한 지남',
  'kasl.intrusionIncidents.list.notice.pending': '대상, 아직 안 함',
  'kasl.intrusionIncidents.list.relief.pending': '{date}까지 제출',
  'kasl.intrusionIncidents.list.relief.overdue': '제출 기한 지남',
  'kasl.intrusionIncidents.list.relief.none': '해당 없음',
  'kasl.intrusionIncidents.notFound.title': '침해사고를 찾을 수 없습니다',
  'kasl.intrusionIncidents.notFound.body': '주소가 잘못됐거나 없는 침해사고입니다.',
  'kasl.intrusionIncidents.status.OPEN.description':
    '대응 중인 침해사고입니다. 신고, 이용자 통지, 피해구제 사항 제출을 마치고 재발 방지 조치를 입력한 뒤 종결합니다.',
  'kasl.intrusionIncidents.status.CLOSED.description':
    '종결한 침해사고입니다. 수정하려면 종결을 취소합니다.',

  // 등록
  'kasl.intrusionIncidents.new.description':
    '침해사고를 알게 되면 바로 등록합니다. 신고 기한(24시간)을 이 기록의 "알게 된 일시"부터 계산합니다.',
  'kasl.intrusionIncidents.new.guide.title': '아는 것부터 입력합니다',
  'kasl.intrusionIncidents.new.guide.body':
    '원인, 피해 내용, 대응 현황은 등록한 뒤에 입력합니다. 등록해도 과학기술정보통신부나 한국인터넷진흥원에 자동으로 신고되거나 이용자에게 통지되지 않습니다.',
  'kasl.intrusionIncidents.new.fromPrivacy.title': '유출 사고의 내용을 가져왔습니다',
  'kasl.intrusionIncidents.new.fromPrivacy.body':
    '유출 사고 "{title}"의 사고 이름, 알게 된 일시와 경위, 침해사고 신고 기록을 채웠습니다. 등록하면 두 기록이 연결되고, 유출 사고의 침해사고 신고 기록은 이 기록으로 이동됩니다. 연결은 취소할 수 없습니다.',
  'kasl.intrusionIncidents.new.fromPrivacy.unavailable.title':
    '이 유출 사고로 침해사고를 등록할 수 없습니다',
  'kasl.intrusionIncidents.new.fromPrivacy.unavailable.body':
    '이미 침해사고 기록과 연결했거나, 종결했거나, 외부의 불법 접근이 "아니요"인 유출 사고입니다.',
  'kasl.intrusionIncidents.new.fromPrivacy.back': '유출 사고로 돌아가기',
  'kasl.intrusionIncidents.open.action': '침해사고 등록',
  'kasl.intrusionIncidents.opened': '침해사고를 등록했습니다. 신고 기한을 확인해 주세요.',

  // 입력란
  'kasl.intrusionIncidents.field.title': '사고 이름',
  'kasl.intrusionIncidents.field.title.help':
    '목록과 알림에서 사고를 구분하는 이름입니다. 예: 메인 화면 변조',
  'kasl.intrusionIncidents.field.knownAt': '알게 된 일시',
  'kasl.intrusionIncidents.field.knownAt.help':
    '침해사고가 생긴 것을 처음 알게 된 일시입니다. 신고 기한을 이때부터 계산합니다.',
  'kasl.intrusionIncidents.field.knownAt.help.basis.article': '제48조의3 ①',
  'kasl.intrusionIncidents.field.knownAt.help.basis.summary':
    '정보통신서비스 제공자는 침해사고가 발생한 것을 알게 된 때부터 24시간 이내에 과학기술정보통신부장관이나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.intrusionIncidents.field.knownHow': '알게 된 경위',
  'kasl.intrusionIncidents.field.knownHow.help':
    '누가 무엇을 보고 알게 됐는지 입력합니다. 알게 된 일시의 근거로 남깁니다.',
  'kasl.intrusionIncidents.field.occurredNote': '발생 일시',
  'kasl.intrusionIncidents.field.occurredNote.help':
    '침해사고가 생긴 일시를 입력합니다. 정확히 모르면 추정한 기간과 근거를 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.field.cause': '원인',
  'kasl.intrusionIncidents.field.cause.help':
    '어떤 공격이 어떤 경로로 들어왔는지 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.field.damage': '피해 내용',
  'kasl.intrusionIncidents.field.damage.help':
    '어떤 화면, 서버, 정보에 어떤 피해가 있었는지 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.field.response': '대응 현황',
  'kasl.intrusionIncidents.field.response.help':
    '접속 차단, 취약점 보완, 복구처럼 지금까지 한 조치를 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.field.facts.basis.article': '제58조의8 ①, 제58조의9 ②',
  'kasl.intrusionIncidents.field.facts.basis.summary':
    '침해사고의 발생 일시, 원인, 피해 내용과 대응 현황은 과학기술정보통신부장관이나 한국인터넷진흥원에 신고할 내용이고, 이용자에게 통지할 내용이기도 합니다.',
  'kasl.intrusionIncidents.field.prevention': '재발 방지 조치',
  'kasl.intrusionIncidents.field.prevention.help':
    '원인을 분석한 결과와 같은 사고를 방지하려고 한 조치를 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.field.prevention.help.basis.article': '제48조의4 ①',
  'kasl.intrusionIncidents.field.prevention.help.basis.summary':
    '정보통신망을 운영하는 자는 침해사고가 발생하면 원인을 분석하고 그 결과에 따라 피해의 확산 방지를 위해 사고 대응, 복구와 재발 방지에 필요한 조치를 해야 합니다.',

  // 서비스 장애
  'kasl.intrusionIncidents.outage.legend': '서비스 장애',
  'kasl.intrusionIncidents.field.outage': '서비스 장애나 기능 중단이 있었나요?',
  'kasl.intrusionIncidents.field.outage.short': '서비스 장애나 기능 중단',
  'kasl.intrusionIncidents.field.outage.help':
    '침해사고 때문에 사이트나 기능을 이용할 수 없었는지 선택합니다. {hours}시간 이상 이어졌으면 이용자 통지 대상입니다.',
  'kasl.intrusionIncidents.field.outage.help.basis.article': '제58조의9 ① 제1호',
  'kasl.intrusionIncidents.field.outage.help.basis.summary':
    '서비스 장애나 기능 중단이 2시간 이상 이어진 침해사고는 이용자에게 통지해야 하는 침해사고입니다.',
  'kasl.intrusionIncidents.outage.YES': '있음',
  'kasl.intrusionIncidents.outage.NO': '없음',
  'kasl.intrusionIncidents.field.outageFrom': '장애가 시작된 일시',
  'kasl.intrusionIncidents.field.outageFrom.help':
    '이어진 시간을 계산하는 데 사용합니다. 정확히 모르면 추정한 일시를 입력합니다.',
  'kasl.intrusionIncidents.field.outageUntil': '장애가 끝난 일시',
  'kasl.intrusionIncidents.field.outageUntil.help':
    '아직 이어지고 있으면 비워 두고, 끝나면 입력합니다. 종결하기 전에 꼭 입력합니다.',
  'kasl.intrusionIncidents.outage.duration':
    '장애나 기능 중단이 {hours}시간 {minutes}분 이어졌습니다.',
  'kasl.intrusionIncidents.outage.ongoing':
    '장애나 기능 중단이 {hours}시간 {minutes}분째 이어지고 있습니다.',

  // 이용자 정보
  'kasl.intrusionIncidents.impact.legend': '이용자 정보에 미친 영향',
  'kasl.intrusionIncidents.field.userInfoImpact': '이용자 정보에 영향이 있나요?',
  'kasl.intrusionIncidents.field.userInfoImpact.short': '이용자 정보에 미친 영향',
  'kasl.intrusionIncidents.field.userInfoImpact.help':
    '이용자 정보가 분실·도난·유출·변조·훼손·유용되었거나 그 가능성이 있는지 선택합니다. 이용자 통지 대상인지 판단하는 데 사용합니다.',
  'kasl.intrusionIncidents.field.userInfoImpact.help.basis.article': '제58조의9 ① 제2호',
  'kasl.intrusionIncidents.field.userInfoImpact.help.basis.summary':
    '이용자 정보가 분실·도난·유출·변조·훼손·유용되었거나 그 가능성이 있는 침해사고는 이용자에게 통지해야 하는 침해사고입니다.',
  'kasl.intrusionIncidents.impact.NONE': '없음',
  'kasl.intrusionIncidents.impact.NONE.help': '이용자 정보에 영향이 없다고 확인했습니다.',
  'kasl.intrusionIncidents.impact.PERSONAL': '개인정보에 영향이 있음(가능성 포함)',
  'kasl.intrusionIncidents.impact.PERSONAL.help':
    '유출 사고 대응에도 기록합니다. 등록한 뒤의 화면에서 이어서 기록할 수 있습니다.',
  'kasl.intrusionIncidents.impact.OTHER':
    '개인정보가 아닌 이용자 정보에 영향이 있거나 이용자 정보가 유용됨(가능성 포함)',
  'kasl.intrusionIncidents.impact.OTHER.help': '어떤 정보에 어떤 영향이 있는지 꼭 입력합니다.',
  'kasl.intrusionIncidents.impact.UNKNOWN': '확인 중',
  'kasl.intrusionIncidents.impact.UNKNOWN.help':
    '가능성이 있어도 이용자 통지 대상입니다. 종결하기 전에 확인한 결과로 변경합니다.',
  'kasl.intrusionIncidents.field.userInfoNote': '영향의 내용',
  'kasl.intrusionIncidents.field.userInfoNote.help.PERSONAL':
    '유출 사고로 기록하지 않고 종결하려면 그 사유를 꼭 입력합니다. 연결한 유출 사고가 있으면 비워 두어도 됩니다.',
  'kasl.intrusionIncidents.field.userInfoNote.help.OTHER':
    '어떤 이용자 정보인지와 영향을 입력합니다. 이용자 개인의 정보는 입력하지 않습니다.',
  'kasl.intrusionIncidents.field.userInfoNote.help.UNKNOWN':
    '지금까지 확인한 내용을 입력할 수 있습니다. 이용자 개인의 정보는 입력하지 않습니다.',

  // 신고
  'kasl.intrusionIncidents.report.legend': '침해사고 신고',
  'kasl.intrusionIncidents.field.reportStatus': '침해사고 신고',
  'kasl.intrusionIncidents.field.reportStatus.help':
    '과학기술정보통신부나 한국인터넷진흥원에 신고했는지 선택합니다. "아직 안 함"이면 기한과 함께 대시보드와 이메일로 최고관리자에게 알립니다.',
  'kasl.intrusionIncidents.reportStatus.COVERED.help':
    '다른 법률에 따라 이미 침해사고를 통지하거나 신고했습니다. 무엇으로 갈음했는지 꼭 입력합니다. 개인정보 유출 신고는 침해사고 신고와 따로 해야 하므로 갈음한 신고가 아닙니다.',
  'kasl.intrusionIncidents.field.reportedAt': '신고 일시',
  'kasl.intrusionIncidents.field.reportedAt.help':
    '신고를 접수한 일시입니다. 기한 안에 신고했는지와 피해구제 사항의 제출 기한을 이 일시로 계산합니다.',
  'kasl.intrusionIncidents.field.reportNote.REPORTED': '접수번호나 메모',
  'kasl.intrusionIncidents.field.reportNote.PENDING': '신고 메모',
  'kasl.intrusionIncidents.field.reportNote.COVERED': '갈음한 신고',
  'kasl.intrusionIncidents.field.reportNote.NOT_APPLICABLE': '신고하지 않는 사유',
  'kasl.intrusionIncidents.field.reportNote.help.REPORTED':
    '신고한 곳과 접수번호를 입력해 두면 나중에 확인할 수 있습니다.',
  'kasl.intrusionIncidents.field.reportNote.help.PENDING':
    '신고를 준비하면서 남길 내용이 있으면 입력합니다.',
  'kasl.intrusionIncidents.field.reportNote.help.COVERED':
    '어느 법률에 따라 언제 어디에 한 신고나 통지인지 입력합니다.',
  'kasl.intrusionIncidents.field.reportNote.help.NOT_APPLICABLE':
    '침해사고가 아니라고 확인한 근거나, 운영 주체가 정보통신서비스 제공자가 아닌 근거를 입력합니다.',
  'kasl.intrusionIncidents.field.followUpReportNote': '추가 신고 메모',
  'kasl.intrusionIncidents.field.followUpReportNote.help':
    '신고한 뒤에 추가로 확인한 사실은 확인한 때부터 24시간 안에 추가로 신고합니다. 추가 신고한 일시와 내용을 입력합니다.',
  'kasl.intrusionIncidents.field.followUpReportNote.help.basis.article': '제58조의8 ②',
  'kasl.intrusionIncidents.field.followUpReportNote.help.basis.summary':
    '침해사고를 신고한 뒤 침해사고에 관하여 추가로 확인되는 사실이 있으면 확인한 때부터 24시간 이내에 신고해야 합니다.',
  'kasl.intrusionIncidents.field.lateReason': '신고 기한을 넘긴 사유',
  'kasl.intrusionIncidents.field.lateReason.help':
    '알게 된 때부터 24시간이 지난 뒤에 신고했습니다. 늦은 사유를 입력합니다. 이 신고는 법에 기한을 늦출 수 있는 사유가 정해져 있지 않습니다.',

  // 이용자 통지
  'kasl.intrusionIncidents.notice.legend': '이용자 통지',
  'kasl.intrusionIncidents.notice.duty':
    '통지 대상인 침해사고는 지체 없이 이용자에게 알립니다. 며칠 안인지는 법에 정해져 있지 않습니다.',
  'kasl.intrusionIncidents.notice.voluntary':
    '이용자 통지는 이 사이트 운영 주체의 법적 의무가 아닐 수 있지만, 피해를 방지하기 위해 같은 절차로 지체 없이 이용자에게 알립니다.',
  'kasl.intrusionIncidents.notice.target.title': '이용자 통지 대상입니다',
  'kasl.intrusionIncidents.notice.target.OUTAGE':
    '서비스 장애나 기능 중단이 {hours}시간 이상 이어졌습니다(정보통신망법 시행령 제58조의9 ① 제1호).',
  'kasl.intrusionIncidents.notice.target.USER_INFO':
    '이용자 정보에 영향이 있거나 그 가능성이 있습니다(정보통신망법 시행령 제58조의9 ① 제2호).',
  'kasl.intrusionIncidents.notice.noTarget':
    '지금 입력한 내용으로는 서비스 장애나 이용자 정보 때문에 통지할 대상이 아닙니다. 다만 그에 준하는 침해사고로서 이용자 정보보호에 중대한 영향을 미칠 우려가 있으면 통지 대상입니다. 법에 기준이 정해져 있지 않으므로 운영 주체가 판단합니다.',
  'kasl.intrusionIncidents.notice.noTarget.subject': '이용자 통지 대상',
  'kasl.intrusionIncidents.notice.noTarget.basis.article': '제58조의9 ① 제3호',
  'kasl.intrusionIncidents.notice.noTarget.basis.summary':
    '제1호나 제2호에 준하는 침해사고로서 이용자 정보보호에 중대한 영향을 미칠 우려가 있는 침해사고도 이용자에게 통지해야 하는 침해사고입니다.',
  'kasl.intrusionIncidents.notice.items.title': '이용자에게 알릴 내용',
  'kasl.intrusionIncidents.notice.items.what': '침해사고의 발생 일시, 원인, 피해 내용',
  'kasl.intrusionIncidents.notice.items.response': '운영 주체의 대응 현황',
  'kasl.intrusionIncidents.notice.items.users': '피해를 줄이기 위해 이용자가 할 수 있는 방법',
  'kasl.intrusionIncidents.notice.items.relief': '이용자 피해구제 조치의 내용',
  'kasl.intrusionIncidents.notice.items.contact': '피해구제 민원을 담당하는 부서와 연락처',
  'kasl.intrusionIncidents.notice.how':
    '서면, 전화, 전자우편, 문자 등으로 알립니다. 발생 일시, 원인, 피해 내용을 아직 확인하지 못했으면 침해사고가 생긴 사실과 지금까지 확인한 것을 먼저 알리고, 더 확인하면 바로 알립니다. 이용자의 연락처를 알 수 없으면 홈페이지에 30일 이상 게시합니다.',
  'kasl.intrusionIncidents.notice.how.subject': '이용자에게 알리는 방법',
  'kasl.intrusionIncidents.notice.how.basis.article': '제58조의9 ②~⑤',
  'kasl.intrusionIncidents.notice.how.basis.summary':
    '통지할 내용, 확인되지 않은 내용이 있을 때 먼저 알리는 방법, 통지 수단, 연락처를 알 수 없을 때 홈페이지에 30일 이상 게시하는 방법을 정하고 있습니다.',
  'kasl.intrusionIncidents.field.userNoticeStatus': '이용자 통지',
  'kasl.intrusionIncidents.field.userNoticeStatus.help':
    '이용자에게 침해사고를 알렸는지 선택합니다. 통지 대상인데 "아직 안 함"이면 대시보드에 알림이 표시됩니다.',
  'kasl.intrusionIncidents.noticeStatus.NOTIFIED': '통지함',
  'kasl.intrusionIncidents.noticeStatus.NOTIFIED.help': '처음 통지한 일시를 입력합니다.',
  'kasl.intrusionIncidents.noticeStatus.PENDING': '아직 안 함',
  'kasl.intrusionIncidents.noticeStatus.PENDING.help':
    '이용자에게 알린 뒤 처음 통지한 일시를 입력합니다.',
  'kasl.intrusionIncidents.noticeStatus.COVERED': '다른 통지로 갈음함',
  'kasl.intrusionIncidents.noticeStatus.COVERED.help':
    '다른 법률에 따라 이미 침해사고를 통지했습니다. 무엇으로 갈음했는지 꼭 입력합니다.',
  'kasl.intrusionIncidents.noticeStatus.NOT_REQUIRED': '통지 대상 아님',
  'kasl.intrusionIncidents.noticeStatus.NOT_REQUIRED.help':
    '통지 대상이 아니라고 판단한 사유를 꼭 입력합니다.',
  'kasl.intrusionIncidents.notice.covered.title': '개인정보 유출 통지와 다른 점을 확인해 주세요',
  'kasl.intrusionIncidents.notice.covered.body':
    '개인정보 유출 통지는 정보주체에게, 이 통지는 이용자에게 합니다. 이 통지에는 이용자가 할 수 있는 방법, 피해구제 조치의 내용, 피해구제 민원을 담당하는 부서와 연락처가 들어 있어야 합니다. 이 내용을 모두 알렸는지 확인하고, 갈음하는지는 운영 주체가 판단합니다. 유출 통지로 갈음할 수 있는지는 법에 분명하게 정해져 있지 않습니다.',
  'kasl.intrusionIncidents.notice.notRequired.title':
    '통지 대상인데 통지하지 않는 것으로 선택했습니다',
  'kasl.intrusionIncidents.notice.notRequired.provider':
    '통지 대상인 침해사고를 이용자에게 통지하지 않으면 1천만원 이하의 과태료가 부과될 수 있습니다. 통지 대상이 아니라고 본 사유를 구체적으로 입력해 주세요.',
  'kasl.intrusionIncidents.notice.notRequired.voluntary':
    '입력한 내용으로는 통지 대상입니다. 통지하지 않는 사유를 구체적으로 입력해 주세요.',
  'kasl.intrusionIncidents.notice.notRequired.basis.article': '제76조 ④ 제11호의4',
  'kasl.intrusionIncidents.notice.notRequired.basis.summary':
    '침해사고의 발생 사실을 이용자에게 통지하지 않은 자에게는 1천만원 이하의 과태료를 부과합니다.',
  'kasl.intrusionIncidents.field.userNoticedAt': '처음 통지한 일시',
  'kasl.intrusionIncidents.field.userNoticedAt.help':
    '이용자에게 처음 알린 일시입니다. 홈페이지에 게시했으면 게시를 시작한 일시를 입력합니다.',
  'kasl.intrusionIncidents.field.userNoticeNote.NOTIFIED': '통지 내용',
  'kasl.intrusionIncidents.field.userNoticeNote.PENDING': '통지 메모',
  'kasl.intrusionIncidents.field.userNoticeNote.COVERED': '갈음한 통지',
  'kasl.intrusionIncidents.field.userNoticeNote.NOT_REQUIRED': '통지 대상이 아닌 사유',
  'kasl.intrusionIncidents.field.userNoticeNote.help.NOTIFIED':
    '알린 방법과 내용의 요지를 입력합니다. 추가로 통지했으면 그 일시와 내용을, 홈페이지에 게시했으면 주소와 기간을 함께 입력합니다.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.PENDING':
    '통지를 준비하면서 남길 내용이 있으면 입력합니다.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.COVERED':
    '어느 법률에 따라 언제 누구에게 한 통지인지 입력합니다.',
  'kasl.intrusionIncidents.field.userNoticeNote.help.NOT_REQUIRED':
    '나중에 판단한 근거를 확인할 수 있게 구체적으로 입력합니다.',

  // 피해구제 사항 제출
  'kasl.intrusionIncidents.relief.legend': '이용자 피해구제 사항의 제출',
  'kasl.intrusionIncidents.relief.deadline':
    '제출 기한은 {date}입니다. 신고한 날의 다음 날부터 계산해 {days}일째 되는 날입니다.',
  'kasl.intrusionIncidents.relief.covered':
    '다른 신고로 갈음했을 때 언제부터 14일을 계산하는지는 법에 정해져 있지 않아 기한을 표시하지 않습니다. 갈음한 신고를 한 날부터 14일로 보는 것이 안전합니다. 판단과 날짜를 메모에 입력해 주세요.',
  'kasl.intrusionIncidents.field.reliefStatus': '피해구제 사항 제출',
  'kasl.intrusionIncidents.field.reliefStatus.help':
    '과학기술정보통신부장관에게 이용자 피해구제 조치의 내용, 대상과 범위, 결과를 제출했는지 선택합니다. "아직 안 함"이면 대시보드에 알림이 표시됩니다.',
  'kasl.intrusionIncidents.reliefStatus.SUBMITTED': '제출함',
  'kasl.intrusionIncidents.reliefStatus.SUBMITTED.help': '제출한 날짜를 입력합니다.',
  'kasl.intrusionIncidents.reliefStatus.PENDING': '아직 안 함',
  'kasl.intrusionIncidents.reliefStatus.PENDING.help': '제출한 뒤 제출한 날짜를 입력합니다.',
  'kasl.intrusionIncidents.reliefStatus.NOT_SUBMITTED': '제출하지 않음',
  'kasl.intrusionIncidents.reliefStatus.NOT_SUBMITTED.help': '제출하지 않는 사유를 꼭 입력합니다.',
  'kasl.intrusionIncidents.relief.notSubmitted.title': '제출하지 않는 것으로 선택했습니다',
  'kasl.intrusionIncidents.relief.notSubmitted.provider':
    '정보통신서비스 제공자가 이 제출을 하지 않아도 되는 경우는 법에 정해져 있지 않습니다. 제출하지 않는 사유를 구체적으로 입력해 주세요.',
  'kasl.intrusionIncidents.field.reliefSubmittedOn': '제출한 날짜',
  'kasl.intrusionIncidents.field.reliefSubmittedOn.help':
    '기한 안에 제출했는지 확인하는 데 사용합니다.',
  'kasl.intrusionIncidents.field.reliefExtended': '제출 기한 연장',
  'kasl.intrusionIncidents.field.reliefExtended.help':
    '부득이한 사유로 과학기술정보통신부장관에게 신청해 기한을 연장받았는지 선택합니다. 연장받은 기한으로 알림을 계산합니다.',
  'kasl.intrusionIncidents.reliefExtended.none': '연장받지 않음',
  'kasl.intrusionIncidents.reliefExtended.date': '연장받음',
  'kasl.intrusionIncidents.field.reliefExtendedUntil': '연장받은 제출 기한',
  'kasl.intrusionIncidents.field.reliefExtendedUntil.help':
    '원래 기한부터 {days}일 안에서 한 차례만 연장받을 수 있습니다.',
  'kasl.intrusionIncidents.field.reliefNote': '제출 메모',
  'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED': '제출하지 않는 사유',
  'kasl.intrusionIncidents.field.reliefNote.help':
    '제출한 방법이나 접수번호, 갈음한 신고의 날짜처럼 나중에 확인할 내용을 입력합니다.',
  'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED.help':
    '나중에 판단한 근거를 확인할 수 있게 구체적으로 입력합니다.',

  // 저장 전 확인
  'kasl.intrusionIncidents.error.title': '사고 이름을 입력해 주세요.',
  'kasl.intrusionIncidents.error.knownAt':
    '침해사고를 알게 된 일시를 입력해 주세요. 지금이거나 그 전이어야 합니다.',
  'kasl.intrusionIncidents.error.knownHow': '침해사고를 알게 된 경위를 입력해 주세요.',
  'kasl.intrusionIncidents.error.outage': '서비스 장애나 기능 중단이 있었는지 선택해 주세요.',
  'kasl.intrusionIncidents.error.outageFrom':
    '장애가 시작된 일시를 입력해 주세요. 지금이거나 그 전이어야 합니다.',
  'kasl.intrusionIncidents.error.outageUntil':
    '장애가 끝난 일시는 시작된 일시와 지금 사이여야 합니다.',
  'kasl.intrusionIncidents.error.userInfoImpact': '이용자 정보에 영향이 있는지 선택해 주세요.',
  'kasl.intrusionIncidents.error.userInfoNote':
    '어떤 이용자 정보에 어떤 영향이 있는지 입력해 주세요.',
  'kasl.intrusionIncidents.error.reportStatus': '침해사고를 신고했는지 선택해 주세요.',
  'kasl.intrusionIncidents.error.reportedAt':
    '신고 일시를 입력해 주세요. 알게 된 일시와 지금 사이여야 합니다.',
  'kasl.intrusionIncidents.error.reportNote.COVERED': '갈음한 신고가 무엇인지 입력해 주세요.',
  'kasl.intrusionIncidents.error.reportNote.NOT_APPLICABLE': '신고하지 않는 사유를 입력해 주세요.',
  'kasl.intrusionIncidents.error.lateReason': '신고 기한을 넘긴 사유를 입력해 주세요.',
  'kasl.intrusionIncidents.error.userNoticeStatus': '이용자에게 통지했는지 선택해 주세요.',
  'kasl.intrusionIncidents.error.userNoticedAt':
    '이용자에게 처음 통지한 일시를 입력해 주세요. 알게 된 일시와 지금 사이여야 합니다.',
  'kasl.intrusionIncidents.error.userNoticeNote.COVERED': '갈음한 통지가 무엇인지 입력해 주세요.',
  'kasl.intrusionIncidents.error.userNoticeNote.NOT_REQUIRED':
    '통지 대상이 아니라고 본 사유를 입력해 주세요.',
  'kasl.intrusionIncidents.error.reliefSubmittedOn':
    '제출한 날짜를 입력해 주세요. 신고한 날과 오늘 사이여야 합니다.',
  'kasl.intrusionIncidents.error.reliefExtendedUntil':
    '연장받은 제출 기한을 입력해 주세요. {from}부터 {until} 사이여야 합니다.',
  'kasl.intrusionIncidents.error.reliefNote': '제출하지 않는 사유를 입력해 주세요.',

  // 상세
  'kasl.intrusionIncidents.clock.title': '해야 할 일과 기한',
  'kasl.intrusionIncidents.clock.report.remaining': '기한까지 {hours}시간 남았습니다.',
  'kasl.intrusionIncidents.clock.report.soon': '기한까지 1시간이 남지 않았습니다.',
  'kasl.intrusionIncidents.clock.report.pending': '아직 신고하지 않았습니다',
  'kasl.intrusionIncidents.clock.report.overdue': '신고 기한이 지났습니다. 바로 신고해 주세요',
  'kasl.intrusionIncidents.clock.report.done': '{at}에 신고했습니다',
  'kasl.intrusionIncidents.clock.report.late': '{at}에 신고했습니다. 기한을 넘겼습니다',
  'kasl.intrusionIncidents.clock.notice.pending': '통지 대상인데 아직 이용자에게 알리지 않았습니다',
  'kasl.intrusionIncidents.clock.notice.none': '아직 통지하지 않음으로 기록했습니다',
  'kasl.intrusionIncidents.clock.notice.elapsed':
    '침해사고를 알게 된 때부터 {hours}시간이 지났습니다.',
  'kasl.intrusionIncidents.clock.notice.done': '{at}에 이용자에게 처음 알렸습니다',
  'kasl.intrusionIncidents.clock.relief.before':
    '침해사고를 신고하면 그날부터 {days}일 안에 제출합니다',
  'kasl.intrusionIncidents.clock.relief.notApplicable':
    '신고하지 않는 침해사고라 제출할 것이 없습니다',
  'kasl.intrusionIncidents.clock.relief.deadline': '제출 기한: {date}까지',
  'kasl.intrusionIncidents.clock.relief.extended': '연장받은 제출 기한: {date}까지',
  'kasl.intrusionIncidents.clock.relief.pending': '아직 제출하지 않았습니다',
  'kasl.intrusionIncidents.clock.relief.overdue': '제출 기한이 지났습니다. 바로 제출해 주세요',
  'kasl.intrusionIncidents.clock.relief.done': '{date}에 제출했습니다',
  'kasl.intrusionIncidents.clock.relief.late': '{date}에 제출했습니다. 기한을 넘겼습니다',
  'kasl.intrusionIncidents.section.info': '사고 정보',
  'kasl.intrusionIncidents.section.records': '신고, 통지, 제출 기록',
  'kasl.intrusionIncidents.edit': '기록 수정',
  'kasl.intrusionIncidents.edit.title': '침해사고 기록 수정',
  'kasl.intrusionIncidents.edit.save': '저장',
  'kasl.intrusionIncidents.saved': '침해사고 기록을 저장했습니다.',
  'kasl.intrusionIncidents.missing': '아직 입력하지 않음',

  // 연결한 유출 사고
  'kasl.intrusionIncidents.section.privacy': '연결한 유출 사고',
  'kasl.intrusionIncidents.privacy.none': '연결한 유출 사고가 없습니다.',
  'kasl.intrusionIncidents.privacy.help':
    '개인정보가 분실·도난·유출·위조·변조·훼손되었거나 그 가능성이 있으면 유출 사고 대응에 이어서 기록합니다. 유출을 알게 된 일시와 유출 대상은 그 화면에서 새로 입력합니다.',
  'kasl.intrusionIncidents.privacy.needed.title': '유출 사고도 기록해 주세요',
  'kasl.intrusionIncidents.privacy.needed.body':
    '개인정보에 영향이 있다고 입력했지만 연결한 유출 사고가 없습니다. 정보주체에게 72시간 안에 통지해야 할 수 있으므로 유출 사고 대응에 바로 기록해 주세요.',
  'kasl.intrusionIncidents.privacy.start': '유출 사고 대응에 이어서 기록',

  // 종결
  'kasl.intrusionIncidents.close.title': '침해사고 종결',
  'kasl.intrusionIncidents.close.help':
    '신고, 이용자 통지, 피해구제 사항 제출과 재발 방지 조치를 마치면 종결합니다. 종결한 기록은 종결을 취소하기 전에는 수정할 수 없습니다.',
  'kasl.intrusionIncidents.close.description':
    '이 침해사고의 대응을 마친 것으로 기록합니다. 종결하면 기한 알림이 더 표시되지 않고, {years}년이 지나면 기록이 자동으로 파기됩니다.',
  'kasl.intrusionIncidents.close.action': '종결',
  'kasl.intrusionIncidents.close.done': '침해사고를 종결했습니다.',
  'kasl.intrusionIncidents.close.blocked.title': '종결하기 전에 할 일이 남았습니다',
  'kasl.intrusionIncidents.blocker.OCCURRED_NOTE': '발생 일시를 입력합니다.',
  'kasl.intrusionIncidents.blocker.CAUSE': '원인을 입력합니다.',
  'kasl.intrusionIncidents.blocker.DAMAGE': '피해 내용을 입력합니다.',
  'kasl.intrusionIncidents.blocker.RESPONSE': '대응 현황을 입력합니다.',
  'kasl.intrusionIncidents.blocker.OUTAGE_UNTIL': '장애가 끝난 일시를 입력합니다.',
  'kasl.intrusionIncidents.blocker.USER_INFO_IMPACT':
    '이용자 정보에 미친 영향이 "확인 중"입니다. 확인한 결과로 변경합니다.',
  'kasl.intrusionIncidents.blocker.PRIVACY_INCIDENT_MISSING':
    '개인정보에 영향이 있는 사고를 유출 사고로 이어서 기록하거나, 유출 사고로 기록하지 않는 사유를 "영향의 내용"에 입력합니다.',
  'kasl.intrusionIncidents.blocker.REPORT':
    '침해사고 신고가 "아직 안 함"입니다. 신고하고 신고 일시를 입력합니다.',
  'kasl.intrusionIncidents.blocker.LATE_REASON': '신고 기한을 넘긴 사유를 입력합니다.',
  'kasl.intrusionIncidents.blocker.USER_NOTICE':
    '이용자 통지가 "아직 안 함"입니다. 통지하고 일시를 입력하거나, 통지 대상이 아닌 사유를 입력합니다.',
  'kasl.intrusionIncidents.blocker.RELIEF':
    '피해구제 사항 제출이 "아직 안 함"입니다. 제출하고 제출한 날짜를 입력합니다.',
  'kasl.intrusionIncidents.blocker.PREVENTION': '재발 방지 조치를 입력합니다.',
  'kasl.intrusionIncidents.blocker.PRIVACY_INCIDENT_OPEN': '연결한 유출 사고를 먼저 종결합니다.',
  'kasl.intrusionIncidents.reopen.title': '종결 취소',
  'kasl.intrusionIncidents.reopen.help':
    '새로 확인한 사실이 있거나 기록을 수정해야 하면 종결을 취소합니다. 자동 파기 기간은 다시 종결한 때부터 계산합니다.',
  'kasl.intrusionIncidents.reopen.done': '종결을 취소했습니다. 기록을 수정할 수 있습니다.',

  // 유출 사고 화면의 연결
  'kasl.intrusionIncidents.link.linked.title': '침해사고 기록과 연결했습니다',
  'kasl.intrusionIncidents.link.linked.body':
    '침해사고 신고, 이용자 통지, 피해구제 사항 제출은 침해사고 기록에서 관리합니다. 정보주체 통지와 개인정보보호위원회 신고는 이 화면에서 계속 기록합니다.',
  'kasl.intrusionIncidents.link.open': '침해사고 기록 보기',
  'kasl.intrusionIncidents.link.create.help':
    '이용자 통지와 피해구제 사항 제출까지 기한과 함께 기록하려면 침해사고 기록을 만들어 주세요. 만들지 않으면 이 화면에서 침해사고 신고만 기록합니다.',
  'kasl.intrusionIncidents.link.create': '침해사고 기록 만들기',
  'kasl.intrusionIncidents.link.choose': '이미 있는 침해사고 기록과 연결',
  'kasl.intrusionIncidents.link.dialog.description':
    '이 유출 사고를 대응 중인 침해사고 기록과 연결합니다. 연결은 취소할 수 없습니다.',
  'kasl.intrusionIncidents.link.dialog.empty':
    '대응 중인 침해사고 기록이 없습니다. 침해사고 기록을 새로 만들어 주세요.',
  'kasl.intrusionIncidents.link.dialog.field': '연결할 침해사고 기록',
  'kasl.intrusionIncidents.link.dialog.field.help':
    '이 유출 사고의 원인이 된 침해사고를 선택합니다. 연결한 뒤의 침해사고 신고 기한은 선택한 기록의 알게 된 일시로 계산합니다.',
  'kasl.intrusionIncidents.link.dialog.option': '알게 된 일시 {at}, 침해사고 신고: {status}',
  'kasl.intrusionIncidents.link.dialog.error': '연결할 침해사고 기록을 선택해 주세요.',
  'kasl.intrusionIncidents.link.dialog.moved':
    '이 유출 사고에 입력한 침해사고 신고 기록("{status}")을 침해사고 기록으로 이동합니다.',
  'kasl.intrusionIncidents.link.dialog.discarded':
    '침해사고 기록에 이미 신고 기록("{kept}")이 있어 그대로 둡니다. 이 유출 사고에 입력한 신고 기록("{status}")은 화면에서 사라지고 감사 로그에만 남습니다.',
  'kasl.intrusionIncidents.link.dialog.nothing':
    '이 유출 사고에는 이동할 침해사고 신고 기록이 없습니다. 신고는 침해사고 기록에서 관리합니다.',
  'kasl.intrusionIncidents.link.dialog.action': '연결',
  'kasl.intrusionIncidents.link.done': '침해사고 기록과 연결했습니다.',
  'kasl.intrusionIncidents.link.fromIntrusion.title': '침해사고 기록에 이어서 기록합니다',
  'kasl.intrusionIncidents.link.fromIntrusion.body':
    '침해사고 "{title}"의 사고 이름과 알게 된 경위를 채웠습니다. 기록을 시작하면 두 기록이 연결됩니다. 유출을 알게 된 일시는 침해사고를 알게 된 일시와 다를 수 있으므로 새로 입력합니다.',
  'kasl.intrusionIncidents.link.fromIntrusion.unavailable.title':
    '이 침해사고 기록에 이어서 기록할 수 없습니다',
  'kasl.intrusionIncidents.link.fromIntrusion.unavailable.body':
    '이미 종결한 침해사고 기록입니다. 종결을 취소한 뒤 다시 시도해 주세요.',
  'kasl.intrusionIncidents.link.fromIntrusion.back': '침해사고 기록으로 돌아가기',
} as const;
