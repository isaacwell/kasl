import { koReportShell } from './ko.shell.ts';

/** 신고 기능의 공개 화면 문구 */
export const koReport = {
  ...koReportShell,
  'kasl.report.error.emailRequired': '이메일을 입력해 주세요.',
  'kasl.report.error.emailFormat':
    '이메일 주소 형식이 올바르지 않습니다. name@example.com처럼 입력해 주세요.',
  'kasl.report.error.rateLimited': '요청이 너무 잦습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.report.error.rateLimitedFor': '요청이 너무 잦습니다. {minutes}분 뒤에 다시 시도해 주세요.',
  'kasl.report.error.network': '서버에 연결하지 못했습니다. 연결을 확인하고 다시 시도해 주세요.',
  'kasl.report.error.unknown': '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  'kasl.report.reason': '신고 사유',
  'kasl.report.choose': '선택',
  'kasl.report.reason.RIGHTS_INFRINGEMENT': '권리 침해(명예훼손, 사생활 침해, 저작권 등)',
  'kasl.report.reason.ILLEGAL_FILMING': '불법촬영물',
  'kasl.report.reason.ILLEGAL_CONTENT': '그 밖의 불법 정보',
  'kasl.report.reason.SPAM': '광고·도배',
  'kasl.report.reason.ABUSE': '욕설·괴롭힘',
  'kasl.report.reason.OTHER': '기타',
  'kasl.report.reasonHelp':
    '불법촬영물로 신고하면 확인이 끝날 때까지 해당 글을 숨김 처리해 둘 수 있습니다. 성적인 내용이 아닌 사진(예: 허락 없이 찍은 얼굴 사진)은 "권리 침해"(초상권·사생활 침해)로 신고해 주세요.',
  'kasl.report.detail': '자세한 내용',
  'kasl.report.detailHelp':
    '신고 내용은 처리 기록으로 남아 관리자가 보게 되므로 연락처 같은 개인정보는 입력하지 마세요.',
  'kasl.report.submit': '신고하기',
  'kasl.report.cancel': '취소',
  'kasl.report.close': '닫기',
  'kasl.report.leave.report':
    '아직 신고하지 않았습니다. 이 창을 닫거나 다른 화면으로 이동하면 입력한 내용이 삭제됩니다.',
  'kasl.report.leave.formal':
    '정식 신고·삭제요청서를 아직 제출하지 않았습니다. 이 창을 닫거나 다른 화면으로 이동하면 다시 제출할 수 없습니다. 앞서 하신 신고는 그대로 접수되어 있습니다.',
  'kasl.report.error.reason': '신고 사유를 선택해 주세요.',
  'kasl.report.received':
    '신고를 접수했습니다. 관리자가 확인합니다. 처리 결과는 따로 알려 드리지 않습니다.',
  'kasl.report.received.member':
    '신고를 접수했습니다. 관리자가 확인하고 처리 결과를 회원 정보의 이메일로 알려 드립니다.',
  'kasl.report.received.email':
    '신고를 접수했습니다. 관리자가 확인하고 처리 경과와 결과를 입력하신 이메일로 알려 드립니다.',
  'kasl.report.illegalKinds': '불법촬영물 등의 종류 (여러 개 선택할 수 있습니다)',
  'kasl.report.illegalKinds.help':
    '해당하는 것을 모두 선택해 주세요. 접수하면 확인이 끝날 때까지 해당 글을 숨김 처리해 둘 수 있습니다.',
  'kasl.report.illegalKind.NONCONSENSUAL_FILMING':
    '불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍히는 사람의 뜻에 반해 찍은 촬영물이나 그 복제물',
  'kasl.report.illegalKind.NONCONSENSUAL_DISTRIBUTION':
    '불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍은 것을, 찍을 때는 동의했거나 스스로 찍었더라도 찍힌 사람의 뜻에 반해 퍼뜨린 촬영물이나 그 복제물',
  'kasl.report.illegalKind.SYNTHETIC_MEDIA':
    '허위영상물: 얼굴·몸·목소리를 본인의 뜻에 반해 성적인 모습으로 편집·합성·가공한 것',
  'kasl.report.illegalKind.SYNTHETIC_MEDIA_DISTRIBUTION':
    '허위영상물: 성적인 모습으로 편집·합성·가공한 것을, 만들 때는 본인이 동의했더라도 본인의 뜻에 반해 퍼뜨린 것',
  'kasl.report.illegalKind.CHILD_SEXUAL_EXPLOITATION': '아동·청소년성착취물',
  'kasl.report.error.illegalKinds': '해당하는 종류를 하나 이상 선택해 주세요.',
  'kasl.report.email': '처리 결과를 받을 이메일',
  'kasl.report.email.help':
    '입력하시면 처리 경과와 결과를 이 주소로 알려 드립니다. 비워 두셔도 신고는 접수됩니다.',
  'kasl.report.email.consent': '이메일 수집·이용에 동의합니다 (이메일을 입력하실 때만)',
  'kasl.report.email.consentHelp':
    '항목: 이메일. 목적: 신고 처리 경과와 결과 통지. 보유 기간: 신고 처리가 끝난 뒤 5일. 동의하지 않으셔도 신고할 수 있고, 그때는 결과를 알려 드리지 못합니다.',
  'kasl.report.email.consentRequired':
    '이메일을 입력하셨으면 수집·이용에 동의해 주세요. 동의하지 않으시려면 이메일 입력란을 비워 주세요.',
  'kasl.report.received.illegalFilming':
    '신고를 접수했습니다. 관리자가 확인합니다. 확인이 끝날 때까지 신고하신 글을 숨김 처리해 둘 수 있습니다.',
  // 연락처를 받는 신고 화면의 국외 이전 안내. 이용계약의 이행이 근거라 동의를 받지 않는다 (개인정보 보호법 제28조의8 ① 3호)
  'kasl.report.overseas.lead':
    '이 사이트는 이용약관에 정한 절차에 따라 신고를 처리하고 신고하신 분에게 결과를 알리기 위해, 신고하신 분이 입력한 정보를 아래의 해외 업체에 보냅니다.',
  'kasl.report.overseas.failed':
    '신고하신 분이 입력한 정보를 이 사이트가 해외 업체에 보내는지에 관한 안내를 불러오지 못했습니다. 이 내용은 개인정보 처리방침에서 확인하실 수 있습니다.',
  'kasl.report.overseas.policy': '개인정보 처리방침 보기',
  'kasl.report.formal.title': '정식 신고·삭제요청서',
  'kasl.report.formal.lead':
    '연락처를 남기시면 전기통신사업법에 따른 정식 신고·삭제요청으로 접수하고 처리 결과를 14일 안에 이메일로 알려 드립니다. 남기지 않으셔도 관리자가 신고를 확인합니다. 이 서식은 지금 이 창에서만, 신고를 접수한 뒤 30분 안에 제출할 수 있습니다. 창을 닫거나 다른 페이지로 이동하면 다시 제출할 수 없습니다.',
  'kasl.report.formal.name': '성명 (기관·단체면 기관·단체명)',
  'kasl.report.formal.phone': '휴대폰 번호',
  'kasl.report.formal.phone.help': '예: 010-1234-5678',
  'kasl.report.formal.email': '이메일',
  'kasl.report.formal.email.help': '처리 결과를 이 주소로 알려 드립니다.',
  'kasl.report.formal.birthDate': '생년월일',
  'kasl.report.formal.birthDate.help': '입력하지 않으셔도 됩니다.',
  'kasl.report.formal.location':
    '불법촬영물 등의 위치(유통 현황)에는 신고하신 글의 주소가 자동으로 들어갑니다.',
  'kasl.report.formal.consent.title': '개인정보 수집·이용 동의',
  'kasl.report.formal.consent.itemsLabel': '수집 항목',
  'kasl.report.formal.consent.items': '성명, 휴대폰 번호, 이메일, 생년월일(입력하신 경우)',
  'kasl.report.formal.consent.purposeLabel': '수집·이용 목적',
  'kasl.report.formal.consent.purpose': '신고인 확인, 불법촬영물 등 유통 신고 접수 및 처리',
  'kasl.report.formal.consent.retentionLabel': '보유 기간',
  'kasl.report.formal.consent.retention': '신고 처리가 끝난 날부터 3년',
  'kasl.report.formal.consent.review':
    '불법촬영물 등에 해당하는지 판단하기 어려우면 방송미디어통신심의위원회에 심의를 요청할 수 있고, 이때 이 신고서의 정보가 위원회에 전달될 수 있습니다.',
  'kasl.report.formal.consent.noReview':
    '이 신고서의 정보는 방송미디어통신심의위원회에 보내지 않습니다. 관리자가 글을 직접 확인해 처리합니다.',
  'kasl.report.formal.direct':
    '피해를 입은 분은 방송미디어통신심의위원회에 디지털성범죄정보 심의를 직접 신청하실 수도 있습니다.',
  'kasl.report.formal.direct.link': '디지털성범죄정보 심의신청 안내(새 창)',
  'kasl.report.formal.consent.refuse':
    '동의를 거부하실 수 있습니다. 거부하시면 정식 신고서로 접수되지 않지만, 앞서 하신 신고는 그대로 접수되어 있습니다.',
  'kasl.report.formal.consent.agree': '위 개인정보 수집·이용에 동의합니다',
  'kasl.report.formal.error.name': '성명을 입력해 주세요.',
  'kasl.report.formal.error.phone': '휴대폰 번호를 010-1234-5678처럼 입력해 주세요.',
  'kasl.report.formal.error.consent':
    '정식 신고서로 제출하시려면 개인정보 수집·이용에 동의해 주세요. 원하지 않으시면 [남기지 않고 닫기]를 눌러 주세요.',
  'kasl.report.formal.submit': '정식 신고서 제출',
  'kasl.report.formal.skip': '남기지 않고 닫기',
  'kasl.report.formal.received':
    '정식 신고서를 받았습니다. 처리 결과는 {dueOn}까지 입력하신 이메일로 알려 드립니다.',
  'kasl.report.illegalFilmingNotice':
    '불법촬영물, 허위영상물(딥페이크), 아동·청소년성착취물을 게시하면 바로 삭제·차단되고, 관련 법에 따라 처벌받을 수 있습니다.',
  // 게시자 본인에게 표시하는 조치 안내(`AuthorMeasureNotice`). 사유와 신고가 있었다는 것은 적지 않는다
  'kasl.report.measure.temporary':
    '사이트 운영자의 임시조치로 이 게시물은 {until}까지 다른 사람에게 표시되지 않습니다. 기한이 지나면 운영자가 확인해 다시 표시하거나 삭제합니다.',
  'kasl.report.measure.hidden': '이 게시물은 숨김 처리되어 다른 사람에게 표시되지 않습니다.',
  'kasl.report.measure.hiddenOn':
    '이 게시물은 {on}에 숨김 처리되어 다른 사람에게 표시되지 않습니다.',
  'kasl.report.measure.removed':
    '이 게시물은 사이트 운영자가 삭제했습니다. 삭제된 게시물은 복구할 수 없습니다.',
  'kasl.report.measure.removedOn':
    '이 게시물은 {on}에 사이트 운영자가 삭제했습니다. 삭제된 게시물은 복구할 수 없습니다.',
  'kasl.report.measure.released': '이 게시물의 숨김 처리가 해제되었습니다.',
  'kasl.report.measure.releasedOn': '이 게시물의 숨김 처리가 {on}에 해제되었습니다.',
  // 조치에 대한 게시자의 의견 제출. 신고가 있었다는 것과 사유는 적지 않는다
  'kasl.report.objection.title': '조치에 대한 의견 제출',
  'kasl.report.objection.lead':
    '등록하신 게시물에 적용된 조치에 대한 의견을 사이트 운영자에게 보냅니다. 조치 한 건에 한 번 제출할 수 있습니다.',
  'kasl.report.objection.noLink':
    '이 화면은 조치를 알리는 이메일의 링크로 열어야 의견을 제출할 수 있습니다. 사이트 운영자가 보낸 이메일에서 의견 제출 링크를 눌러 주세요.',
  'kasl.report.objection.login':
    '의견을 제출하려면 이메일을 받은 회원으로 로그인해야 합니다. 로그인하지 않았으면 새 창에서 이 사이트에 로그인한 뒤 이 화면에서 제출해 주세요.',
  'kasl.report.objection.body': '의견',
  'kasl.report.objection.bodyHelp':
    '조치를 다시 검토해야 하는 이유를 사실대로 입력해 주세요. 사이트 운영자가 확인합니다. 주민등록번호 등 신분증의 번호는 입력하지 마세요.',
  'kasl.report.objection.error.body': '사이트 운영자에게 보낼 의견을 입력해 주세요.',
  'kasl.report.objection.submit': '의견 제출',
  'kasl.report.objection.done':
    '의견을 제출했습니다. 사이트 운영자가 검토한 결과를 이메일로 알려 드립니다.',
  'kasl.report.objection.leave':
    '작성 중인 의견을 아직 제출하지 않았습니다. 나가면 작성한 내용이 사라집니다.',
  'kasl.report.objection.received':
    '이 조치에 대한 의견을 제출하셨습니다. 사이트 운영자가 검토한 결과를 이메일로 알려 드립니다.',
  'kasl.report.objection.answered':
    '제출하신 의견을 사이트 운영자가 검토하고 결과를 이메일로 알려 드렸습니다.',
  'kasl.report.copyright.intro':
    '이 홈페이지에 올라온 글이 자신의 저작권 등을 침해한다고 생각하면, 아래 수령인에게 복제·전송의 중단을 요청할 수 있습니다(저작권법 제103조 제1항).',
  'kasl.report.copyright.agent': '중단·재개 요청을 받는 사람(수령인)',
  'kasl.report.copyright.agent.name': '성명·소속',
  'kasl.report.copyright.agent.phone': '전화번호',
  'kasl.report.copyright.agent.fax': '팩스번호',
  'kasl.report.copyright.agent.faxNone': '없음({reason})',
  'kasl.report.copyright.agent.email': '이메일',
  'kasl.report.copyright.agent.address': '우편물을 받을 주소',
  'kasl.report.copyright.agent.preparing': '수령인 정보를 준비하고 있습니다.',
  'kasl.report.copyright.takedown.title': '복제·전송의 중단 요청',
  'kasl.report.copyright.takedown':
    '복제·전송 중단 요청서(저작권법 시행규칙 별지 제40호서식)에 권리자임을 소명하는 자료와 본인임을 확인할 수 있는 자료를 붙여 수령인에게 보내 주세요(저작권법 시행령 제40조). 요청을 받으면 바로 중단하고 요청하신 분과 글을 등록한 분에게 알립니다(저작권법 제103조 제2항). 요청서는 글을 등록한 분에게 보내는 통보에 함께 첨부되므로, 요청서에 기재한 성명과 연락처가 그분에게 전달됩니다(저작권법 시행령 제41조 제1항).',
  'kasl.report.copyright.resume.title': '복제·전송의 재개 요청',
  'kasl.report.copyright.resume':
    '글을 등록한 분은 중단 통보를 받은 날부터 {days}일 안에 복제·전송 재개 요청서(「저작권법 시행규칙」 별지 제43호서식)에 정당한 권리가 있음을 소명하는 자료를 붙여 수령인에게 재개를 요청할 수 있습니다(저작권법 제103조 제3항, 같은 법 시행령 제42조).',
  'kasl.report.copyright.warning':
    '정당한 권리 없이 복제·전송의 중단이나 재개를 요구하면 그로 인한 손해를 배상해야 합니다(저작권법 제103조 제6항).',
  'kasl.report.copyright.other.title': '그 밖의 권리 침해',
  // 기관 요청으로 가린 회원 글의 자리 문구. 댓글의 `kasl.comment.placeholder.legal.*`와 같은 근거, 게시물 기준
  'kasl.report.placeholder.legal.ELECTION':
    '선거관리위원회의 요청으로 숨김 처리된 게시물입니다(공직선거법 제82조의4 제4항). 글을 등록한 분은 숨김 처리된 날부터 3일 안에 요청한 선거관리위원회에 이의신청할 수 있습니다(같은 조 제6항).',
  'kasl.report.placeholder.legal.CANDIDATE':
    '후보자의 요청으로 숨김 처리된 게시물입니다(공직선거법 제82조의4 제4항).',
  'kasl.report.placeholder.legal.KCC_ORDER':
    '방송미디어통신위원회의 명령으로 숨김 처리된 게시물입니다(정보통신망법 제44조의7).',
  'kasl.report.placeholder.legal.KCSC_CORRECTION':
    '방송미디어통신심의위원회의 시정요구로 숨김 처리된 게시물입니다. 글을 등록한 분은 위원회에 이의신청할 수 있습니다(정보통신에 관한 심의규정 제17조).',
  'kasl.report.placeholder.legal.EXPOSED_DATA':
    '개인정보가 드러나 있어 개인정보보호위원회 등의 요청으로 숨김 처리된 게시물입니다(개인정보 보호법 제34조의2).',
  'kasl.report.placeholder.legal.COPYRIGHT_ORDER':
    '문화체육관광부장관의 명령으로 숨김 처리된 게시물입니다(저작권법 제133조의2).',
  'kasl.report.placeholder.legal.COPYRIGHT_RECOMMENDATION':
    '한국저작권보호원의 시정권고에 따라 숨김 처리된 게시물입니다(저작권법 제133조의3).',
  'kasl.report.placeholder.legal.COPYRIGHT_EMERGENCY':
    '문화체육관광부장관의 긴급차단 명령으로 숨김 처리된 게시물입니다(저작권법 제133조의4). 글을 등록한 분은 차단된 날부터 5일 안에 문화체육관광부장관에게 이의를 신청할 수 있습니다(같은 조 제3항).',
  'kasl.report.placeholder.legal.COPYRIGHT_TAKEDOWN':
    '권리주장자의 요청으로 복제·전송을 중단한 게시물입니다(저작권법 제103조). 글을 등록한 분은 "저작권 보호 안내"에 기재된 방법으로 재개를 요청할 수 있습니다.',
  'kasl.report.copyright.other':
    '명예훼손이나 사생활 침해처럼 저작권이 아닌 권리 침해는 해당 글의 "이 글 신고"로 신고해 주세요. 회원만 볼 수 있어 열 수 없는 글이라면 위 수령인이나 사이트의 문의 양식으로 알려 주세요. 담당자가 확인해 대신 접수합니다.',
} as const;
