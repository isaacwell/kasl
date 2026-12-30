/** 기관 등의 게시물 삭제 요청과 저작권 게시중단 화면의 문구 */
export const koLegalRequests = {
  'kasl.legalRequests.title': '기관 요청',
  'kasl.legalRequests.menuHint':
    '선거관리위원회 등 기관이 법에 근거해 보낸 게시물 조치 요청과 저작권 게시중단 요청을 처리합니다. 요청이 왔을 때만 사용합니다.',
  'kasl.legalRequests.description':
    '선거관리위원회·방송미디어통신위원회·문화체육관광부 등 법에 근거한 게시물 조치 요청과 저작권 게시중단 요청입니다. 상태 옆의 날짜는 그 단계의 기한입니다. 요청을 열면 법정 기한(말일이 토요일·공휴일이면 다음 날)과 권장 처리일을 함께 표시합니다.',
  'kasl.legalRequests.retention':
    '끝난 요청의 연락처와 받은 서류는 {months}개월, 처리 경과는 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.legalRequests.retention.recordsOnly':
    '끝난 요청의 처리 경과는 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.legalRequests.retention.more':
    '기간은 시스템 설정에서 정하므로 이 화면에서 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청하고 처리방침도 함께 수정합니다. 분쟁·소송 중인 요청은 요청 화면에서 기간이 지나도 보관하게 할 수 있습니다. 기간을 정할 때 참고한 근거는 다음과 같습니다.',
  'kasl.legalRequests.filter.form': '기관 요청 검색 조건',
  'kasl.legalRequests.filter.all': '모든 요청',
  'kasl.legalRequests.list.caption': '기관 요청 목록',
  'kasl.legalRequests.list.summary': '모두 {total}건.',
  'kasl.legalRequests.empty': '요청이 없습니다.',
  'kasl.legalRequests.notFound': '요청을 찾을 수 없습니다',
  'kasl.legalRequests.detail.title': '기관 요청',
  'kasl.legalRequests.detail.summary': '요청 내용',
  'kasl.legalRequests.detail.deadlines': '기한',
  'kasl.legalRequests.detail.targets': '대상 글',
  'kasl.legalRequests.detail.events': '처리 기록',
  'kasl.legalRequests.detail.contacts': '권리주장자·재개 요청자 연락처',
  'kasl.legalRequests.detail.candidate': '요청한 후보자의 이름',
  'kasl.legalRequests.detail.authorInfo': '복제·전송자 정보',
  'kasl.legalRequests.status.OPEN': '처리 중',
  'kasl.legalRequests.status.CLOSED': '끝남',
  'kasl.legalRequests.stage.WAITING_OBJECTION': '이의신청 기간(숨김 상태)',
  'kasl.legalRequests.stage.OBJECTED': '이의신청 결과 기다림',
  'kasl.legalRequests.stage.RESTRICTED': '철회될 때까지 숨김 처리',
  'kasl.legalRequests.stage.NOTICE_PENDING': '중단 통보 확인 전',
  'kasl.legalRequests.stage.RESUME_WINDOW': '재개 요청 기간',
  'kasl.legalRequests.stage.RESUME_DECISION': '재개 요청 판단',
  'kasl.legalRequests.stage.RESUME_SCHEDULED': '재개 예정',
  'kasl.legalRequests.stage.SUIT': '소송 중(재개하지 않음)',
  'kasl.legalRequests.stage.AWAITING_DISPOSITION': '삭제 또는 유지를 선택할 차례',
  'kasl.legalRequests.stage.KEPT': '분쟁 중이라 유지',
  'kasl.legalRequests.stage.SUSPENSION_PENDING': '계정 정지 통지 전',
  'kasl.legalRequests.stageOn': '({date})',
  'kasl.legalRequests.stageOn.NOTICE_PENDING': '(권장 처리일 {date})',
  'kasl.legalRequests.stageOn.RESUME_WINDOW': '(재개 요청 기한 {date})',
  'kasl.legalRequests.stageOn.RESUME_DECISION': '(권장 처리일 {date})',
  'kasl.legalRequests.stageOn.RESUME_SCHEDULED': '(재개예정일 {date})',
  'kasl.legalRequests.stageOn.WAITING_OBJECTION': '(이의신청 기한 {date})',
  'kasl.legalRequests.stageOn.KEPT': '(다시 확인할 날 {date})',
  'kasl.legalRequests.claimant': '권리주장자',
  'kasl.legalRequests.candidate': '후보자',
  'kasl.legalRequests.claimant.help':
    '복제·전송의 중단 요청서(저작권법 시행규칙 별지 제40호서식)에 기재된 대로 입력합니다. 연락처는 암호화해 두고, 볼 때마다 감사 로그에 남습니다.',
  'kasl.legalRequests.none': '없음',
  'kasl.legalRequests.yes': '예',
  'kasl.legalRequests.no': '아니요',
  'kasl.legalRequests.field.basis': '근거',
  'kasl.legalRequests.field.measure': '요청 내용',
  'kasl.legalRequests.field.requester': '요청한 곳',
  'kasl.legalRequests.field.requester.help':
    '요청서·명령서에 기재된 요청한 곳의 이름을 입력합니다. 근거를 선택하면 그 근거의 요청한 곳을 채우거나 예를 표시합니다.',
  'kasl.legalRequests.field.requester.more':
    '요청한 곳은 근거마다 법이 정합니다. 선거관리위원회의 요청은 각급 선거관리위원회가 하고 읍·면·동 선거관리위원회는 하지 않습니다(「공직선거법」 제82조의4 ④). 노출된 개인정보의 삭제·차단 요청은 개인정보보호위원회 또는 한국인터넷진흥원이 합니다(「개인정보 보호법」 제34조의2 ②, 같은 법 시행령 제40조의2). 저작권 명령·긴급차단 명령·정보 제공 명령은 문화체육관광부장관(「저작권법」 제133조의2, 제133조의4, 제103조의3 ②), 시정권고는 한국저작권보호원(같은 법 제133조의3), 정보통신망 명령은 방송미디어통신위원회(「정보통신망 이용촉진 및 정보보호 등에 관한 법률」 제44조의7 ③·④), 시정요구는 방송미디어통신심의위원회(「방송미디어통신위원회의 설치 및 운영에 관한 법률」 제22조 제4호)가 합니다.',
  // 근거별 "요청한 곳"의 기본값과 도움말. 법이 요청 주체를 하나로 정한 근거만 기본값을 두고, 여럿이거나 지역마다 다르면 비워 둔다
  'kasl.legalRequests.requester.ELECTION': '',
  'kasl.legalRequests.requester.ELECTION.help':
    '요청한 선거관리위원회의 이름을 입력합니다(예: ○○시 선거관리위원회). 읍·면·동 선거관리위원회는 요청하지 않습니다.',
  'kasl.legalRequests.requester.CANDIDATE': '',
  'kasl.legalRequests.requester.CANDIDATE.help':
    '요청한 후보자(후보자가 되려는 사람 포함)의 이름을 입력합니다(예: ○○시장 후보자 홍길동). 주소·전화번호는 입력하지 않습니다. 이름은 암호화해 두고, 볼 때마다 감사 로그에 남습니다.',
  'kasl.legalRequests.requester.KCC_ORDER': '방송미디어통신위원회',
  'kasl.legalRequests.requester.KCC_ORDER.help':
    '이 명령은 방송미디어통신위원회가 합니다. 명령서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.requester.KCSC_CORRECTION': '방송미디어통신심의위원회',
  'kasl.legalRequests.requester.KCSC_CORRECTION.help':
    '시정요구는 방송미디어통신심의위원회가 합니다. 요청서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.requester.EXPOSED_DATA': '',
  'kasl.legalRequests.requester.EXPOSED_DATA.help':
    '요청서에 기재된 곳(개인정보보호위원회 또는 한국인터넷진흥원)을 입력합니다.',
  'kasl.legalRequests.requester.COPYRIGHT_ORDER': '문화체육관광부장관',
  'kasl.legalRequests.requester.COPYRIGHT_ORDER.help':
    '이 명령은 문화체육관광부장관이 합니다. 명령서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.requester.COPYRIGHT_RECOMMENDATION': '한국저작권보호원',
  'kasl.legalRequests.requester.COPYRIGHT_RECOMMENDATION.help':
    '시정권고는 한국저작권보호원이 합니다. 권고서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.requester.COPYRIGHT_EMERGENCY': '문화체육관광부장관',
  'kasl.legalRequests.requester.COPYRIGHT_EMERGENCY.help':
    '긴급차단 명령은 문화체육관광부장관이 합니다. 명령서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.requester.COPYRIGHT_INFO_ORDER': '문화체육관광부장관',
  'kasl.legalRequests.requester.COPYRIGHT_INFO_ORDER.help':
    '정보 제공 명령은 문화체육관광부장관이 합니다. 명령서에 다르게 기재되어 있으면 수정합니다.',
  'kasl.legalRequests.field.receivedOn': '받은 날',
  'kasl.legalRequests.field.dueOn': '이행기간·기한',
  'kasl.legalRequests.field.dueOn.help':
    '요청서·명령서에 기재된 날을 입력합니다. 없으면 비워 둡니다.',
  'kasl.legalRequests.field.dueOn.help.required': '요청서·명령서에 기재된 날을 입력합니다.',
  'kasl.legalRequests.field.documentNo': '문서 번호',
  'kasl.legalRequests.field.detail': '요청서 내용 메모',
  'kasl.legalRequests.field.detail.help':
    '요청서에서 나중에 확인할 내용을 입력합니다. 이메일로는 보내지 않습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 삭제를 요청한 문장과 요청 사유',
  'kasl.legalRequests.field.detail.suspension': '명령·권고의 내용',
  'kasl.legalRequests.field.detail.suspension.help':
    '명령서·권고서에 기재된 정지 사유와 기간을 그대로 입력합니다. 회원에게 보내는 계정 정지 통지 이메일에 그대로 들어갑니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 경고를 3회 받은 뒤 ○월 ○일에 다시 전송함, 정지 기간 14일',
  'kasl.legalRequests.field.work': '저작물(제호 등)',
  'kasl.legalRequests.field.work.help':
    '요청서에 기재된 저작물의 제목과 종류를 입력합니다. 권리주장자와 게시자에게 보내는 통보 이메일에 그대로 들어갑니다. 예: 사진 "○○의 봄"',
  'kasl.legalRequests.field.targets': '대상 글',
  'kasl.legalRequests.field.targets.help':
    '선택한 종류의 게시물을 찾아 선택합니다. 글은 제목이나 작성자 이름으로, 댓글은 댓글 내용이나 작성자 닉네임으로 찾습니다. 여러 개를 선택할 수 있습니다.',
  'kasl.legalRequests.field.comply': '따를지',
  'kasl.legalRequests.field.comply.help':
    '이 요청은 따를 의무가 없습니다. 담당자가 정하고 이유를 남깁니다.',
  'kasl.legalRequests.field.complyReason': '따르거나 따르지 않는 이유',
  'kasl.legalRequests.field.complyReason.help':
    '글을 확인하고 그렇게 정한 근거를 입력합니다. 요청한 곳에 자동으로 보내지 않습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 요청서에 기재된 글을 확인했으나 위법하다고 볼 근거가 분명하지 않음',
  'kasl.legalRequests.field.opinion': '의견제출(의견진술) 기회',
  'kasl.legalRequests.field.opinion.help':
    '명령·시정요구 전에 의견을 제출할 기회를 받았는지 요청서를 보고 선택합니다.',
  'kasl.legalRequests.field.notifyAuthor': '게시자에게 알릴지',
  'kasl.legalRequests.field.notifyReason': '그렇게 정한 이유',
  'kasl.legalRequests.field.notifyReason.help':
    '게시자에게 알리거나 알리지 않기로 한 이유를 입력합니다. 게시자에게는 보내지 않습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 수사 중이라 알리지 말라는 요청이 있었음',
  'kasl.legalRequests.field.createdBy': '등록한 사람',
  'kasl.legalRequests.field.status': '상태',
  'kasl.legalRequests.field.action': '할 일',
  'kasl.legalRequests.field.on': '있었던 날',
  'kasl.legalRequests.field.channel': '방법',
  'kasl.legalRequests.field.channel.help': '예: 전화, 우편, 이메일, 게시판 공지',
  'kasl.legalRequests.field.court': '법원',
  'kasl.legalRequests.field.caseNo': '사건 번호',
  'kasl.legalRequests.field.note': '메모',
  'kasl.legalRequests.field.note.help':
    '나중에 확인할 사실을 입력합니다. 처리 기록에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 담당 부서와 통화해 결과를 문서로 받기로 함',
  'kasl.legalRequests.field.note.RESTORE.help':
    '글을 다시 공개하는 이유를 입력합니다. 처리 기록에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 게시자에게 권리가 있다는 판결이 확정됨',
  'kasl.legalRequests.field.note.WITHDRAWN.help.takedown':
    '권리주장자 쪽에서 누가 언제 어떤 방법으로 알려 왔는지 입력합니다. 받은 이메일이나 문서는 기록하기 전에 [서류 추가]로 업로드해 주세요. 요청이 끝나면 추가할 수 없습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다.',
  'kasl.legalRequests.field.note.NOT_SUSPENDED.help':
    '정지할 계정이 없는 이유를 입력합니다. 조치 결과로도 통보할 내용입니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 비회원이 작성한 글이라 계정이 없음',
  'kasl.legalRequests.field.objectionResult': '이의신청의 결과',
  'kasl.legalRequests.field.accept': '재개를 인정할지',
  'kasl.legalRequests.field.resumeOn': '재개예정일',
  'kasl.legalRequests.field.resumeOn.help':
    '재개를 요구받은 날의 7일 이후부터 14일까지의 날 가운데 내일 이후의 날을 선택합니다.',
  'kasl.legalRequests.field.resumeOn.help.late':
    '내일 이후의 날을 선택합니다. 사이트가 권리주장자에게 재개예정일을 먼저 알려야 하므로 오늘은 선택할 수 없습니다.',
  'kasl.legalRequests.field.resumeOn.help.basis.article': '제43조 ②',
  'kasl.legalRequests.field.resumeOn.help.basis.summary':
    '재개예정일은 복제·전송의 재개를 요구받은 날의 7일 이후부터 14일까지의 기간 중의 날로 해야 합니다.',
  'kasl.legalRequests.field.notifyRejection': '재개 요청자에게 결과를 알릴지',
  'kasl.legalRequests.field.rejectReason': '인정하지 않는 이유',
  'kasl.legalRequests.field.rejectReason.help':
    '재개를 인정하지 않는 이유를 입력합니다. 알리기로 하면 재개 요청자에게 이메일로 그대로 보냅니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 제출한 자료로는 저작물을 사용할 권리가 있는지 확인할 수 없음',
  'kasl.legalRequests.field.keepReason': '유지하는 이유(진행 중인 분쟁·소송)',
  'kasl.legalRequests.field.keepReason.help':
    '진행 중인 분쟁이나 소송을 입력합니다. 처리 기록에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 권리주장자와 게시자의 소송이 진행 중임(사건 번호 ○○)',
  'kasl.legalRequests.field.recheckOn': '다시 확인할 날',
  'kasl.legalRequests.basis.choose': '선택',
  'kasl.legalRequests.basis.ELECTION': '선거관리위원회의 삭제·취급 제한 요청',
  'kasl.legalRequests.basis.ELECTION.help':
    '지체 없이 따릅니다. 게시자에게 알리고, 삭제 요청이면 게시자의 이의신청 기간(숨김 처리된 날부터 3일) 동안 숨김 처리해 두었다가 그 뒤에 삭제합니다. 따르지 않으면 과태료나 형벌을 받을 수 있습니다.',
  'kasl.legalRequests.basis.ELECTION.help.basis.article': '제82조의4 ⑤·⑦',
  'kasl.legalRequests.basis.ELECTION.help.basis.summary':
    '선거관리위원회의 삭제 요청이나 취급의 거부·정지·제한 요청을 받은 홈페이지 관리·운영자는 지체 없이 따라야 하고, 정보를 게시한 사람에게 요청이 있었다는 사실과 이의신청을 할 수 있다는 사실을 알려야 합니다.',
  'kasl.legalRequests.basis.ELECTION.help.more':
    '요청의 근거는 공직선거법 제82조의4 ④, 게시자의 이의신청(숨김 처리된 날부터 3일 안)은 같은 조 ⑥입니다. 따르지 않으면 300만원 이하의 과태료(제261조 ⑥ 제4호), 두 번 이상 요청을 받고도 따르지 않으면 2년 이하의 징역 또는 400만원 이하의 벌금(제256조 ③ 제1호 마목)입니다.',
  'kasl.legalRequests.basis.CANDIDATE': '후보자의 삭제 요청',
  'kasl.legalRequests.basis.CANDIDATE.help':
    '따를 의무가 없습니다. 따를지와 이유를 남기고, 따르면 게시자에게 알립니다.',
  'kasl.legalRequests.basis.CANDIDATE.help.basis.article': '제82조의4 ④',
  'kasl.legalRequests.basis.CANDIDATE.help.basis.summary':
    '후보자는 이 법에 위반되는 정보의 삭제나 취급의 거부·정지·제한을 홈페이지 관리·운영자에게 요청할 수 있습니다. 따르지 않으면 후보자는 관할 선거구선거관리위원회에 알릴 수 있고, 위원회가 위반이라고 보면 위원회가 다시 요청합니다.',
  'kasl.legalRequests.basis.KCC_ORDER': '방송미디어통신위원회의 처리 거부·정지·제한 명령',
  'kasl.legalRequests.basis.KCC_ORDER.help':
    '명령이 풀릴 때까지 숨김 처리합니다. 게시자 통지는 법이 정하지 않아 담당자가 정합니다.',
  'kasl.legalRequests.basis.KCC_ORDER.help.basis.article': '제44조의7 ③·④',
  'kasl.legalRequests.basis.KCC_ORDER.help.basis.summary':
    '방송미디어통신위원회는 불법정보에 대해 정보통신서비스 제공자나 게시판 관리·운영자에게 그 처리를 거부·정지·제한하도록 명할 수 있고, 일부 정보는 관계 기관의 요청이 있으면 명해야 합니다.',
  'kasl.legalRequests.basis.KCSC_CORRECTION': '방송미디어통신심의위원회의 시정요구',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help':
    '조치 결과는 지체 없이 알립니다. 이의신청은 시정요구를 받은 날부터 30일 안에 합니다. 게시자에게는 사이트가 받은 날부터 계산한 날을 안내합니다. 조치 결과는 시정요구 문서에 기재된 회신처로 보냅니다. 회신처가 없으면 그 문서를 보낸 부서에 확인합니다.',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.basis.article': '제7조 ③',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.basis.summary':
    '시정요구(삭제·접속차단, 이용정지·이용해지 등)를 받은 정보통신서비스 제공자나 게시판 관리·운영자는 그 조치 결과를 방송미디어통신심의위원회에 지체 없이 알려야 합니다.',
  'kasl.legalRequests.basis.KCSC_CORRECTION.help.more':
    '시정요구의 근거는 방송미디어통신위원회의 설치 및 운영에 관한 법률 제22조 제4호, 같은 법 시행령 제7조 ②, 정보통신에 관한 심의규정 제16조입니다. 이의신청 기간 30일은 정보통신에 관한 심의규정 제17조 ①이 정합니다.',
  'kasl.legalRequests.basis.EXPOSED_DATA': '노출된 개인정보의 삭제·차단 요청',
  'kasl.legalRequests.basis.EXPOSED_DATA.help':
    '개인정보보호위원회나 한국인터넷진흥원의 요청을 따릅니다. 게시자 통지는 법이 정하지 않아 담당자가 정합니다.',
  'kasl.legalRequests.basis.EXPOSED_DATA.help.basis.article': '제34조의2 ②',
  'kasl.legalRequests.basis.EXPOSED_DATA.help.basis.summary':
    '개인정보처리자는 공중에 노출된 개인정보에 대해 개인정보보호위원회나 대통령령으로 지정한 전문기관(한국인터넷진흥원)의 요청이 있으면 삭제·차단 등 필요한 조치를 해야 합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER': '문화체육관광부장관의 명령(저작권)',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help':
    '명령을 받은 날부터 5일(계정 정지 10일, 게시판 서비스 정지 15일) 안에 조치 결과를 알립니다. 경고와 계정 정지는 늘 알립니다. 조치 결과는 조치결과 통보서(저작권법 시행규칙 별지 제57호의2서식)에 기재해 명령서에 기재된 회신처로 보냅니다. 회신처가 없으면 그 문서를 보낸 부서에 확인합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.basis.article': '제133조의2 ⑥',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.basis.summary':
    '문화체육관광부장관의 경고·삭제·접속차단 명령은 받은 날부터 5일, 계정 정지 명령은 10일, 게시판 서비스 정지 명령은 15일 안에 조치 결과를 장관에게 통보해야 합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_ORDER.help.more':
    '명령의 근거는 저작권법 제133조의2 ①(경고, 삭제·전송 중단, 접속차단), ②(계정 정지), ④(게시판 서비스 정지)입니다. 계정은 정지하기 7일 전에 복제·전송자에게 알립니다(같은 조 ③).',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION': '한국저작권보호원의 시정권고',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help':
    '따를 의무는 없지만, 따르든 따르지 않든 권고를 받은 날부터 5일(계정 정지 10일) 안에 보호원에 서면으로 결과를 알립니다. 따르지 않으면 그 사유를 기록합니다. 결과는 권고서에 기재된 회신처로 보냅니다. 회신처가 없으면 그 문서를 보낸 부서에 확인합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.more':
    '서면에 기재할 것은 저작권법 시행령 제72조의6 ③이 정합니다: 조치한 내용, 이행 일자, 수락을 거부하면 그 사유.',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.basis.article': '제133조의3 ②',
  'kasl.legalRequests.basis.COPYRIGHT_RECOMMENDATION.help.basis.summary':
    '한국저작권보호원의 시정권고를 받은 온라인서비스제공자는 권고를 받은 날부터 5일(계정 정지 권고는 10일) 안에 조치 결과를 보호원에 통보해야 합니다. 권고를 따르지 않으면 보호원은 문화체육관광부장관에게 명령을 요청할 수 있습니다.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY': '문화체육관광부장관의 긴급차단 명령',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help':
    '지체 없이 접속을 차단합니다. 해제 명령을 받으면 즉시 해제하고, 확정 통지를 받으면 끝냅니다.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.basis.article': '제133조의4',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.basis.summary':
    '문화체육관광부장관은 침해가 명백하고 긴급한 경우 불법복제물등의 접속 차단(긴급차단)을 명령할 수 있습니다. 게시자가 차단된 날부터 5일 안에 이의를 제기하면 장관이 해제하고, 심의 결과에 따라 접속차단으로 확정되거나 해제됩니다.',
  'kasl.legalRequests.basis.COPYRIGHT_EMERGENCY.help.more':
    '해제 명령을 받으면 즉시 해제해야 한다는 것은 저작권법 시행령 제72조의7 ③이 정합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER': '복제·전송자 정보 제공 명령',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help':
    '명령을 받은 날부터 7일 안에 가진 정보(성명·주소·연락처)를 제출하고, 제출한 뒤 지체 없이 복제·전송자에게 알립니다. 글은 숨김 처리하지 않습니다. 정보는 정보 제공서(저작권법 시행규칙 별지 제44호의4서식)에 기재해 명령서에 기재된 회신처로 보냅니다. 회신처가 없으면 그 문서를 보낸 부서에 확인합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.basis.article': '제103조의3 ③',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.basis.summary':
    '정보 제공 명령을 받은 온라인서비스제공자는 받은 날부터 7일 안에 복제·전송자의 정보를 문화체육관광부장관에게 제출해야 합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_INFO_ORDER.help.more':
    '정보를 제출한 뒤 복제·전송자에게 지체 없이 알려야 한다는 것은 저작권법 시행령 제44조의4 ④가 정합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN': '권리주장자의 복제·전송 중단 요청',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help':
    '즉시 중단하고, 중단한 날부터 3일 안에 권리주장자와 복제·전송자에게 알립니다. 통보받은 날부터 30일 안에 재개 요청이 없어도 자동으로 삭제하지 않습니다. 알림이 표시되면 [삭제](기본 선택)나 분쟁 중 유지를 선택합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.basis.article': '제103조 ②',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.basis.summary':
    '복제·전송의 중단 요구를 받은 온라인서비스제공자는 즉시 복제·전송을 중단시키고 권리주장자와 복제·전송자에게 그 사실을 알려야 합니다.',
  'kasl.legalRequests.basis.COPYRIGHT_TAKEDOWN.help.more':
    '알리는 기한(중단한 날부터 3일)과 통보서는 저작권법 시행령 제41조 ①이 정합니다.',
  'kasl.legalRequests.measure.DELETE': '삭제',
  'kasl.legalRequests.measure.RESTRICT': '취급의 거부·정지·제한',
  'kasl.legalRequests.measure.DELETE_OR_BLOCK': '삭제 또는 접속차단',
  'kasl.legalRequests.measure.SUSPEND_USER': '이용정지',
  'kasl.legalRequests.measure.TERMINATE_USER': '이용해지',
  'kasl.legalRequests.measure.YOUTH_LABEL': '청소년유해정보 표시 등',
  'kasl.legalRequests.measure.WARNING': '복제·전송자에 대한 경고',
  'kasl.legalRequests.measure.DELETE_OR_STOP': '삭제 또는 전송 중단',
  'kasl.legalRequests.measure.BLOCK_ACCESS': '접속차단',
  'kasl.legalRequests.measure.SUSPEND_ACCOUNT': '계정 정지',
  'kasl.legalRequests.measure.SUSPEND_BOARD': '게시판 서비스 정지',
  'kasl.legalRequests.measure.PROVIDE_INFO': '복제·전송자 정보 제공',
  'kasl.legalRequests.measure.STOP': '복제·전송의 중단',
  'kasl.legalRequests.notice.ALWAYS':
    '법이 게시자 통지를 정했습니다. 등록하면 연락처가 있는 게시자에게 이메일로 알리고, 연락처가 없으면 다른 방법으로 알린 뒤 처리 기록에 기재합니다.',
  'kasl.legalRequests.notice.CHOOSE':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.legalRequests.notice.CHOOSE.more':
    '법이 게시자 통지를 정하지 않았습니다. 알릴지를 선택하고 그 사유를 남깁니다(예: 수사 중이라 알리지 말라는 요청). "알리지 않음"을 선택하면 나중에 글을 다시 공개할 때도 게시자에게 알리지 않습니다.',
  'kasl.legalRequests.notify.true': '알림',
  'kasl.legalRequests.notify.false': '알리지 않음',
  'kasl.legalRequests.comply.true': '따름',
  'kasl.legalRequests.comply.false': '따르지 않음',
  'kasl.legalRequests.accept.true': '인정함(재개 예정)',
  'kasl.legalRequests.accept.false': '인정하지 않음',
  'kasl.legalRequests.opinion.choose': '선택',
  'kasl.legalRequests.opinion.GIVEN': '기회를 받음',
  'kasl.legalRequests.opinion.NOT_GIVEN_URGENT': '받지 않음: 공공의 안전·복리를 위해 긴급',
  'kasl.legalRequests.opinion.NOT_GIVEN_UNKNOWN': '받지 않음: 당사자나 연락처를 알 수 없음',
  'kasl.legalRequests.opinion.NOT_GIVEN_PROVEN': '받지 않음: 확정판결 등으로 사실이 증명됨',
  'kasl.legalRequests.opinion.WAIVED': '받지 않음: 의견진술을 포기함',
  'kasl.legalRequests.opinion.NOT_GIVEN_OTHER': '받지 않음: 그 밖의 사유',
  'kasl.legalRequests.objectionResult.WITHDRAWN': '요청 철회(다시 공개)',
  'kasl.legalRequests.objectionResult.DISMISSED': '기각',
  'kasl.legalRequests.objectionResult.REJECTED': '각하',
  'kasl.legalRequests.objectionResult.ACCEPTED': '인용(다시 공개)',
  'kasl.legalRequests.deadlines.help':
    '권장 처리일은 말일을 늘리지 않은 날이고, 법정 기한은 말일이 토요일·일요일·공휴일이면 그다음 날입니다.',
  'kasl.legalRequests.deadlines.help.basis.article': '제161조',
  'kasl.legalRequests.deadlines.help.basis.summary':
    '기간의 말일이 토요일이나 공휴일(일요일 포함)이면 기간은 그다음 날로 끝납니다.',
  'kasl.legalRequests.deadline.dates': '권장 처리일 {recommended} · 법정 기한 {statutory}',
  'kasl.legalRequests.deadline.range': '{from}부터 {to}까지',
  'kasl.legalRequests.deadline.from': '{from}부터(끝나는 날의 제한 없음)',
  'kasl.legalRequests.deadline.immediate': '지체 없이',
  'kasl.legalRequests.deadline.done': '마침',
  'kasl.legalRequests.deadline.REQUEST_DUE': '요청서의 이행기간',
  'kasl.legalRequests.deadline.SITE_OBJECTION': '사이트의 이의신청',
  'kasl.legalRequests.deadline.AUTHOR_OBJECTION': '게시자의 이의신청',
  'kasl.legalRequests.deadline.RESULT_REPORT': '조치 결과 통보',
  'kasl.legalRequests.deadline.INFO_SUBMIT': '정보 제공서 제출',
  'kasl.legalRequests.deadline.TAKEDOWN_NOTICE': '중단 통보',
  'kasl.legalRequests.deadline.RESUME_REQUEST': '재개 요청',
  'kasl.legalRequests.deadline.RESUME_DECISION': '재개 판단',
  'kasl.legalRequests.deadline.RESUME_DATE_RANGE': '재개예정일로 선택할 수 있는 날',
  'kasl.legalRequests.deadline.RESUME_DATE_PASSED': '법이 정한 재개예정일의 기간',
  'kasl.legalRequests.deadline.RESUME_DATE_FROM': '재개예정일로 선택할 수 있는 날',
  'kasl.legalRequests.deadline.SUSPENSION_NOTICE': '계정 정지 통지',
  'kasl.legalRequests.target.report': '신고 기록',
  'kasl.legalRequests.target.blocked': '숨김 처리함',
  'kasl.legalRequests.events.empty': '아직 기록이 없습니다.',
  'kasl.legalRequests.event.AUTHOR_NOTIFIED': '게시자에게 알림',
  'kasl.legalRequests.event.AUTHOR_NOT_REACHED': '게시자 연락처 없음',
  'kasl.legalRequests.event.AUTHOR_REOPEN_NOTIFIED': '게시자에게 다시 공개한 사실을 알림',
  'kasl.legalRequests.event.AUTHOR_REOPEN_NOT_REACHED':
    '게시자 연락처가 없어 다시 공개한 사실을 알리지 못함',
  'kasl.legalRequests.event.WARNING_DELIVERED': '경고 전달',
  'kasl.legalRequests.event.SITE_OBJECTION': '사이트의 이의신청',
  'kasl.legalRequests.event.AUTHOR_OBJECTION': '게시자의 이의신청',
  'kasl.legalRequests.event.OBJECTION_RESULT': '이의신청 결과',
  'kasl.legalRequests.event.WITHDRAWN': '요청 철회',
  'kasl.legalRequests.event.RELEASE_ORDER': '해제 명령',
  'kasl.legalRequests.event.CONFIRMED': '확정 통지',
  'kasl.legalRequests.event.REMOVED': '삭제',
  'kasl.legalRequests.event.RESTORED': '다시 공개',
  'kasl.legalRequests.event.RESULT_REPORTED': '조치 결과 통보',
  'kasl.legalRequests.event.BOARD_NOTICE_POSTED': '게시판 공지',
  'kasl.legalRequests.event.CLAIMANT_NOTIFIED': '권리주장자에게 알림',
  'kasl.legalRequests.event.COPY_SENT': '요청서 사본 보냄',
  'kasl.legalRequests.event.NOTICE_DONE': '중단 통보 마침',
  'kasl.legalRequests.event.RESUME_REQUESTED': '재개 요청 받음',
  'kasl.legalRequests.event.RESUME_ACCEPTED': '재개 인정',
  'kasl.legalRequests.event.RESUME_REJECTED': '재개 인정하지 않음',
  'kasl.legalRequests.event.SUIT_FILED': '소송 제기 통보',
  'kasl.legalRequests.event.RESUMED': '재개함',
  'kasl.legalRequests.event.WINDOW_ENDED': '재개 요청 기간 끝남',
  'kasl.legalRequests.event.KEPT': '유지',
  'kasl.legalRequests.event.AUTO_REMOVED': '이의신청 기간이 지나 삭제',
  'kasl.legalRequests.event.WAIT_RESTARTED': '백업에서 복구해 이의신청 기간을 새로 시작',
  'kasl.legalRequests.event.SUSPENSION_SCHEDULED': '계정 정지 통지·예약',
  'kasl.legalRequests.event.CLOSED': '끝냄',
  'kasl.legalRequests.event.NOTE': '메모',
  'kasl.legalRequests.action.title': '처리 기록 입력',
  'kasl.legalRequests.action.choose': '선택',
  'kasl.legalRequests.action.submit': '기록',
  'kasl.legalRequests.action.done': '기록했습니다.',
  'kasl.legalRequests.action.NOTE': '메모',
  'kasl.legalRequests.action.NOTE.help': '처리하면서 있었던 일을 남깁니다.',
  'kasl.legalRequests.action.AUTHOR_NOTIFIED': '게시자에게 알림',
  'kasl.legalRequests.action.AUTHOR_NOTIFIED.help':
    '이메일 밖의 방법(전화, 우편, 게시판 공지 등)으로 알렸으면 기록합니다.',
  'kasl.legalRequests.action.SITE_OBJECTION': '사이트의 이의신청',
  'kasl.legalRequests.action.SITE_OBJECTION.help':
    '사이트가 요청한 곳에 이의신청을 했으면 기록합니다.',
  'kasl.legalRequests.action.AUTHOR_OBJECTION': '게시자의 이의신청',
  'kasl.legalRequests.action.AUTHOR_OBJECTION.help':
    '게시자가 이의신청했다고 알려 오면 기록합니다. 결과를 기록할 때까지 숨김 처리해 둡니다.',
  'kasl.legalRequests.action.OBJECTION_RESULT': '이의신청 결과',
  'kasl.legalRequests.action.OBJECTION_RESULT.help':
    '철회·인용이면 이 요청의 글을 모두 다시 공개하고, 각하·기각이면 모두 요청대로 처리합니다. 글마다 결과가 다르면 먼저 [글 나누기]로 글을 나눈 뒤 요청마다 결과를 기록해 주세요. 글을 숨김 처리한 사실을 이메일로 알린 게시자에게는 다시 공개한 사실도 이메일로 알립니다.',
  'kasl.legalRequests.action.WITHDRAWN': '요청 철회',
  'kasl.legalRequests.action.WITHDRAWN.help':
    '요청한 곳이 요청을 철회하면 이 요청의 글을 모두 다시 공개하고(예약한 계정 정지도 취소) 끝냅니다. 끝난 요청도 숨김 처리된 글이 남아 있으면 기록할 수 있습니다. 일부 글만 철회되었으면 [글 나누기]로 그 글을 새 요청으로 이동해 기록해 주세요. 숨김 처리를 이메일로 알린 게시자에게는 다시 공개한 사실도 알립니다. 알리지 않기로 한 요청은 제외합니다.',
  'kasl.legalRequests.action.WITHDRAWN.help.takedown':
    '권리주장자나 그 대리인이 복제·전송 중단 요청을 철회한다고 사이트에 알려 왔을 때 기록합니다. 기록하면 재개예정일을 기다리지 않고 이 요청의 글을 모두 바로 다시 공개하고 끝냅니다. 중단한 사실을 이메일로 알린 게시자에게는 다시 공개한 사실도 이메일로 알립니다. 게시자의 재개 요청은 철회가 아니라 "재개 요청 받음"으로 기록합니다.',
  'kasl.legalRequests.action.RELEASE_ORDER': '해제 명령',
  'kasl.legalRequests.action.RELEASE_ORDER.help':
    '긴급차단의 해제 명령을 받으면 이 요청의 글을 모두 즉시 해제합니다. 일부 글만 해제하라는 명령이면 먼저 [글 나누기]로 해제할 글을 새 요청으로 이동한 뒤 새 요청에 기록해 주세요. 글을 숨김 처리한 사실을 이메일로 알린 게시자에게는 다시 공개한 사실도 이메일로 알립니다. 게시자에게 알리지 않기로 선택한 요청이면 알리지 않습니다.',
  'kasl.legalRequests.action.RELEASE_ORDER.help.basis.article': '제72조의7 ③',
  'kasl.legalRequests.action.RELEASE_ORDER.help.basis.summary':
    '이의신청을 받은 문화체육관광부장관이 긴급차단의 해제를 명령하면 온라인서비스제공자는 즉시 해제해야 합니다.',
  'kasl.legalRequests.action.CONFIRMED': '확정 통지',
  'kasl.legalRequests.action.CONFIRMED.help':
    '긴급차단이 확정되었다는 통지를 받으면 접속차단으로 남기고 끝냅니다.',
  'kasl.legalRequests.action.REMOVE': '삭제',
  'kasl.legalRequests.action.REMOVE.help': '대상 글을 삭제하고 종결합니다.',
  'kasl.legalRequests.action.RESTORE': '다시 공개',
  'kasl.legalRequests.action.RESTORE.help':
    '대상 글을 다시 공개하고 끝냅니다. 이유를 메모에 꼭 입력합니다. 글을 숨김 처리한 사실을 이메일로 알린 게시자에게는 다시 공개한 사실도 이메일로 알립니다.',
  'kasl.legalRequests.action.RESULT_REPORTED': '조치 결과 통보',
  'kasl.legalRequests.action.RESULT_REPORTED.help':
    '요청한 곳에 조치 결과(정보 제공 명령이면 정보 제공서)를 보낸 날을 기록합니다.',
  'kasl.legalRequests.action.WARNING_DELIVERED': '경고 전달',
  'kasl.legalRequests.action.WARNING_DELIVERED.help':
    '이메일 밖의 방법으로 경고를 전했으면 기록합니다.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED': '게시판 공지',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help':
    '게시판 서비스 정지를 홈페이지와 그 게시판에 미리 알린 날을 기록합니다. 정지하기 10일 전부터 알립니다.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.basis.article': '제133조의2 ⑤',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.basis.summary':
    '게시판 서비스 정지 명령을 받은 온라인서비스제공자는 정지하기 10일 전부터 홈페이지와 해당 게시판에 서비스가 정지된다는 사실을 게시해야 합니다.',
  'kasl.legalRequests.action.BOARD_NOTICE_POSTED.help.more':
    '게시할 때는 명령서의 사항(정지할 게시판, 명령을 3회 이상 받은 사실, 위법 행위의 내용, 정지 기간)을 이용자가 쉽게 알 수 있게 기재합니다(저작권법 시행령 제72조의4 ④).',
  'kasl.legalRequests.action.CLAIMANT_NOTIFIED': '권리주장자에게 알림',
  'kasl.legalRequests.action.CLAIMANT_NOTIFIED.help': '이메일 밖의 방법으로 알렸으면 기록합니다.',
  'kasl.legalRequests.action.COPY_SENT': '요청서 사본 보냄',
  'kasl.legalRequests.action.COPY_SENT.help':
    '복제·전송자에게 중단 요청서 사본을, 권리주장자에게 재개 요청서 사본을 보낸 날과 방법을 기록합니다.',
  'kasl.legalRequests.action.NOTICE_DONE': '중단 통보 마침',
  'kasl.legalRequests.action.NOTICE_DONE.help':
    '권리주장자와 이 요청의 게시자에게 모두 알린 뒤 입력합니다. 날짜에는 게시자가 통보를 받은 날을 입력합니다. 게시자에게 알린 날보다 이른 날은 입력할 수 없습니다. 그날부터 30일이 재개 요청 기간입니다.',
  'kasl.legalRequests.action.RESUME_REQUESTED': '재개 요청 받음',
  'kasl.legalRequests.action.RESUME_REQUESTED.help':
    '복제·전송자의 재개 요청서(「저작권법 시행규칙」 별지 제43호서식)를 받은 날과 요청자를 기록합니다.',
  'kasl.legalRequests.action.RESUME_DECISION': '재개 판단',
  'kasl.legalRequests.action.RESUME_DECISION.help':
    '정당한 권리에 따른 것인지 판단합니다. 인정하면 재개예정일을 정해 권리주장자에게 알리고, 그날 글이 다시 공개되면 중단을 이메일로 알린 게시자에게도 알립니다. 인정하지 않아도 재개 요청 기간에는 게시자가 다시 요청할 수 있어 글을 삭제하지 않습니다. 일부 글만 인정하려면 먼저 [글 나누기]로 글을 나눈 뒤 요청마다 판단해 주세요.',
  'kasl.legalRequests.action.SUIT_FILED': '소송 제기 통보',
  'kasl.legalRequests.action.SUIT_FILED.help':
    '권리주장자가 재개예정일 전에 소송을 냈다고 알려 오면 재개하지 않습니다.',
  'kasl.legalRequests.action.SUIT_FILED.help.basis.article': '제103조 ③ 단서',
  'kasl.legalRequests.action.SUIT_FILED.help.basis.summary':
    '복제·전송자가 재개를 요구하면 재개예정일에 재개해야 하지만, 권리주장자가 재개예정일 전에 소를 제기한 사실을 알려 오면 재개하지 않습니다.',
  'kasl.legalRequests.action.KEEP': '분쟁 중이라 유지',
  'kasl.legalRequests.action.KEEP.help': '삭제하지 않고 중단한 채로 둡니다.',
  'kasl.legalRequests.action.CLOSE': '끝내기',
  'kasl.legalRequests.action.CLOSE.help':
    '더 할 일이 없으면 끝냅니다. 숨김 처리된 글이 남아 있으면 끝낼 수 없으니 철회나 삭제를 기록합니다.',
  'kasl.legalRequests.keep.help':
    '재개 요청이 없으면 삭제하는 것이 기본입니다. 분쟁·소송이 진행 중일 때만 유지하고, 다시 확인할 날(1년 안)을 정합니다.',
  'kasl.legalRequests.contact.CLAIMANT': '권리주장자',
  'kasl.legalRequests.contact.RESUME_REQUESTER': '재개 요청자',
  'kasl.legalRequests.contact.CANDIDATE': '후보자',
  'kasl.legalRequests.candidate.show': '이름 보기(재인증)',
  'kasl.legalRequests.contacts.show': '연락처 보기(재인증)',
  'kasl.legalRequests.authorInfo.help':
    '복제·전송자의 성명·주소·연락처입니다. 정보 제공서를 작성할 때만 보고, 볼 때마다 사유와 함께 감사 로그에 남습니다.',
  'kasl.legalRequests.authorInfo.show': '정보 보기(재인증)',
  'kasl.legalRequests.authorInfo.reason': '열람 사유',
  'kasl.legalRequests.authorInfo.reason.example': '예: 명령서 ○○호에 따른 정보 제공서 작성',
  'kasl.legalRequests.suspension.title': '계정 정지 통지와 예약',
  'kasl.legalRequests.suspension.help':
    '정지할 계정과 기간을 이메일로 알리고 정지를 예약합니다. 통지한 다음 날부터 7일을 센 다음 날 0시에 정지하고, 기간이 끝나면 자동으로 해제합니다.',
  'kasl.legalRequests.suspension.help.basis.article': '제133조의2 ③',
  'kasl.legalRequests.suspension.help.basis.summary':
    '계정 정지 명령을 받은 온라인서비스제공자는 계정을 정지하기 7일 전에 해당 복제·전송자에게 계정이 정지된다는 사실을 알려야 합니다.',
  'kasl.legalRequests.suspension.help.more':
    '알릴 때는 명령서의 사항(계정, 경고를 3회 이상 받은 사실과 그 뒤에 전송한 사실, 정지 기간)을 기재해 서면으로 알립니다(저작권법 시행령 제72조의3 ④).',
  'kasl.legalRequests.suspension.target': '정지할 계정의 글',
  'kasl.legalRequests.suspension.days': '정지 기간',
  'kasl.legalRequests.suspension.days.help':
    '명령서·권고서의 기간대로 입력합니다. 6개월을 넘을 수 없습니다.',
  'kasl.legalRequests.suspension.submit': '통지하고 정지 예약',
  'kasl.legalRequests.suspension.done': '정지를 알리고 예약했습니다.',
  'kasl.legalRequests.new.title': '기관 요청 등록',
  'kasl.legalRequests.new.description':
    '받은 요청서·명령서대로 등록합니다. 근거를 선택하면 그 근거에 필요한 입력란이 나타납니다. 성폭력피해상담소 같은 기관·단체나 개인이 보낸 불법촬영물 등의 삭제 요청은 여기가 아니라 [신고 처리]의 [기관·개인 요청 등록]으로 남깁니다.',
  'kasl.legalRequests.new.blockNotice': '등록하면 대상 글을 바로 숨김 처리합니다.',
  'kasl.legalRequests.new.submit': '등록',
  'kasl.legalRequests.new.done': '요청을 등록했습니다.',
  'kasl.legalRequests.party.name': '성명(상호)',
  'kasl.legalRequests.party.phone': '전화번호',
  'kasl.legalRequests.party.email': '이메일',
  'kasl.legalRequests.party.address': '주소',
  'kasl.legalRequests.error.basis': '근거를 선택해 주세요.',
  'kasl.legalRequests.error.measure': '요청 내용을 선택해 주세요.',
  'kasl.legalRequests.error.requester': '요청한 곳을 입력해 주세요.',
  'kasl.legalRequests.error.receivedOn': '받은 날을 입력해 주세요.',
  'kasl.legalRequests.error.dueOn': '요청서에 기재된 이행기간·기한을 입력해 주세요.',
  'kasl.legalRequests.error.work': '중단을 요청한 저작물(제호 등)을 입력해 주세요.',
  'kasl.legalRequests.error.claimant': '권리주장자의 성명(상호)을 입력해 주세요.',
  'kasl.legalRequests.error.comply': '따를지 따르지 않을지 선택해 주세요.',
  'kasl.legalRequests.error.complyReason': '따르거나 따르지 않는 이유를 입력해 주세요.',
  'kasl.legalRequests.error.opinion': '의견제출(의견진술) 기회를 받았는지 선택해 주세요.',
  'kasl.legalRequests.error.notify': '알릴지 알리지 않을지 선택해 주세요.',
  'kasl.legalRequests.error.notifyReason': '그렇게 정한 이유를 입력해 주세요.',
  'kasl.legalRequests.error.targets': '대상 글을 찾아 하나 이상 선택해 주세요.',
  'kasl.legalRequests.error.action': '할 일을 선택해 주세요.',
  'kasl.legalRequests.error.method': '방법을 입력해 주세요.',
  'kasl.legalRequests.error.court': '법원을 입력해 주세요.',
  'kasl.legalRequests.error.caseNo': '사건 번호를 입력해 주세요.',
  'kasl.legalRequests.error.objectionResult': '이의신청의 결과를 선택해 주세요.',
  'kasl.legalRequests.error.party': '재개를 요청한 사람의 성명(상호)을 입력해 주세요.',
  'kasl.legalRequests.error.accept': '재개를 인정할지 선택해 주세요.',
  'kasl.legalRequests.error.resumeOn': '재개예정일을 입력해 주세요.',
  'kasl.legalRequests.error.rejectReason': '인정하지 않는 이유를 입력해 주세요.',
  'kasl.legalRequests.error.keepReason': '유지하는 이유(진행 중인 분쟁·소송)를 입력해 주세요.',
  'kasl.legalRequests.error.note': '메모를 입력해 주세요.',
  'kasl.legalRequests.error.suspensionTarget': '정지할 계정의 글을 선택해 주세요.',
  'kasl.legalRequests.error.days': '정지 기간을 1 이상의 숫자로 입력해 주세요.',
  'kasl.legalRequests.event.RETENTION_HELD': '보관 기간이 지나도 삭제하지 않도록 보류',
  'kasl.legalRequests.event.RETENTION_RELEASED': '보류 해제',
  'kasl.legalRequests.notice.recommended':
    '알림을 권장합니다. 게시자는 차단된 날부터 5일 안에 이의를 제기할 수 있어, 알려야 기한 안에 이의할 수 있습니다.',
  'kasl.legalRequests.notice.recommended.basis.article': '제133조의4 ③',
  'kasl.legalRequests.notice.recommended.basis.summary':
    '긴급차단된 불법복제물등의 게시자나 관련 책임자는 차단된 날부터 5일 안에 이의를 제기할 수 있습니다.',
  'kasl.legalRequests.files.title': '받은 서류',
  'kasl.legalRequests.files.help':
    'PDF·JPEG·PNG만 받고, 요청 하나에 {count}개까지입니다. 이메일로 보내는 요청서·재개 요청서는 종류별 합계가 {size}까지입니다.',
  'kasl.legalRequests.files.help.agency':
    '기관이 보낸 요청서·명령서와 붙임 서류는 담당자의 이름과 연락처처럼 요청을 처리하는 데 필요 없는 개인정보를 가리고 업로드해 주세요.',
  'kasl.legalRequests.files.help.more':
    '요청서·명령서와 붙임 서류를 암호화해 보관합니다. 열 때마다 재인증하고 감사 로그에 남습니다.',
  'kasl.legalRequests.files.empty': '보관한 서류가 없습니다.',
  'kasl.legalRequests.files.requestDocuments': '받은 요청서·명령서',
  'kasl.legalRequests.files.requestDocuments.takedown':
    '복제·전송 중단 요청서를 업로드하면 작성자에게 보내는 중단 통보 이메일에 사본을 붙입니다.',
  'kasl.legalRequests.files.requestDocuments.takedown.more':
    '이메일로 보낼 수 없으면 다른 방법으로 보내고 처리 기록에 "요청서 사본 보냄"을 입력합니다.',
  'kasl.legalRequests.files.requestDocuments.takedown.basis.article': '제41조 ①',
  'kasl.legalRequests.files.requestDocuments.takedown.basis.summary':
    '복제·전송을 중단시킨 온라인서비스제공자는 중단한 날부터 3일 이내에 권리주장자와 복제·전송자에게 통보하고, 복제·전송자에게는 권리주장자가 제출한 중단 요청서를 붙여야 합니다.',
  'kasl.legalRequests.files.attachments': '붙임 서류(소명·본인 확인 자료 등)',
  'kasl.legalRequests.files.attachments.help': '붙임 서류는 이메일로 보내지 않고 보관만 합니다.',
  'kasl.legalRequests.files.pick': '파일 선택',
  'kasl.legalRequests.files.remove': '{name} 제거',
  'kasl.legalRequests.files.kind': '서류 종류',
  'kasl.legalRequests.files.kind.REQUEST': '요청서·명령서',
  'kasl.legalRequests.files.kind.RESUME_REQUEST': '재개 요청서',
  'kasl.legalRequests.files.kind.ATTACHMENT': '붙임 서류',
  'kasl.legalRequests.files.add': '서류 추가',
  'kasl.legalRequests.files.add.help.REQUEST':
    '요청서는 게시자에게 보내는 중단 통보 이메일에 사본으로 붙습니다. 통보한 뒤에 업로드했으면 요청 상세의 "사본 이메일로 보내기"에서 사본을 보냅니다.',
  'kasl.legalRequests.files.add.help.RESUME_REQUEST':
    '재개 요청서는 재개를 인정할 때 권리주장자에게 보내는 통보 이메일에 사본으로 붙습니다. 인정한 뒤에 업로드했으면 요청 상세의 "사본 이메일로 보내기"에서 사본을 보냅니다.',
  'kasl.legalRequests.files.upload': '업로드',
  'kasl.legalRequests.files.added': '서류를 보관했습니다.',
  'kasl.legalRequests.files.open': '{name} 열기(재인증)',
  'kasl.legalRequests.files.meta': '{kind} · {size} · {name}({at})',
  'kasl.legalRequests.files.noneChosen': '업로드할 파일을 선택해 주세요.',
  'kasl.legalRequests.copy.title': '사본 이메일로 보내기',
  'kasl.legalRequests.copy.REQUEST': '요청서 사본을 작성자에게 보내기',
  'kasl.legalRequests.copy.RESUME_REQUEST': '재개 요청서 사본을 권리주장자에게 보내기',
  'kasl.legalRequests.copy.help':
    '보관한 서류를 이메일에 붙여 보내고 처리 기록에 "요청서 사본 보냄"을 남깁니다.',
  'kasl.legalRequests.copy.help.more':
    '이메일 주소가 없으면 다른 방법으로 보내고 할 일에서 "요청서 사본 보냄"을 선택합니다.',
  'kasl.legalRequests.copy.done': '사본을 이메일로 보냈습니다.',
  'kasl.legalRequests.hold.title': '법적 보류',
  'kasl.legalRequests.hold.help':
    '분쟁·소송이 진행 중이면 보관 기간이 지나도 이 요청의 기록·연락처·서류를 삭제하지 않도록 자동 삭제를 보류합니다. 1년 안에서 다시 확인할 날을 정하고, 그날 점검 알림이 표시됩니다.',
  'kasl.legalRequests.hold.current': '보류 중: {reason} (다시 확인할 날 {date})',
  'kasl.legalRequests.hold.reason': '보류 사유(진행 중인 분쟁·소송)',
  'kasl.legalRequests.hold.reason.help':
    '기록을 더 보관해야 하는 분쟁이나 소송을 입력합니다. 처리 기록에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 권리주장자와 게시자의 소송이 진행 중임(사건 번호 ○○)',
  'kasl.legalRequests.hold.reviewOn': '다시 확인할 날',
  'kasl.legalRequests.hold.submit': '보류 설정',
  'kasl.legalRequests.hold.update': '다시 확인할 날 수정',
  'kasl.legalRequests.hold.release': '보류 해제',
  'kasl.legalRequests.hold.done': '법적 보류를 설정했습니다.',
  'kasl.legalRequests.hold.released': '법적 보류를 해제했습니다.',
  'kasl.legalRequests.hold.releaseConfirm.title': '보류 해제',
  'kasl.legalRequests.hold.releaseConfirm.body':
    '해제하면 보관 기간이 지난 기록·연락처·서류가 다음 자동 삭제가 실행될 때 삭제되고 복구할 수 없습니다. 분쟁·소송이 끝났는지 확인한 뒤 해제해 주세요.',
  'kasl.legalRequests.export.description':
    '선택한 기간에 받은 기관 요청을 근거·요청 내용·처리 경과와 함께 CSV로 받습니다. 권리주장자 등의 연락처는 담지 않습니다. 재인증과 사유가 필요하고 감사 로그에 남습니다.',
  'kasl.legalRequests.export.period.help':
    '요청을 받은 날로 선택합니다. 처음에는 이번 달 1일부터 오늘까지의 기간이 입력되어 있습니다. 한 번에 1년까지 다운로드할 수 있고, 더 긴 기간은 나눠 받습니다.',
  'kasl.legalRequests.export.download': '처리 기록 다운로드',
  'kasl.legalRequests.export.reason':
    '다운로드 사유를 입력해 주세요. 사유와 담긴 요청이 감사 로그에 남습니다.',
  'kasl.legalRequests.error.holdReason': '보류 사유를 입력해 주세요.',
  'kasl.legalRequests.error.reviewOn': '다시 확인할 날을 입력해 주세요.',
  'kasl.legalRequests.claimant.disclosure':
    '등록하면 권리주장자의 성명(상호)·전화번호·이메일·주소가 게시자에게 보내는 중단 통보서에 실리고, 업로드한 요청서 사본도 함께 갑니다. 요청서를 받을 때 권리주장자에게 이 점을 알려 둡니다.',
  'kasl.legalRequests.claimant.disclosure.basis.article': '제41조 ①',
  'kasl.legalRequests.claimant.disclosure.basis.summary':
    '복제·전송을 중단시킨 온라인서비스제공자는 중단한 날부터 3일 안에 권리주장자와 복제·전송자에게 통보서로 알리고, 복제·전송자에게는 권리주장자가 제출한 중단 요청서를 붙여야 합니다.',
  'kasl.legalRequests.claimant.disclosure.more':
    '복제·전송자에게 보내는 통보서의 서식은 저작권법 시행규칙 별지 제41호서식입니다.',
  'kasl.legalRequests.resume.late.title': '법이 정한 재개예정일의 기간이 이미 지났습니다',
  'kasl.legalRequests.resume.late.title.today': '법이 정한 재개예정일의 기간이 오늘 끝납니다',
  'kasl.legalRequests.resume.late':
    '법이 정한 기간은 재개를 요구받은 날의 7일 이후부터 14일까지인 {from}부터 {to}까지입니다. 게시자의 글은 지금도 방문자에게 숨김 처리되어 있으므로 가능한 한 이른 날을 선택해 주세요. 선택한 날이 되면 사이트가 게시자의 글을 방문자에게 자동으로 다시 공개합니다.',
  'kasl.legalRequests.resume.later.title': '선택한 날이 가장 이른 날보다 {days}일 늦습니다',
  'kasl.legalRequests.resume.later':
    '{date}에 다시 공개될 때까지 게시자의 글은 방문자에게 계속 숨김 처리됩니다. 연도까지 날짜가 맞는지 확인해 주세요.',
  'kasl.legalRequests.resume.disclosure':
    '재개를 인정하면 재개 요청자의 성명(상호)·전화번호가 권리주장자에게 보내는 재개 통보서에 실리고, 업로드한 재개 요청서 사본도 함께 갑니다.',
  'kasl.legalRequests.resume.disclosure.basis.article': '제43조 ①',
  'kasl.legalRequests.resume.disclosure.basis.summary':
    '재개 요구를 받은 온라인서비스제공자는 3일 안에 정당한 권리에 의한 것인지 정하고, 인정하면 재개예정일을 정해 통보서를 권리주장자에게 보내야 합니다.',
  'kasl.legalRequests.resume.disclosure.more':
    '재개 통보서의 서식은 저작권법 시행규칙 별지 제44호서식입니다.',
  'kasl.legalRequests.resume.noRequestFile':
    '재개 요청서가 업로드되지 않았습니다. 재개 통보서에는 재개 요청서를 첨부해야 합니다. 위의 "서류 추가"에서 재개 요청서를 먼저 업로드하면 통보 이메일에 사본이 붙습니다. 업로드하지 않고 인정하면 통보 이메일에 사본은 따로 보내 드린다고 기재되므로, 인정한 뒤 재개 요청서를 업로드해 사본을 보내야 합니다.',
  'kasl.legalRequests.resume.noRequestFile.basis.article': '제16조',
  'kasl.legalRequests.resume.noRequestFile.basis.summary':
    '재개 통보를 할 때에는 재개 통보서에 재개 요청서를 첨부해 통보해야 합니다.',
  'kasl.legalRequests.error.filesCount': '서류는 요청 하나에 {max}개까지 업로드할 수 있습니다.',
  'kasl.legalRequests.error.filesSize':
    '요청서·명령서는 파일 하나와 합계가 {max}를 넘을 수 없습니다(이메일 첨부 한도). 스캔 해상도를 낮춰 주세요.',
  'kasl.legalRequests.error.fileSize': '파일 하나가 {max}를 넘을 수 없습니다.',
  'kasl.legalRequests.error.channel': '통지한 방법을 입력해 주세요.',
  'kasl.legalRequests.error.noticedOn': '통지한 날을 입력해 주세요.',
  'kasl.legalRequests.suspension.noMember':
    '대상 글 가운데 회원이 작성한 글이 없어(비회원 글, 탈퇴한 회원) 정지할 계정이 없습니다. 아래 "처리 기록 입력"에서 "정지할 수 없음"을 선택하고 사유를 입력한 뒤, 그 사유를 조치 결과로 통보합니다.',
  'kasl.legalRequests.suspension.manual': '이메일 대신 통지한 방법',
  'kasl.legalRequests.suspension.manual.help':
    '회원의 이메일 주소가 없어 이메일로 알릴 수 없습니다. 서면 등 다른 방법으로 알린 뒤 그 방법과 날을 기록합니다. 정지는 그 날을 기준으로 시작합니다.',
  'kasl.legalRequests.suspension.noticedOn': '통지한 날',
  'kasl.legalRequests.suspension.preview': '통지 내용 미리 보기',
  'kasl.legalRequests.suspension.preview.from': '정지 시작(0시)',
  'kasl.legalRequests.suspension.preview.until': '정지 종료(0시에 해제)',
  'kasl.legalRequests.suspension.preview.channel': '통지 방법',
  'kasl.legalRequests.suspension.preview.mail': '회원의 계정 이메일',
  'kasl.legalRequests.suspension.text.COPYRIGHT_ORDER':
    '문화체육관광부장관의 명령(저작권법 제133조의2 제2항)에 따라 계정을 정지합니다. 이 계정의 복제·전송자는 경고를 3회 이상 받았고 그 뒤에도 불법복제물등을 전송했습니다.',
  'kasl.legalRequests.suspension.text.COPYRIGHT_RECOMMENDATION':
    '한국저작권보호원의 시정권고(저작권법 제133조의3 제1항 제3호)를 따라 계정을 정지합니다. 보호원은 이 계정의 복제·전송자가 반복적으로 불법복제물등을 전송했다고 보았습니다. 이 경우의 통지는 법에 없지만 명령과 같게 7일 전에 알립니다.',
  'kasl.legalRequests.suspension.detail.COPYRIGHT_ORDER': '아래는 명령의 내용입니다.',
  'kasl.legalRequests.suspension.detail.COPYRIGHT_RECOMMENDATION': '아래는 권고의 내용입니다.',
  'kasl.legalRequests.action.NOT_SUSPENDED': '정지할 수 없음',
  'kasl.legalRequests.action.NOT_SUSPENDED.help':
    '비회원 글, 탈퇴한 회원, 회원 기능이 없는 사이트처럼 정지할 계정이 없을 때 선택합니다. 사유를 메모에 꼭 입력하고, 그 사유를 조치 결과로 통보합니다.',
  'kasl.legalRequests.event.NOT_SUSPENDED': '정지할 수 없음',

  // 저작권 수령인을 공지하지 않았을 때 중단 요청의 등록·상세·재개 처리에 보이는 경고
  'kasl.legalRequests.agentMissing':
    '복제·전송 중단 및 재개 요구를 받을 수령인을 아직 공지하지 않았습니다(저작권법 제103조 제4항). 중단은 요구를 받으면 즉시 해야 하므로 등록은 그대로 진행됩니다. 다만 통보를 받은 게시자가 "저작권 보호 안내"에서 재개를 요구할 곳을 찾을 수 없고, 수령인을 공지하지 않으면 같은 조 제5항의 책임 면제를 받지 못할 수 있습니다. 통보하기 전에 수령인을 지정해 주세요.',
  'kasl.legalRequests.agentMissing.link': '수령인 지정하기',
  'kasl.legalRequests.agentMissing.superAdminOnly':
    '수령인은 최고관리자가 사이트 설정에서 지정합니다. 최고관리자에게 요청해 주세요.',
  'kasl.copyrightAgent.title': '저작권 수령인',
  'kasl.copyrightAgent.description':
    '저작권 침해 게시물의 중단·재개 요구를 받을 사람입니다. 공개 페이지에 표시되며, 모두 기재해 공지해야 저작권법의 책임 제한을 받을 수 있습니다.',
  'kasl.copyrightAgent.description.basis.article': '제103조 ④',
  'kasl.copyrightAgent.description.basis.summary':
    '온라인서비스제공자는 복제·전송의 중단과 재개의 요구를 받을 사람(수령인)을 지정해 이용자들이 쉽게 알 수 있도록 공지해야 합니다.',
  'kasl.copyrightAgent.description.more':
    '수령인의 성명과 소속부서명, 전화번호, 팩스 번호, 이메일 주소, 우편물을 받을 주소를 모두 공지해야 합니다(저작권법 시행령 제44조). 공지하고 정해진 절차대로 중단·재개를 한 경우에 책임이 면제됩니다(같은 법 제103조 ⑤).',
  'kasl.copyrightAgent.noDepartment.filled': '"부서 없음"을 선택해 "대표"로 채웁니다',
  'kasl.copyrightAgent.complete': '다 입력함',
  'kasl.copyrightAgent.remaining': '입력할 항목 {count}개 남음',
  'kasl.copyrightAgent.public': '공개 페이지 "저작권 보호 안내" 보기',
  'kasl.copyrightAgent.save': '저작권 수령인 저장',
  'kasl.copyrightAgent.saved':
    '{time}에 저작권 수령인을 저장했습니다. 공개 페이지에 바로 표시됩니다.',
  'kasl.copyrightAgent.savedIncomplete':
    '{time}에 저장했습니다. 입력하지 않은 항목이 있어 공개 페이지에는 아직 "준비하고 있습니다"로 표시됩니다.',
  'kasl.copyrightAgent.error.fax': '"팩스 번호 있음"을 선택했다면 팩스 번호를 입력해 주세요.',
  'kasl.copyrightAgent.error.faxNoneReason':
    '"팩스 없음"을 선택했다면 팩스가 없는 사유를 입력해 주세요.',

  // 처리 기록의 방법·결과 (서버가 적은 값을 푼 글)
  'kasl.legalRequests.eventDetail.mail': '이메일',
  'kasl.legalRequests.eventDetail.sent': '{count}명에게 보냄',
  'kasl.legalRequests.eventDetail.missing': '연락처 없음 {count}명',
  'kasl.legalRequests.eventDetail.claimant.stopped': '중단 사실 통보',
  'kasl.legalRequests.eventDetail.claimant.resume': '재개 예정 통보',
  'kasl.legalRequests.eventDetail.copy.request': '중단 요청서 사본',
  'kasl.legalRequests.eventDetail.copy.resume': '재개 요청서 사본',
  'kasl.legalRequests.eventDetail.resumeOn': '재개 예정일 {date}',
  'kasl.legalRequests.eventDetail.reviewOn': '다시 확인할 날 {date}',
  'kasl.legalRequests.eventDetail.rejection.notify': '재개 요청자에게 알리기로 함',
  'kasl.legalRequests.eventDetail.rejection.no-notify': '재개 요청자에게 알리지 않기로 함',
  'kasl.legalRequests.eventDetail.court': '법원 {court}',
  'kasl.legalRequests.eventDetail.caseNo': '사건 번호 {caseNo}',
  'kasl.legalRequests.eventDetail.suspension': '{from}부터 {until} 0시까지 정지',

  // 중단 통보를 마치기 전의 안내
  'kasl.legalRequests.noticePending.title': '중단 통보를 마쳤는지 확인해 주세요',
  'kasl.legalRequests.noticePending.claimant.mail': '권리주장자에게 통보 이메일을 보냈습니다.',
  'kasl.legalRequests.noticePending.claimant.other':
    '권리주장자에게 이메일 대신 다른 방법으로 알린 것을 기록했습니다.',
  'kasl.legalRequests.noticePending.claimant.none':
    '권리주장자의 이메일이 없어 통보하지 못했습니다. 다른 방법으로 알린 뒤 아래 "처리 기록 입력"에 기록해 주세요.',
  'kasl.legalRequests.noticePending.author.mail':
    '게시자 {count}명에게 통보 이메일을 보냈습니다. 요청서 사본은 아직 보내지 않았습니다. 요청서 사본도 함께 보내야 합니다.',
  'kasl.legalRequests.noticePending.author.mailCopy':
    '게시자 {count}명에게 통보 이메일과 요청서 사본을 보냈습니다.',
  'kasl.legalRequests.noticePending.resumeCopy':
    '권리주장자에게 재개 요청서 사본을 아직 보내지 않았습니다. 재개 요청서를 업로드한 뒤 사본을 보내 주세요.',
  'kasl.legalRequests.noticePending.author.other':
    '게시자에게 이메일 대신 다른 방법으로 알린 것을 기록했습니다.',
  'kasl.legalRequests.noticePending.author.missing':
    '연락처가 없는 게시자가 {count}명 있습니다. 다른 방법으로 알려 주세요.',
  'kasl.legalRequests.noticePending.todo':
    '통보는 중단한 날부터 3일 안({date}까지)에 마쳐야 합니다. 통보를 마쳤으면 [중단 통보 마침 기록]을 눌러 게시자가 통보를 받은 날을 기록해 주세요. 그날부터 30일이 게시자의 재개 요청 기간입니다.',
  'kasl.legalRequests.noticePending.todo.basis.article': '제41조, 제42조 ①',
  'kasl.legalRequests.noticePending.todo.basis.summary':
    '복제·전송을 중단하면 중단한 날부터 3일 안에 권리주장자와 복제·전송자에게 통보해야 하고, 복제·전송자는 통보받은 날부터 30일 안에 재개를 요구할 수 있습니다.',
  'kasl.legalRequests.noticePending.record': '중단 통보 마침 기록',
  'kasl.legalRequests.field.on.NOTICE_DONE': '게시자가 통보를 받은 날',
  'kasl.legalRequests.error.on': '날짜를 입력해 주세요.',

  // 저작권 게시중단: 게시자마다 나눈 요청과 글 나누기
  'kasl.legalRequests.field.intakeNo': '접수 번호',
  'kasl.legalRequests.intakeNo.withId': '{intakeNo} (요청 번호 {id})',
  'kasl.legalRequests.rowName': '{basis}, 접수 {intakeNo}, 요청 {id}',
  'kasl.legalRequests.targets.more': '{first} 외 {count}건',
  'kasl.legalRequests.new.perAuthor':
    '선택한 글의 게시자가 여럿이면 게시자마다 요청을 따로 등록합니다. 통보를 받은 날, 재개 요청 기간(30일), 재개예정일이 게시자마다 따로 정해집니다. 비회원이 작성한 글은 글마다 따로 등록합니다. 권리주장자 정보와 받은 서류는 한 번만 입력하면 나뉜 요청에서 함께 사용합니다.',
  'kasl.legalRequests.new.perAuthor.basis.article': '제103조 ③, 같은 법 시행령 제42조 ①',
  'kasl.legalRequests.new.perAuthor.basis.summary':
    '통보를 받은 복제·전송자는 통보받은 날부터 30일 안에 재개를 요구할 수 있고, 온라인서비스제공자는 재개요구사실과 재개예정일을 권리주장자에게 통보한 뒤 그날에 재개합니다.',
  'kasl.legalRequests.new.doneSplit':
    "요청 {count}건으로 나누어 등록하고 글을 모두 숨김 처리했습니다. '함께 접수된 요청'에서 다른 요청을 확인해 주세요.",
  'kasl.legalRequests.siblings.title': '함께 접수된 요청',
  'kasl.legalRequests.siblings.help':
    '같은 요청서로 접수되어 나뉜 요청입니다. 통보와 재개 절차는 요청마다 따로 진행하고, 권리주장자가 요청을 철회하면 철회도 요청마다 입력합니다. 받은 서류는 함께 사용하며, 모든 요청의 보관 기간이 지나면 파기합니다.',
  'kasl.legalRequests.siblings.help.agency':
    '한 문서로 접수한 요청의 글을 나눠 만든 요청입니다. 철회, 이의신청, 해제, 확정은 요청마다 따로 기록하고 그 요청의 글에만 적용됩니다. 받은 서류는 함께 사용하며, 모든 요청의 보관 기간이 지나면 파기합니다.',
  'kasl.legalRequests.siblings.help.reported':
    '한 문서로 접수한 요청의 글을 나눠 만든 요청입니다. 철회, 이의신청, 해제, 확정은 요청마다 따로 기록하고 그 요청의 글에만 적용됩니다. 조치 결과는 문서마다 한 번 통보하므로 한 요청에 기록하면 나머지 요청에도 기록됩니다. 받은 서류는 함께 사용하며, 모든 요청의 보관 기간이 지나면 파기합니다.',
  'kasl.legalRequests.siblings.help.infoOrder':
    '한 문서로 접수한 요청의 글을 나눠 만든 요청입니다. 정보 제공서를 한 번에 냈으면 결과를 기록할 때 다른 요청에도 함께 기록할 수 있습니다. 받은 서류는 함께 사용하며, 모든 요청의 보관 기간이 지나면 파기합니다.',
  'kasl.legalRequests.siblings.id': '요청 번호',
  'kasl.legalRequests.siblings.request': '요청 {id}',
  'kasl.legalRequests.siblings.targets': '대상 글',
  'kasl.legalRequests.rejectedWithinWindow':
    '재개를 인정하지 않았지만 재개 요청 기간이 {date}까지 남아 있습니다. 그때까지 게시자가 다시 요청할 수 있어 글을 숨김 상태로 두고 삭제하지 않습니다. 기간이 지나면 삭제하거나 유지할 수 있습니다.',
  'kasl.legalRequests.field.resumeTargets': '재개를 요구한 글',
  'kasl.legalRequests.field.resumeTargets.help':
    '재개 요청서(「저작권법 시행규칙」 별지 제43호서식)의 위치정보에 기재된 글을 선택해 주세요. 일부만 선택하면 선택하지 않은 글은 새 요청으로 나뉘어 중단된 채 남고, 재개 요청 기간도 그대로입니다.',
  'kasl.legalRequests.error.resumeTargets': '재개를 요구한 글을 선택해 주세요.',
  'kasl.legalRequests.field.alsoSiblings': '함께 접수된 다른 요청 {count}건에도 기록',
  'kasl.legalRequests.field.alsoSiblings.help':
    '권리주장자에게 한 번에 알렸으면 선택해 주세요. 중단 통보를 기다리는 요청에만 기록합니다.',
  'kasl.legalRequests.split.title': '글 나누기',
  'kasl.legalRequests.split.help':
    '권리주장자가 일부 글의 요청만 철회했거나 게시자의 재개 요청을 일부 글만 인정할 때처럼 따로 처리할 글을 새 요청으로 이동합니다. 새 요청에 철회를 기록하면 이동한 글만 다시 공개됩니다. 지금까지의 처리 기록, 권리주장자 정보, 받은 서류는 새 요청에서도 볼 수 있습니다. 나눈 뒤에는 다시 합칠 수 없습니다.',
  'kasl.legalRequests.split.help.blocked':
    '기관이 일부 글만 철회했거나, 이의신청이나 해제 명령이 일부 글에만 해당할 때 그 글을 새 요청으로 이동합니다. 나누는 것만으로는 글이 공개되거나 삭제되지 않고, 게시자에게 다시 알리지도 않습니다. 나눈 뒤 새 요청에 철회나 결과를 기록하면 이동한 글만 다시 공개되고, 이 요청에 남은 글은 계속 숨김 처리됩니다. 문서번호, 지금까지의 처리 기록, 받은 서류는 새 요청에서도 볼 수 있습니다. 나눈 뒤에는 다시 합칠 수 없습니다.',
  'kasl.legalRequests.split.help.unblocked':
    '이 요청의 글 가운데 일부를 따로 처리해야 할 때 그 글을 새 요청으로 이동합니다. 문서번호, 지금까지의 처리 기록, 받은 서류는 새 요청에서도 볼 수 있습니다. 나눈 뒤에는 다시 합칠 수 없습니다.',
  'kasl.legalRequests.split.help.suspension':
    '계정 정지는 회원에게 적용되므로 같은 회원이 작성한 글은 나눌 수 없습니다. 예약한 계정 정지는 그 회원의 글이 있는 요청으로 이동됩니다. 정지할 회원이 여럿이면 정지를 예약하기 전에 회원마다 글을 나눠 주세요.',
  'kasl.legalRequests.split.moves': '새 요청으로 이동하는 글',
  'kasl.legalRequests.split.stays': '이 요청에 남는 글',
  'kasl.legalRequests.split.unchanged':
    '두 요청의 글은 모두 계속 숨김 처리됩니다. 철회나 결과를 기록해야 그 요청의 글이 다시 공개됩니다.',
  'kasl.legalRequests.split.done.blocked':
    '글을 나누었습니다. 이동한 글은 새 요청 {id}에 있고, 글은 모두 숨김 처리되어 있습니다. 이동한 글만 다시 공개하려면 요청 {id}에 철회나 결과를 기록해 주세요.',
  'kasl.legalRequests.split.targets': '새 요청으로 이동할 글',
  'kasl.legalRequests.split.targets.help': '이 요청에는 글을 하나 이상 남겨 주세요.',
  'kasl.legalRequests.split.confirm':
    '선택한 글 {count}건을 새 요청으로 이동하고 이 요청에는 {rest}건을 남깁니다. 나눈 요청은 다시 합칠 수 없습니다.',
  'kasl.legalRequests.split.done': '글을 나누었습니다. 이동한 글은 새 요청 {id}에 있습니다.',
  'kasl.legalRequests.split.open': '요청 {id} 보기',
  'kasl.legalRequests.error.splitTargets':
    '이동할 글을 하나 이상 선택하고, 이 요청에 글을 하나 이상 남겨 주세요.',
  'kasl.legalRequests.event.SPLIT': '글을 나눔',
  'kasl.legalRequests.event.SUSPENSION_ELSEWHERE': '글을 나눠 계정 정지는 다른 요청에 있음',
  'kasl.legalRequests.eventDetail.splitWith': '요청 {id}',

  // 기록하기 전에 어느 글이 다시 공개되고 어느 글이 계속 가려지는지 알린다
  'kasl.legalRequests.outcome.restore': '기록하면 다시 공개되는 글',
  'kasl.legalRequests.outcome.remove': '기록하면 삭제되는 글',
  'kasl.legalRequests.outcome.keep': '계속 숨김 처리되는 글',
  'kasl.legalRequests.outcome.keep.request': '계속 숨김 처리되는 글(함께 접수된 요청 {id})',
  'kasl.legalRequests.outcome.restore.other':
    '다른 신고나 요청으로도 숨김 처리된 글은 이 요청에 기록해도 다시 공개되지 않습니다.',
  'kasl.legalRequests.outcome.partial':
    '일부 글에만 해당하면 기록하기 전에 글을 나눠 주세요. 글 나누기로 이동하면 지금 입력한 내용은 저장되지 않습니다.',
  'kasl.legalRequests.field.reportedTogether':
    '조치 결과는 문서마다 한 번 통보하므로, 함께 접수된 다른 요청에도 같은 날이 기록됩니다.',
  'kasl.legalRequests.field.submittedTogether':
    '함께 접수된 다른 요청의 글도 같은 정보 제공서에 포함해 제출함',
  'kasl.legalRequests.field.submittedTogether.help':
    '선택하면 처리 중인 다른 요청에도 제출한 날을 기록하고, 그 글의 작성자에게도 정보를 제공했다고 이메일로 알립니다.',

  // 되돌릴 수 없는 일의 확인
  'kasl.legalRequests.action.REMOVE.confirm.title': '게시물 삭제',
  'kasl.legalRequests.action.REMOVE.confirm.body':
    '이 요청의 대상 게시물을 삭제하고 요청을 끝냅니다. 삭제한 게시물은 되돌릴 수 없습니다.',
  'kasl.legalRequests.copy.confirm.REQUEST.title': '요청서 사본 보내기',
  'kasl.legalRequests.copy.confirm.REQUEST.body':
    '보관한 요청서를 이메일에 붙여 작성자에게 보냅니다. 보낸 이메일은 취소할 수 없습니다.',
  'kasl.legalRequests.copy.confirm.RESUME_REQUEST.title': '재개 요청서 사본 보내기',
  'kasl.legalRequests.copy.confirm.RESUME_REQUEST.body':
    '보관한 재개 요청서를 이메일에 붙여 권리주장자에게 보냅니다. 보낸 이메일은 취소할 수 없습니다.',
  'kasl.legalRequests.copy.confirm.submit': '사본 보내기',
  'kasl.legalRequests.suspension.confirm.mail':
    '회원의 계정 이메일로 아래 내용을 보내고 계정 정지를 예약합니다. 보낸 뒤에는 통지를 취소하거나 정지 기간을 변경할 수 없습니다. 예약한 정지는 기관이 요청을 철회했다고 기록할 때만 취소됩니다.',
  'kasl.legalRequests.suspension.confirm.manual':
    '아래 방법으로 알린 것으로 기록하고 계정 정지를 예약합니다. 저장한 뒤에는 정지 기간을 변경할 수 없습니다. 예약한 정지는 기관이 요청을 철회했다고 기록할 때만 취소됩니다.',
  'kasl.legalRequests.suspension.preview.noticedOn': '통지한 날',
} as const;
