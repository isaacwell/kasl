/** 개인정보 노출 예방의 문구: 저장할 때의 경고와 노출 점검 화면 (보호법 제34조의2 ①) */
export const koExposure = {
  'kasl.exposure.title': '개인정보 노출 점검',
  'kasl.exposure.description':
    '홈페이지에 등록된 글의 제목·본문과 댓글에서 주민등록번호, 계좌번호, 카드번호처럼 공중에 노출되면 안 되는 개인정보로 보이는 값을 밤마다 찾습니다. 찾은 값 자체는 이 목록에 표시하지 않습니다. 관리자가 수정할 수 있는 글은 이름을 누르면 열리는 편집 화면에서 확인하고, 이름에 링크가 없는 글과 댓글은 관리 메뉴의 [내용 보기]로 확인합니다.',
  'kasl.exposure.description.basis.article': '제34조의2 ①',
  'kasl.exposure.description.basis.summary':
    '개인정보처리자는 고유식별정보, 계좌정보, 신용카드정보 등 개인정보가 정보통신망을 통해 공중에 노출되지 않도록 해야 합니다.',
  'kasl.exposure.request':
    '개인정보보호위원회나 한국인터넷진흥원이 노출된 개인정보의 삭제·차단을 요청하면 관리자가 해당 글을 바로 수정하거나 숨김 처리해야 합니다.',
  'kasl.exposure.request.basis.article': '제34조의2 ②',
  'kasl.exposure.request.basis.summary':
    '개인정보처리자는 공중에 노출된 개인정보에 대해 개인정보보호위원회나 대통령령으로 지정한 전문기관(한국인터넷진흥원)의 요청이 있으면 해당 정보를 삭제하거나 차단하는 등 필요한 조치를 해야 합니다.',
  'kasl.exposure.request.register':
    '받은 요청은 기관 요청에 근거 "노출된 개인정보의 삭제·차단 요청"으로 등록합니다.',
  'kasl.exposure.scope':
    '첨부 파일의 내용은 검사하지 않습니다. 글 제목과 본문, 댓글만 검사합니다. 검사하는 종류: {types}.',
  'kasl.exposure.lastScan': '마지막 전체 검사 일시: {at}',
  'kasl.exposure.lastScan.never':
    '아직 모두 검사한 적이 없습니다. 검사는 매일 새벽에 자동으로 실행됩니다.',
  'kasl.exposure.filter.form': '개인정보 노출 점검 검색 조건',
  'kasl.exposure.filter.status': '처리 상태',
  'kasl.exposure.filter.grade': '등급',
  'kasl.exposure.filter.kind': '종류',
  'kasl.exposure.filter.all': '모두',
  'kasl.exposure.status.OPEN': '처리 전',
  'kasl.exposure.status.HIDDEN': '숨김',
  'kasl.exposure.status.AUTHOR_EDITED': '작성자가 수정함, 다시 확인 필요',
  'kasl.exposure.status.DISMISSED': '문제없음',
  'kasl.exposure.grade.CERTAIN': '확실',
  'kasl.exposure.grade.SUSPECT': '의심',
  'kasl.exposure.kind.RESIDENT_NUMBER': '주민등록번호',
  'kasl.exposure.kind.FOREIGNER_NUMBER': '외국인등록번호',
  'kasl.exposure.kind.PASSPORT_NUMBER': '여권번호',
  'kasl.exposure.kind.DRIVER_LICENSE': '운전면허번호',
  'kasl.exposure.kind.CARD_NUMBER': '카드번호',
  'kasl.exposure.kind.ACCOUNT_NUMBER': '계좌번호',
  'kasl.exposure.kind.PHONE': '전화번호',
  'kasl.exposure.kind.EMAIL': '이메일 주소',
  'kasl.exposure.field.title': '제목',
  'kasl.exposure.field.body': '본문',
  'kasl.exposure.finding': '{field}: {kind} {count}건({grade})',
  'kasl.exposure.finding.list': '{field}: {kind} {count}건({grade}, 명단으로 표시됨)',
  'kasl.exposure.list.caption': '개인정보 노출 점검 결과',
  'kasl.exposure.list.summary': '모두 {total}건.',
  'kasl.exposure.list.empty': '찾은 것이 없습니다.',
  'kasl.exposure.list.noOpen': '처리 전인 글이 없습니다.',
  'kasl.exposure.list.hidden': '숨긴 글 {count}건은 기한 안에 처리를 정해야 합니다.',
  'kasl.exposure.list.showHidden': '숨긴 글 보기',
  'kasl.exposure.list.authorEdited':
    '숨긴 뒤에 작성자가 수정한 글 {count}건은 관리자의 확인을 기다립니다. 내용을 확인하고 기한 안에 처리를 정해야 합니다.',
  'kasl.exposure.list.showAuthorEdited': '작성자가 수정한 글 보기',
  'kasl.exposure.column.target': '글',
  'kasl.exposure.column.findings': '찾은 것',
  'kasl.exposure.column.status': '처리',
  'kasl.exposure.column.checkedAt': '검사 일시',
  'kasl.exposure.rowName': '{typeName} {id}번',
  'kasl.exposure.untitled': '(제목 없음)',
  'kasl.exposure.origin.WRITE_CONFIRM': '작성자가 경고를 보고 그대로 올림',
  'kasl.exposure.handled': '{name}, {at}',
  'kasl.exposure.edit': '수정',
  // 관리 화면이 없는 종류의 글을 이 목록에서 읽는다
  'kasl.exposure.content': '내용 보기',
  'kasl.exposure.content.title': '글의 내용',
  'kasl.exposure.content.about':
    '"{name}"의 지금 내용입니다. 개인정보가 들어 있을 수 있으니 다른 사람에게 표시되지 않게 확인해 주세요. 열람한 기록이 접속기록에 남습니다.',
  'kasl.exposure.content.unavailable':
    '내용을 불러올 수 없습니다. 삭제되었거나 신고에 따라 조치한 글일 수 있습니다.',
  'kasl.exposure.content.close': '닫기',
  'kasl.exposure.content.closed':
    '신고 조치나 보호자 동의 대기 등 다른 이유로 이미 표시되지 않는 글이라 내용을 열 수 없습니다. 처리는 내용을 열지 않고도 할 수 있습니다.',
  'kasl.exposure.hide': '숨김',
  'kasl.exposure.hide.body':
    '"{name}"을(를) 공개 화면에서 내립니다. 숨긴 때부터 {max}일 안에 삭제, 수정한 뒤 공개, 숨김 해제 가운데 하나를 꼭 선택해야 합니다. 숨긴 동안에는 작성자가 수정할 수 있게 그 자리와 숨긴 이유가 남습니다. 광고처럼 없앨 글은 숨기지 말고 삭제해 주세요.',
  'kasl.exposure.hidden':
    '{time}에 "{name}"을(를) 숨겼습니다. 처리 상태 "숨김"에서 {at}까지 [처리 정하기]로 처리해 주세요.',
  'kasl.exposure.unhide': '숨김 해제',
  'kasl.exposure.unhide.body':
    '숨긴 "{name}"을(를) 다시 공개합니다. 개인정보를 수정했는지 먼저 확인해 주세요. 공개할 때 다시 검사해, 찾은 것이 없으면 이 목록에서 제외되고 남아 있으면 "처리 전"으로 돌아갑니다.',
  'kasl.exposure.unhidden.FINISHED':
    '{time}에 "{name}"을(를) 다시 공개했습니다. 다시 검사에서 찾은 것이 없어 처리를 마쳤고 목록에서 제외되었습니다.',
  'kasl.exposure.unhidden.FOUND':
    '{time}에 "{name}"을(를) 다시 공개했습니다. 다시 검사에서 찾은 것이 남아 있어 "처리 전"으로 돌아갔습니다. 개인정보가 아니면 [문제없음]으로 처리해 주세요.',
  'kasl.exposure.unhidden.NOT_CHECKED':
    '{time}에 "{name}"의 숨김을 해제했습니다. 다른 이유로 아직 표시되지 않는 글이라 다시 검사하지 못해 "처리 전"에 남겼습니다.',
  'kasl.exposure.authorEdited': '작성자가 {at}에 수정함',
  'kasl.exposure.recheck.none': '저장할 때 다시 검사: 찾은 것 없음',
  'kasl.exposure.recheck.found': '저장할 때 다시 검사: 아직 찾은 것이 있음',
  'kasl.exposure.keepHidden': '숨김 유지',
  'kasl.exposure.keepHidden.body':
    '작성자의 수정이 충분하지 않을 때 "{name}"을(를) 숨긴 채로 두고 작성자가 다시 수정하게 합니다. 수정하면 이 목록에 다시 올라옵니다. 처리 기한은 늘어나지 않습니다. 처리 기한 {at}(남은 날 {days}일)',
  'kasl.exposure.keepHidden.overdue': '숨김 유지(기한이 지나 선택할 수 없음)',
  'kasl.exposure.keptHidden': '{time}에 "{name}"의 숨김을 유지했습니다. 처리 기한은 그대로입니다.',
  'kasl.exposure.dismiss': '문제없음',
  'kasl.exposure.dismiss.body':
    '"{name}"에서 찾은 값이 노출되면 안 되는 개인정보가 아니라고 판단합니다. 글의 내용이 변경되기 전까지는 이 글을 처리할 글로 다시 표시하지 않습니다.',
  'kasl.exposure.dismiss.reason': '판단한 이유',
  'kasl.exposure.dismiss.reasonHelp':
    '예: 공개한 계좌다, 샘플 번호다. 입력한 사유는 감사 로그에 남습니다.',
  'kasl.exposure.dismiss.reasonHelp.more':
    '문제없음으로 처리한 글은 내용이 변경되어 다시 검사에 걸릴 때까지 처리 전 목록에 표시되지 않습니다.',
  'kasl.exposure.dismissed': '{time}에 "{name}"을(를) 문제없음으로 처리했습니다.',
  'kasl.exposure.changed': '다른 관리자가 먼저 처리했습니다. 목록을 다시 불러왔습니다.',
  'kasl.exposure.allowed.title': '허용 값',
  'kasl.exposure.allowed.description':
    '대표번호, 후원 계좌, 대표 이메일처럼 공개해도 되는 값입니다. 여기에 입력한 값은 찾지 않습니다.',
  'kasl.exposure.allowed.value': '값',
  'kasl.exposure.allowed.value.help': '번호는 하이픈이 있어도 없어도 같은 값으로 봅니다.',
  'kasl.exposure.allowed.note': '설명',
  'kasl.exposure.allowed.note.help': '무엇인지 입력합니다. 예: 후원 계좌(○○은행)',
  'kasl.exposure.allowed.add': '허용 값 추가',
  'kasl.exposure.allowed.added': '{time}에 허용 값을 추가했습니다. 다음 검사부터 적용됩니다.',
  'kasl.exposure.allowed.remove': '{value} 삭제',
  'kasl.exposure.allowed.removed': '허용 값을 삭제했습니다.',
  'kasl.exposure.allowed.empty': '등록한 허용 값이 없습니다.',
  'kasl.exposure.allowed.value.required': '허용할 값을 입력해 주세요.',
  'kasl.exposure.allowed.note.required': '무엇인지 설명을 입력해 주세요.',
  'kasl.exposure.allowed.caption': '허용 값',

  // 숨긴 글의 처리 기한과 글마다의 처리
  'kasl.exposure.overdue.notice':
    '숨긴 뒤 {days}일의 처리 기한이 지난 글·댓글이 {count}건 있습니다. 자동으로 삭제하거나 다시 공개하지 않으니 글마다 [처리 정하기]로 바로 처리해 주세요.',
  'kasl.exposure.overdue.show': '기한 지난 글 보기',
  'kasl.exposure.soon.notice':
    '처리 기한이 {days}일 안에 끝나는 숨긴 글·댓글이 {count}건 있습니다. 숨긴 때부터 {max}일 안에 글마다 [처리 정하기]로 처리해 주세요.',
  'kasl.exposure.soon.show': '기한이 다가온 글 보기',
  'kasl.exposure.filter.SOON': '숨김(기한 임박)',
  'kasl.exposure.filter.OVERDUE': '숨김(기한 지남)',
  'kasl.exposure.remainingDays': '남은 날 {days}일',
  'kasl.exposure.overdueDays': '기한 {days}일 지남',
  'kasl.exposure.hideDeadline': '처리 기한 {at}',
  'kasl.exposure.trashed': '휴지통에 있음',
  'kasl.exposure.decide': '처리 정하기',
  'kasl.exposure.decide.title': '숨긴 글의 처리 정하기',
  'kasl.exposure.decide.body': '"{name}"을(를) 어떻게 처리할지 선택합니다.',
  'kasl.exposure.decide.remaining': '처리 기한 {at}(남은 날 {days}일)',
  'kasl.exposure.decide.overdue': '처리 기한 {at}(기한 {days}일 지남)',
  'kasl.exposure.decide.authorNotice':
    '회원이나 방문자가 작성한 글·댓글이라면 숨긴 사실을 작성자에게 자동으로 알리지 않습니다. 작성자는 글을 다시 찾아와야 숨긴 이유를 볼 수 있습니다.',
  'kasl.exposure.decide.choice': '처리 방법',
  'kasl.exposure.decide.choice.help':
    '숨긴 때부터 {days}일 안에 하나를 꼭 선택해야 하고, 기한은 늘릴 수 없습니다. 기한이 지나도 자동으로 삭제하거나 다시 공개하지 않습니다.',
  'kasl.exposure.decide.choice.more':
    '이 법은 영리를 목적으로 정보를 제공하는 사이트 등에 적용되지만, 이 사이트는 운영 형태와 관계없이 같은 기한을 사용합니다. 삭제 권한이 없거나 신고 처리 중이라 삭제할 수 없는 글이면 그 글의 담당자나 최고관리자에게 요청합니다. 휴지통을 사용하는 글은 삭제하면 휴지통으로 가고, 보관 기간이 지나면 영구 삭제됩니다. 휴지통에 있는 동안에는 관리자 화면에 처리 기한을 표시하지 않습니다. 글에 다른 사람의 개인정보가 있다면 그 사람이 삭제를 요구할 수 있습니다.',
  'kasl.exposure.decide.choice.help.basis.article': '제44조의3 ②, 제44조의2 ④ 후단',
  'kasl.exposure.decide.choice.help.basis.summary':
    '정보통신서비스 제공자가 사생활 침해 등 타인의 권리를 침해한다고 인정해 스스로 임시조치한 경우에도 임시조치의 기간은 30일 이내로 합니다.',
  'kasl.exposure.decide.delete': '삭제',
  'kasl.exposure.decide.delete.screen':
    '이 글의 관리 화면으로 이동해 삭제합니다. 삭제한 기록은 그 화면에서 남습니다.',
  'kasl.exposure.decide.delete.here':
    '이 목록에서 바로 삭제합니다. 다음 창에서 되돌릴 수 있는지를 확인하고 사유를 입력합니다.',
  'kasl.exposure.decide.delete.superAdminOnly':
    '이 종류의 글은 최고관리자만 삭제할 수 있어 선택할 수 없습니다. 최고관리자에게 요청해 주세요.',
  'kasl.exposure.decide.delete.noPermission':
    '이 글을 다루는 메뉴의 삭제 권한이 없어 선택할 수 없습니다. 그 글의 담당자나 최고관리자에게 요청해 주세요.',
  'kasl.exposure.decide.delete.noScreen':
    '이 글을 삭제할 관리 화면을 찾을 수 없어 선택할 수 없습니다. 그 글의 담당자나 최고관리자에게 요청해 주세요.',
  'kasl.exposure.decide.fix': '수정한 뒤 공개',
  'kasl.exposure.decide.fix.screen':
    '이 글의 관리 화면으로 이동합니다. 개인정보 부분을 수정해 저장한 뒤 그 화면에서 공개합니다. 공개할 때 다시 검사에서 찾은 것이 없으면 이 목록에서 제외됩니다.',
  'kasl.exposure.decide.fix.authorEdited':
    '작성자가 수정했고 다시 검사에서 찾은 것이 없습니다. 수정한 글을 확인했으면 바로 다시 공개합니다. 공개할 때 한 번 더 검사해, 찾은 것이 없으면 처리를 마치고 목록에서 제외됩니다.',
  'kasl.exposure.decide.fix.stillFound':
    '작성자가 수정했지만 다시 검사에서 개인정보로 보이는 값이 남아 있어 선택할 수 없습니다. 작성자가 한 번 더 수정하면 선택할 수 있습니다.',
  'kasl.exposure.decide.fix.authorOnly':
    '이 글은 작성자만 수정할 수 있어 아직 선택할 수 없습니다. 작성자가 수정하면 이 목록에 "작성자가 수정함"으로 표시되고, 그때 선택할 수 있습니다.',
  'kasl.exposure.decide.fix.noScreen':
    '이 글을 수정할 관리 화면을 찾을 수 없어 선택할 수 없습니다. 그 글의 담당자나 최고관리자에게 요청해 주세요.',
  'kasl.exposure.decide.unhide': '숨김 해제',
  'kasl.exposure.decide.unhide.help':
    '지금 내용 그대로 다시 공개합니다. 노출되면 안 되는 개인정보가 없다고 확인했을 때 선택합니다. 다시 검사에서 찾은 것이 남아 있으면 "처리 전"으로 돌아가니, 개인정보가 아니면 이어서 [문제없음]으로 처리합니다.',
  'kasl.exposure.decide.choiceRequired': '처리 방법을 선택해 주세요.',
  'kasl.exposure.decide.confirm': '선택한 대로 진행',
  'kasl.exposure.delete': '숨긴 글 삭제',
  'kasl.exposure.delete.body.permanent': '"{name}"을(를) 삭제합니다. 삭제하면 되돌릴 수 없습니다.',
  'kasl.exposure.delete.body.restorable':
    '"{name}"을(를) 삭제합니다. 삭제한 뒤에 되돌릴 수 있습니다.',
  'kasl.exposure.delete.authorNotice':
    '삭제하면 작성자에게 이메일로 알립니다. 이메일에는 여기에 입력한 사유가 아니라 "개인정보가 드러나 있어 숨김 처리해 두었던 게시물"이라는 정해진 이유를 기재합니다. 탈퇴한 회원이 남긴 글은 알리지 않습니다.',
  'kasl.exposure.delete.held':
    '이 글에는 근거가 "기타"인 보류가 걸려 있습니다. 진행 중인 분쟁이나 조사에 필요한 자료일 수 있습니다.',
  'kasl.exposure.delete.reason': '삭제하는 사유',
  'kasl.exposure.delete.reasonHelp':
    '예: 작성자가 수정하지 않았다. 입력한 사유는 감사 로그에만 남고 작성자에게 보내지 않습니다. 찾은 개인정보는 입력하지 마세요.',
  'kasl.exposure.deleted': '{time}에 "{name}"을(를) 삭제했습니다.',

  // 저장할 때의 경고 (모든 관리자 글 편집 화면)
  'kasl.exposure.warning.title': '개인정보가 들어 있는 것 같습니다',
  'kasl.exposure.warning.body':
    '아래 값은 공중에 노출되면 안 되는 개인정보일 수 있습니다. 수정한 뒤 저장하는 것을 권합니다. 그대로 저장하면 그 사실이 감사 로그와 노출 점검 목록에 남습니다.',
  'kasl.exposure.warning.body.basis.article': '제34조의2 ①',
  'kasl.exposure.warning.body.basis.summary':
    '개인정보처리자는 고유식별정보, 계좌정보, 신용카드정보 등 개인정보가 정보통신망을 통해 공중에 노출되지 않도록 해야 합니다.',
  'kasl.exposure.warning.body.more':
    '"확실"은 형식이 맞고 주변 글자나 번호의 앞자리로 그 종류임이 분명한 값, "의심"은 형식만 맞는 값입니다. 같은 종류가 여러 줄에 이어지는 명단이면 "확실"로 높여 표시합니다. 전화번호와 이메일 주소는 명단일 때만 이 창에 표시합니다. 이 기준은 법령이 정한 값이 아니라 찾기를 돕는 기준입니다.',
  'kasl.exposure.warning.fix': '수정',
  'kasl.exposure.warning.proceed': '그대로 저장',
} as const;
