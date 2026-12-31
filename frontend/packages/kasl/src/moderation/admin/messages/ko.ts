/** 신고 처리 관리자 화면의 문구 */
export const koReportsAdmin = {
  'kasl.reports.title': '신고 처리',
  'kasl.reports.description':
    '회원과 비회원이 작성한 게시물에 들어온 신고입니다. 권리침해 삭제 요청은 지체 없이 조치해야 합니다.',
  'kasl.reports.retention':
    '처리를 마친 신고 기록은 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.reports.retention.illegalFilming':
    '처리를 마친 신고 기록은 {years}년(불법촬영물등 신고는 법에 따라 {illegalYears}년)이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.reports.retention.more':
    '기간은 시스템 설정에서 정하므로 이 화면에서 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청하고 처리방침도 함께 수정합니다.',
  'kasl.reports.target': '{typeName} {id}번',
  'kasl.reports.titleHidden.ILLEGAL_FILMING':
    '제목 숨김(불법촬영물 등으로 신고된 적이 있는 게시물: 제목도 피해일 수 있습니다)',
  'kasl.reports.titleHidden.BLOCKED':
    '제목 숨김(임시조치되거나 숨김 처리된 글: 최고관리자가 설정 > 사이트 설정의 [신고 처리] 탭에서 제목이 표시되게 할 수 있습니다)',
  'kasl.reports.measure.auto': '기간 없이 숨김 처리함',
  'kasl.reports.measure.until': '{until}까지 임시조치',
  'kasl.reports.measure.expired':
    '임시조치 기간 종료({until}): 글을 삭제하거나 임시조치를 해제해 주세요',
  'kasl.reports.filter.form': '신고 검색 조건',
  'kasl.reports.filter.all': '모든 상태',
  'kasl.reports.filter.held': '삭제 요청으로 내용을 보존 중인 신고만',
  'kasl.reports.filter.overdue': '결과 통지 기한을 넘긴 신고만',
  'kasl.reports.held.badge': '보존 중',
  'kasl.reports.field.status': '상태',
  'kasl.reports.field.target': '신고된 글',
  'kasl.reports.field.reason': '신고 사유',
  'kasl.reports.field.detail': '신고 내용',
  'kasl.reports.field.reporter': '신고인',
  'kasl.reports.field.createdAt': '접수',
  'kasl.reports.field.createdAtKst': '접수',
  'kasl.reports.field.handledAt': '처리 일시',
  'kasl.reports.field.handledBy': '처리한 사람',
  'kasl.reports.field.handleNote': '처리 사유',
  'kasl.reports.status.OPEN': '접수됨',
  // 필터의 선택지는 두 종류를 함께 부르고, 배지는 신고 종류에 따라 나눈다: 일반 신고는 법령 용어 "임시조치"(정보통신망법 제44조의2 ②), 불법촬영물등은 "숨김 처리"
  'kasl.reports.status.BLOCKED': '임시조치·숨김 처리함',
  'kasl.reports.status.BLOCKED.temporary': '임시조치함',
  'kasl.reports.status.BLOCKED.illegal': '숨김 처리함',
  'kasl.reports.status.REMOVED': '삭제함',
  'kasl.reports.status.DISMISSED': '조치하지 않음',
  'kasl.reports.status.RESTORED': '임시조치·숨김 처리 해제함',
  'kasl.reports.status.RESTORED.temporary': '임시조치 해제함',
  'kasl.reports.status.RESTORED.illegal': '숨김 처리 해제함',
  'kasl.reports.list.caption': '신고 목록',
  'kasl.reports.list.summary': '모두 {total}건. 최근에 접수한 순서입니다.',
  'kasl.reports.empty': '들어온 신고가 없습니다.',
  'kasl.reports.emptyFiltered': '이 상태의 신고가 없습니다.',
  'kasl.reports.emptyHeld': '삭제 요청으로 내용을 보존 중인 신고가 없습니다.',
  'kasl.reports.emptyOverdue': '결과 통지 기한을 넘긴 신고가 없습니다.',
  'kasl.reports.autoBlocked': '바로 숨김 처리',
  'kasl.reports.autoBlocked.body':
    '불법촬영물 등의 신고라서 접수하면서 글이 바로 숨김 처리되었습니다. 내용을 확인해 삭제하거나 숨김 처리를 해제해 주세요.',
  'kasl.reports.autoBlockSkipped.GUEST_LIMIT':
    '비회원의 불법촬영물 등 신고로 바로 숨김 처리되는 글의 수(비회원 한 사람이 하루에, 또는 사이트 전체에서 한 시간에)를 넘어, 접수하면서 글이 숨김 처리되지 않았습니다.',
  'kasl.reports.autoBlockSkipped.MEMBER_LIMIT':
    '회원 한 명의 불법촬영물 등 신고로 하루에 바로 숨김 처리되는 글의 수를 넘어, 접수하면서 글이 숨김 처리되지 않았습니다.',
  'kasl.reports.autoBlockSkipped.REVIEWED_BEFORE':
    '관리자가 전에 확인해 조치하지 않았거나 숨김 처리를 해제한 글이라, 불법촬영물 등으로 다시 신고됐지만 접수하면서 글이 숨김 처리되지 않았습니다. 그 뒤에 내용이 변경되었을 수 있습니다.',
  'kasl.reports.autoBlockSkipped.TARGET_POLICY':
    '접수해도 자동으로 숨김 처리하지 않는 종류라 숨김 처리되지 않았습니다.',
  'kasl.reports.autoBlockSkipped.visible':
    '글이 지금 다른 사람에게 표시됩니다. 지체 없이 확인해 조치하고, 확인하는 데 시간이 걸리면 먼저 "판단할 때까지 숨김 처리"를 선택해 주세요.',
  'kasl.reports.alertOnReceipt.body':
    '이 종류는 신고를 접수해도 자동으로 숨김 처리되지 않습니다. 불법촬영물 등은 인식하면 지체 없이 조치해야 합니다(전기통신사업법 제22조의5).',
  'kasl.reports.alertOnReceipt.reason': '자동으로 숨김 처리하지 않는 이유: {reason}',
  // 조치에 대한 게시자의 의견과 회신
  'kasl.reports.filter.objection': '게시자의 의견에 회신하지 않은 신고만',
  'kasl.reports.emptyObjection': '게시자의 의견에 회신하지 않은 신고가 없습니다.',
  'kasl.reports.objection.badge': '의견 접수',
  'kasl.reports.section.objection': '게시자의 의견',
  'kasl.reports.objection.submittedAt': '의견 접수 일시',
  'kasl.reports.objection.body': '의견',
  'kasl.reports.objection.answer': '회신',
  'kasl.reports.objection.waiting': '아직 회신하지 않았습니다.',
  'kasl.reports.objection.result': '결과',
  'kasl.reports.objection.result.KEPT': '조치 유지',
  'kasl.reports.objection.result.RELEASED': '숨김 처리 해제',
  'kasl.reports.objection.result.REMOVED': '삭제',
  'kasl.reports.objection.answeredAt': '회신 일시',
  'kasl.reports.objection.answeredBy': '회신한 관리자',
  'kasl.reports.objection.guide':
    '의견을 검토한 뒤 조치를 해제하거나 삭제하거나 임시조치 기간을 다시 정하려면 아래의 조치에서 회신과 함께 저장합니다. 지금 조치를 그대로 유지하려면 회신만 보냅니다.',
  'kasl.reports.objection.guide.removed':
    '이미 삭제한 글이라 복구할 수 없습니다. 의견을 검토한 결과를 게시자에게 회신해 주세요.',
  'kasl.reports.objection.answer.open': '조치를 유지하고 회신',
  'kasl.reports.objection.answer.title': '게시자의 의견에 회신',
  'kasl.reports.objection.answer.description':
    '지금 조치를 유지한다는 결과와 회신을 게시자에게 이메일로 보냅니다. 회신은 한 번만 할 수 있습니다.',
  'kasl.reports.objection.answer.description.removed':
    '삭제를 유지한다는 결과와 회신을 게시자에게 이메일로 보냅니다. 회신은 한 번만 할 수 있습니다.',
  'kasl.reports.objection.answer.field': '게시자에게 보낼 회신',
  'kasl.reports.objection.answer.help':
    '회신은 게시자에게 그대로 발송됩니다. 신고한 사람이 누구인지, 신고 내용을 적지 마세요.',
  'kasl.reports.objection.answer.required': '게시자에게 보낼 회신을 입력해 주세요.',
  'kasl.reports.objection.answer.submit': '회신 보내기',
  'kasl.reports.objection.answered': '게시자에게 회신을 보냈습니다.',
  'kasl.reports.objection.otherReport': '같은 글의 다른 신고에 연결된 의견입니다.',
  'kasl.reports.objection.otherReport.link': '신고 {id} 열기',
  'kasl.reports.objection.settings.title': '조치에 대한 게시자의 의견',
  'kasl.reports.objection.settings.body':
    '숨김 처리하거나 임시조치하거나 삭제한 글의 게시자에게 이메일로 알릴 때, 의견을 어디로 보내도록 안내할지 정합니다.',
  'kasl.reports.objection.settings.form.help':
    '게시자가 이메일의 링크나 사이트의 화면에서 의견을 제출하고, 관리자는 신고 상세에서 확인해 회신합니다. 의견은 조치 한 건에 한 번 받습니다.',
  'kasl.reports.objection.settings.contact.help':
    '게시자에게 사이트의 문의처를 안내합니다. 관리자가 문의를 직접 확인해 회신합니다.',
  'kasl.reports.objection.settings.noPage':
    '이 사이트에는 의견 제출 화면이 없어 선택할 수 없습니다. 사이트를 개발한 담당자에게 추가하도록 요청해 주세요.',
  'kasl.reports.objection.settings.days.help':
    '법은 의견을 받는 기간을 정하지 않았습니다. 이용자가 많은 큰 서비스에서는 게시자가 통지를 받은 날부터 6개월 이내에 이의신청을 할 수 있습니다. 신고 처리 기록의 보관 기간({months}개월)보다 길게 정할 수 없습니다. 최대 {max}일입니다. 정한 기간은 이용약관에도 적어 주세요.',
  'kasl.reports.objection.settings.days.basis.article': '제44조의12 ④',
  'kasl.reports.objection.settings.days.basis.summary':
    '대통령령으로 정하는 대규모 정보통신서비스 제공자가 정보의 삭제 등의 조치를 통지하면, 게시자 등은 통지를 받은 날부터 6개월 이내에 이의신청을 할 수 있습니다.',
  'kasl.reports.objection.settings.days.error': '1에서 {max} 사이의 날수를 입력해 주세요.',
  'kasl.reports.objection.settings.saved': '조치에 대한 게시자의 의견 설정을 저장했습니다({time}).',
  'kasl.reports.alertOnReceipt.settings.title': '자동으로 숨김 처리하지 않는 종류',
  'kasl.reports.alertOnReceipt.settings.body':
    '아래 종류는 불법촬영물 등 신고를 접수해도 자동으로 숨김 처리하지 않고 운영 담당자에게 이메일로 바로 알립니다. 처리할 때까지 한 시간마다 다시 알립니다. 불법촬영물 등은 인식하면 지체 없이 조치해야 합니다(전기통신사업법 제22조의5). 이 목록은 사이트를 만들 때 정한 것이라 여기에서 변경할 수 없습니다.',
  'kasl.reports.alertOnReceipt.settings.noRecipients':
    '운영 알림 이메일을 받는 사람이 없어, 지금은 아래 종류도 접수하는 즉시 숨김 처리합니다.',
  'kasl.reports.reporter.MEMBER': '회원',
  'kasl.reports.reporter.GUEST': '비회원',
  'kasl.reports.notFound.title': '신고를 찾을 수 없습니다',
  'kasl.reports.notFound.body': '주소가 잘못됐거나 없는 신고입니다.',
  'kasl.reports.detail.title': '신고 상세',
  'kasl.reports.detail.heading': '신고: {target}',
  'kasl.reports.detail.none': '입력하지 않음',
  'kasl.reports.section.report': '신고 내용',
  'kasl.reports.section.handled': '처리 기록',
  'kasl.reports.history.title': '처리 이력',
  'kasl.reports.history.summary': '처리한 순서대로 일시, 조치, 처리한 사람, 사유를 표시합니다.',
  'kasl.reports.history.action': '조치',
  'kasl.reports.history.automatic': '자동 처리',
  'kasl.reports.reporter.copyrightClaimant': '권리주장자(저작권 중단 요청)',
  'kasl.reports.reporter.electionCandidate': '후보자(선거 관련 삭제 요청)',
  'kasl.reports.handle.remove.title': '게시물 삭제',
  'kasl.reports.handle.remove.body':
    '신고된 게시물을 삭제합니다. 삭제한 게시물은 복구할 수 없습니다.',
  'kasl.reports.handledBy.unknown': '알 수 없음',
  'kasl.reports.legalRequest.body':
    '기관 요청(또는 저작권 게시중단 요청)으로 차단한 글의 기록입니다. 이 화면에서는 풀거나 삭제할 수 없고, 그 요청의 상세에서 철회·삭제 등을 기록해 처리합니다.',
  'kasl.reports.legalRequest.link': '기관 요청 {id}번 열기',
  'kasl.reports.blockedByOther.blocked':
    '같은 글을 다른 신고나 기관 요청도 차단하고 있습니다. 이 신고를 해제해도 글은 그 신고·요청이 풀릴 때까지 숨김 상태로 남습니다.',
  'kasl.reports.blockedByOther.restored':
    '이 신고는 해제했지만 다른 신고나 기관 요청이 같은 글을 아직 차단하고 있어 글은 숨김 처리되어 있습니다.',
  'kasl.reports.handle.closed': '처리가 끝난 신고입니다. 더 할 수 있는 조치가 없습니다.',
  'kasl.reports.handle.closedWhileEditing':
    '다른 관리자가 이 신고의 처리를 끝냈습니다. 아래는 작성하던 내용이며 저장할 수 없습니다. 필요한 내용을 복사한 뒤 위의 [최신 내용 다시 불러오기]를 눌러 주세요.',
  'kasl.reports.handle.open': '조치 입력',
  'kasl.reports.handle.title': '조치',
  'kasl.reports.handle.action': '조치 선택',
  'kasl.reports.handle.action.help':
    '이메일로 알리는 사람은 조치마다 다르며 각 조치의 설명에 기재되어 있습니다. 이메일 주소가 없는 사람에게는 알릴 수 없습니다. 모든 조치는 감사 로그에 남습니다.',
  'kasl.reports.handle.action.help.authorOnly':
    '신고한 사람이 연락처를 남기지 않아 신고한 사람에게는 이메일로 알릴 수 없습니다. 작성자에게 이메일로 알리는지는 조치마다 다르며 각 조치의 설명에 기재되어 있습니다. 이메일 주소가 없는 작성자에게는 알릴 수 없습니다. 모든 조치는 감사 로그에 남습니다.',
  'kasl.reports.handle.action.help.registered':
    '관리자가 직접 등록한 신고 기록이라 신고하거나 요청한 사람에게는 이메일을 보내지 않습니다. 작성자에게 이메일로 알리는지는 조치마다 다르며 각 조치의 설명에 기재되어 있습니다. 이메일 주소가 없는 작성자에게는 알릴 수 없습니다. 모든 조치는 감사 로그에 남습니다.',
  'kasl.reports.handle.action.more':
    '삭제를 선택하면 법적 보류가 걸려 있는 글도 바로 삭제합니다. 영장·법원 명령이나 법령상 보존 의무에 따른 보류는 등록할 때 그 글의 내용과 파일을 따로 보관해 두었으므로, 보관한 내용은 보류 화면에서 최고관리자가 볼 수 있습니다. 글을 숨기거나 삭제해도 이미 본 사람의 브라우저에는 이미지가 최대 1일, 이미 공유된 링크의 미리보기와 검색 결과에는 한동안 더 남을 수 있습니다. 급히 없애야 하면 카카오톡이나 검색엔진 등 그 서비스에 삭제를 요청해 주세요.',
  'kasl.reports.handle.action.required': '어떤 조치를 할지 선택해 주세요.',
  'kasl.reports.handle.days': '임시조치 기간',
  'kasl.reports.handle.days.help': '1일부터 {max}일까지 입력할 수 있습니다.',
  'kasl.reports.handle.days.help.more':
    '기간이 끝나도 자동으로 해제되지 않고, 삭제하거나 임시조치를 해제하라는 알림이 표시됩니다.',
  'kasl.reports.handle.days.invalid': '임시조치 기간은 1부터 {max}까지의 숫자로 입력해 주세요.',
  'kasl.reports.handle.note': '처리 사유',
  'kasl.reports.handle.note.help':
    '글을 보고 그렇게 판단한 이유를 입력합니다. 감사 로그와 신고 기록 다운로드 파일에 남습니다. 주민등록번호 등 신분증의 번호는 입력하지 않습니다. 예: 실명과 연락처를 동의 없이 등록한 글임을 확인함',
  'kasl.reports.handle.note.required': '처리 사유를 입력해 주세요.',
  'kasl.reports.handle.submit': '조치 저장',
  'kasl.reports.handle.done.TEMPORARY_BLOCK': '임시조치했습니다. 글이 숨김 처리되었습니다.',
  'kasl.reports.handle.done.BLOCK':
    '글을 숨김 처리했습니다. 확인한 뒤 글을 삭제할지 숨김 처리를 해제할지 정해 주세요.',
  'kasl.reports.handle.done.REMOVE': '게시물을 삭제했습니다.',
  'kasl.reports.handle.done.DISMISS': '조치하지 않는 것으로 처리했습니다.',
  'kasl.reports.handle.done.RESTORE': '해제했습니다. 글이 다시 표시됩니다.',
  'kasl.reports.handle.done.RESTORE.blockedByOther':
    '해제했습니다. 다른 신고나 기관 요청이 같은 글을 차단하고 있어 글은 계속 숨김 처리되어 있습니다.',
  'kasl.reports.handle.done.RESTORE.stillHidden':
    '해제했습니다. 이 글은 신고가 아닌 다른 사유로 숨김 처리되어 있어 다른 사람이 계속 볼 수 없습니다. 글을 관리하는 메뉴에서 글의 상태를 확인해 주세요.',
  'kasl.reports.handle.done.RESTORE.deleted':
    '해제했습니다. 삭제 요청된 글이라 다시 공개되지 않습니다.',
  'kasl.reports.action.TEMPORARY_BLOCK': '임시조치',
  'kasl.reports.action.TEMPORARY_BLOCK.help':
    '글을 숨김 처리합니다. 임시조치를 선택하면 글을 숨김 처리할 기간(일)을 아래에 입력합니다. 기간이 끝나도 글이 자동으로 다시 공개되지는 않습니다. 권리침해인지 판단하기 어렵거나 다툼이 예상될 때 사용합니다.',
  'kasl.reports.action.BLOCK': '판단할 때까지 숨김 처리',
  'kasl.reports.action.BLOCK.help':
    '바로 판단하기 어려우면 먼저 글을 숨김 처리해 두고, 확인한 뒤 삭제할지 다시 공개할지 정합니다.',
  'kasl.reports.action.REMOVE': '삭제',
  'kasl.reports.action.REMOVE.help': '글을 삭제합니다. 삭제한 글은 복구할 수 없습니다.',
  'kasl.reports.action.REMOVE.help.clear':
    '글을 삭제합니다. 삭제한 글은 복구할 수 없습니다. 불법이거나 다른 사람의 권리를 침해한 것이 명백할 때 사용합니다.',
  'kasl.reports.action.DISMISS': '조치하지 않음',
  'kasl.reports.action.DISMISS.help': '글을 그대로 둡니다.',
  'kasl.reports.action.RESTORE': '숨김 처리 해제',
  'kasl.reports.action.RESTORE.temporary': '임시조치 해제',
  'kasl.reports.action.RESTORE.help': '숨김 처리된 글을 다시 표시합니다.',
  // 조치의 설명 뒤에 붙는다: 그 조치를 누구에게 이메일로 알리는지. authorOnly는 신고한 사람의 연락처가 없는 신고다
  'kasl.reports.action.TEMPORARY_BLOCK.notice': '작성자와 신고한 사람에게 이메일로 알립니다.',
  'kasl.reports.action.TEMPORARY_BLOCK.notice.authorOnly': '작성자에게 이메일로 알립니다.',
  'kasl.reports.action.BLOCK.notice':
    '작성자에게는 글을 숨김 처리했다는 사실만 바로 이메일로 알리고, 사유와 신고가 있었다는 사실은 알리지 않습니다. 신고한 사람에게는 삭제하거나 다시 공개할 때 이메일로 알립니다.',
  'kasl.reports.action.BLOCK.notice.authorOnly':
    '작성자에게는 글을 숨김 처리했다는 사실만 바로 이메일로 알리고, 사유와 신고가 있었다는 사실은 알리지 않습니다.',
  'kasl.reports.action.REMOVE.notice': '작성자와 신고한 사람에게 이메일로 알립니다.',
  'kasl.reports.action.REMOVE.notice.authorOnly': '작성자에게 이메일로 알립니다.',
  'kasl.reports.action.DISMISS.notice':
    '신고한 사람에게만 이메일로 알리고, 작성자에게는 신고가 있었다는 사실을 알리지 않습니다.',
  'kasl.reports.action.DISMISS.notice.authorOnly':
    '작성자에게는 신고가 있었다는 사실을 알리지 않습니다.',
  'kasl.reports.action.RESTORE.notice':
    '신고한 사람에게 이메일로 알립니다. 작성자에게는 글을 숨김 처리했을 때 이메일로 알린 경우에만 다시 공개한 사실을 이메일로 알립니다.',
  'kasl.reports.action.RESTORE.notice.authorOnly':
    '작성자에게는 글을 숨김 처리했을 때 이메일로 알린 경우에만 다시 공개한 사실을 이메일로 알립니다.',
  'kasl.reports.action.REVIEW_REQUEST.notice':
    '신고한 사람에게 심의를 요청한 사실을 이메일로 알립니다. 작성자에게는 지금 새로 글을 숨김 처리하는 경우에만 글을 숨김 처리했다는 사실을 이메일로 알립니다.',
  'kasl.reports.action.REVIEW_REQUEST.notice.authorOnly':
    '작성자에게는 지금 새로 글을 숨김 처리하는 경우에만 글을 숨김 처리했다는 사실을 이메일로 알립니다.',
  'kasl.reports.action.REVIEW_RESULT.notice':
    '"해당"이면 글을 삭제한 사실을 작성자와 신고한 사람에게 이메일로 알립니다. 다른 결과는 작성자와 신고한 사람에게 이메일로 알리지 않습니다.',
  'kasl.reports.action.REVIEW_RESULT.notice.authorOnly':
    '"해당"이면 글을 삭제한 사실을 작성자에게 이메일로 알립니다. 다른 결과는 작성자에게 이메일로 알리지 않습니다.',
  'kasl.reports.reporter.AGENCY': '기관·단체',
  'kasl.reports.reporter.PERSONAL': '개인 요청(관리자 등록)',
  'kasl.reports.reporter.OPERATOR': '운영자 직접(신고·요청 없음)',
  'kasl.reports.action.REVIEW_REQUEST': '심의 요청함',
  'kasl.reports.action.REVIEW_REQUEST.help':
    '불법촬영물인지 판단하기 어려워 방송미디어통신심의위원회에 심의를 요청했습니다. 심의 중에는 숨김 처리를 유지합니다.',
  'kasl.reports.action.REVIEW_RESULT': '심의 결과 입력',
  'kasl.reports.action.REVIEW_RESULT.help':
    '위원회의 회신을 입력합니다. "해당"이면 글을 삭제합니다. 이때는 숨김 처리를 해제할 수 없습니다.',
  'kasl.reports.handle.done.REVIEW_REQUEST':
    '심의 요청을 기록했습니다. 결과가 올 때까지 숨김 처리를 유지합니다.',
  'kasl.reports.handle.done.REVIEW_RESULT': '심의 결과를 기록했습니다.',
  'kasl.reports.handle.done.REVIEW_RESULT.APPLICABLE':
    '"해당" 통보를 기록하고 게시물을 삭제했습니다.',
  'kasl.reports.handle.done.REVIEW_RESULT.NOT_APPLICABLE':
    '"비해당" 통보를 기록했습니다. 숨김 처리는 그대로이니 숨김 처리를 해제할지 글을 삭제할지 정해 주세요.',
  'kasl.reports.handle.done.REVIEW_RESULT.NOT_REVIEWED':
    '심의하지 않는다는 통보와 사유를 기록했습니다. 숨김 처리는 그대로이니 숨김 처리를 해제할지 글을 삭제할지 정해 주세요.',
  'kasl.reports.handle.illegalBasis':
    '불법촬영물등은 신고를 받으면 바로 삭제하거나 접속을 차단해야 합니다. 판단이 어려우면 숨김 처리를 유지한 채 심의를 요청합니다.',
  'kasl.reports.handle.illegalBasis.noReview':
    '글을 직접 확인해 불법촬영물등이면 바로 삭제합니다. 숨김 처리된 글은 삭제하거나 다시 공개하기로 정할 때까지 계속 숨김 상태로 둡니다.',
  'kasl.reports.handle.illegalBasis.basis.article': '제22조의5 ①',
  'kasl.reports.handle.illegalBasis.basis.summary':
    '조치의무사업자는 불법촬영물등이 유통되는 사정을 신고·삭제요청 등으로 알게 되면 지체 없이 삭제·접속차단 등 유통방지에 필요한 조치를 해야 합니다.',
  'kasl.reports.investigator.legend': '수사기관 신고 기록',
  'kasl.reports.investigator.help':
    '이 사이트의 운영 주체는 직무상 알게 된 아동·청소년대상 성범죄를 수사기관에 신고해야 하는 기관·시설·단체입니다. 아동·청소년성착취물은 삭제와 별도로 수사기관(112 등)에 신고해야 합니다. 신고한 날과 기관을 입력해야 삭제할 수 있습니다.',
  'kasl.reports.investigator.help.basis.article': '제34조 ②',
  'kasl.reports.investigator.help.basis.summary':
    '유치원·학교·의료기관·아동복지시설 등 법이 정한 기관·시설·단체의 장과 종사자는 직무상 아동·청소년대상 성범죄의 발생 사실을 알게 되면 즉시 수사기관에 신고해야 합니다.',
  'kasl.reports.investigator.help.more':
    '입력한 신고 기록은 신고 처리 기록과 감사 로그에 남습니다.',
  'kasl.reports.investigator.date': '수사기관에 신고한 날',
  'kasl.reports.investigator.date.required':
    '수사기관에 신고한 날을 오늘이거나 그 전의 날로 입력해 주세요.',
  'kasl.reports.investigator.agency': '신고한 수사기관',
  'kasl.reports.investigator.agency.help':
    '예: 가상경찰서 여성청소년과. 담당자 이름은 입력하지 않아도 됩니다.',
  'kasl.reports.investigator.agency.required': '신고한 수사기관을 입력해 주세요.',
  'kasl.reports.investigator.receipt': '접수번호',
  'kasl.reports.investigator.receipt.help': '받았으면 입력합니다. 받지 않았으면 비워 둡니다.',
  'kasl.reports.investigator.recorded': '{on}에 {agency}에 신고함',
  'kasl.reports.investigator.recorded.receipt': '{on}에 {agency}에 신고함(접수번호 {receipt})',
  'kasl.reports.handle.illegalGuide':
    '신고인 정보가 없다는 것은 해제 사유가 아닙니다. 판단이 어려우면 방송미디어통신심의위원회에 심의를 요청하고 그동안 숨김 처리를 유지해 주세요.',
  'kasl.reports.handle.illegalGuide.noReview':
    '신고인 정보가 없다는 것은 해제 사유가 아닙니다. 판단이 어려우면 서둘러 해제하지 말고 계속 숨김 상태로 둔 채 더 확인해 주세요.',
  'kasl.reports.handle.illegalGuide.pendingNoReview':
    '이 사이트는 이제 심의를 요청하지 않지만, 이미 요청한 심의의 결과는 받는 대로 입력해 처리를 마칠 수 있습니다. 그동안 글은 계속 숨김 상태로 둡니다.',
  'kasl.reports.handle.reviewPrepare':
    '방송미디어통신심의위원회에 심의를 요청할 때는 글의 주소와 글 화면을 캡처한 파일을 준비해 주세요. 캡처에 이 글과 관계없는 사람의 이름, 사진, 연락처 등이 표시되면 삭제하고 보내 주세요. 요청은 아래 위원회의 화면에서 하고, 요청하는 사람의 본인인증(휴대전화나 아이핀)이 필요합니다. 여기에는 요청한 사실을 기록합니다.',
  'kasl.reports.handle.reviewPrepare.withoutReporter':
    '이 신고의 신고인에게는 신고서의 정보를 위원회에 보내지 않는다고 안내했습니다. 심의를 요청할 때 신고서에 기재된 신고인의 이름, 연락처, 생년월일을 위원회에 보내지 마세요.',
  'kasl.reports.handle.reviewPrepare.basis.article': '제30조의5 ③',
  'kasl.reports.handle.reviewPrepare.basis.summary':
    '조치의무사업자는 신고받은 정보가 불법촬영물등인지 판단하기 어려우면 방송미디어통신심의위원회에 심의를 요청할 수 있습니다.',
  'kasl.reports.handle.reviewPrepare.link': '디지털성범죄정보 심의요청(조치의무사업자 전용)',
  'kasl.reports.handle.confirm': '글을 직접 확인했고 불법촬영물이 아니라고 판단했습니다',
  'kasl.reports.handle.confirm.notice':
    '불법촬영물 사유로 신고된 글입니다. 직접 확인하고 판단한 근거를 처리 사유에 입력해 주세요. 이 판단은 감사 로그에 남습니다.',
  'kasl.reports.handle.confirm.required':
    '글을 직접 확인했고 불법촬영물이 아니라고 판단했는지 체크해 주세요.',
  'kasl.reports.handle.reviewResult.required': '심의 결과를 선택해 주세요.',
  'kasl.reports.handle.reviewReason.help':
    '위원회가 알려 온 사유를 입력합니다. 신고인·게시자의 이름이나 연락처는 입력하지 마세요.',
  'kasl.reports.handle.reviewReason.basis.article': '제11조 ⑤',
  'kasl.reports.handle.reviewReason.basis.summary':
    '위원회는 심의 요건에 누락된 것이 있어 보완을 요청했는데도 보완하지 않으면 그 이유를 알리고 심의하지 않을 수 있습니다.',
  'kasl.reports.handle.reviewReason.required': '위원회가 알려 온 사유를 입력해 주세요.',
  'kasl.reports.action.REVIEW_REQUEST.mark': '불법촬영물등으로 의심되어 심의 요청함',
  'kasl.reports.action.REVIEW_REQUEST.mark.help':
    '글이 불법촬영물등인지 판단하기 어려워 방송미디어통신심의위원회에 심의를 요청했습니다. 이 신고를 불법촬영물등 신고로 표시하고, 심의 중에는 글을 숨김 처리해 둡니다.',
  'kasl.reports.mark.check': '이 글은 불법촬영물등입니다',
  'kasl.reports.mark.check.help':
    '신고인이 선택한 사유와 관계없이, 글을 직접 보고 불법촬영물등이라고 판단했으면 체크합니다.',
  'kasl.reports.mark.legend': '불법촬영물등으로 표시',
  'kasl.reports.mark.meaning':
    '불법촬영물등은 아래 다섯 가지입니다. 욕설·명예훼손 같은 그 밖의 불법 정보는 여기에 포함되지 않습니다.',
  'kasl.reports.mark.changes':
    '표시하면 이 신고는 불법촬영물등 신고로 처리됩니다. 신고기록목록에 들어가고, 신고 목록에서 글 제목을 숨기며, 같은 글에 들어오는 불법촬영물등 신고와 같은 절차를 따릅니다. 신고인이 선택한 접수 사유는 그대로 남습니다.',
  'kasl.reports.mark.retention':
    '이 사이트는 사전조치의무사업자라 이 신고의 기록을 처리 완료일부터 적어도 3년 동안 보관합니다.',
  'kasl.reports.mark.irreversible': '표시는 되돌릴 수 없습니다. 제출하기 전에 다시 확인해 주세요.',
  'kasl.reports.mark.kinds': '불법촬영물등의 종류',
  'kasl.reports.mark.kinds.required': '불법촬영물등의 종류를 하나 이상 선택해 주세요.',
  'kasl.reports.field.receivedReason': '접수 사유',
  'kasl.reports.field.illegalMark': '불법촬영물등 확인',
  'kasl.reports.mark.marked': '처리 중 불법촬영물등으로 확인',
  'kasl.reports.mark.markedAt': '처리 중 불법촬영물등으로 확인함({at})',
  'kasl.reports.handle.reviewDate.help':
    '오늘 날짜가 입력되어 있습니다. 다른 날이면 수정합니다. 오늘보다 늦은 날은 선택할 수 없습니다.',
  'kasl.reports.handle.reviewDate.required': '날짜를 오늘이나 그 전의 날로 입력해 주세요.',
  'kasl.reports.handle.days.limit':
    '임시조치는 처음 설정한 때부터 {max}일을 넘길 수 없습니다. {limit}까지만 늘릴 수 있습니다.',
  'kasl.reports.measure.noExtension':
    '임시조치 기간이 끝났습니다. 임시조치는 30일을 넘겨 늘릴 수 없으니 삭제하거나 임시조치를 해제하고, 판단한 근거를 처리 사유에 입력해 주세요.',
  'kasl.reports.review.pending': '심의 중',
  'kasl.reports.review.waiting': '회신 기다림',
  'kasl.reports.review.requestedOn': '심의 요청일',
  'kasl.reports.review.repliedOn': '회신일',
  'kasl.reports.review.result': '심의 결과',
  'kasl.reports.review.result.APPLICABLE': '해당',
  'kasl.reports.review.result.APPLICABLE.help':
    '불법촬영물 등에 해당한다는 통보입니다. 글을 바로 삭제합니다.',
  'kasl.reports.review.result.NOT_APPLICABLE': '비해당',
  'kasl.reports.review.result.NOT_APPLICABLE.help':
    '해당하지 않는다는 통보입니다. 숨김 처리는 그대로이고, 숨김 처리를 해제할지 글을 삭제할지 따로 정합니다.',
  'kasl.reports.review.result.NOT_REVIEWED': '심의하지 않음',
  'kasl.reports.review.result.NOT_REVIEWED.help':
    '위원회가 심의하지 않고 그 이유를 알려 온 경우입니다. 숨김 처리는 그대로이고, 숨김 처리를 해제할지 글을 삭제할지 따로 정합니다.',
  'kasl.reports.review.reason': '심의하지 않은 사유',
  'kasl.reports.section.review': '심의',
  'kasl.reports.section.sameImages': '같은 이미지를 사용하는 다른 글',
  'kasl.reports.sameImages.count':
    '신고된 글의 이미지와 같은 이미지가 다른 글 {count}곳에 있습니다.',
  'kasl.reports.sameImages.separateCopies':
    '다른 글에서 복사해 추가한 이미지는 원본과 따로인 사본이라, 이 신고를 삭제로 처리해도 위 글의 이미지는 그대로 남습니다. 같은 문제가 있으면 각 글을 열어 따로 처리해 주세요.',
  'kasl.reports.sameImages.quarantinedTogether':
    '불법촬영물등 신고이므로, 삭제로 처리하면 위 글의 같은 이미지도 함께 격리되어 더는 표시되지 않습니다. 격리한 기록은 감사 로그에 남습니다.',
  'kasl.reports.sameImages.loadFailed': '같은 이미지를 사용하는 글을 불러오지 못했습니다.',
  'kasl.reports.field.authorNotice': '작성자에게 알림',
  'kasl.reports.authorNotice.hide.SENT': '글을 숨김 처리한 사실을 작성자에게 이메일로 알렸습니다.',
  'kasl.reports.authorNotice.hide.NO_ADDRESS':
    '작성자의 이메일 주소가 없어 글을 숨김 처리한 사실을 알리지 못했습니다.',
  'kasl.reports.authorNotice.hide.NOT_SENT':
    '글을 숨김 처리한 사실을 작성자에게 알리지 않았습니다. 이미 숨김 처리되어 있던 글이거나, 기관 요청을 등록할 때 게시자에게 알리지 않기로 선택한 글입니다.',
  'kasl.reports.authorNotice.release.SENT': '해제한 사실을 작성자에게 이메일로 알렸습니다.',
  'kasl.reports.authorNotice.release.NO_ADDRESS':
    '작성자의 이메일 주소가 없어 해제한 사실을 알리지 못했습니다.',
  'kasl.reports.authorNotice.release.NOT_SENT':
    '해제한 사실을 작성자에게 알리지 않았습니다. 글을 숨김 처리한 사실을 알린 적이 없거나, 게시자에게 알리지 않기로 선택했거나, 글이 다시 공개되지 않은 경우입니다.',
  'kasl.reports.section.formal': '정식 신고·삭제요청서',
  'kasl.reports.section.notice': '처리 결과 통지',
  'kasl.reports.section.deletion': '삭제 요청',
  'kasl.reports.deletion.notice.AUTHOR':
    '작성자가 이 글의 삭제를 요청했습니다. 공개 화면과 작성자에게는 이미 삭제한 글로 표시되고, 내용은 판단에 사용할 수 있게 이 화면에만 남겨 뒀습니다. 신고 처리를 끝내면(삭제·해제·조치하지 않음 모두) 내용이 삭제되고 복구할 수 없습니다. 임시조치나 숨김 처리를 해제해도 글이 다시 공개되지 않고, 작성자에게 알리지도 않습니다.',
  'kasl.reports.deletion.notice.OWNER_PURGED':
    '이 댓글이 달린 글이 영구 삭제되었습니다. 댓글은 공개 화면에서 사라졌고, 내용은 판단에 사용할 수 있게 이 화면에만 남겨 뒀습니다. 신고 처리를 끝내면(삭제·해제·조치하지 않음 모두) 내용이 삭제되고 복구할 수 없습니다. 임시조치나 숨김 처리를 해제해도 글이 다시 공개되지 않고, 작성자에게 알리지도 않습니다.',
  'kasl.reports.deletion.notice.CONTENT_PURGE':
    '이 글을 휴지통에서 영구 삭제하려 했습니다. 공개 화면에서는 이미 삭제한 글이고, 내용은 판단에 사용할 수 있게 이 화면에만 남겨 뒀습니다. 신고 처리를 끝내면(삭제·해제·조치하지 않음 모두) 내용이 삭제되고 복구할 수 없습니다. 임시조치나 숨김 처리를 해제해도 글이 다시 공개되지 않고, 작성자에게 알리지도 않습니다.',
  'kasl.reports.deletion.finished': '신고 처리가 끝나 잠가 둔 내용을 삭제했습니다.',
  'kasl.reports.deletion.requestedAt': '삭제 요청 시각',
  'kasl.reports.deletion.author': '작성자',
  'kasl.reports.deletion.author.none': '(이름 없음: 탈퇴한 회원 등)',
  'kasl.reports.deletion.title': '제목',
  'kasl.reports.deletion.body': '내용',
  'kasl.reports.deletion.files': '첨부',
  'kasl.reports.deletion.file': '첨부 {number}',
  'kasl.reports.deletion.context.title': '원본 글의 제목',
  'kasl.reports.deletion.context.body': '원본 글의 내용',
  'kasl.reports.deletion.unavailable': '내용을 불러오지 못했습니다. 이미 삭제되었을 수 있습니다.',
  'kasl.reports.field.location': '글 주소(유통 위치)',
  'kasl.reports.location.hidden': '삭제했거나 숨김 처리된 글이라 공개 화면에서는 볼 수 없습니다.',
  'kasl.reports.location.open': '공개 화면에서 보기',
  'kasl.reports.location.openOther': '공개 화면에서 보기({host})',
  'kasl.reports.section.preview': '신고된 글의 내용',
  'kasl.reports.preview.about':
    '판단에 사용하도록 본문을 글자로만 표시합니다. 이미지와 첨부는 열지 않고 이름만 표시되며, 누르면 새 창에서 열립니다.',
  'kasl.reports.preview.folded.ILLEGAL_FILMING':
    '불법촬영물 등 신고라 내용을 접어 두었습니다. 내용 자체가 피해일 수 있으니 판단에 필요할 때만 열어 주세요. 열면 연 사람과 시각이 기록에 남습니다.',
  'kasl.reports.preview.folded.BLOCKED':
    '임시조치되거나 숨김 처리된 글이라 내용을 접어 두었습니다(사이트 설정에서 이런 글의 제목을 숨기고 있습니다). 열면 연 사람과 시각이 기록에 남습니다.',
  'kasl.reports.preview.open': '내용 보기',
  'kasl.reports.preview.body': '본문',
  'kasl.reports.preview.body.empty': '(본문 없음)',
  'kasl.reports.preview.links': '이미지와 첨부',
  'kasl.reports.preview.link.IMAGE': '이미지: {name}',
  'kasl.reports.preview.link.ATTACHMENT': '첨부: {name}',
  'kasl.reports.preview.link.unnamed': '이름 없음',
  'kasl.reports.preview.unavailable':
    '내용을 불러오지 못했습니다. 글이 삭제되었거나 숨김 처리되었을 수 있습니다.',
  'kasl.reports.field.illegalKinds': '신고·삭제 요청 사유',
  'kasl.reports.field.contact': '신고인 연락처',
  'kasl.reports.contact.formal': '정식 신고서 있음(아래에서 볼 수 있습니다)',
  'kasl.reports.contact.email': '처리 결과를 받을 이메일 있음(결과를 자동으로 보냅니다)',
  'kasl.reports.contact.none': '없음',
  'kasl.reports.formal.badge': '정식 신고',
  'kasl.reports.formal.description':
    '신고인이 남긴 성명·연락처입니다. 볼 때 다시 인증하고, 열람한 사실이 감사 로그에 남습니다. 처리가 끝나고 3년이 지나면 파기됩니다.',
  'kasl.reports.formal.show': '정식 신고서 보기',
  'kasl.reports.formal.purged': '보유 기간이 지나 신고인 정보를 파기했습니다.',
  'kasl.reports.formal.name': '성명(기관·단체명)',
  'kasl.reports.formal.birthDate': '생년월일',
  'kasl.reports.formal.phone': '휴대폰 번호',
  'kasl.reports.formal.email': '이메일',
  'kasl.reports.formal.consent': '개인정보 수집·이용 동의',
  'kasl.reports.formal.consent.value': '{at}에 동의함 (문구 버전 {version})',
  'kasl.reports.notice.dueOn': '결과 통지 기한',
  'kasl.reports.notice.extendedUntil': '연장한 처리 완료 예정일',
  'kasl.reports.notice.notifiedAt': '결과 통지 일시',
  'kasl.reports.notice.notYet': '아직 알리지 않음',
  'kasl.reports.notice.overdue.legal': '법정 기한을 넘김: {count}일 지남(결과 통지 기한 {due})',
  'kasl.reports.notice.overdue': '기한을 넘김: {count}일 지남(결과 통지 기한 {due})',
  'kasl.reports.notice.extend.title': '처리 결과 통지 기한 연장',
  'kasl.reports.notice.extend.help':
    '처리를 마치면 결과가 신고인에게 자동으로 전송됩니다. 기한 안에 마치기 어려우면 기한을 연장합니다. 연장하면 사유와 예정일이 신고인에게 이메일로 전송됩니다.',
  'kasl.reports.notice.extend.repeated':
    '이미 한 번 연장했습니다. 고시가 허용하는 연장은 한 차례이고 사전조치의무사업자는 다시 연장할 수 없습니다. 이 사이트는 운영 주체의 법적 성격에서 사전조치의무사업자라고 답하지 않아 다시 연장할 수 있지만, 다시 연장하면 감사 로그에 남습니다.',
  'kasl.reports.notice.extend.limited':
    '이미 한 번 연장해 더 연장할 수 없습니다. 처리를 마치면 결과가 신고인에게 자동으로 전송됩니다. 연장한 예정일이 다가오거나 지나면 점검 알림과 운영 알림 이메일로 알립니다.',
  'kasl.reports.notice.extend.limited.basis.article': '제5조 ③',
  'kasl.reports.notice.extend.limited.basis.summary':
    '사전조치의무사업자는 신고된 게시물의 처리 결과를 신고일부터 14일 안에 신고인에게 알려야 합니다. 기간 안에 처리하기 어려우면 처리 기간을 한 차례 연장할 수 있고, 이때 연장 사유와 처리 완료 예정일을 지체 없이 알려야 합니다.',
  'kasl.reports.notice.until': '새 처리 완료 예정일',
  'kasl.reports.notice.until.invalid': '현재 기한보다 늦은 날을 선택해 주세요.',
  'kasl.reports.notice.reason': '연장 사유',
  'kasl.reports.notice.reason.help':
    '처리가 늦어지는 이유를 신고인이 알 수 있게 입력합니다. 입력한 사유는 신고인에게 그대로 이메일로 전송되므로 신고인·게시자의 개인정보는 입력하지 마세요. 예: 신고하신 글을 확인하는 데 시간이 더 필요합니다',
  'kasl.reports.notice.reason.required': '연장 사유를 입력해 주세요.',
  'kasl.reports.notice.extend': '기한 연장하고 알리기',
  'kasl.reports.notice.extended': '기한을 연장하고 신고인에게 알렸습니다.',
  'kasl.reports.export.description':
    '불법촬영물 등 신고의 신고서와 처리 결과를 CSV 파일(엑셀로 열 수 있는 표 파일)로 받습니다. 정식 신고와 간편 신고, 기관 요청, 개인 요청, 다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 확인한 신고를 구분하고, 정식 신고는 신고인 정보가 담깁니다.',
  'kasl.reports.export.period.help':
    '접수한 날로 선택합니다. 처음에는 이번 달 1일부터 오늘까지의 기간이 입력되어 있습니다. 한 번에 1년까지 다운로드할 수 있고, 더 긴 기간은 나눠 받습니다.',
  'kasl.reports.export.download': '신고 기록 다운로드',
  'kasl.reports.export.reason':
    '신고인의 개인정보가 담길 수 있는 파일입니다. 다운로드 사유를 입력해 주세요. 사유와 담긴 신고가 감사 로그에 남습니다.',
  'kasl.reports.agency.title': '요청 등록·직접 조치',
  'kasl.reports.agency.wholeType.title': '전체 숨김 처리 확인',
  'kasl.reports.agency.wholeType.body':
    '이 종류는 숨김 처리하면 선택한 {type} 전체가 방문자에게 표시되지 않습니다. 계속하시겠습니까?',
  'kasl.reports.agency.description':
    '기관·단체나 개인이 문의·이메일·전화로 보낸 삭제 요청을 신고로 등록하거나, 신고나 요청이 없어도 운영자가 판단해 게시물을 조치합니다. 행정기관이 법에 근거해 보낸 요청과 저작권 게시중단은 [기관 요청] 메뉴에서 등록합니다.',
  'kasl.reports.agency.kind': '구분',
  'kasl.reports.agency.kind.AGENCY': '기관·단체 요청',
  'kasl.reports.agency.kind.PERSONAL': '개인 요청(피해자 등)',
  'kasl.reports.agency.kind.OPERATOR': '직접 조치(신고·요청 없이)',
  'kasl.reports.agency.personalNotice':
    '회원만 보는 글이나 그 댓글처럼 요청한 사람이 직접 신고할 수 없는 글에 사용합니다. 이 화면에는 본인의 동의를 받은 기록이 없으므로 요청한 사람의 이름·연락처는 입력하지 마세요. 회신에 필요한 연락처는 요청이 온 곳(1:1 문의, 이메일 등)에 그대로 두고 그곳에서 답합니다.',
  'kasl.reports.agency.targetType': '글 종류',
  'kasl.reports.agency.targetType.choose': '선택',
  'kasl.reports.agency.targetType.required': '글 종류를 선택해 주세요.',
  'kasl.reports.agency.targetId': '게시물',
  'kasl.reports.agency.targetId.help':
    '선택한 종류의 게시물을 찾아 선택합니다. 글은 제목이나 작성자 이름으로, 댓글은 댓글 내용이나 작성자 닉네임으로 찾습니다.',
  'kasl.reports.agency.targetId.help.more':
    '회원만 보는 글과 그 댓글도 찾아 등록할 수 있습니다. 숫자만 입력하면 게시물 번호로도 찾습니다.',
  'kasl.reports.agency.targetId.required': '게시물을 찾아 선택해 주세요.',
  'kasl.reports.agency.name': '요청한 기관·단체',
  'kasl.reports.agency.name.help':
    '기관·단체의 이름만 입력합니다. 이 기록은 신고 기록 다운로드 파일에도 담기므로 담당자 개인의 정보는 입력하지 마세요.',
  'kasl.reports.agency.name.required': '요청한 기관·단체의 이름을 입력해 주세요.',
  'kasl.reports.agency.channel': '요청이 온 경로',
  'kasl.reports.agency.channel.required': '요청이 온 경로를 선택해 주세요.',
  'kasl.reports.agency.channel.EMAIL': '이메일',
  'kasl.reports.agency.channel.DOCUMENT': '공문(우편·팩스 포함)',
  'kasl.reports.agency.channel.PHONE': '전화',
  'kasl.reports.agency.channel.OTHER': '그 밖의 경로',
  'kasl.reports.agency.channel.INQUIRY': '1:1 문의',
  'kasl.reports.agency.channel.POST': '우편',
  'kasl.reports.agency.kinds.required': '요청 사유를 하나 이상 선택해 주세요.',
  'kasl.reports.agency.reason': '사유',
  'kasl.reports.agency.reason.required': '사유를 선택해 주세요.',
  'kasl.reports.agency.detail': '요청 내용',
  'kasl.reports.agency.detail.help':
    '무엇을 해 달라는 요청인지와 문서 번호를 입력합니다. 신고 기록 다운로드 파일에도 담기므로 담당자의 이름·연락처와 주민등록번호 등 신분증의 번호는 입력하지 마세요. 예: 게시물 삭제 요청, 공문 제○○호',
  'kasl.reports.agency.detail.help.PERSONAL':
    '무엇을 해 달라는 요청인지와 문의 접수 번호를 입력합니다. 이 기록은 신고 기록 다운로드 파일에도 담기므로 요청한 사람의 이름·연락처와 주민등록번호 등 신분증의 번호는 입력하지 마세요. 예: 게시물 삭제 요청, 1:1 문의 ○○번',
  'kasl.reports.agency.blockNotice': '등록하면 해당 글이 바로 가려지고 감사 로그에 남습니다.',
  'kasl.reports.agency.openNotice':
    '등록해도 글은 숨김 처리되지 않습니다. 등록한 뒤 신고 상세에서 글을 확인하고 임시조치나 삭제 등으로 처리해 주세요.',
  'kasl.reports.agency.openNotice.RIGHTS_INFRINGEMENT':
    '권리침해 삭제 요청은 지체 없이 조치하고, 처리 결과를 요청받은 경로로 요청한 사람에게 직접 알려 주세요. 처리할 때 알린 날과 경로를 기록합니다.',
  'kasl.reports.agency.submit': '등록하고 숨김 처리하기',
  'kasl.reports.agency.submit.OPEN': '등록하기',
  'kasl.reports.agency.submit.OPERATOR': '조치하기',
  'kasl.reports.agency.done': '기관 요청을 등록하고 글을 숨김 처리했습니다.',
  'kasl.reports.agency.done.PERSONAL': '개인 요청을 등록하고 글을 숨김 처리했습니다.',
  'kasl.reports.agency.done.OPEN': '개인 요청을 등록했습니다. 글을 확인하고 처리해 주세요.',
  'kasl.reports.agency.done.OPERATOR': '운영자의 직접 조치를 적용했습니다.',
  'kasl.reports.operator.terms':
    '시행 중인 이용약관이 없습니다. 임시조치의 내용과 절차는 이용약관에 미리 밝혀야 합니다. 이용약관을 먼저 시행해 주세요. 급하면 조치를 먼저 할 수 있습니다.',
  'kasl.reports.operator.terms.basis.article': '제44조의2 ⑤, 제44조의3 ②',
  'kasl.reports.operator.terms.basis.summary':
    '정보통신서비스 제공자는 필요한 조치의 내용과 절차 등을 미리 약관에 구체적으로 밝혀야 하고, 스스로 하는 임시조치에도 이 규정을 준용합니다.',
  'kasl.reports.operator.rights':
    '신고나 요청이 없어도 게시물이 다른 사람의 권리를 침해한다고 판단하면 {max}일 안에서 임시조치할 수 있습니다.',
  'kasl.reports.operator.rights.basis.article': '제44조의3',
  'kasl.reports.operator.rights.basis.summary':
    '정보통신서비스 제공자는 자신이 운영·관리하는 정보통신망에 사생활 침해나 명예훼손 등 타인의 권리를 침해하는 정보가 유통된다고 인정하면 임의로 임시조치를 할 수 있습니다.',
  'kasl.reports.operator.other':
    '이 사유의 조치는 이용약관에 따른 것입니다. 이용약관에 게시물을 제한하는 조항이 있는지 확인해 주세요.',
  'kasl.reports.operator.action.TEMPORARY_BLOCK.help':
    '정한 기간 동안 다른 사람이 볼 수 없게 합니다. 작성자에게 조치한 사실과 사유의 종류, 기한을 이메일로 알립니다. 기한이 지나도 자동으로 해제되지 않으므로 삭제하거나 해제해야 합니다.',
  'kasl.reports.operator.action.REMOVE.help':
    '삭제한 게시물은 복구할 수 없습니다. 작성자에게 삭제한 사실과 사유의 종류를 이메일로 알립니다.',
  'kasl.reports.operator.action.BLOCK.help':
    '판단할 때까지 다른 사람이 볼 수 없게 합니다. 작성자에게는 숨김 처리한 사실만 이메일로 알리고 사유는 알리지 않습니다.',
  'kasl.reports.operator.action.REMOVE.illegal.help':
    '삭제한 게시물은 복구할 수 없습니다. 같은 이미지를 사용하는 다른 게시물의 이미지도 함께 격리합니다. 작성자에게는 삭제한 사실만 이메일로 알리고 사유는 알리지 않습니다.',
  'kasl.reports.operator.days.legal':
    '1일부터 {max}일까지 입력합니다. {max}일은 권리침해 임시조치의 법정 상한입니다.',
  'kasl.reports.operator.days.policy':
    '1일부터 {max}일까지 입력합니다. 이 사유의 {max}일은 법정 기한이 아니라 신고 처리와 같은 운영 기준입니다.',
  'kasl.reports.operator.note': '판단한 이유',
  'kasl.reports.operator.note.help':
    '신고 처리 기록과 감사 로그에만 남고 작성자에게 보내지 않습니다. 다른 사람의 개인정보는 입력하지 마세요.',
  'kasl.reports.operator.remove.body':
    '선택한 게시물을 삭제합니다. 삭제한 게시물은 복구할 수 없습니다.',
  'kasl.reports.applicant.legend': '요청한 사람에게 결과 알림',
  'kasl.reports.applicant.help':
    '요청한 사람의 연락처를 저장하지 않아 이메일이 자동으로 발송되지 않습니다. 요청받은 경로로 요청한 사람에게 처리 결과를 직접 알리고 기록해 주세요.',
  'kasl.reports.applicant.basis.article': '제44조의2 ②',
  'kasl.reports.applicant.basis.summary':
    '정보통신서비스 제공자는 권리침해 정보의 삭제 등을 요청받으면 지체 없이 삭제·임시조치 등 필요한 조치를 하고 즉시 신청인과 정보게재자에게 알려야 합니다.',
  'kasl.reports.applicant.told': '요청한 사람에게 결과를 알렸습니까?',
  'kasl.reports.applicant.told.required': '요청한 사람에게 결과를 알렸는지 선택해 주세요.',
  'kasl.reports.applicant.told.YES': '알렸습니다',
  'kasl.reports.applicant.told.NO': '알릴 방법이 없습니다',
  'kasl.reports.applicant.date': '알린 날',
  'kasl.reports.applicant.date.required': '요청을 등록한 날부터 오늘까지의 날짜를 입력해 주세요.',
  'kasl.reports.applicant.channel': '알린 경로',
  'kasl.reports.applicant.channel.required': '결과를 알린 경로를 선택해 주세요.',
  'kasl.reports.applicant.reason': '알리지 못한 이유',
  'kasl.reports.applicant.reason.help':
    '요청한 사람의 이름과 연락처는 입력하지 마세요. 예: 발신 번호 표시 제한으로 온 전화라 연락할 수 없음',
  'kasl.reports.applicant.reason.required': '알리지 못한 이유를 입력해 주세요.',
  'kasl.reports.applicant.notified': '{on}에 알림({channel})',
  'kasl.reports.applicant.skipped': '알리지 못함: {reason}',
  'kasl.reports.legal.childProtection':
    '이 사이트의 운영 주체는 직무상 알게 된 아동·청소년대상 성범죄를 수사기관에 신고해야 하는 기관·시설·단체입니다. 삭제와 별도로 수사기관(112 등)에 신고해야 합니다.',
  'kasl.reports.legal.childProtection.subject': '수사기관 신고 의무',
  'kasl.reports.legal.childProtection.basis.article': '제34조 ②',
  'kasl.reports.legal.childProtection.basis.summary':
    '유치원·학교·의료기관·아동복지시설 등 법이 정한 기관·시설·단체의 장과 종사자는 직무상 아동·청소년대상 성범죄의 발생 사실을 알게 되면 즉시 수사기관에 신고해야 합니다.',
  'kasl.reports.legal.temporaryMeasure.duty': '임시조치는 이 사이트 운영 주체의 법적 의무입니다.',
  'kasl.reports.legal.temporaryMeasure': '임시조치',
  'kasl.reports.legal.temporaryMeasure.duty.basis.article': '제44조의2 ②',
  'kasl.reports.legal.temporaryMeasure.duty.basis.summary':
    '정보통신서비스 제공자는 사생활 침해나 명예훼손 등 권리를 침해받은 사람의 삭제 요청을 받으면 지체 없이 삭제·임시조치 등 필요한 조치를 하고 신청인과 게시자에게 알려야 합니다.',
  'kasl.reports.legal.temporaryMeasure.voluntary':
    '임시조치는 이 사이트 운영 주체의 법적 의무가 아닐 수 있지만, 피해를 방지하기 위해 같은 절차를 따릅니다.',
  'kasl.reports.legal.temporaryMeasure.voluntary.basis.article': '제44조의2 ②',
  'kasl.reports.legal.temporaryMeasure.voluntary.basis.summary':
    '정보통신서비스 제공자는 사생활 침해나 명예훼손 등 권리를 침해받은 사람의 삭제 요청을 받으면 지체 없이 삭제·임시조치 등 필요한 조치를 하고 신청인과 게시자에게 알려야 합니다.',
  'kasl.reports.menuHint':
    '회원이 작성한 글·댓글에 들어온 신고(권리침해 삭제 요청 등)를 처리합니다.',
} as const;
