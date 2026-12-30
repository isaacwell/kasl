/** 유출 사고 화면의 문구. 회원·댓글 모듈의 메일 통지 화면도 공용 부품(받는 사람 수, 확인 대화상자)의 문구를 여기서 읽는다 */
export const koPrivacyIncidents = {
  'kasl.privacyIncidents.title': '유출 사고 대응',
  'kasl.privacyIncidents.new': '사고 기록 시작',
  'kasl.privacyIncidents.detail.title': '유출 사고',
  'kasl.privacyIncidents.formNotice.title': '폼 제출자에게 이메일 통지',
  'kasl.privacyIncidents.description':
    '개인정보의 유출(또는 유출 가능성)을 알게 된 때부터 통지·신고·종결까지의 기록입니다. 사고마다 신고 여부와 기한을 함께 기록하고, 통지는 경로마다 여러 번 기록할 수 있습니다. 최고관리자만 사용할 수 있습니다.',
  'kasl.privacyIncidents.scope':
    '개인정보의 분실, 도난, 위조, 변조, 훼손도 유출과 같이 이 화면에 기록합니다(「개인정보 보호법」 제23조 ②의 "유출등").',
  'kasl.privacyIncidents.retention':
    '종결한 사고의 기록은 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.privacyIncidents.retention.more':
    '기간은 시스템 설정에서 정하므로 이 화면에서 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청하고 처리방침도 함께 수정합니다.',
  'kasl.privacyIncidents.list.caption': '유출 사고 목록',
  'kasl.privacyIncidents.list.summary': '모두 {total}건. 알게 된 일시가 최근인 것부터 표시됩니다.',
  'kasl.privacyIncidents.list.empty': '기록한 유출 사고가 없습니다.',
  'kasl.privacyIncidents.notFound.title': '사고를 찾을 수 없습니다',
  'kasl.privacyIncidents.notFound.body': '주소가 잘못됐거나 없는 사고입니다.',
  'kasl.privacyIncidents.people': '{count}명',
  'kasl.privacyIncidents.people.range': '최소 {count}명, 최대 {most}명',
  'kasl.privacyIncidents.count': '{count}건',
  'kasl.privacyIncidents.unknown': '모름',
  'kasl.privacyIncidents.by': '{name}, {at}',
  'kasl.privacyIncidents.incident': '사고',
  'kasl.privacyIncidents.status.OPEN': '대응 중',
  'kasl.privacyIncidents.status.CLOSED': '종결',
  'kasl.privacyIncidents.status.OPEN.description':
    '대응 중인 사고입니다. 통지와 신고를 마치고 피해 최소화 조치 내역을 입력한 뒤 종결합니다.',
  'kasl.privacyIncidents.status.CLOSED.description':
    '종결한 사고입니다. 기록은 대응을 마친 증빙이므로 수정할 수 없습니다. 추가로 알릴 내용이 확인되면 종결을 취소하고 통지합니다.',

  // 사고 열기
  'kasl.privacyIncidents.new.description':
    '유출이나 유출 가능성을 알게 되면 먼저 개인정보 보호책임자와 운영 담당자에게 알리고, 바로 기록을 시작합니다. 정보주체 통지의 기한을 이 기록의 "알게 된 일시"부터 셉니다.',
  'kasl.privacyIncidents.new.guide.title': '아는 것부터 입력합니다',
  'kasl.privacyIncidents.new.guide.body':
    '아직 모르는 것은 "모름"으로 두고 나중에 수정합니다. 유출이면 모름은 "예"로 다뤄 신고 대상으로 봅니다. 이 기록을 시작해도 기관에 신고되지는 않습니다. 신고할 사이트와 기한은 기록을 시작한 뒤의 화면에서 안내하고, 신고했는지도 그 화면에 기록합니다. 수정한 내용은 모두 감사 로그에 남습니다.',
  'kasl.privacyIncidents.open.action': '사고 기록 시작',
  'kasl.privacyIncidents.opened': '사고 기록을 시작했습니다. 기한 안에 통지와 신고를 해 주세요.',

  // 사고의 칸
  'kasl.privacyIncidents.field.title': '사고 이름',
  'kasl.privacyIncidents.field.title.help':
    '나중에 알아볼 수 있게 날짜와 있었던 일을 짧게 입력합니다. 개인정보는 입력하지 않습니다. 예: 3월 단체 이메일 주소 노출',
  'kasl.privacyIncidents.field.title.help.more':
    '목록과 대시보드 알림에서 이 사고를 가리킬 이름입니다. 여러 화면에 그대로 표시됩니다.',
  'kasl.privacyIncidents.field.kind': '사고의 종류',
  'kasl.privacyIncidents.field.kind.help':
    '유출을 확인했는지, 유출됐을 가능성이 있는지에 따라 정보주체에게 알리는 내용이 다릅니다.',
  'kasl.privacyIncidents.field.kind.help.more':
    '유출 가능성으로 알려야 하는 경우는 「개인정보 보호법 시행령」 제39조의2가 정합니다.',
  'kasl.privacyIncidents.field.kind.help.basis.article': '제34조 ①·②',
  'kasl.privacyIncidents.field.kind.help.basis.summary':
    '유출등을 알게 되면 지체 없이 정보주체에게 알려야 하고(①), 대통령령으로 정하는 유출등의 가능성을 알게 되었을 때에도 알려야 합니다(②).',
  'kasl.privacyIncidents.kind.BREACH': '유출',
  'kasl.privacyIncidents.kind.BREACH.help': '개인정보가 유출된 것을 확인했습니다.',
  'kasl.privacyIncidents.kind.POSSIBILITY': '유출 가능성',
  'kasl.privacyIncidents.kind.POSSIBILITY.help':
    '유출됐을 가능성이 있습니다. 확인되기 전이라도 정보주체에게 먼저 알립니다.',
  'kasl.privacyIncidents.field.knownAt': '알게 된 일시',
  'kasl.privacyIncidents.field.knownAt.help':
    '유출(또는 그 가능성)을 처음 알게 된 일시를 입력합니다. 정보주체에게 통지할 72시간을 이때부터 셉니다. 처음부터 유출로 기록한 사고이면 개인정보보호위원회에 신고할 72시간도 이때부터 셉니다.',
  'kasl.privacyIncidents.field.knownAt.help.basis.article': '제39조 ①, 제40조 ①',
  'kasl.privacyIncidents.field.knownAt.help.basis.summary':
    '유출등을 알게 되었을 때부터 72시간 이내에 정보주체에게 알리고, 신고 대상이면 같은 기한 안에 개인정보보호위원회 또는 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.privacyIncidents.field.breachConfirmedAt': '유출을 확인한 일시',
  'kasl.privacyIncidents.field.breachConfirmedAt.help':
    '유출 가능성으로 기록한 사고에서 실제로 유출된 것을 확인한 일시를 입력합니다. 신고 대상이면 이때부터 72시간 안에 개인정보보호위원회에 신고합니다. 유출 가능성을 이미 알린 정보주체에게는 이때부터 72시간 안에 유출 통지를 합니다.',
  'kasl.privacyIncidents.field.breachConfirmedAt.help.basis.article':
    '제39조 ①, 제39조의3 ②, 제40조 ①',
  'kasl.privacyIncidents.field.breachConfirmedAt.help.basis.summary':
    '유출등을 알게 되면 72시간 이내에 정보주체에게 알려야 하고(제39조 ①), 신고 대상이면 72시간 이내에 신고해야 합니다(제40조 ①). 유출 가능성 통지의 기한 안에 실제로 유출된 것을 확인하면 유출 가능성 통지 대신 유출 통지를 해야 합니다(제39조의3 ②).',
  'kasl.privacyIncidents.field.knownHow': '알게 된 경위',
  'kasl.privacyIncidents.field.knownHow.help':
    '누가 우리에게 어떻게 알려 왔는지, 또는 우리가 무엇을 보고 알았는지 입력합니다.',
  'kasl.privacyIncidents.field.knownHow.help.more':
    '72시간 안에 정보주체에게 알리지 못하면 실제로 알게 된 일시를 입증해야 할 수 있습니다(「표준 개인정보 보호지침」 제26조 ④).',
  'kasl.privacyIncidents.field.occurredNote': '유출 시점과 경위',
  'kasl.privacyIncidents.field.occurredNote.help': '언제, 어떻게 유출됐는지 아는 만큼 입력합니다.',
  'kasl.privacyIncidents.field.occurredNote.help.more':
    '모르면 비워 두고 확인되면 수정합니다. 확인된 내용부터 정보주체에게 먼저 알리고 추가로 확인되는 대로 알릴 수 있습니다(「개인정보 보호법 시행령」 제39조 ②).',
  'kasl.privacyIncidents.field.affectedGroups': '유출 대상 정보주체',
  'kasl.privacyIncidents.field.affectedGroups.help':
    '하나 이상 선택합니다. 유출 대상마다 통지 경로(회원 이메일, 폼 제출자 이메일 등)가 다르므로, 상세 화면에서 알맞은 통지 경로를 안내합니다.',
  'kasl.privacyIncidents.group.MEMBERS': '회원',
  'kasl.privacyIncidents.group.FORM_SUBMITTERS': '폼 제출자(문의·신청)',
  'kasl.privacyIncidents.group.GUEST_COMMENTERS': '비회원 댓글 작성자',
  'kasl.privacyIncidents.group.REPORTERS': '신고한 사람',
  'kasl.privacyIncidents.group.ADMINS': '관리자',
  'kasl.privacyIncidents.group.OTHER': '그 밖의 사람',
  'kasl.privacyIncidents.field.subjectEstimate': '정보주체 수(추정)',
  'kasl.privacyIncidents.field.subjectEstimate.help':
    '알면 숫자로 입력합니다. 유출된 정보주체가 1,000명 이상이면 개인정보보호위원회에 신고해야 합니다. 신고할 사이트는 "개인정보보호위원회 신고"에 있습니다.',
  'kasl.privacyIncidents.field.subjectEstimate.help.more':
    '같은 사람은 한 번만 셉니다. 입력하지 않았거나 이미 유출 통지를 한 사람보다 적게 입력했으면, 통지 기록에서 가장 많게 센 수로 신고 대상인지 판단합니다. 유출 가능성이나 유출되지 않음만 알린 사람은 그 수에 포함하지 않습니다. 여러 번 통지한 사람이나 연락처를 모르는 사람이 겹치면 실제보다 많을 수 있으므로, 확인한 수를 입력해 주세요.',
  'kasl.privacyIncidents.field.subjectEstimate.help.basis.article': '제40조 ① 제1호',
  'kasl.privacyIncidents.field.subjectEstimate.help.basis.summary':
    '1천명 이상의 정보주체에 관한 개인정보가 유출등이 되면 72시간 이내에 신고해야 합니다.',
  'kasl.privacyIncidents.subjectEstimate.low':
    '유출 통지를 한 사람({people})보다 적습니다. 실제 수를 확인해 수정해 주세요. 수정할 때까지는 통지 기록에서 가장 많게 센 수로 신고 대상인지 판단합니다.',
  'kasl.privacyIncidents.field.sensitiveOrUnique.short': '민감정보·고유식별정보',
  'kasl.privacyIncidents.field.sensitiveOrUnique': '민감정보·고유식별정보가 들어 있나요?',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help':
    '건강, 신념, 주민등록번호 같은 정보가 들어 있으면 1명이라도 개인정보보호위원회에 신고합니다.',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.article': '제40조 ① 제2호',
  'kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.summary':
    '민감정보나 고유식별정보가 유출등이 되면 정보주체의 수와 관계없이 신고해야 합니다.',
  'kasl.privacyIncidents.field.externalIntrusion.short': '외부의 불법 접근',
  'kasl.privacyIncidents.field.externalIntrusion': '외부의 불법 접근으로 생겼나요?',
  'kasl.privacyIncidents.field.externalIntrusion.help':
    '해킹 등 외부의 불법 접근이면 1명이라도 개인정보보호위원회에 신고하고, 24시간 안에 침해사고 신고도 합니다.',
  'kasl.privacyIncidents.field.externalIntrusion.help.more':
    '침해사고 신고는 「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제48조의3 ①이 정합니다.',
  'kasl.privacyIncidents.field.externalIntrusion.help.basis.article': '제40조 ① 제3호',
  'kasl.privacyIncidents.field.externalIntrusion.help.basis.summary':
    '외부로부터의 불법적인 접근으로 개인정보가 유출등이 되면 정보주체의 수와 관계없이 신고해야 합니다.',
  'kasl.privacyIncidents.answer.YES': '예',
  'kasl.privacyIncidents.answer.NO': '아니요',
  'kasl.privacyIncidents.answer.UNKNOWN': '모름',
  'kasl.privacyIncidents.answer.UNKNOWN.help': '확인될 때까지 "예"로 다룹니다.',
  'kasl.privacyIncidents.field.status': '상태',
  'kasl.privacyIncidents.field.notices': '통지',
  'kasl.privacyIncidents.field.createdBy': '기록을 시작한 사람',
  'kasl.privacyIncidents.field.updatedBy': '마지막으로 수정한 사람',
  'kasl.privacyIncidents.field.closedAt': '종결 일시',

  // 신고 기록
  'kasl.privacyIncidents.report.legend': '개인정보보호위원회 신고 기록',
  'kasl.privacyIncidents.report.threshold.sensitive':
    '이 사이트는 이용자라는 사실만으로 민감정보가 드러나므로, 1명의 정보라도 유출되면 알게 된 때부터 72시간 안에 개인정보보호위원회(또는 한국인터넷진흥원)에 신고합니다.',
  'kasl.privacyIncidents.report.threshold.sensitive.basis.article': '제40조 ①',
  'kasl.privacyIncidents.report.threshold.sensitive.basis.summary':
    '1,000명 이상의 유출, 민감정보·고유식별정보의 유출, 외부의 불법 접근으로 생긴 유출은 알게 된 때부터 72시간 안에 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다. 회수·삭제 등으로 권익 침해 가능성이 현저히 낮아졌으면 신고하지 않을 수 있습니다.',
  'kasl.privacyIncidents.report.threshold.sensitive.more':
    '신고 의무는 개인정보 보호법 제34조 ④가 정하고, 신고 대상과 기한은 같은 법 시행령 제40조 ①이 정합니다.',
  'kasl.privacyIncidents.report.threshold.general':
    '1,000명 이상이거나, 민감정보·고유식별정보가 들어 있거나, 외부의 불법 접근으로 생긴 유출은 알게 된 때부터 72시간 안에 개인정보보호위원회(또는 한국인터넷진흥원)에 신고합니다.',
  'kasl.privacyIncidents.report.threshold.general.basis.article': '제40조 ①',
  'kasl.privacyIncidents.report.threshold.general.basis.summary':
    '1,000명 이상의 유출, 민감정보·고유식별정보의 유출, 외부의 불법 접근으로 생긴 유출은 알게 된 때부터 72시간 안에 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다. 회수·삭제 등으로 권익 침해 가능성이 현저히 낮아졌으면 신고하지 않을 수 있습니다.',
  'kasl.privacyIncidents.report.threshold.general.more':
    '신고 의무는 개인정보 보호법 제34조 ④가 정하고, 신고 대상과 기한은 같은 법 시행령 제40조 ①이 정합니다.',
  'kasl.privacyIncidents.report.threshold.possibility':
    '유출 가능성만 있는 동안에는 개인정보보호위원회에 신고할 의무가 없습니다. 유출을 확인하면 사고의 종류를 "유출"로 변경하고, 신고 대상이면 확인한 때부터 72시간 안에 신고합니다. 이미 신고했으면 "신고함"을 선택해 기록합니다.',
  // 신고할 곳: 주소는 official-sites.ts에 있고, 여기에는 메뉴를 찾아가는 방법을 적는다
  'kasl.privacyIncidents.place.report.subject': '개인정보 유출을 신고할 사이트',
  'kasl.privacyIncidents.place.report':
    '신고는 개인정보 포털의 "QUICK 사업자" > "기타 서비스" > "개인정보 유출신고"에서 합니다. 신고하는 사람의 본인인증이 필요합니다.',
  'kasl.privacyIncidents.place.report.link': '개인정보 포털(privacy.go.kr)',
  'kasl.privacyIncidents.place.report.more':
    '신고서에는 유출된 개인정보의 항목과 규모, 유출된 시점과 경위, 정보주체가 피해를 줄이는 방법, 개인정보처리자의 대응 조치와 피해 구제 절차, 피해 신고를 받는 부서와 연락처, 개인정보 보호책임자와 신고 담당자의 성명·부서·직위·연락처를 기재합니다. 이 사고 기록과 정보주체에게 보낸 통지의 내용을 옮겨 적을 수 있습니다. 항목이나 경위를 아직 확인하지 못했으면 확인한 내용만 먼저 신고하고, 추가로 확인되면 즉시 신고합니다. 온라인 신고가 중단된 동안에는 개인정보 포털의 유출신고 화면에 안내된 방법으로 제출합니다. 은행, 보험회사 등 금융위원회의 감독을 받는 곳에서 1만 명 이상의 개인신용정보가 누설되었으면 금융위원회나 금융감독원(전화 1332)에 지체 없이 신고해야 합니다(신용정보의 이용 및 보호에 관한 법률 제39조의4 ③).',
  'kasl.privacyIncidents.place.report.basis.article': '제28조 ②~④',
  'kasl.privacyIncidents.place.report.basis.summary':
    '신고는 별지 제1호서식의 개인정보 유출등 신고서로 하고, 개인정보 포털(www.privacy.go.kr)을 통해 할 수 있습니다. 구체적인 내용을 확인하지 못했으면 그때까지 확인된 내용을 우선 신고하고, 추가로 확인되는 내용은 확인되는 즉시 신고해야 합니다.',
  'kasl.privacyIncidents.place.intrusion.subject': '침해사고를 신고할 사이트',
  'kasl.privacyIncidents.place.intrusion':
    '신고는 한국인터넷진흥원 보호나라의 "침해사고 신고" > "신고하기"에서 합니다. 개인정보 유출 신고와 따로 해야 합니다.',
  'kasl.privacyIncidents.place.intrusion.link': '보호나라(boho.or.kr)',
  'kasl.privacyIncidents.place.intrusion.more':
    '신고 화면에서 사고 유형, 기업과 신고자의 정보, 사고 현황, 대응 현황을 입력합니다. 해킹 대응이 급하면 한국인터넷진흥원의 상담 전화 118(국번 없이, 해킹·바이러스 긴급상담은 24시간)에 문의할 수 있습니다.',
  'kasl.privacyIncidents.field.reportStatus': '개인정보보호위원회 신고',
  'kasl.privacyIncidents.field.reportStatus.help':
    '개인정보 포털에서 신고했는지 기록합니다. 여기에 남기지 않으면 기한이 지나도 알 수 없습니다.',
  'kasl.privacyIncidents.field.reportStatus.help.more':
    '"아직 안 함"이면 신고할 때까지 대시보드에 기한과 함께 알림이 표시됩니다. 회수·삭제 등으로 권익 침해 가능성이 현저히 낮아졌으면 신고하지 않을 수 있습니다(「개인정보 보호법 시행령」 제40조 ① 단서).',
  'kasl.privacyIncidents.field.reportStatus.help.basis.article': '제40조 ①',
  'kasl.privacyIncidents.field.reportStatus.help.basis.summary':
    '1천명 이상, 민감정보·고유식별정보, 외부의 불법적인 접근 가운데 하나에 해당하는 유출등은 72시간 이내에 신고해야 합니다. 권익 침해 가능성이 현저히 낮아진 경우에는 신고하지 않을 수 있습니다.',
  'kasl.privacyIncidents.reportStatus.REPORTED': '신고함',
  'kasl.privacyIncidents.reportStatus.REPORTED.help': '이미 신고했습니다. 신고 일시를 입력합니다.',
  'kasl.privacyIncidents.reportStatus.PENDING': '아직 안 함',
  'kasl.privacyIncidents.reportStatus.PENDING.help':
    '72시간 안에 신고하고, 신고한 뒤 [신고 기록 수정]으로 신고 일시를 입력합니다.',
  'kasl.privacyIncidents.reportStatus.PENDING.possibility': '신고하지 않음',
  'kasl.privacyIncidents.reportStatus.PENDING.possibility.help':
    '유출을 확인하기 전이라 신고 의무가 없습니다. 유출되지 않은 것으로 확인되면 신고하지 않은 채로 종결할 수 있습니다.',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED': '신고 대상 아님',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.help':
    '1,000명 이상, 민감·고유식별정보, 외부의 불법 접근 가운데 어디에도 해당하지 않습니다. 그 사유를 꼭 입력합니다.',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked':
    '현재 입력한 값으로는 신고 대상이므로 선택할 수 없습니다. 민감정보·고유식별정보가 들어 있거나, 외부의 불법 접근으로 생겼거나, 1,000명 이상이면 신고 대상입니다. "모름"도 "예"로 다룹니다.',
  'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked.sensitive':
    '이 사이트는 이용자라는 사실만으로 민감정보가 드러나므로, 1명의 정보라도 유출되면 신고 대상입니다. 그래서 선택할 수 없습니다.',
  'kasl.privacyIncidents.reportStatus.MITIGATED': '위험이 현저히 낮아져 신고하지 않음',
  'kasl.privacyIncidents.reportStatus.MITIGATED.help':
    '유출된 정보를 회수하는 등 피해 우려가 현저히 낮아졌습니다. 법에 판단 기준이 없으므로 조치 내역과 그렇게 판단한 사유를 꼭 입력합니다.',
  'kasl.privacyIncidents.field.reportedAt': '신고 일시',
  'kasl.privacyIncidents.field.reportedAt.help':
    '알게 된 일시와 현재 시각 사이여야 합니다. 기한을 넘겼으면 늦은 사유를 함께 입력합니다.',
  'kasl.privacyIncidents.field.reportNote.REPORTED': '접수번호나 메모',
  'kasl.privacyIncidents.field.reportNote.REPORTED.help':
    '신고 접수번호 등 나중에 확인할 것을 입력합니다. 입력하지 않아도 됩니다.',
  'kasl.privacyIncidents.field.reportNote.PENDING': '메모',
  'kasl.privacyIncidents.field.reportNote.PENDING.help':
    '신고 준비 상황 등을 입력합니다. 입력하지 않아도 됩니다.',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED': '신고 대상이 아닌 사유',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED.help': '판단의 근거를 입력합니다.',
  'kasl.privacyIncidents.field.reportNote.NOT_REQUIRED.help.more':
    '예: 1,000명 미만이고 민감·고유식별정보가 없으며 내부 실수로 생겼습니다. 감사를 받을 때 이 판단을 증명하는 기록입니다.',
  'kasl.privacyIncidents.field.reportNote.MITIGATED': '조치 내역과 사유',
  'kasl.privacyIncidents.field.reportNote.MITIGATED.help':
    '위험이 현저히 낮아졌다고 판단한 조치(회수, 삭제 확인 등)와 그 사유를 입력합니다.',
  'kasl.privacyIncidents.intrusion.legend': '침해사고 신고 기록',
  'kasl.privacyIncidents.intrusion.duty':
    '해킹 등 침해사고는 알게 된 때부터 24시간 안에 과학기술정보통신부나 한국인터넷진흥원에 신고합니다.',
  'kasl.privacyIncidents.intrusion.duty.basis.article': '제48조의3 ①',
  'kasl.privacyIncidents.intrusion.duty.basis.summary':
    '정보통신서비스 제공자는 침해사고가 발생하면 알게 된 때부터 24시간 안에 과학기술정보통신부장관이나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.privacyIncidents.intrusion.voluntary':
    '침해사고 신고는 이 사이트 운영 주체의 법적 의무가 아닐 수 있지만, 피해를 방지하기 위해 같은 절차(24시간 안 신고)를 따릅니다.',
  'kasl.privacyIncidents.intrusion.voluntary.basis.article': '제48조의3 ①',
  'kasl.privacyIncidents.intrusion.voluntary.basis.summary':
    '정보통신서비스 제공자는 침해사고가 발생하면 알게 된 때부터 24시간 안에 과학기술정보통신부장관이나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.privacyIncidents.intrusion.voluntary.short':
    '이 사이트의 운영 주체에게는 법적 의무가 아닐 수 있지만 같은 절차를 따릅니다.',
  // 침해사고의 이용자 통지 (정보통신망법 제48조의3 ④, 2026. 3. 31. 신설, 시행령 제58조의9)
  'kasl.privacyIncidents.intrusion.userNotice.subject': '침해사고의 이용자 통지',
  'kasl.privacyIncidents.intrusion.userNotice':
    '이용자 정보가 분실·도난·유출·변조·훼손·유용되었거나 그 가능성이 있는 침해사고, 서비스 장애나 기능 중단이 2시간 이상 이어진 침해사고 등은 지체 없이 이용자에게도 알립니다. 연락처를 알 수 없으면 홈페이지에 30일 이상 게시합니다.',
  'kasl.privacyIncidents.intrusion.userNotice.voluntary':
    '이 사이트의 운영 주체에게는 법적 의무가 아닐 수 있지만, 이용자 정보가 분실·도난·유출·변조·훼손·유용되었거나 그 가능성이 있는 침해사고 등은 같은 방법으로 지체 없이 이용자에게도 알립니다. 연락처를 알 수 없으면 홈페이지에 30일 이상 게시합니다.',
  'kasl.privacyIncidents.intrusion.userNotice.more':
    '침해사고의 발생 일시, 원인, 피해 내용, 대응 현황, 피해를 줄이기 위한 이용자의 대처 방법, 피해 구제 조치, 피해 구제 민원을 담당하는 부서와 연락처를 이용자에게 모두 알립니다. 발생 일시 등을 아직 확인하지 못했으면 확인된 것부터 먼저 알리고 더 확인되는 대로 바로 알립니다. 서면, 전화, 전자우편, 팩스, 문자 등으로 알립니다(「정보통신망 이용촉진 및 정보보호 등에 관한 법률 시행령」 제58조의9). 이미 다른 법률에 따른 침해사고 통지를 했으면 이 통지를 한 것으로 봅니다(같은 법 제48조의3 ④ 후단). 정보주체에게 한 개인정보 유출 통지에 이 통지의 내용(이용자의 대처 방법, 피해 구제 조치, 민원을 담당하는 부서)도 함께 기재했는지 확인하고, 그 통지로 갈음하는지는 운영 주체가 판단합니다.',
  'kasl.privacyIncidents.intrusion.userNotice.basis.article': '제48조의3 ④',
  'kasl.privacyIncidents.intrusion.userNotice.basis.summary':
    '정보통신서비스 제공자는 대통령령으로 정하는 침해사고가 발생하면 지체 없이 그 사실을 해당 이용자에게 통지해야 합니다. 이미 다른 법률에 따른 침해사고 통지를 했으면 이 통지를 한 것으로 봅니다.',
  // 침해사고를 신고한 뒤의 피해구제 사항 제출 (정보통신망법 제48조의10 ②, 2026. 3. 31. 신설, 시행령 제60조의16)
  'kasl.privacyIncidents.intrusion.relief.subject': '이용자 피해구제 사항의 제출',
  'kasl.privacyIncidents.intrusion.relief':
    '침해사고를 신고한 날부터 14일 안에 이용자 피해구제 조치의 내용, 대상과 범위, 결과를 과학기술정보통신부장관에게 제출합니다. 부득이하면 신청해서 14일 안에서 한 차례 연장받을 수 있습니다.',
  'kasl.privacyIncidents.intrusion.relief.voluntary':
    '이 사이트의 운영 주체에게는 법적 의무가 아닐 수 있습니다. 정보통신서비스 제공자이면 침해사고를 신고한 날부터 14일 안에 이용자 피해구제 조치의 내용, 대상과 범위, 결과를 과학기술정보통신부장관에게 제출해야 합니다.',
  'kasl.privacyIncidents.intrusion.relief.basis.article': '제60조의16',
  'kasl.privacyIncidents.intrusion.relief.basis.summary':
    '정보통신서비스 제공자는 침해사고를 신고한 날부터 14일 이내에 이용자 피해구제 조치의 내용, 대상과 범위, 결과 등을 과학기술정보통신부장관에게 제출해야 합니다(같은 법 제48조의10 ②). 부득이한 사유가 인정되면 신청에 따라 14일을 넘지 않는 범위에서 한 차례만 연장됩니다.',
  'kasl.privacyIncidents.intrusion.conflict.COMMERCIAL':
    '"운영 주체의 법적 성격"에서 정보보호 최고책임자를 "정보통신서비스 제공자 아님"으로 답했지만 운영 주체의 종류가 영리여서, 이 화면은 침해사고 신고와 이용자 통지를 법적 의무로 안내합니다. 제공자가 아님을 확인했으면 "해당 없음"을 선택하고 사유를 입력합니다.',
  'kasl.privacyIncidents.intrusion.conflict.TELECOM':
    '부가통신사업을 신고했거나 신고 면제 대상인 운영 주체는 정보통신서비스 제공자입니다(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제2조 ① 3호). 정보보호 최고책임자의 답변("정보통신서비스 제공자 아님")과 맞지 않으니 사이트 개발자에게 설정 확인을 요청해 주세요.',
  'kasl.privacyIncidents.intrusion.conflict.link': '운영 주체의 법적 성격 보기',
  'kasl.privacyIncidents.intrusion.none': '아직 선택하지 않음',
  'kasl.privacyIncidents.field.intrusionReportStatus': '침해사고 신고',
  'kasl.privacyIncidents.field.intrusionReportStatus.help':
    '외부의 불법 접근이 "예"나 "모름"이면 꼭 선택합니다.',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.more':
    '"아직 안 함"이면 24시간 기한과 함께 대시보드에 알림이 표시됩니다. 이미 다른 법률에 따라 침해사고를 통지하거나 신고했으면 이 신고를 한 것으로 봅니다(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제48조의3 ① 후단).',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.basis.article': '제48조의3 ①',
  'kasl.privacyIncidents.field.intrusionReportStatus.help.basis.summary':
    '정보통신서비스 제공자는 침해사고를 알게 된 때부터 24시간 이내에 과학기술정보통신부장관이나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.privacyIncidents.intrusionStatus.REPORTED': '신고함',
  'kasl.privacyIncidents.intrusionStatus.REPORTED.help': '신고 일시를 입력합니다.',
  'kasl.privacyIncidents.intrusionStatus.PENDING': '아직 안 함',
  'kasl.privacyIncidents.intrusionStatus.PENDING.help':
    '24시간 안에 신고하고 신고 일시를 입력합니다.',
  'kasl.privacyIncidents.intrusionStatus.COVERED': '다른 신고로 갈음함',
  'kasl.privacyIncidents.intrusionStatus.COVERED.help':
    '다른 법률에 따른 신고로 갈음했습니다. 무엇으로 갈음했는지 꼭 입력합니다.',
  'kasl.privacyIncidents.intrusionStatus.NOT_APPLICABLE': '해당 없음',
  'kasl.privacyIncidents.intrusionStatus.NOT_APPLICABLE.help':
    '침해사고가 아니라고 확인했거나, 운영 주체가 정보통신서비스 제공자가 아니어서 신고하지 않기로 한 경우입니다. 사유를 꼭 입력합니다.',
  'kasl.privacyIncidents.field.intrusionReportedAt': '침해사고 신고 일시',
  'kasl.privacyIncidents.field.intrusionReportNote.REPORTED': '접수번호나 메모',
  'kasl.privacyIncidents.field.intrusionReportNote.PENDING': '메모',
  'kasl.privacyIncidents.field.intrusionReportNote.COVERED': '갈음한 신고',
  'kasl.privacyIncidents.field.intrusionReportNote.NOT_APPLICABLE': '해당하지 않는 사유',
  'kasl.privacyIncidents.field.intrusionReportNote.help':
    '갈음한 신고나 해당하지 않는 사유는 꼭 입력합니다. 신고했으면 접수번호 등도 입력할 수 있습니다.',
  'kasl.privacyIncidents.field.lateReason': '기한을 넘긴 사유',
  'kasl.privacyIncidents.field.lateReason.help':
    '통지나 신고가 기한을 넘겼으면 정당한 사유를 입력합니다.',
  'kasl.privacyIncidents.field.lateReason.help.breach':
    '정보주체에게 한 유출 통지가 기한을 넘겼으면, 유출의 확산을 방지하기 위한 긴급한 조치(접속 차단, 취약점 보완, 유출된 정보의 회수·삭제 등)나 천재지변 등 부득이한 사유를 입력합니다.',
  'kasl.privacyIncidents.field.lateReason.help.possibility':
    '정보주체에게 한 유출 가능성 통지가 기한을 넘겼으면 천재지변 등 부득이한 사유를 입력합니다. 긴급한 조치가 필요했다는 것은 사유로 인정되지 않습니다.',
  'kasl.privacyIncidents.field.lateReason.help.report':
    '개인정보보호위원회 신고가 기한을 넘겼으면 천재지변 등 부득이한 사유를 입력합니다. 긴급한 조치가 필요했다는 것은 사유로 인정되지 않습니다.',
  'kasl.privacyIncidents.field.lateReason.help.intrusion':
    '침해사고 신고가 기한을 넘겼으면 늦은 사유를 입력합니다. 이 신고는 법에 기한을 늦출 수 있는 사유가 정해져 있지 않습니다.',
  'kasl.privacyIncidents.field.lateReason.help.report.basis.article': '제40조 ① 단서',
  'kasl.privacyIncidents.field.lateReason.help.report.basis.summary':
    '천재지변이나 그 밖에 부득이한 사유로 72시간 이내에 신고하기 곤란하면 그 사유가 해소된 뒤 즉시 신고할 수 있습니다.',
  'kasl.privacyIncidents.field.lateReason.help.more': '나중에 사유가 있었음을 증명하는 기록입니다.',
  'kasl.privacyIncidents.field.lateReason.help.basis.article':
    '제39조 ① 단서, 제39조의3 ① 단서, 제40조 ① 단서',
  'kasl.privacyIncidents.field.lateReason.help.basis.summary':
    '유출 통지는 유출의 확산을 방지하기 위한 긴급한 조치가 필요하거나 천재지변 등 부득이한 사유가 있으면, 유출 가능성 통지와 신고는 천재지변 등 부득이한 사유가 있으면 그 사유가 해소된 뒤 즉시 할 수 있습니다.',

  // 상세
  'kasl.privacyIncidents.clock.title': '기한',
  'kasl.privacyIncidents.clock.deadline': '기한: {deadline}',
  'kasl.privacyIncidents.clock.notice': '정보주체 통지',
  'kasl.privacyIncidents.clock.notice.basis':
    '알게 된 때부터 72시간 안에 알립니다. 연락처를 모르면 홈페이지에 30일 이상 게시합니다.',
  'kasl.privacyIncidents.clock.notice.basis.basis.article': '제39조 ①·③',
  'kasl.privacyIncidents.clock.notice.basis.basis.summary':
    '유출을 알게 되면 72시간 안에 정보주체에게 알려야 합니다. 연락처를 알 수 없으면 홈페이지에 30일 이상 게시해 통지를 갈음할 수 있습니다.',
  'kasl.privacyIncidents.clock.notice.basis.more':
    '통지 의무는 개인정보 보호법 제34조 ①이 정합니다.',
  'kasl.privacyIncidents.clock.notice.done': '첫 통지: {at}',
  'kasl.privacyIncidents.clock.notice.partial': '통지 기록이 없는 유출 대상: {groups}',
  'kasl.privacyIncidents.clock.notice.undelivered':
    '보낸 이메일이 한 통도 전송되지 않은 유출 대상: {groups}',
  'kasl.privacyIncidents.clock.notice.pending': '아직 통지하지 않았습니다',
  'kasl.privacyIncidents.clock.notice.overdue': '기한이 지났습니다. 바로 통지해 주세요',
  'kasl.privacyIncidents.clock.breach': '유출 확인 뒤의 유출 통지',
  'kasl.privacyIncidents.clock.breach.basis':
    '유출 가능성을 알린 정보주체에게, 유출을 확인한 때부터 72시간 안에 유출 통지를 합니다.',
  'kasl.privacyIncidents.clock.breach.basis.basis.article': '제39조 ①',
  'kasl.privacyIncidents.clock.breach.basis.basis.summary':
    '유출등을 알게 되었을 때에는 72시간 이내에 정보주체에게 알려야 합니다.',
  'kasl.privacyIncidents.clock.breach.basis.more':
    '유출 가능성을 알린 뒤 유출을 확인하면 그때부터 72시간 안에 알린다는 설명은 개인정보보호위원회의 「개인정보 유출등 대응 안내서」에 있습니다.',
  'kasl.privacyIncidents.clock.breach.done': '유출 통지: {at}',
  'kasl.privacyIncidents.clock.breach.partial':
    '첫 유출 통지: {at}. 유출 가능성을 알린 사람 가운데 {count}명에게는 아직 결과를 알리지 않았습니다',
  'kasl.privacyIncidents.clock.breach.partial.outside':
    '첫 유출 통지: {at}. 유출 가능성을 알린 사람 가운데 {count}명에게는 이메일로 결과를 알린 기록이 없습니다. 직접 알림이나 홈페이지 게시로 알렸는지 종결할 때 확인합니다',
  'kasl.privacyIncidents.clock.breach.pending': '아직 유출 통지를 하지 않았습니다',
  'kasl.privacyIncidents.possibility.next.title': '유출됐는지 확인하면 정보주체에게 다시 알립니다',
  'kasl.privacyIncidents.possibility.next.body':
    '유출을 확인했으면 사고 정보에서 사고의 종류를 "유출"로 변경하고 유출을 확인한 일시를 입력합니다. 신고 대상이면 확인한 때부터 72시간 안에 개인정보보호위원회에 신고합니다. 유출 가능성을 이미 알린 정보주체에게는 확인한 때부터 72시간 안에 유출 통지를 하고, 아직 알리지 않았으면 유출 가능성 통지 대신 위의 기한 안에 유출 통지를 합니다.',
  'kasl.privacyIncidents.possibility.next.notLeaked':
    '유출되지 않은 것을 확인했으면 유출 가능성을 알린 정보주체에게 그 사실을 바로 알립니다.',
  'kasl.privacyIncidents.possibility.next.basis.article': '제39조의3 ②·③, 제40조 ①',
  'kasl.privacyIncidents.possibility.next.basis.summary':
    '기한 안에 실제로 유출된 사실을 확인하면 유출 가능성 통지 대신 유출 통지를 해야 하고(제39조의3 ②), 유출 가능성을 알린 뒤 유출되지 않은 사실을 확인하면 즉시 정보주체에게 그 사실을 알려야 합니다(제39조의3 ③). 신고 대상이면 유출된 것을 알게 된 때부터 72시간 이내에 신고해야 합니다(제40조 ①).',
  'kasl.privacyIncidents.clock.report': '개인정보보호위원회 신고',
  'kasl.privacyIncidents.clock.report.basis':
    '유출된 것을 알게 된 때부터 72시간 안에 개인정보보호위원회나 한국인터넷진흥원에 신고합니다. 유출 가능성으로 기록했다가 유출을 확인했으면 확인한 때부터 셉니다.',
  'kasl.privacyIncidents.clock.report.basis.basis.article': '제40조 ①',
  'kasl.privacyIncidents.clock.report.basis.basis.summary':
    '1,000명 이상의 유출, 민감정보·고유식별정보의 유출, 외부의 불법 접근으로 생긴 유출은 알게 된 때부터 72시간 안에 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다. 회수·삭제 등으로 권익 침해 가능성이 현저히 낮아졌으면 신고하지 않을 수 있습니다.',
  'kasl.privacyIncidents.clock.report.basis.more':
    '신고 의무는 개인정보 보호법 제34조 ④가 정하고, 신고 대상과 기한은 같은 법 시행령 제40조 ①이 정합니다.',
  'kasl.privacyIncidents.clock.report.done': '신고함: {at}',
  'kasl.privacyIncidents.clock.report.pending': '아직 신고하지 않았습니다',
  'kasl.privacyIncidents.clock.report.basis.possibility':
    '유출 가능성만 있는 동안에는 신고 의무가 없습니다. 유출을 확인하면 사고의 종류를 "유출"로 변경합니다. 신고 대상이면 확인한 때부터 72시간 안에 신고합니다.',
  'kasl.privacyIncidents.clock.report.notYetDue': '유출을 확인하기 전이라 신고 기한이 없습니다',
  'kasl.privacyIncidents.clock.report.overdue': '기한이 지났습니다. 바로 신고해 주세요',
  'kasl.privacyIncidents.clock.intrusion': '침해사고 신고',
  'kasl.privacyIncidents.clock.intrusion.basis':
    '알게 된 때부터 24시간 안에 과학기술정보통신부나 한국인터넷진흥원에 신고합니다.',
  'kasl.privacyIncidents.clock.intrusion.basis.basis.article': '제48조의3 ①',
  'kasl.privacyIncidents.clock.intrusion.basis.basis.summary':
    '정보통신서비스 제공자는 침해사고가 발생하면 알게 된 때부터 24시간 안에 과학기술정보통신부장관이나 한국인터넷진흥원에 신고해야 합니다.',
  'kasl.privacyIncidents.clock.intrusion.pending': '아직 신고하지 않았습니다',
  'kasl.privacyIncidents.clock.intrusion.overdue': '기한이 지났습니다. 바로 신고해 주세요',
  'kasl.privacyIncidents.section.info': '사고 정보',
  'kasl.privacyIncidents.section.report': '신고 기록',
  'kasl.privacyIncidents.section.notices': '통지',
  'kasl.privacyIncidents.section.close': '종결',
  'kasl.privacyIncidents.unnotified.title.short': '통지 기록이 없는 유출 대상',
  'kasl.privacyIncidents.unnotified.title': '아직 통지 기록이 없는 유출 대상이 있습니다',
  'kasl.privacyIncidents.unnotified.body':
    '{groups}에게 보낸 이메일 통지 기록이 없습니다. 유출을 알게 되면 해당 정보주체 모두에게 알려야 합니다. 아래 이메일 경로로 통지하거나, 다른 방법으로 알렸으면 직접 알림을, 연락처를 몰라 게시했으면 홈페이지 게시를 기록해 주세요. 이 대상의 개인정보가 유출되지 않았으면 사고 정보에서 유출 대상을 수정해 주세요.',
  'kasl.privacyIncidents.unnotified.body.basis.article': '제34조 ①',
  'kasl.privacyIncidents.unnotified.body.basis.summary':
    '유출을 알게 되면 지체 없이 해당 정보주체에게 알려야 하고, 연락처를 알 수 없는 등 정당한 사유가 있을 때만 홈페이지 게시로 갈음할 수 있습니다.',
  'kasl.privacyIncidents.undelivered.title.short': '이메일이 전송되지 않은 유출 대상',
  'kasl.privacyIncidents.undelivered.title':
    '보낸 이메일이 한 통도 전송되지 않은 유출 대상이 있습니다',
  'kasl.privacyIncidents.undelivered.body':
    '{groups}에게 이메일을 보냈지만 한 통도 전송되지 않았으므로, 이 대상에게는 아직 통지한 것이 아닙니다. 유출을 알게 되면 해당 정보주체 모두에게 알려야 합니다. 이 대상에게 이메일을 다시 보내거나, 다른 방법으로 알렸으면 직접 알림을, 연락처를 몰라 게시했으면 홈페이지 게시를 기록해 주세요.',
  'kasl.privacyIncidents.undelivered.outside':
    '{groups}에게 이메일을 보냈지만 한 통도 전송되지 않았습니다. 직접 알림이나 홈페이지 게시로 이 대상 모두에게 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.unknownContacts.title': '이메일로 통지하지 못한 사람이 있습니다',
  'kasl.privacyIncidents.unknownContacts.body':
    '이메일 주소가 없어 통지하지 못한 사람이 {count}명 있습니다. 다른 방법으로 알렸으면 직접 알림을, 연락처를 알 수 없으면 홈페이지에 30일 이상 게시하고 게시를 기록해 주세요.',
  'kasl.privacyIncidents.awaiting.title': '유출 가능성만 알리고 결과를 알리지 않은 사람이 있습니다',
  'kasl.privacyIncidents.awaiting.body':
    '유출 가능성을 이메일로 알린 정보주체 가운데 {count}명에게 아직 결과를 알리지 않았습니다. 유출된 사람에게는 유출 통지를, 유출되지 않은 것을 확인한 사람에게는 유출되지 않음 통지를 보내 주세요. 다른 방법으로 알렸으면 직접 알림이나 홈페이지 게시를 기록해 주세요. 탈퇴나 파기로 정보가 삭제되어 더 알릴 수 없는 사람은 세지 않습니다.',
  'kasl.privacyIncidents.awaiting.body.possibility':
    '유출 가능성을 이메일로 알린 정보주체 가운데 {count}명에게 아직 결과를 알리지 않았습니다. 유출되지 않은 것을 확인했으면 유출되지 않음 통지를 보내 주세요. 유출을 확인했으면 사고의 종류를 "유출"로 변경한 뒤 유출 통지를 보내 주세요. 탈퇴나 파기로 정보가 삭제되어 더 알릴 수 없는 사람은 세지 않습니다.',
  'kasl.privacyIncidents.awaiting.body.outside':
    '유출 가능성을 이메일로 알린 정보주체 가운데 {count}명에게 이메일로 결과를 알린 기록이 없습니다. 직접 알림이나 홈페이지 게시로 결과를 알린 기록이 있지만 그 가운데 누가 받았는지는 셀 수 없습니다. 이 사람들 모두에게 이미 알렸으면 따로 할 일은 없습니다. 종결할 때 확인합니다. 알리지 않은 사람이 있으면 유출 통지나 유출되지 않음 통지를 보내 주세요.',
  'kasl.privacyIncidents.info.edit': '사고 정보 수정',
  'kasl.privacyIncidents.info.save': '사고 정보 저장',
  'kasl.privacyIncidents.info.saved': '사고 정보를 수정했습니다. 감사 로그에 남았습니다.',
  'kasl.privacyIncidents.report.edit': '신고 기록 수정',
  'kasl.privacyIncidents.report.save': '신고 기록 저장',
  'kasl.privacyIncidents.report.saved': '신고 기록을 수정했습니다. 감사 로그에 남았습니다.',
  'kasl.privacyIncidents.report.nowRequired.badge': '신고 대상이 됨',
  'kasl.privacyIncidents.report.nowRequired.title': '신고 대상이 되었습니다',
  'kasl.privacyIncidents.report.nowRequired':
    '"신고 대상 아님"으로 기록했지만, 유출 통지를 한 사람이 늘어나는 등 그 뒤에 기록이 변경되어 지금은 신고 대상입니다. 개인정보보호위원회나 한국인터넷진흥원에 신고한 뒤 신고 기록을 수정해 주세요. 같은 사람이 겹쳐 세어졌으면 사고 정보에서 정보주체 수를 확인한 수로 수정해 주세요.',

  'kasl.privacyIncidents.channel.already':
    '이 사고로 이미 통지 {total}건을 했습니다. 마지막 통지 일시는 {at}입니다. 같은 통지를 다시 보내는 것이 아닌지 확인해 주세요.',
  // 통지 목록
  'kasl.privacyIncidents.notices.caption': '이 사고의 통지',
  'kasl.privacyIncidents.notices.summary':
    '모두 {total}건. 통지 대상은 {people}입니다. 보낸 순서로 표시됩니다.',
  'kasl.privacyIncidents.notices.summary.failed':
    '모두 {total}건. 통지 대상은 {people}이고, 그 가운데 정보주체에게 전송하지 못한 이메일이 {failed}통 있습니다. 보낸 순서로 표시됩니다.',
  'kasl.privacyIncidents.notices.summary.undelivered':
    '모두 {total}건. 이메일이 정보주체에게 한 통도 전송되지 않아 통지한 사람이 없습니다. 보낸 순서로 표시됩니다.',
  'kasl.privacyIncidents.notices.counting.title': '통지 대상의 수를 세는 방법',
  'kasl.privacyIncidents.notices.counting':
    '이메일은 같은 경로로 여러 번 보내도 한 사람을 한 번만 셉니다. 경로가 다른 통지와 직접 알림은 같은 사람이 겹쳤는지 알 수 없어, 겹쳤을 때의 최소 수와 겹치지 않았을 때의 최대 수를 함께 표시합니다.',
  'kasl.privacyIncidents.notices.counting.more':
    '직접 알림은 관리자가 입력한 사람 수로 세고, 입력하지 않은 직접 알림과 홈페이지 게시는 몇 명이 보았는지 알 수 없어 세지 않습니다. 이메일의 통지 대상에는 전송 중이거나 전송하지 못한 사람도 들어 있고, 한 통도 전송되지 않은 통지의 대상은 세지 않습니다. "전송됨"은 이메일 서비스가 이메일을 접수했다는 뜻이며, 정보주체의 받은편지함에 도착했는지는 이 화면에서 알 수 없습니다. 신고 대상인지는 사고 정보의 정보주체 수로 판단합니다. 입력하지 않았거나 유출 통지를 한 사람보다 적으면, 유출 통지를 한 사람의 최대 수에 유출 통지에서 연락처를 몰라 보내지 못한 수를 더해 판단합니다. 이메일을 전송하지 못한 사람도 개인정보가 유출된 사람이므로 이 수에 포함합니다.',
  'kasl.privacyIncidents.notices.empty':
    '아직 통지가 없습니다. 아래의 이메일 통지나 직접 알림·홈페이지 게시 기록으로 추가합니다.',
  'kasl.privacyIncidents.notices.sentAt': '통지 일시',
  'kasl.privacyIncidents.notices.channel': '경로',
  'kasl.privacyIncidents.notices.recipients': '통지 대상 수',
  'kasl.privacyIncidents.notices.recipients.none': '셀 수 없음(게시)',
  'kasl.privacyIncidents.notices.detail': '방법·대상',
  'kasl.privacyIncidents.notices.createdBy': '기록한 사람',
  'kasl.privacyIncidents.notices.items.header': '알린 글',
  'kasl.privacyIncidents.notices.items': '알린 글 보기',
  'kasl.privacyIncidents.notices.posting': '{location} ({from} ~ {until})',
  'kasl.privacyIncidents.notices.unknown': '연락처 모름 {count}건',
  'kasl.privacyIncidents.notices.mail.pending': '전송 중 {count}통',
  'kasl.privacyIncidents.notices.mail.sent': '전송됨 {count}통',
  'kasl.privacyIncidents.notices.mail.failed': '전송 실패 {count}통',
  'kasl.privacyIncidents.mailPending.body':
    '정보주체에게 보낼 이메일 가운데 아직 전송 중인 것이 {count}통 있습니다. 전송하지 못한 이메일은 최대 5일 동안 다시 시도합니다. 이메일 서비스의 하루 발송 한도에 걸리면 며칠이 걸릴 수 있으니, 통지 기한까지 전송되기 어려우면 아직 받지 못한 정보주체에게 문자·전화·서면으로 직접 알리고 기록해 주세요.',
  'kasl.privacyIncidents.mailPending.body.closed':
    '정보주체에게 보낸 이메일 가운데 아직 전송 중인 것이 {count}통 있습니다. 전송하지 못한 이메일은 최대 5일 동안 다시 시도하고, 끝내 전송하지 못하면 대시보드의 할 일에서 관리자에게 알립니다. 통지 기한까지 전송되기 어려우면 종결을 취소한 뒤, 아직 받지 못한 정보주체에게 문자·전화·서면으로 직접 알리고 기록해 주세요. 그런 다음 다시 종결합니다.',
  'kasl.privacyIncidents.mailPending.refresh': '전송 결과 새로 고침',
  'kasl.privacyIncidents.mailPending.refreshing': '전송 결과를 불러오는 중입니다.',
  'kasl.privacyIncidents.mailPending.refreshed':
    '{time}에 전송 결과를 확인했습니다. 정보주체에게 보내는 이메일 {count}통이 아직 전송 중입니다.',
  'kasl.privacyIncidents.mailPending.finished':
    '{time}에 전송 결과를 확인했습니다. 정보주체에게 보내는 이메일의 전송이 모두 끝났습니다.',
  'kasl.privacyIncidents.mailPending.finished.failed':
    '{time}에 전송 결과를 확인했습니다. 전송이 끝났지만 정보주체에게 전송하지 못한 이메일이 {count}통 있습니다.',
  'kasl.privacyIncidents.mailFailed.title': '정보주체에게 전송하지 못한 이메일이 있습니다',
  'kasl.privacyIncidents.mailFailed.body':
    '이메일 {count}통을 끝내 전송하지 못했습니다. 그 이메일을 받을 정보주체 모두에게 다른 방법으로 알린 기록이 아직 없습니다. 다른 방법으로도 알리지 않은 정보주체에게는 통지한 것이 아닙니다. 위 통지 기록의 [전송하지 못한 사람 보기]에서 누구인지 확인해, 이메일 발송 설정을 확인한 뒤 이메일을 다시 보내거나 문자·전화·서면으로 직접 알리고 기록해 주세요.',
  'kasl.privacyIncidents.mailFailed.closed':
    '이 사고를 종결할 때 전송 중이던 이메일 {count}통을 끝내 전송하지 못했습니다. 다른 방법으로도 알리지 않은 정보주체에게는 통지한 것이 아닙니다. 위 통지 기록의 [전송하지 못한 사람 보기]에서 누구인지 확인하고, 종결을 취소한 뒤 그 정보주체에게 문자·전화·서면으로 직접 알리고 기록하거나 이메일을 다시 보내고, 다시 종결해 주세요.',
  'kasl.privacyIncidents.mailFailed.resend':
    '같은 대상에게 이메일을 다시 보내면 이미 전송된 사람에게도 한 번 더 전송됩니다.',
  'kasl.privacyIncidents.mailFailed.resend.notLeaked':
    '유출되지 않음 통지를 다시 보내면 이미 전송된 사람은 제외하고 전송합니다. 처음 보낸 날부터 30일이 지나면 누가 받지 못했는지 알 수 없어 이메일로 다시 보낼 수 없으니, 문자·전화·서면으로 알려 주세요.',
  'kasl.privacyIncidents.list.mailFailed': '이메일 전송 실패 {count}통',
  'kasl.privacyIncidents.list.mailPending': '이메일 전송 중 {count}통',
  'kasl.privacyIncidents.failedPeople.open': '전송하지 못한 사람 보기',
  'kasl.privacyIncidents.failedPeople.title': '통지 이메일을 전송하지 못한 사람',
  'kasl.privacyIncidents.failedPeople.description':
    '{at}에 보낸 통지 이메일을 끝내 전송하지 못한 정보주체입니다. 이 가운데 다른 방법으로도 알리지 않은 정보주체에게는 통지한 것이 아니므로 문자·전화·서면으로 직접 알리고, 유출 사고 화면의 "직접 알림 기록"에 입력해 주세요. 여기에 표시된 사람은 개인정보 접속기록에 남습니다.',
  'kasl.privacyIncidents.failedPeople.reauth':
    '통지 이메일을 전송하지 못한 사람은 본인 확인을 해야 볼 수 있습니다. 다시 시도를 눌러 패스키로 인증해 주세요.',
  'kasl.privacyIncidents.failedPeople.closed':
    '종결한 사고에는 기록할 수 없습니다. 이 사람들에게 직접 알린 것을 더 기록해야 하면 먼저 종결을 취소한 뒤 기록하고 다시 종결해 주세요.',
  'kasl.privacyIncidents.failedPeople.contact':
    '기록을 열면 전화번호처럼 이메일 말고 다른 연락처가 있는지 확인할 수 있습니다. 비회원 댓글에는 이메일 말고 다른 연락처가 없습니다. 연락처를 알 수 없는 사람에게는 홈페이지에 {days}일 이상 게시하는 것으로 통지를 갈음할 수 있습니다.',
  'kasl.privacyIncidents.failedPeople.contact.basis.article': '제39조 ③, 제39조의3 ④',
  'kasl.privacyIncidents.failedPeople.contact.basis.summary':
    '정보주체의 연락처를 알 수 없는 등 정당한 사유가 있으면 인터넷 홈페이지에 30일 이상 게시하는 것으로 통지를 갈음할 수 있습니다.',
  'kasl.privacyIncidents.failedPeople.caption': '이메일을 전송하지 못한 사람',
  'kasl.privacyIncidents.failedPeople.summary': '모두 {total}명.',
  'kasl.privacyIncidents.failedPeople.empty': '찾을 수 있는 사람이 없습니다.',
  'kasl.privacyIncidents.failedPeople.email': '이메일',
  'kasl.privacyIncidents.failedPeople.records': '통지를 보낸 근거가 된 기록',
  'kasl.privacyIncidents.failedPeople.addressChanged': '통지 뒤에 이메일 변경됨',
  'kasl.privacyIncidents.failedPeople.record.member': '회원 {name}(회원 번호 {id})',
  'kasl.privacyIncidents.failedPeople.record.form-submission': '{name} 제출 {id}번({date})',
  'kasl.privacyIncidents.failedPeople.record.comment': '비회원 댓글 {id}번, 작성자 {name}({date})',
  'kasl.privacyIncidents.failedPeople.record.other': '기록 {id}번',
  'kasl.privacyIncidents.failedPeople.record.more': '그 밖에 {count}건',
  'kasl.privacyIncidents.failedPeople.unmatched':
    '전송하지 못한 이메일 가운데 {count}통은 받을 사람을 확정할 수 없습니다. 통지를 보낸 뒤에 회원이 탈퇴했거나, 폼 제출이나 댓글이 삭제됐거나, 회원이 이메일을 변경했기 때문입니다. 연락처가 삭제되어 알 수 없는 사람에게는 홈페이지에 {days}일 이상 게시해 알려 주세요.',
  'kasl.privacyIncidents.failedPeople.unmatched.changed':
    '통지를 보낸 뒤에 이메일을 변경한 사람은 표에 "통지 뒤에 이메일 변경됨"으로 표시했습니다. 그 사람에게 전송됐는지는 알 수 없으므로 함께 알려 주세요.',
  'kasl.privacyIncidents.failedPeople.forgotten':
    '이메일을 보낸 지 30일이 지나 누구에게 전송하지 못했는지 이제 알 수 없습니다. 이 통지의 대상 모두에게 문자·전화·서면으로 직접 알려 주세요. 연락처를 알 수 없는 사람에게는 홈페이지에 {days}일 이상 게시해 알려 주세요.',
  'kasl.privacyIncidents.failedPeople.forgotten.resend':
    '이메일을 같은 대상에게 다시 보내도 됩니다. 이미 전송된 사람에게도 한 번 더 전송됩니다.',
  'kasl.privacyIncidents.channel.MANUAL': '직접 알림',
  'kasl.privacyIncidents.channel.POSTING': '홈페이지 게시',
  'kasl.privacyIncidents.noticeKind': '통지의 종류',
  'kasl.privacyIncidents.noticeKind.recording.help':
    '처음 알리는지, 확인된 내용을 더 알리는지 선택합니다.',
  'kasl.privacyIncidents.noticeKind.help.more':
    '추가 통지는 「개인정보 보호법 시행령」 제39조 ②, 유출 아님 확인 통지는 같은 영 제39조의3 ③이 정합니다.',
  'kasl.privacyIncidents.noticeKind.help.basis.article': '제34조 ①·②',
  'kasl.privacyIncidents.noticeKind.help.basis.summary':
    '유출등을 알게 되면 지체 없이 정보주체에게 알려야 하고(①), 대통령령으로 정하는 유출등의 가능성을 알게 되었을 때에도 알려야 합니다(②).',
  'kasl.privacyIncidents.noticeKind.BREACH': '유출 통지',
  'kasl.privacyIncidents.noticeKind.POSSIBILITY': '유출 가능성 통지',
  'kasl.privacyIncidents.noticeKind.FOLLOW_UP': '추가 통지',
  'kasl.privacyIncidents.noticeKind.NOT_LEAKED': '유출되지 않음 통지',

  // 메일 통지 경로와 기록
  'kasl.privacyIncidents.mail.help':
    '경로마다 받는 사람을 선택하고, 받는 사람 수와 전송되는 이메일을 확인한 뒤 전송합니다. "유출 대상"으로 표시된 경로가 이 사고의 유출 대상에게 통지하는 경로입니다.',
  'kasl.privacyIncidents.mail.none':
    '이 사이트에는 이메일로 통지할 경로가 없습니다. 직접 알리거나 홈페이지에 게시하고 기록해 주세요.',
  'kasl.privacyIncidents.mail.affected': '유출 대상',
  'kasl.privacyIncidents.manual.title': '직접 알림 기록',
  'kasl.privacyIncidents.manual.description':
    '이 화면 밖에서 이메일·문자·전화·서면으로 정보주체에게 알린 내역을 기록합니다. 알린 글도 함께 남깁니다.',
  'kasl.privacyIncidents.manual.save': '직접 알림 기록',
  'kasl.privacyIncidents.manual.saved': '직접 알림을 기록했습니다.',
  'kasl.privacyIncidents.posting.title': '홈페이지 게시 기록',
  'kasl.privacyIncidents.posting.description':
    '연락처를 알 수 없는 정보주체를 위해 홈페이지(팝업존이나 공지 게시판 등)에 게시한 내역을 기록합니다. 게시한 글도 함께 남깁니다.',
  'kasl.privacyIncidents.posting.save': '홈페이지 게시 기록',
  'kasl.privacyIncidents.posting.saved': '홈페이지 게시를 기록했습니다.',
  'kasl.privacyIncidents.field.noticedAt': '통지 일시',
  'kasl.privacyIncidents.field.noticedAt.help':
    '실제로 알린 날짜와 시각을 입력합니다. 기한(알게 된 때부터 72시간)은 이 시각으로 따집니다.',
  'kasl.privacyIncidents.field.noticedAt.posting': '게시 시작 일시',
  'kasl.privacyIncidents.field.noticedAt.posting.help':
    '실제로 게시를 시작한 날짜와 시각을 입력합니다. 기한(알게 된 때부터 72시간)은 이 시각으로 따집니다.',
  'kasl.privacyIncidents.field.noticedAt.help.basis.article': '제39조 ①',
  'kasl.privacyIncidents.field.noticedAt.help.basis.summary':
    '유출등을 알게 되었을 때에는 정당한 사유가 없으면 72시간 이내에 정보주체에게 알려야 합니다.',
  'kasl.privacyIncidents.field.manualMethod': '알린 방법',
  'kasl.privacyIncidents.field.manualMethod.help':
    '전화, 문자, 우편, 서면 등 무엇으로 알렸는지 입력합니다.',
  'kasl.privacyIncidents.field.manualMethod.help.more': '알린 사실을 증명하는 기록입니다.',
  'kasl.privacyIncidents.field.recipientCount': '알린 사람 수',
  'kasl.privacyIncidents.field.recipientCount.help':
    '알면 숫자로 입력합니다. 이메일로 이미 알린 사람에게 다시 알린 것이어도 그대로 입력합니다.',
  'kasl.privacyIncidents.field.audience': '알린 대상',
  'kasl.privacyIncidents.field.audience.help':
    '어느 유출 대상에게 알렸는지 입력합니다. 입력하지 않아도 됩니다. 개인의 이름이나 연락처는 입력하지 않습니다.',
  'kasl.privacyIncidents.field.audience.help.more': '이 기록은 사고 기록으로 계속 남습니다.',
  'kasl.privacyIncidents.field.postingLocation': '게시한 곳',
  'kasl.privacyIncidents.field.postingLocation.help': '게시한 홈페이지의 주소나 위치를 입력합니다.',
  'kasl.privacyIncidents.field.postingLocation.help.more': '게시한 사실을 증명하는 기록입니다.',
  'kasl.privacyIncidents.field.postingUntil': '게시 끝 날짜',
  'kasl.privacyIncidents.field.postingUntil.help':
    '연락처를 몰라 게시하는 통지는 {days}일 이상 게시합니다.',
  'kasl.privacyIncidents.field.postingUntil.help.basis.article': '제39조 ③',
  'kasl.privacyIncidents.field.postingUntil.help.basis.summary':
    '정보주체의 연락처를 알 수 없는 등 정당한 사유가 있으면 홈페이지에 30일 이상 게시하는 것으로 통지를 갈음할 수 있습니다.',

  // 메일 경로 화면(폼·회원·댓글 공용)
  'kasl.privacyIncidents.channel.deadline': '{deadline}까지',
  'kasl.privacyIncidents.channel.closed.title': '종결한 사고입니다',
  'kasl.privacyIncidents.channel.closed.body':
    '종결한 사고에는 통지를 추가할 수 없습니다. 추가로 알릴 내용이 있으면 사고 화면에서 종결을 취소해 주세요.',
  'kasl.privacyIncidents.irreversible.title': '보낸 통지는 되돌릴 수 없습니다',
  'kasl.privacyIncidents.irreversible.body':
    '[통지 보내기]를 누르면 받는 사람 수와 전송되는 이메일을 다시 확인하는 창이 표시됩니다. 그 창에서 확인해야 이메일이 전송됩니다. 전송하면 이 사고의 통지 목록에 기록됩니다.',
  'kasl.privacyIncidents.preview.action': '받는 사람 수와 이메일 확인',
  'kasl.privacyIncidents.preview.title': '받는 사람 수',
  'kasl.privacyIncidents.preview.unknown':
    '이메일 주소가 없어 이메일로 알릴 수 없는 사람이 {count}명 있습니다.',
  'kasl.privacyIncidents.preview.posting':
    '이메일을 받지 못하는 사람이 있다면: 이메일을 남기지 않았거나 이 조건에 해당하지 않아 알릴 방법이 없는 사람이 있을 수 있습니다. 그런 사람을 위해 같은 내용을 사이트 홈페이지(공지 게시판이나 팝업존)에 {days}일 이상 게시하고, 사고 화면의 [홈페이지 게시 기록]에 기록합니다.',
  'kasl.privacyIncidents.preview.posting.basis.article': '제39조 ③',
  'kasl.privacyIncidents.preview.posting.basis.summary':
    '정보주체의 연락처를 알 수 없는 등 정당한 사유가 있으면 통지할 사항을 홈페이지에 30일 이상 게시해 통지를 갈음할 수 있습니다.',
  'kasl.privacyIncidents.send.action': '통지 보내기',
  'kasl.privacyIncidents.confirm.title': '{kind} 보내기',
  'kasl.privacyIncidents.confirm.irreversible': '전송한 이메일은 되돌릴 수 없습니다.',
  'kasl.privacyIncidents.confirm.agree':
    '{people}에게 이메일이 전송되며, 전송한 이메일은 되돌릴 수 없다는 것을 확인했습니다.',
  'kasl.privacyIncidents.confirm.agree.required': '보내려면 위 내용을 확인하고 체크해 주세요.',
  'kasl.privacyIncidents.confirm.action': '{people}에게 전송',
  'kasl.privacyIncidents.channel.sent':
    '{people}에게 보낼 이메일의 전송을 시작했습니다. 전송된 수와 실패한 수는 이 사고의 통지 목록에서 확인해 주세요.',

  // 폼 경로
  'kasl.privacyIncidents.formNotice.description':
    '폼(문의·신청)을 제출한 사람에게 제출할 때 받은 이메일로 알립니다. 주소는 화면에 표시되지 않고 수만 표시됩니다.',
  'kasl.privacyIncidents.form.forms': '통지할 폼',
  'kasl.privacyIncidents.form.forms.help':
    '유출된 제출이 있는 폼을 하나 이상 선택합니다. 폼마다 통지를 보낼 이메일 항목이 정해집니다.',
  'kasl.privacyIncidents.form.forms.none': '이 사이트에는 선택할 수 있는 폼이 없습니다.',
  'kasl.privacyIncidents.form.noEmail':
    '이 폼에는 이메일 항목이 없어 제출자를 연락처 모름으로 셉니다. 홈페이지 게시로 알립니다.',
  'kasl.privacyIncidents.form.replyField':
    '답변을 받는 폼이라 답변을 받을 이메일 항목({field})으로 보냅니다.',
  'kasl.privacyIncidents.form.onlyField': '이메일 항목 {field}(으)로 보냅니다.',
  'kasl.privacyIncidents.form.emailField': '{form}: 어느 항목이 제출한 본인의 주소인가요?',
  'kasl.privacyIncidents.form.emailField.help':
    '이메일 항목이 여럿인 폼입니다. 본인이 아닌 주소(추천인 등)로 보내면 통지가 아닙니다.',
  'kasl.privacyIncidents.form.period': '제출 기간',
  'kasl.privacyIncidents.form.period.help':
    '유출된 제출이 들어온 기간을 날짜로 입력합니다. 끝 날짜의 제출까지 포함합니다.',
  'kasl.privacyIncidents.form.from': '시작 날짜',
  'kasl.privacyIncidents.form.until': '끝 날짜',
  'kasl.privacyIncidents.form.statuses': '처리 상태',
  'kasl.privacyIncidents.form.statuses.help': '선택하지 않으면 모든 상태의 제출에 보냅니다.',
  'kasl.privacyIncidents.form.preview.count':
    '받는 사람은 {mails}명입니다. 같은 이메일 주소로 여러 번 제출한 경우에도 한 통만 전송됩니다.',
  'kasl.privacyIncidents.form.confirm.body': '폼 제출자 {mails}에게 {kind}의 이메일을 전송합니다.',
  'kasl.privacyIncidents.form.error.forms': '통지할 폼을 하나 이상 선택해 주세요.',
  'kasl.privacyIncidents.form.error.emailField':
    '이 폼에서 통지를 보낼 이메일 항목을 선택해 주세요.',
  'kasl.privacyIncidents.form.error.from': '제출 기간의 시작 날짜를 입력해 주세요.',
  'kasl.privacyIncidents.form.error.until': '제출 기간의 끝 날짜를 입력해 주세요.',
  'kasl.privacyIncidents.form.error.range':
    '시작 날짜가 끝 날짜보다 늦습니다. 날짜를 변경해 주세요.',
  'kasl.privacyIncidents.form.error.noRecipients':
    '선택한 조건에 맞는 받는 사람이 없습니다. 조건을 변경하거나 홈페이지 게시로 알려 주세요.',

  // 종결
  'kasl.privacyIncidents.close.title': '사고 종결',
  'kasl.privacyIncidents.close.description':
    '종결하면 사고 정보와 신고 기록을 수정하거나 통지를 추가할 수 없습니다. 종결한 뒤 추가로 알릴 내용이 확인되면 종결을 취소하고 통지합니다. 피해 최소화 조치 내역을 입력해 주세요.',
  'kasl.privacyIncidents.close.help':
    '통지(홈페이지 게시 포함)와 신고를 마치면 피해 최소화 조치 내역을 입력하고 종결합니다.',
  'kasl.privacyIncidents.close.help.basis.article': '제34조 ③',
  'kasl.privacyIncidents.close.help.basis.summary':
    '개인정보가 유출되면 회수·삭제 등 피해 확산을 방지하는 조치를 포함해 피해를 최소화하는 대책을 마련하고 필요한 조치를 해야 합니다.',
  'kasl.privacyIncidents.close.blocked.title': '아직 종결할 수 없습니다',
  'kasl.privacyIncidents.close.blocked.notice':
    '통지 기록이 없습니다. 정보주체에게 통지했거나 유출되지 않았다고 알렸으면 그 통지를 먼저 기록해 주세요.',
  'kasl.privacyIncidents.close.blocked.undelivered':
    '정보주체에게 보낸 이메일이 한 통도 전송되지 않았습니다. 이메일을 다시 보내거나 직접 알림·홈페이지 게시를 기록해 주세요.',
  'kasl.privacyIncidents.close.blocked.breach':
    '유출 가능성을 알린 뒤 유출을 확인했으므로 정보주체에게 유출 통지를 해야 합니다.',
  'kasl.privacyIncidents.close.blocked.groups':
    '{groups}에게 알린 기록이 없습니다. 이메일로 통지하거나 직접 알림·홈페이지 게시를 기록해 주세요. 유출 대상이 아니면 사고 정보를 수정해 주세요.',
  'kasl.privacyIncidents.close.blocked.unknown':
    '이메일 주소가 없어 통지하지 못한 사람이 있는데 직접 알림이나 홈페이지 게시 기록이 없습니다.',
  'kasl.privacyIncidents.close.blocked.report':
    '유출을 확인한 사고인데 개인정보보호위원회 신고가 "아직 안 함"입니다. 신고한 뒤 신고 기록을 수정해 주세요.',
  'kasl.privacyIncidents.close.blocked.report.nowRequired':
    '개인정보보호위원회에 신고해야 하는데 "신고 대상 아님"으로 기록되어 있습니다. 신고한 뒤 신고 기록을 수정해 주세요.',
  'kasl.privacyIncidents.close.blocked.intrusion':
    '침해사고 신고가 "아직 안 함"입니다. 신고한 뒤 신고 기록을 수정해 주세요.',
  'kasl.privacyIncidents.close.action': '종결',
  'kasl.privacyIncidents.close.done': '사고를 종결했습니다.',
  'kasl.privacyIncidents.close.relief':
    '침해사고를 신고한 정보통신서비스 제공자는 신고한 날부터 14일 안에 이용자 피해구제 조치의 내용, 대상과 범위, 결과를 과학기술정보통신부장관에게 제출해야 합니다. 사고를 종결해도 이 기한은 그대로이니 제출했는지 확인해 주세요.',
  'kasl.privacyIncidents.close.mailPending':
    '정보주체에게 보낸 이메일 가운데 아직 전송 중인 것이 {count}통 있습니다. 종결해도 전송은 계속되고, 전송이 늦어지거나 실패하면 대시보드의 할 일에서 관리자에게 알립니다.',
  'kasl.privacyIncidents.close.coverage.notice':
    '{groups}에게 보낸 이메일 통지 기록이 없습니다. 직접 알림이나 홈페이지 게시로 이 대상 모두에게 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.close.coverage.confirm':
    '이메일 통지 기록이 없는 유출 대상에게도 직접 알림이나 홈페이지 게시로 알렸습니다',
  'kasl.privacyIncidents.close.coverage.confirm.failed':
    '이메일 전송에 실패한 사람에게도 다른 방법으로 알렸습니다',
  'kasl.privacyIncidents.close.coverage.confirm.both':
    '이메일 통지 기록이 없는 유출 대상과 이메일 전송에 실패한 사람에게도 직접 알림이나 홈페이지 게시로 알렸습니다',
  'kasl.privacyIncidents.close.coverage.failed':
    '정보주체에게 전송하지 못한 이메일이 {count}통 있습니다. 받지 못한 사람에게 이메일을 다시 보냈거나 다른 방법으로 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.close.result.awaiting':
    '유출 가능성을 알린 정보주체 가운데 {count}명에게 결과를 알린 이메일 기록이 없습니다. 탈퇴나 파기로 정보가 삭제되어 더 알릴 수 없는 사람은 이미 제외한 수입니다. 이 사람들 모두에게 유출 통지나 유출되지 않음 통지를 했는지 확인해 주세요.',
  'kasl.privacyIncidents.close.result.outsideMail':
    '유출 가능성을 직접 알림이나 홈페이지 게시로 알렸습니다. 누가 받았는지 이 화면에서 셀 수 없으므로, 그 정보주체 모두에게 결과를 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.close.result.confirm':
    '유출 가능성을 알린 정보주체 가운데 정보가 삭제되어 더 알릴 수 없는 사람을 제외한 모두에게 결과(유출 통지나 유출되지 않음 통지)를 알렸습니다',
  'kasl.privacyIncidents.close.result.confirm.possibility':
    '유출 가능성을 알린 정보주체 가운데 정보가 삭제되어 더 알릴 수 없는 사람을 제외한 모두에게 결과를 알렸거나, 유출됐는지 끝내 확인되지 않아 알릴 결과가 없습니다',
  'kasl.privacyIncidents.reopen.title': '사고 종결 취소',
  'kasl.privacyIncidents.reopen.action': '종결 취소',
  'kasl.privacyIncidents.reopen.description':
    '종결을 취소하면 통지를 추가하거나 사고 정보와 신고 기록을 수정할 수 있습니다. 마친 뒤 다시 종결해 주세요. 이 기록의 보관 기간은 다시 종결한 때부터 계산합니다.',
  'kasl.privacyIncidents.reopen.description.basis.article': '제39조 ②',
  'kasl.privacyIncidents.reopen.description.basis.summary':
    '먼저 통지한 뒤 추가로 확인되는 내용은 확인되는 즉시 통지해야 합니다.',
  'kasl.privacyIncidents.reopen.done': '사고의 종결을 취소했습니다.',
  'kasl.privacyIncidents.field.mitigation': '피해 최소화 조치 내역',
  'kasl.privacyIncidents.field.mitigation.help':
    '유출된 정보의 회수·삭제 요청, 접근 차단, 재발 방지 조치 등을 입력합니다.',
  'kasl.privacyIncidents.field.mitigation.help.more':
    '개인정보처리자가 해야 하는 조치를 이행했음을 증명하는 기록입니다.',
  'kasl.privacyIncidents.field.mitigation.help.basis.article': '제34조 ③',
  'kasl.privacyIncidents.field.mitigation.help.basis.summary':
    '유출등이 되면 회수·삭제 등 피해 확산을 방지하는 조치를 포함해 피해를 최소화할 대책을 마련하고 필요한 조치를 해야 합니다.',

  // 오류
  'kasl.privacyIncidents.error.title': '사고 이름을 입력해 주세요.',
  'kasl.privacyIncidents.error.kind': '사고의 종류를 선택해 주세요.',
  'kasl.privacyIncidents.error.knownAt':
    '알게 된 일시를 입력해 주세요. 지금이거나 그 전이어야 합니다.',
  'kasl.privacyIncidents.error.breachConfirmedAt':
    '유출을 확인한 일시를 입력해 주세요. 알게 된 일시와 지금 사이여야 합니다.',
  'kasl.privacyIncidents.error.knownHow': '알게 된 경위를 입력해 주세요.',
  'kasl.privacyIncidents.error.affectedGroups': '유출 대상 정보주체를 하나 이상 선택해 주세요.',
  'kasl.privacyIncidents.error.subjectEstimate': '정보주체 수는 0 이상의 숫자로 입력해 주세요.',
  'kasl.privacyIncidents.error.sensitiveOrUnique':
    '민감정보·고유식별정보가 들어 있는지 선택해 주세요. 모르면 "모름"을 선택합니다.',
  'kasl.privacyIncidents.error.externalIntrusion':
    '외부의 불법 접근으로 생겼는지 선택해 주세요. 모르면 "모름"을 선택합니다.',
  'kasl.privacyIncidents.error.reportStatus': '개인정보보호위원회에 신고했는지 선택해 주세요.',
  'kasl.privacyIncidents.error.reportRequired':
    '이 사고는 신고 대상입니다. "신고함"이나 "아직 안 함"을 선택해 주세요.',
  'kasl.privacyIncidents.error.reportedAt':
    '신고 일시를 입력해 주세요. 알게 된 일시와 현재 시각 사이여야 합니다.',
  'kasl.privacyIncidents.error.reportNote': '신고 대상이 아닌 사유를 입력해 주세요.',
  'kasl.privacyIncidents.error.reportMitigatedNote':
    '위험이 현저히 낮아졌다고 판단한 조치와 사유를 입력해 주세요.',
  'kasl.privacyIncidents.error.intrusionReportStatus': '침해사고를 신고했는지 선택해 주세요.',
  'kasl.privacyIncidents.error.intrusionReportedAt':
    '침해사고 신고 일시를 입력해 주세요. 알게 된 일시와 현재 시각 사이여야 합니다.',
  'kasl.privacyIncidents.error.intrusionReportNote':
    '갈음한 신고나 해당하지 않는 사유를 입력해 주세요.',
  'kasl.privacyIncidents.error.lateReason': '기한을 넘긴 사유를 입력해 주세요.',
  'kasl.privacyIncidents.error.noticeKind': '통지의 종류를 선택해 주세요.',
  'kasl.privacyIncidents.error.noticedAt':
    '통지 일시는 유출을 알게 된 일시와 지금 사이의 시각으로 입력해 주세요.',
  'kasl.privacyIncidents.error.noticedAt.posting':
    '게시 시작 일시는 유출을 알게 된 일시와 지금 사이의 시각으로 입력해 주세요.',
  'kasl.privacyIncidents.error.manualMethod': '알린 방법을 입력해 주세요.',
  'kasl.privacyIncidents.error.recipientCount': '알린 사람 수는 0 이상의 숫자로 입력해 주세요.',
  'kasl.privacyIncidents.error.postingLocation': '게시한 곳을 입력해 주세요.',
  'kasl.privacyIncidents.error.postingUntil': '게시 끝 날짜를 입력해 주세요.',
  'kasl.privacyIncidents.error.postingMin':
    '연락처를 몰라 게시하는 통지는 {days}일 이상 게시해야 합니다(「개인정보 보호법 시행령」 제39조 ③). 끝 날짜를 변경해 주세요.',
  'kasl.privacyIncidents.error.mitigation': '피해 최소화 조치 내역을 입력해 주세요.',
  'kasl.privacyIncidents.error.coverage':
    '이메일 통지 기록이 없는 유출 대상에게 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.error.coverage.failed':
    '이메일 전송에 실패한 사람에게 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.error.coverage.both':
    '이메일 통지 기록이 없는 유출 대상과 이메일 전송에 실패한 사람에게 알렸는지 확인해 주세요.',
  'kasl.privacyIncidents.error.result':
    '유출 가능성을 알린 정보주체에게 결과를 알렸는지 확인해 주세요.',
} as const;
