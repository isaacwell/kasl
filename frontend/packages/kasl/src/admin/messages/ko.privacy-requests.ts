/** 정보주체 요구 기록 화면의 문구 */
export const koPrivacyRequests = {
  'kasl.privacyRequests.return.body':
    '정보주체 요구 {id}번을 처리하는 중입니다. 처리한 뒤 요구 화면으로 돌아가 조치 내역에 입력해 주세요.',
  'kasl.privacyRequests.return.link': '정보주체 요구 {id}번으로 돌아가기',
  'kasl.privacyRequests.title': '정보주체 요구',
  'kasl.privacyRequests.new': '요구 접수',
  'kasl.privacyRequests.detail.title': '정보주체 요구',
  'kasl.privacyRequests.description':
    '정보주체(개인정보의 주인인 회원·방문자 본인)가 전화·이메일·방문 등으로 한 열람·정정·삭제 등의 요구를 기록합니다. 받은 날부터 10일 안에 요구한 사람에게 결과를 알려야 합니다. 회원이 내 정보에서 스스로 한 탈퇴·철회는 여기에 기록하지 않습니다.',
  'kasl.privacyRequests.description.basis.article': '제41조 ④, 제43조 ③, 제44조 ②',
  'kasl.privacyRequests.description.basis.summary':
    '열람 요구는 받은 날부터 10일 안에 열람하게 하고, 정정·삭제 요구와 처리정지 요구는 받은 날부터 10일 안에 조치한 사실이나 따르지 않은 이유와 이의제기 방법을 알려야 합니다.',
  'kasl.privacyRequests.retention':
    '처리를 마친 요구의 기록은 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.privacyRequests.retention.more':
    '기간은 시스템 설정에서 정하므로 이 화면에서 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청하고 처리방침도 함께 수정합니다.',
  'kasl.privacyRequests.filter': '보기',
  'kasl.privacyRequests.filter.form': '정보주체 요구 검색 조건',
  'kasl.privacyRequests.filter.all': '모든 요구',
  'kasl.privacyRequests.filter.open': '처리 중인 요구',
  'kasl.privacyRequests.filter.closed': '종결한 요구',
  'kasl.privacyRequests.list.caption': '정보주체 요구',
  'kasl.privacyRequests.list.summary': '모두 {total}건.',
  'kasl.privacyRequests.list.empty': '기록한 요구가 없습니다.',
  'kasl.privacyRequests.list.empty.first':
    '아직 기록한 요구가 없습니다. 본인에게서 열람·정정·삭제 등의 요구를 받으면 [요구 접수]로 기록합니다.',
  'kasl.privacyRequests.rowName': '{date}에 받은 요구({id}번)',
  'kasl.privacyRequests.cancel': '취소',
  'kasl.privacyRequests.none': '없음',

  'kasl.privacyRequests.deadline.left': '기한 {date}({days}일 남음)',
  'kasl.privacyRequests.deadline.today': '기한 {date}(오늘까지)',
  'kasl.privacyRequests.deadline.overdue': '기한 {date}({days}일 지남)',
  'kasl.privacyRequests.deadline.closed': '기한 {date}',
  'kasl.privacyRequests.deadline.deferred':
    '연기 중: 연기 사유가 없어지면 지체 없이 열람하게 합니다(「개인정보 보호법」 제35조 제3항)',

  'kasl.privacyRequests.state.OPEN': '처리 중',
  'kasl.privacyRequests.state.DUE_SOON': '기한 임박',
  'kasl.privacyRequests.state.OVERDUE': '기한 지남',
  'kasl.privacyRequests.state.DEFERRED': '연기 중',
  'kasl.privacyRequests.state.CLOSED': '종결',

  'kasl.privacyRequests.kind.ACCESS': '열람',
  'kasl.privacyRequests.kind.ACCESS.option': '열람(제35조)',
  'kasl.privacyRequests.kind.CORRECTION': '정정',
  'kasl.privacyRequests.kind.CORRECTION.option': '정정(제36조)',
  'kasl.privacyRequests.kind.DELETION': '삭제',
  'kasl.privacyRequests.kind.DELETION.option': '삭제(제36조)',
  'kasl.privacyRequests.kind.SUSPENSION': '처리정지',
  'kasl.privacyRequests.kind.SUSPENSION.option': '처리정지(제37조)',
  'kasl.privacyRequests.kind.CONSENT_WITHDRAWAL': '동의 철회',
  'kasl.privacyRequests.kind.CONSENT_WITHDRAWAL.option': '동의 철회(제37조)',
  'kasl.privacyRequests.kind.OTHER': '그 밖의 요구',
  'kasl.privacyRequests.kind.OTHER.option': '그 밖의 요구',

  'kasl.privacyRequests.channel.ONLINE': '홈페이지',
  'kasl.privacyRequests.channel.EMAIL': '이메일',
  'kasl.privacyRequests.channel.PHONE': '전화',
  'kasl.privacyRequests.channel.LETTER': '서면(우편·팩스)',
  'kasl.privacyRequests.channel.VISIT': '방문',
  'kasl.privacyRequests.channel.OTHER': '그 밖의 경로',
  'kasl.privacyRequests.channel.UNRECORDED': '기록하지 않음(법적 보류 화면에서 기록)',

  'kasl.privacyRequests.relation.SELF': '본인',
  'kasl.privacyRequests.relation.LEGAL_REPRESENTATIVE':
    '만 14세 미만 아동의 법정대리인(「개인정보 보호법」 제38조 제2항)',
  'kasl.privacyRequests.relation.OTHER_LEGAL_REPRESENTATIVE':
    '그 밖의 법정대리인(성년후견인 등, 「개인정보 보호법 시행령」 제45조 제1항 제1호)',
  'kasl.privacyRequests.relation.DELEGATE': '위임받은 대리인(「개인정보 보호법」 제38조 제1항)',

  'kasl.privacyRequests.outcome.DONE': '요구대로 처리함',
  'kasl.privacyRequests.outcome.PARTIAL': '일부를 제한함(열람)',
  'kasl.privacyRequests.outcome.REFUSED': '거절함',
  'kasl.privacyRequests.outcome.NO_DATA': '처리하는 정보가 없음',
  'kasl.privacyRequests.outcome.WITHDRAWN': '요구한 사람이 취하함',
  'kasl.privacyRequests.outcome.UNVERIFIED': '본인(대리인) 확인이 되지 않아 처리하지 못함',
  'kasl.privacyRequests.outcome.PARTIAL.blocked': '일부 제한은 열람 요구에만 선택할 수 있습니다.',
  'kasl.privacyRequests.outcome.NO_DATA.blocked':
    '법적 보류에 연결된 요구에는 선택할 수 없습니다. 보류로 남긴 정보도 처리하는 정보입니다.',

  'kasl.privacyRequests.outcome.NO_DATA.check':
    '회원·폼 제출·비회원 댓글에 없어도 신고나 기관 요청(저작권 게시중단 등)의 기록에 이 사람의 이름과 연락처가 남아 있을 수 있습니다. 그 기록은 자동으로 찾지 못합니다. 이 사이트가 신고나 기관 요청을 받으면 그 화면에서 직접 확인한 뒤 선택해 주세요. 신고 내용을 심의 기관에 보낸 적이 있으면 그 제공 사실도 답변에 포함합니다.',
  'kasl.privacyRequests.basis.A35_4_1': '제35조 제4항 제1호: 법률에 따라 열람이 금지되거나 제한됨',
  'kasl.privacyRequests.basis.A35_4_2':
    '제35조 제4항 제2호: 다른 사람의 생명·신체를 해할 우려가 있거나 다른 사람의 재산과 그 밖의 이익을 부당하게 침해할 우려가 있음',
  'kasl.privacyRequests.basis.A35_4_3':
    '제35조 제4항 제3호: 공공기관의 조세, 성적 평가, 시험, 보상금, 감사 등의 업무에 중대한 지장을 줌',
  'kasl.privacyRequests.basis.A36_1':
    '제36조 제1항 단서: 다른 법령에서 그 개인정보가 수집 대상으로 명시되어 삭제를 요구할 수 없음',
  'kasl.privacyRequests.basis.A37_2_1':
    '제37조 제2항 제1호: 법률에 특별한 규정이 있거나 법령상 의무를 지키기 위하여 불가피함',
  'kasl.privacyRequests.basis.A37_2_2':
    '제37조 제2항 제2호: 다른 사람의 생명·신체를 해할 우려가 있거나 다른 사람의 재산과 그 밖의 이익을 부당하게 침해할 우려가 있음',
  'kasl.privacyRequests.basis.A37_2_3':
    '제37조 제2항 제3호: 공공기관이 다른 법률에서 정하는 소관 업무를 수행할 수 없음',
  'kasl.privacyRequests.basis.A37_2_4':
    '제37조 제2항 제4호: 약속한 서비스를 제공하지 못하는 등 계약 이행이 곤란하고, 정보주체가 해지 의사를 명확하게 밝히지 않음',
  'kasl.privacyRequests.basis.OTHER_LAW': '그 밖의 법적 근거(근거의 설명에 조문을 입력합니다)',

  'kasl.privacyRequests.field.receivedOn': '받은 날',
  'kasl.privacyRequests.field.receivedOn.help':
    '{days}일 기한을 받은 날부터 셉니다. 늦게 입력하더라도 실제로 받은 날을 입력합니다.',
  'kasl.privacyRequests.field.channel': '받은 경로',
  'kasl.privacyRequests.field.channel.help':
    '수집한 창구와 같은 방법으로도 요구를 받아야 합니다. 홈페이지의 요구 화면으로 접수된 요구는 자동으로 들어옵니다.',
  'kasl.privacyRequests.field.channel.help.more': '경로별로 처리를 돌아볼 때 사용합니다.',
  'kasl.privacyRequests.field.channel.help.basis.article': '제41조 ② 제2호',
  'kasl.privacyRequests.field.channel.help.basis.summary':
    '정당한 사유가 없으면 최소한 개인정보를 수집한 창구나 방법과 같은 방법으로 열람을 요구할 수 있게 해야 합니다.',
  'kasl.privacyRequests.field.kinds': '요구 종류',
  'kasl.privacyRequests.field.kinds.help':
    '종류마다 결과 통지서와 거절할 수 있는 근거가 다릅니다. 괄호의 조문은 「개인정보 보호법」의 조문입니다. 개인정보 전송 요구나 자동화된 결정에 대한 요구는 "그 밖의 요구"로 선택합니다.',
  'kasl.privacyRequests.field.kinds.help.more':
    '개인정보 전송 요구는 개인정보 보호법 제35조의2, 자동화된 결정에 대한 요구는 제37조의2가 정합니다.',
  'kasl.privacyRequests.field.relation': '요구한 사람',
  'kasl.privacyRequests.field.relation.help':
    '대리인은 위임장이 필요합니다. 만 14세 미만은 법정대리인이 요구할 수 있습니다. 대리인이면 받은 확인 서류를 함께 기록합니다.',
  'kasl.privacyRequests.field.relation.help.more':
    '만 14세 미만 아동의 법정대리인은 「개인정보 보호법」 제38조 제2항에 따라 요구할 수 있습니다.',
  'kasl.privacyRequests.field.relation.help.basis.article': '제45조 ②',
  'kasl.privacyRequests.field.relation.help.basis.summary':
    '대리인이 정보주체를 대리할 때에는 개인정보보호위원회가 고시하는 정보주체의 위임장을 제출해야 합니다.',
  'kasl.privacyRequests.field.requestDetail': '무엇을 요구했는지',
  'kasl.privacyRequests.field.requestDetail.help':
    '요구한 내용만 입력하고, 개인정보 원문(주민등록번호, 계좌번호 등)은 입력하지 마세요.',
  'kasl.privacyRequests.field.requestDetail.help.more':
    '무엇을 처리했는지 나중에 확인하는 기록입니다. 이 기록은 처리 내역으로 계속 남습니다.',
  'kasl.privacyRequests.field.identityCheck': '본인 확인 방법',
  'kasl.privacyRequests.field.identityCheck.help':
    '다른 사람의 개인정보를 잘못 제공하지 않도록 확인한 방법을 입력합니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다. 예: 가입한 이메일로 보낸 확인 요청에 답장을 받음',
  'kasl.privacyRequests.field.identityCheck.help.more':
    '수집할 때 받지 않은 서류를 더 요구하면 안 됩니다(「표준 개인정보 보호지침」 제34조). 이 기록은 처리 내역으로 계속 남습니다.',
  'kasl.privacyRequests.field.identityCheck.help.basis.article': '제46조 ①',
  'kasl.privacyRequests.field.identityCheck.help.basis.summary':
    '열람, 정정·삭제, 전송, 처리정지, 자동화된 결정에 대한 거부·설명 등의 요구를 받으면 요구한 사람이 본인이거나 정당한 대리인인지 확인해야 합니다.',
  'kasl.privacyRequests.field.identityCheck.intakeHelp':
    '접수할 때 확인했으면 입력합니다. 결정하기 전에는 꼭 입력해야 합니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다. 예: 가입한 이메일로 보낸 확인 요청에 답장을 받음',
  'kasl.privacyRequests.field.identityCheck.intakeHelp.more':
    '이 기록은 처리 내역으로 계속 남습니다.',
  'kasl.privacyRequests.field.representativeProof': '받은 확인 서류',
  'kasl.privacyRequests.field.representativeProof.help':
    '대리권을 확인한 서류의 종류를 선택합니다. 결정하기 전에 꼭 선택해야 합니다. 서류의 원문이나 번호는 입력하지 마세요.',
  'kasl.privacyRequests.field.representativeProof.help.more':
    '어떤 서류로 확인했는지만 남깁니다. 대리인의 개인정보는 대리권을 확인하는 데만 사용합니다(「표준 개인정보 보호지침」 제11조 제5항).',
  'kasl.privacyRequests.field.representativeProof.help.basis.article': '제45조 ②',
  'kasl.privacyRequests.field.representativeProof.help.basis.summary':
    '대리인이 정보주체를 대리할 때에는 개인정보보호위원회가 고시하는 정보주체의 위임장을 제출해야 합니다.',
  'kasl.privacyRequests.field.representativeProof.intakeHelp':
    '접수할 때 받았으면 선택합니다. 결정하기 전에는 꼭 선택해야 합니다. 서류의 원문이나 번호는 입력하지 마세요.',
  'kasl.privacyRequests.field.representativeProof.intakeHelp.more':
    '어떤 서류로 확인했는지만 남깁니다(「표준 개인정보 보호지침」 제11조 제5항).',
  'kasl.privacyRequests.field.identityCheck.decidedHelp':
    '결과를 정한 요구라 비울 수 없습니다. 수정할 내용이 있으면 변경합니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다. 예: 가입한 이메일로 보낸 확인 요청에 답장을 받음',
  'kasl.privacyRequests.field.identityCheck.decidedHelp.more':
    '결과를 정할 때 근거가 된 기록입니다.',
  'kasl.privacyRequests.field.identityCheck.withdrawnHelp':
    '결과가 "요구한 사람이 취하함"이면 선택입니다. 비워 두면 "확인하기 전에 취하함"으로 남습니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다.',
  'kasl.privacyRequests.field.identityCheck.withdrawnHelp.more':
    '확인하기 전에 취하했으면 비워 둡니다. 다른 사람에게 개인정보를 주지 않았으니 확인 기록의 목적이 없고, 받지 않은 서류를 더 요구하지 않습니다(「표준 개인정보 보호지침」 제34조).',
  'kasl.privacyRequests.field.representativeProof.decidedHelp':
    '결과를 정한 요구라 비울 수 없습니다. 어떤 서류로 확인했는지만 남기고 서류의 원문이나 번호는 입력하지 마세요.',
  'kasl.privacyRequests.field.representativeProof.decidedHelp.more':
    '결과를 정할 때 근거가 된 기록입니다.',
  'kasl.privacyRequests.field.representativeProof.withdrawnHelp':
    '결과가 "요구한 사람이 취하함"이면 선택입니다.',
  'kasl.privacyRequests.field.representativeProof.withdrawnHelp.more':
    '서류를 제출하기 전에 취하했으면 "확인하지 않음"을 선택합니다. 받은 서류가 있으면 그 종류만 선택합니다.',
  'kasl.privacyRequests.field.representativeProofNote': '확인한 방법',
  'kasl.privacyRequests.field.representativeProofNote.help':
    '어떤 방법으로 대리권을 확인했는지 200자 안으로 입력합니다. 신분증이나 증명서로 확인했으면 그 사실만 입력하고, 주민등록번호 등 그 안의 번호와 이름, 연락처는 입력하지 않습니다.',
  'kasl.privacyRequests.proof.legend': '법정대리인의 확인 서류',
  'kasl.privacyRequests.proof.POWER_OF_ATTORNEY':
    '위임장(「개인정보 처리 방법에 관한 고시」 별지 제11호서식)',
  'kasl.privacyRequests.proof.LEGAL_REPRESENTATION_DOCUMENT':
    '법정대리인임을 증명하는 서류(가족관계증명서, 후견 등기사항증명서 등)',
  'kasl.privacyRequests.proof.OTHER': '그 밖의 방법(방법을 직접 입력)',
  'kasl.privacyRequests.proof.none': '아직 확인하지 않음',
  'kasl.privacyRequests.proof.none.withdrawn': '확인하지 않음(확인하기 전에 취하함)',
  'kasl.privacyRequests.proof.delegateHelp':
    '위임받은 대리인은 정보주체의 위임장을 내야 합니다. 기록에는 서류의 종류만 남습니다.',
  'kasl.privacyRequests.proof.gap.title': '법정대리인의 서류는 사례마다 선택합니다',
  'kasl.privacyRequests.proof.gap.body':
    '「개인정보 보호법 시행령」 제45조 제2항을 글자대로 읽으면 법정대리인도 정보주체의 위임장을 내야 합니다. 그러나 법정대리인은 법에 따라 대리권을 가지므로, 어린 아동처럼 위임장의 위임자(정보주체) 서명을 받기 어려운 경우가 있습니다. 이 점을 다룬 판례나 해석이 없어 미리 정해 두지 않았습니다. 이 요구에서 어떤 서류로 확인했는지 선택해 기록해 주세요.',
  'kasl.privacyRequests.subjectRefs.find': '회원·폼 제출·댓글에서 찾기',
  'kasl.privacyRequests.subjectRefs.find.help':
    '본인을 확인한 뒤 이 사람의 회원 계정이나 폼 제출, 비회원 댓글을 찾아 이어 두면 처리할 기록을 함께 볼 수 있습니다. 신고나 기관 요청의 기록은 여기서 찾지 못하니 그 화면에서 따로 확인해 주세요.',
  'kasl.privacyRequests.field.subjectRefs': '이 요구의 정보주체 기록',
  'kasl.privacyRequests.field.subjectRefs.help':
    '요구한 정보주체의 회원 정보, 폼 제출, 비회원 댓글을 찾아서 선택합니다. 회원은 한 명만 선택합니다.',
  'kasl.privacyRequests.field.subjectRefs.help.more':
    '열람 요구이면 여기서 선택한 기록에 이어진 제3자 제공 현황을 이 화면에 함께 표시합니다. 같은 사람의 제출이 여럿이면 모두 선택합니다. 닉네임의 일부나 이름·이메일·전화번호 전체로 찾고, 결과에는 이메일 일부만 표시됩니다. 신고나 기관 요청(저작권 게시중단 등)을 하며 남긴 이름과 연락처는 여기서 찾지 못하니 그 화면에서 따로 확인합니다. 찾은 기록이 없으면 비워 둡니다.',
  'kasl.privacyRequests.provisions.title': '제3자 제공 현황',
  'kasl.privacyRequests.provisions.help':
    '열람에 답할 때 알릴 내용입니다. 이 요구에 선택한 정보주체 기록에 이어진 제공 가운데 본인에게 표시하기로 정한 것만 표시됩니다.',
  'kasl.privacyRequests.provisions.source':
    '이 화면에서는 입력하지 않습니다. 최고관리자가 "제공 기록·대장"에 기록한 내용 가운데 이 정보주체에 대한 것이 자동으로 표시됩니다.',
  'kasl.privacyRequests.provisions.source.link': '제공 기록·대장으로 이동',
  'kasl.privacyRequests.provisions.unlinked':
    '이 요구에 정보주체 기록이 연결되어 있지 않아 이 정보주체에 대한 제공 기록을 찾을 수 없습니다. 이 사이트에 이 정보주체의 기록이 있으면 위의 "이 요구의 정보주체 기록"에 연결합니다.',
  'kasl.privacyRequests.provisions.thirdParty': '제3자에게 제공한 것',
  'kasl.privacyRequests.provisions.thirdParty.none':
    '이 정보주체의 개인정보를 제3자에게 제공했다고 알릴 기록이 없습니다. 제공한 적이 있는데 기록하지 않았다면 최고관리자가 "제공 기록·대장"에 먼저 기록해야 합니다.',
  'kasl.privacyRequests.provisions.additionalUses': '수집·이용의 목적: 추가로 이용한 목적',
  'kasl.privacyRequests.provisions.additionalUses.none': '알릴 추가 이용이 없습니다.',
  'kasl.privacyRequests.provisions.item':
    '{on}: {recipient}에 {items} 제공(목적: {purpose}, {basis})',
  'kasl.privacyRequests.provisions.use':
    '{on}: {recipient}이(가) {items}을(를) {purpose}에 이용({basis})',
  'kasl.privacyRequests.unlisted.title': '원본 명단에서 확인할 제공',
  'kasl.privacyRequests.unlisted.help':
    '이 사이트에 기록이 없는 사람에게 한 제공입니다. 원본 명단에서 이 정보주체가 있는지 확인하고, 결정할 때 그 결과를 기록합니다.',
  'kasl.privacyRequests.unlisted.name': '{recipient}에 한 제공({on})',
  'kasl.privacyRequests.unlisted.source': '대상: {description}. 원본 명단: {location}',
  'kasl.privacyRequests.unlisted.unchecked': '아직 원본 명단에서 확인한 결과가 없습니다.',
  'kasl.privacyRequests.unlisted.checked.in': '원본 명단에 있음({name}, {at} 확인)',
  'kasl.privacyRequests.unlisted.checked.out': '원본 명단에 없음({name}, {at} 확인)',
  'kasl.privacyRequests.unlisted.legend': '원본 명단 확인',
  'kasl.privacyRequests.unlisted.decide.help':
    '제공마다 원본 명단에서 이 정보주체를 찾아보고 결과를 선택합니다. 있으면 그 제공도 열람 응답에 알립니다.',
  'kasl.privacyRequests.unlisted.in': '원본 명단에 있음',
  'kasl.privacyRequests.unlisted.out': '원본 명단에 없음',
  'kasl.privacyRequests.unlisted.choose': '원본 명단에서 확인한 결과를 선택해 주세요.',
  'kasl.privacyRequests.unlisted.required':
    '원본 명단에서 확인할 제공마다 확인한 결과를 선택해 주세요.',
  'kasl.privacyRequests.continuous.title': '계속 제공',
  'kasl.privacyRequests.continuous.help':
    '제공받는 자 목록에서 계속 제공하는 항목 중 이 정보주체가 포함된 것입니다. 열람 응답에는 제공한 기간으로 알립니다.',
  'kasl.privacyRequests.continuous.item':
    '{period}: {recipient}에 {items} 제공(목적: {purpose}, {basis})',
  'kasl.privacyRequests.continuous.since': '{from}부터 지금까지',
  'kasl.privacyRequests.continuous.between': '{from}부터 {to}까지',
  'kasl.privacyRequests.continuous.consent.now': '{from}에 동의함',
  'kasl.privacyRequests.continuous.consent.between': '{from}에 동의, {to}에 철회함',
  'kasl.privacyRequests.outsideContinuous.title': '원본에서 확인할 계속 제공',
  'kasl.privacyRequests.outsideContinuous.help':
    '사이트 밖에서 동의를 받았거나 사이트 기록 밖의 사람에게 계속 제공하는 항목입니다. 원본에서 이 정보주체가 있는지 확인하고, 결정할 때 그 결과를 기록합니다.',
  'kasl.privacyRequests.outsideContinuous.source.unlisted':
    '사이트 기록 밖의 사람에게 제공합니다. 제공받는 자 목록의 기록과 원본 명단에서 확인합니다.',
  'kasl.privacyRequests.outsideContinuous.source.consent': '동의 기록이 있는 곳: {location}',
  'kasl.privacyRequests.outsideContinuous.legend': '계속 제공의 원본 확인',
  'kasl.privacyRequests.outsideContinuous.decide.help':
    '항목마다 원본에서 이 정보주체를 찾아보고 결과를 선택합니다. 있으면 그 제공도 열람 응답에 알립니다.',
  'kasl.privacyRequests.outsideContinuous.name': '{recipient}에 계속 제공',
  'kasl.privacyRequests.outsideContinuous.required':
    '원본에서 확인할 계속 제공마다 확인한 결과를 선택해 주세요.',
  'kasl.privacyRequests.requester.legend': '결과를 알릴 곳',
  'kasl.privacyRequests.requester.help':
    '결과를 알리는 데만 사용합니다. 결과를 알리면 이름과 연락처 원문을 삭제합니다.',
  'kasl.privacyRequests.field.requesterName': '이름',
  'kasl.privacyRequests.field.requesterContact': '연락처',
  'kasl.privacyRequests.field.requesterContact.help':
    '이메일 주소, 전화번호, 주소 가운데 결과를 받겠다고 한 것 하나를 입력합니다.',
  'kasl.privacyRequests.field.dueOn': '기한',
  'kasl.privacyRequests.field.state': '상태',
  'kasl.privacyRequests.field.createdBy': '기록한 사람',
  'kasl.privacyRequests.field.updatedBy': '마지막으로 수정한 사람',
  'kasl.privacyRequests.field.outcome': '결과',
  'kasl.privacyRequests.field.outcome.help':
    '거절하거나 일부를 제한하면 요구한 사람에게 근거와 이의제기 방법을 함께 알려야 합니다.',
  'kasl.privacyRequests.field.outcome.help.more': '결과마다 알릴 내용이 다릅니다.',
  'kasl.privacyRequests.field.refusalBasis': '거절·일부 제한의 근거',
  'kasl.privacyRequests.field.refusalBasis.help':
    '요구한 사람에게 사유와 이의제기 방법을 알려야 합니다. 근거의 조문은 「개인정보 보호법」의 조문입니다.',
  'kasl.privacyRequests.field.refusalBasis.help.notListed.A35_4_3':
    '「개인정보 보호법」 제35조 제4항 제3호(공공기관의 업무)는 공공기관에만 적용되어 목록에 없습니다.',
  'kasl.privacyRequests.field.refusalBasis.help.notListed.A37_2_3':
    '「개인정보 보호법」 제37조 제2항 제3호(공공기관의 소관 업무)는 공공기관에만 적용되어 목록에 없습니다.',
  'kasl.privacyRequests.field.refusalBasis.help.more':
    '이 요구의 종류에 사용할 수 있는 근거만 표시됩니다. 열람 거절은 「개인정보 보호법」 제35조 제4항, 처리정지 거절은 같은 법 제37조 제4항이 사유를 알리게 합니다.',
  'kasl.privacyRequests.field.refusalBasis.help.basis.article': '제42조 ②',
  'kasl.privacyRequests.field.refusalBasis.help.basis.summary':
    '열람을 연기하거나 거절하려면 요구를 받은 날부터 10일 이내에 그 사유와 이의제기 방법을 정보주체에게 알려야 합니다.',
  'kasl.privacyRequests.field.refusalNote': '근거의 설명',
  'kasl.privacyRequests.field.refusalNote.help':
    '거절하거나 제한한 이유를 정보주체가 알 수 있게 입력합니다. "그 밖의 법적 근거"를 선택하면 조문과 이유를 꼭 입력합니다. 예: 다른 사람의 연락처가 함께 기재되어 있어 그 부분을 제외하고 열람하게 함',
  'kasl.privacyRequests.field.objectionMethod': '이의제기 방법',
  'kasl.privacyRequests.field.objectionMethod.help':
    '불복하는 사람이 이의를 제기할 수 있게 안내해야 합니다. 이의를 받는 부서와 연락처, 방법을 입력합니다.',
  'kasl.privacyRequests.field.objectionMethod.help.basis.article': '제38조 ⑤',
  'kasl.privacyRequests.field.objectionMethod.help.basis.summary':
    '열람등요구에 대한 거절 등 조치에 불복하는 정보주체가 이의를 제기할 수 있도록 절차를 마련하고 안내해야 합니다.',
  'kasl.privacyRequests.field.actionNote': '조치 내역',
  'kasl.privacyRequests.field.actionNote.help':
    '요구에 따라 처리한 내역을 입력합니다(파기한 폼 제출 번호, 정정한 항목 등). 이 기록은 처리 내역으로 계속 남으므로 개인정보 원문은 입력하지 마세요.',
  'kasl.privacyRequests.field.actionNote.replacing':
    '변경하거나 삭제하기 전의 글은 따로 남지 않으므로, 남겨 둘 내용은 삭제하지 말고 이어서 입력합니다.',
  'kasl.privacyRequests.field.withdrawalNote': '취하한 경로와 사유',
  'kasl.privacyRequests.field.withdrawalNote.help':
    '언제, 어떤 경로(전화, 이메일, 방문 등)로 취하했는지와 그 사유를 입력합니다. 개인정보 원문은 입력하지 마세요.',
  'kasl.privacyRequests.field.withdrawalNote.help.more':
    '본인 확인 없이 종결할 수 있는 결과라, 다른 사람이 본인인 척 취하하지 않았는지 나중에 확인할 수 있게 꼭 남깁니다.',
  'kasl.privacyRequests.withdrawnBeforeCheck': '확인하기 전에 취하함',
  'kasl.privacyRequests.field.notifiedOn': '결과를 알린 날',
  'kasl.privacyRequests.field.notifiedOn.help':
    '요구한 사람에게 결과를 알려야 처리가 끝납니다. 기한 안에 알렸는지 이 날로 봅니다.',
  'kasl.privacyRequests.field.noticeMethod': '알린 방법',
  'kasl.privacyRequests.field.noticeMethod.help': '알린 사실의 기록입니다(이메일, 우편, 전화 등).',
  'kasl.privacyRequests.field.closedAt': '종결 일시',
  'kasl.privacyRequests.field.deferredReason': '연기 사유',
  'kasl.privacyRequests.field.deferredReason.help':
    '기한 안에 열람하게 할 수 없는 이유와 언제 가능한지 입력합니다. 열람을 연기하면 그 사유를 정보주체에게 알려야 합니다. 예: 보관된 종이 서류를 찾는 데 시간이 걸려 ○월 ○일까지 열람하게 할 예정임',
  'kasl.privacyRequests.field.deferredReason.help.basis.article': '제35조 ③',
  'kasl.privacyRequests.field.deferredReason.help.basis.summary':
    '정해진 기간 안에 열람하게 할 수 없는 정당한 사유가 있으면 그 사유를 알리고 열람을 연기할 수 있으며, 사유가 없어지면 지체 없이 열람하게 해야 합니다.',
  'kasl.privacyRequests.field.deferredNotifiedOn': '연기를 알린 날',
  'kasl.privacyRequests.field.deferredNotifiedOn.help':
    '연기와 그 사유는 요구를 받은 날부터 10일 안에 요구한 사람에게 알려야 합니다.',
  'kasl.privacyRequests.field.deferredNotifiedOn.help.basis.article': '제42조 ②',
  'kasl.privacyRequests.field.deferredNotifiedOn.help.basis.summary':
    '열람을 연기하거나 거절하려면 요구를 받은 날부터 10일 이내에 그 사유와 이의제기 방법을 정보주체에게 알려야 합니다.',

  'kasl.privacyRequests.error.receivedOn':
    '받은 날을 입력해 주세요. 오늘이거나 그 전이어야 합니다.',
  'kasl.privacyRequests.error.channel': '받은 경로를 선택해 주세요.',
  'kasl.privacyRequests.error.kinds': '요구 종류를 한 가지 이상 선택해 주세요.',
  'kasl.privacyRequests.error.relation': '요구한 사람이 본인인지 대리인인지 선택해 주세요.',
  'kasl.privacyRequests.error.requestDetail': '무엇을 요구했는지 입력해 주세요.',
  'kasl.privacyRequests.error.identityCheck':
    '본인(대리인) 확인 방법을 입력해 주세요. 결정하기 전에 꼭 입력해야 합니다.',
  'kasl.privacyRequests.error.representativeProof':
    '대리권을 확인한 서류를 선택해 주세요. 결정하기 전에 꼭 선택해야 합니다.',
  'kasl.privacyRequests.error.identityCheck.decided':
    '결과를 정한 요구라 본인(대리인) 확인 방법을 비울 수 없습니다. 수정할 내용이 있으면 수정해 주세요.',
  'kasl.privacyRequests.error.representativeProof.decided':
    '결과를 정한 요구라 대리권을 확인한 서류를 비울 수 없습니다. 서류의 종류를 선택해 주세요.',
  'kasl.privacyRequests.error.withdrawalNote':
    '취하한 경로와 사유를 입력해 주세요. 본인 확인 없이 종결하는 결과라 꼭 남깁니다.',
  'kasl.privacyRequests.error.representativeProofNote': '대리권을 확인한 방법을 입력해 주세요.',
  'kasl.privacyRequests.error.outcome': '결과를 선택해 주세요.',
  'kasl.privacyRequests.error.refusalBasis': '거절하거나 일부를 제한한 근거를 선택해 주세요.',
  'kasl.privacyRequests.error.refusalNote': '근거의 설명(조문과 이유)을 입력해 주세요.',
  'kasl.privacyRequests.error.objectionMethod': '이의제기 방법을 입력해 주세요.',
  'kasl.privacyRequests.error.notifiedOn':
    '결과를 알린 날을 입력해 주세요. 받은 날과 오늘 사이여야 합니다.',
  'kasl.privacyRequests.error.noticeMethod': '결과를 알린 방법을 입력해 주세요.',
  'kasl.privacyRequests.error.deferredReason': '연기 사유를 입력해 주세요.',
  'kasl.privacyRequests.error.deferredNotifiedOn':
    '연기를 알린 날을 입력해 주세요. 받은 날과 오늘 사이여야 합니다.',

  'kasl.privacyRequests.new.description':
    '전화·이메일·서면·방문 등으로 받은 열람·정정·삭제·처리정지·동의 철회 요구를 기록합니다. 회원이 내 정보에서 스스로 한 탈퇴·철회는 여기에 기록하지 않습니다.',
  'kasl.privacyRequests.new.submit': '접수',
  'kasl.privacyRequests.new.done': '요구를 접수했습니다.',
  'kasl.privacyRequests.notFound.title': '요구를 찾을 수 없습니다',
  'kasl.privacyRequests.notFound.body': '삭제되었거나 주소가 잘못되었습니다.',
  'kasl.privacyRequests.detail.heading': '{date}에 받은 요구({id}번)',
  'kasl.privacyRequests.steps': '처리 단계',
  'kasl.privacyRequests.step.received': '접수',
  'kasl.privacyRequests.step.identity': '본인 확인',
  'kasl.privacyRequests.step.decision': '결정',
  'kasl.privacyRequests.step.notice': '결과 통지',
  'kasl.privacyRequests.step.done': '마침',
  'kasl.privacyRequests.step.current': '할 차례',
  'kasl.privacyRequests.step.later': '아직',
  'kasl.privacyRequests.superAdminRequired': '결정 전에 최고관리자의 확인이 필요합니다.',
  'kasl.privacyRequests.superAdminRequired.badge': '최고관리자 확인 필요',
  'kasl.privacyRequests.holdLinked': '보류 {id}번',
  'kasl.privacyRequests.hold.title': '법적 보류 {id}번에 연결된 요구입니다',
  'kasl.privacyRequests.hold.body':
    '결정과 통지는 최고관리자만 합니다. 담당자에게는 보류를 표시하지 않고 최고관리자의 확인이 필요하다고만 표시됩니다. 보류로 남긴 정보도 처리하는 정보이므로 "처리하는 정보가 없음"으로 답할 수 없습니다.',
  'kasl.privacyRequests.hold.link': '법적 보류 화면',
  'kasl.privacyRequests.contact.erased': '결과를 알려 삭제했습니다',
  'kasl.privacyRequests.contact.erase':
    '결과를 알리면 요구한 사람의 이름·연락처 원문을 삭제합니다.',
  'kasl.privacyRequests.edit.action': '접수 내용 수정',
  'kasl.privacyRequests.edit.submit': '수정 내용 저장',
  'kasl.privacyRequests.edit.done': '접수 내용을 수정했습니다.',
  'kasl.privacyRequests.defer.title': '열람 연기',
  'kasl.privacyRequests.defer.action': '열람 연기',
  'kasl.privacyRequests.defer.description':
    '열람을 제한하거나 거절할 사유가 있어 연기할 때 기록합니다. 연기한 뒤에는 날짜 기한 없이, 사유가 없어지면 지체 없이 열람하게 합니다.',
  'kasl.privacyRequests.defer.description.basis.article': '제35조 ③ 후단',
  'kasl.privacyRequests.defer.description.basis.summary':
    '열람을 제한하거나 거절할 사유가 있으면 정보주체에게 그 사유를 알리고 열람을 연기할 수 있으며, 그 사유가 없어지면 지체 없이 열람하게 해야 합니다.',
  'kasl.privacyRequests.defer.submit': '연기 기록',
  'kasl.privacyRequests.defer.done': '열람 연기를 기록했습니다.',
  'kasl.privacyRequests.decision.title': '본인 확인과 결정',
  'kasl.privacyRequests.decision.submit': '결정 기록',
  'kasl.privacyRequests.decision.done': '결정을 기록했습니다.',
  'kasl.privacyRequests.decision.again': '결정 수정',
  'kasl.privacyRequests.decision.pending': '아직 결정하지 않았습니다.',
  'kasl.privacyRequests.refusal.legend': '거절·일부 제한',
  'kasl.privacyRequests.notice.title': '결과 통지',
  'kasl.privacyRequests.notice.afterDecision': '결과를 정한 뒤에 알린 날을 입력합니다.',
  'kasl.privacyRequests.notice.pending': '아직 결과를 알리지 않았습니다.',
  'kasl.privacyRequests.notice.submit': '통지 기록',
  'kasl.privacyRequests.notice.done': '결과 통지를 기록하고 요구를 종결했습니다.',
  'kasl.privacyRequests.notice.confirm.title': '결과 통지 기록과 종결',
  'kasl.privacyRequests.notice.confirm.erase':
    '종결하면 이 요구를 더 수정할 수 없고, 요구한 사람의 이름·연락처 원문을 삭제합니다. 되돌릴 수 없습니다.',
  'kasl.privacyRequests.notice.confirm.action': '기록하고 종결',
  'kasl.privacyRequests.basis.WITHDRAWN_KEPT':
    '탈퇴한 회원이 남긴 글을 삭제하지 않기로 함(이유는 근거의 설명에 있습니다)',
  // 탈퇴한 회원이 남긴 글의 삭제 요구
  'kasl.privacyRequests.field.withdrawnContent': '탈퇴한 회원이 남긴 글의 삭제 요구',
  'kasl.privacyRequests.field.withdrawnContent.help':
    '탈퇴하며 글을 남긴 사람이 해당 글을 삭제해 달라고 했으면 선택합니다. 종류에 "삭제"가 있어야 하고, 요구한 회원은 선택하지 않습니다.',
  'kasl.privacyRequests.field.withdrawnContent.help.more':
    '남긴 글은 작성자 정보가 삭제되어 본인이 작성한 글인지 기록으로 확인할 수 없습니다. 선택하면 결정 단계에서 처리를 직접 선택하고 삭제할 글을 지정합니다. 이미 탈퇴해 회원으로 찾을 수 없습니다.',
  'kasl.privacyRequests.error.withdrawnContent':
    '탈퇴한 회원이 남긴 글의 요구는 종류에 "삭제"가 있어야 하고 요구한 회원을 선택하지 않습니다.',
  'kasl.privacyRequests.withdrawn.yes': '예',
  'kasl.privacyRequests.withdrawn.intro':
    '탈퇴하며 남긴 글은 작성자 정보가 삭제되어, 요구한 사람이 작성한 글인지 기록으로 확인할 수 없습니다. 확인용 정보를 남기는 것은 근거 없는 보관이므로 남기지 않습니다. 글의 내용과 요구한 사람이 제출한 자료를 보고 아래에서 처리를 직접 선택해 주세요. 선택한 처리와 사유는 감사 로그와 이 기록에 남습니다.',
  'kasl.privacyRequests.field.withdrawnChoice': '처리',
  'kasl.privacyRequests.field.withdrawnChoice.help':
    '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.privacyRequests.field.withdrawnChoice.help.more':
    '법이 탈퇴하며 남긴 글의 삭제 요구를 따로 정하지 않아 사이트가 답변을 대신 정하지 않습니다. 각 선택의 뜻을 읽고 선택합니다. 결과는 두 삭제 선택이 "요구대로 처리함", "삭제하지 않습니다"가 "거절함"이고, 거절하면 입력한 사유가 거절 근거의 설명으로 남습니다. 알아볼 수 있는 내용이 있으면 「개인정보 보호법」 제36조 제2항에 따라 지체 없이 삭제하고, 삭제하지 않으면 같은 법 제36조 제4항과 같은 법 시행령 제43조 제3항에 따라 10일 안에 요구한 사람에게 그 사실을 알립니다.',
  'kasl.privacyRequests.withdrawnChoice.IDENTIFIABLE':
    '요청자를 알아볼 수 있는 내용이 있는 글이므로 삭제합니다',
  'kasl.privacyRequests.withdrawnChoice.IDENTIFIABLE.help':
    '글에 요청자의 이름·연락처·사진처럼 요청자를 알아볼 수 있는 내용이 있으면 요청자의 개인정보입니다. 개인정보 보호법 제36조의 삭제 요구로 보고 지체 없이 삭제합니다.',
  'kasl.privacyRequests.withdrawnChoice.UNVERIFIED': '본인임을 확인할 수 없지만 삭제합니다',
  'kasl.privacyRequests.withdrawnChoice.UNVERIFIED.help':
    '요청자가 작성한 글인지 확인할 수 없지만 요청을 받아들여 삭제합니다. 다른 사람이 남의 글을 삭제하게 하는 데 악용될 수 있으므로, 사유에 삭제해도 된다고 판단한 이유를 입력합니다.',
  'kasl.privacyRequests.withdrawnChoice.KEEP': '삭제하지 않습니다',
  'kasl.privacyRequests.withdrawnChoice.KEEP.help':
    '삭제하지 않으면 그 사실과 이유, 이의제기 방법을 요구를 받은 날부터 10일 안에 요구한 사람에게 알려야 합니다.',
  'kasl.privacyRequests.withdrawnChoice.REQUEST_WITHDRAWN': '요구한 사람이 취하했습니다',
  'kasl.privacyRequests.field.withdrawnReason': '근거와 사유',
  'kasl.privacyRequests.field.withdrawnReason.help': '무엇을 보고 이렇게 판단했는지 입력합니다.',
  'kasl.privacyRequests.field.withdrawnReason.help.more':
    '예: 본문에 요청자의 실명과 연락처가 있다, 요청자가 작성한 날짜와 내용을 정확히 댔다. 나중에 이 판단을 다시 볼 때와 결과를 알릴 때 사용합니다.',
  'kasl.privacyRequests.contents.legend': '삭제할 글',
  'kasl.privacyRequests.contents.help':
    '요구한 사람이 알려 준 글의 주소를 입력하고 찾습니다. 탈퇴한 회원이 작성한 글만 찾습니다. 한 번에 {limit}개까지 지정할 수 있습니다.',
  'kasl.privacyRequests.contents.keepHelp':
    '삭제하지 않는 글도 지정해 두면 어떤 글에 대한 요구였는지 기록에 남습니다. 지정하지 않아도 됩니다.',
  'kasl.privacyRequests.contents.address': '글의 주소',
  'kasl.privacyRequests.contents.address.help':
    '사이트의 글 주소를 그대로 붙여 넣어 주세요. 댓글은 주소 끝의 "#comment-번호"까지 포함합니다.',
  'kasl.privacyRequests.contents.find': '찾기',
  'kasl.privacyRequests.contents.notFound':
    '해당 주소에서 탈퇴한 회원이 작성한 글을 찾지 못했습니다. 탈퇴하지 않은 회원의 글은 회원 본인이 삭제할 수 있고, 비회원·관리자의 글은 이 요구로 삭제하지 않습니다.',
  'kasl.privacyRequests.contents.duplicate': '이미 지정한 글입니다.',
  'kasl.privacyRequests.contents.limit': '한 번에 {limit}개까지 지정할 수 있습니다.',
  'kasl.privacyRequests.contents.empty': '아직 지정한 글이 없습니다.',
  'kasl.privacyRequests.contents.caption': '지정한 글',
  'kasl.privacyRequests.contents.col.kind': '종류',
  'kasl.privacyRequests.contents.col.title': '제목·내용',
  'kasl.privacyRequests.contents.col.writtenAt': '작성 일시',
  'kasl.privacyRequests.contents.col.state': '삭제 가능 여부',
  'kasl.privacyRequests.contents.col.result': '결과',
  'kasl.privacyRequests.contents.remove': '{title} 제거',
  'kasl.privacyRequests.contents.erased': '이미 삭제한 글',
  'kasl.privacyRequests.contents.FREE': '삭제 가능',
  'kasl.privacyRequests.contents.REASON_REQUIRED':
    '근거가 "기타"인 보류가 적용되어 있습니다. 삭제하려면 보류된 글을 삭제하는 사유를 입력해야 합니다',
  'kasl.privacyRequests.contents.noPermission':
    '이 글을 다루는 메뉴의 삭제 권한이 없어 삭제할 수 없습니다',
  'kasl.privacyRequests.contents.result.ERASED': '삭제함',
  'kasl.privacyRequests.contents.result.HELD':
    '처리 중인 신고가 있어 내용을 잠가 둠(신고 처리가 끝나면 삭제됩니다)',
  'kasl.privacyRequests.contents.result.KEPT': '삭제하지 않음',
  'kasl.privacyRequests.field.holdReason': '보류가 적용된 글을 삭제하는 사유',
  'kasl.privacyRequests.field.holdReason.help':
    '그래도 삭제하는 사유를 입력합니다. 감사 로그에 남습니다.',
  'kasl.privacyRequests.field.holdReason.help.more':
    '진행 중인 분쟁이나 조사에 필요한 글일 수 있어 보류가 걸려 있습니다.',
  'kasl.privacyRequests.withdrawn.reportNote':
    '처리 중인 신고가 있는 글은 삭제한 것으로 보이게 하되 신고 처리가 끝날 때까지 내용을 남겨 둡니다.',
  'kasl.privacyRequests.withdrawn.confirm.title': '글 삭제와 결정 기록',
  'kasl.privacyRequests.withdrawn.confirm.body':
    '지정한 글 {count}개를 삭제합니다. 삭제한 글은 되돌릴 수 없고, 이 요구의 처리는 다시 정할 수 없습니다.',
  'kasl.privacyRequests.withdrawn.confirm.action': '삭제하고 기록',
  'kasl.privacyRequests.error.withdrawnChoice': '처리를 선택해 주세요.',
  'kasl.privacyRequests.error.withdrawnReason': '근거와 사유를 입력해 주세요.',
  'kasl.privacyRequests.error.contents': '삭제할 글을 하나 이상 지정해 주세요.',
  'kasl.privacyRequests.error.contentsBlocked':
    '삭제할 수 없는 글이 있습니다. 해당 글을 목록에서 제외하거나 "삭제하지 않습니다"를 선택해 주세요.',
  'kasl.privacyRequests.error.holdReason': '보류가 적용된 글을 삭제하는 사유를 입력해 주세요.',
  // 홈페이지 접수와 "요구가 아님"
  'kasl.privacyRequests.online.unverified': '홈페이지 접수, 본인 확인 전',
  'kasl.privacyRequests.online.body':
    '방문자가 홈페이지의 요구 화면에서 제출한 요구입니다. 기재된 연락처로 연락해 본인(대리인이면 대리 자격)을 확인하고 아래 "결정"에 확인 방법을 입력해 주세요. 끝내 확인되지 않으면 [확인되지 않아 종결]을 누릅니다. 광고·장난·빈 내용처럼 요구가 아니면 [요구가 아님]으로 삭제합니다.',
  'kasl.privacyRequests.dismiss.action': '요구가 아님',
  'kasl.privacyRequests.dismiss.description':
    '광고, 장난, 빈 내용처럼 개인정보 요구가 아닌 제출만 삭제합니다. 삭제하면 되돌릴 수 없고, 사유만 기록에 남습니다. 본인 확인이 안 되는 요구는 여기서 삭제하지 말고, 요구한 사람에게 알린 뒤 [확인되지 않아 종결]을 눌러 주세요.',
  'kasl.privacyRequests.dismiss.submit': '삭제',
  'kasl.privacyRequests.dismiss.done': '요구가 아닌 제출을 삭제했습니다.',
  'kasl.privacyRequests.field.dismissReason': '요구가 아니라고 판단한 사유',
  'kasl.privacyRequests.field.dismissReason.help': '예: 상품 광고 글, 내용 없이 같은 글자만 반복',
  'kasl.privacyRequests.error.dismissReason':
    '요구가 아니라고 판단한 사유를 500자 안으로 입력해 주세요.',
  // 본인(대리인) 확인이 되지 않아 종결
  'kasl.privacyRequests.unverified.action': '확인되지 않아 종결',
  'kasl.privacyRequests.unverified.step': '확인되지 않음',
  'kasl.privacyRequests.unverified.offer.title': '본인(대리인) 확인이 끝내 되지 않나요?',
  'kasl.privacyRequests.unverified.offer.body':
    '확인을 요청했는데 응답이 없거나, 제출한 자료로 확인할 수 없거나, 자료가 맞지 않으면 거절이 아니라 "본인(대리인) 확인이 되지 않아 처리하지 못함"으로 종결합니다. 대리인이 위임장 등 대리권을 확인할 자료를 제출하지 않은 경우도 같습니다. 같은 사람이 확인을 거쳐 다시 요구하면 언제든 새 요구로 받습니다.',
  'kasl.privacyRequests.unverified.form.title': '확인되지 않아 종결',
  'kasl.privacyRequests.unverified.form.description':
    '요구한 사람이 본인이거나 정당한 대리인인지 확인해야 처리할 수 있습니다. 확인을 요청한 기록과 확인되지 않은 사유를 남기고, 그 사실과 다시 요구하는 방법, 이의제기 방법을 요구한 사람에게 알린 뒤 종결합니다. 거절이 아니므로 거절 근거를 선택하지 않습니다.',
  'kasl.privacyRequests.unverified.form.description.basis.article': '제46조 ①, 제45조 ②',
  'kasl.privacyRequests.unverified.form.description.basis.summary':
    '열람·정정·삭제·처리정지 등의 요구를 받으면 요구한 사람이 본인이거나 정당한 대리인인지 확인해야 하고, 대리인은 정보주체의 위임장을 내야 합니다.',
  'kasl.privacyRequests.unverified.documents.title.short': '받지 않은 서류',
  'kasl.privacyRequests.unverified.documents.title': '받지 않은 서류를 이유로 종결할 수 없습니다',
  'kasl.privacyRequests.unverified.documents.body':
    '수집할 때 받지 않은 서류(신분증 사본 등)를 요구했다가 제출하지 않았다는 이유로는 종결할 수 없습니다. 수집할 때와 같거나 더 쉬운 방법으로 확인을 요청해야 합니다.',
  'kasl.privacyRequests.unverified.documents.basis.article': '제34조 ①, ②',
  'kasl.privacyRequests.unverified.documents.basis.summary':
    '열람등요구에는 수집할 때 요구하지 않았던 증빙서류나 추가 절차를 요구할 수 없고, 본인 또는 정당한 대리인임을 확인할 때도 같습니다.',
  'kasl.privacyRequests.unverified.documents.more':
    '필요 이상의 개인정보를 받지 않는 원칙(개인정보 보호법 제16조 제1항)과 법령에 근거가 없으면 주민등록번호를 처리하지 않는 원칙(제24조의2 제1항)에 따른 것입니다. 예를 들어 이메일로 가입한 회원에게는 가입한 이메일로 회신을 받는 방법으로 확인합니다.',
  'kasl.privacyRequests.unverified.field.acknowledged':
    '위 안내를 읽었습니다. 이 요구는 수집할 때 받지 않은 서류를 제출하지 않았다는 이유로 종결하는 것이 아닙니다.',
  'kasl.privacyRequests.unverified.timing.left':
    '법정 기한: 받은 날부터 10일, {date}({days}일 남음)',
  'kasl.privacyRequests.unverified.timing.overdue':
    '법정 기한: 받은 날부터 10일, {date}({days}일 지남)',
  'kasl.privacyRequests.unverified.timing.elapsed':
    '첫 확인 요청부터 {first}일, 마지막 확인 요청부터 {last}일 지났습니다.',
  'kasl.privacyRequests.unverified.timing.noWait':
    '확인을 몇 번, 얼마 동안 기다려야 하는지는 법에 정해져 있지 않습니다. 언제 종결할지는 담당자가 정하고 그 사유를 아래에 입력합니다.',
  'kasl.privacyRequests.unverified.timing.defer':
    '열람 요구는 기한 안에 확인을 마칠 수 없는 정당한 사유가 있으면 종결하기 전에 요구한 사람에게 연기를 알릴 수 있습니다.',
  'kasl.privacyRequests.unverified.field.requests': '확인을 요청한 기록',
  'kasl.privacyRequests.unverified.field.requests.help':
    '언제, 어떤 경로로, 어떤 확인 방법을 요청했는지 모두 입력합니다. 받은 서류의 사본이나 번호, 연락처는 입력하지 않습니다.',
  'kasl.privacyRequests.unverified.request.legend': '확인 요청 {number}',
  'kasl.privacyRequests.unverified.field.requestedOn': '확인 요청 {number}의 요청한 날',
  'kasl.privacyRequests.unverified.field.channel': '확인 요청 {number}의 연락 경로',
  'kasl.privacyRequests.unverified.field.method': '확인 요청 {number}의 요청한 확인 방법',
  'kasl.privacyRequests.unverified.field.method.help':
    '어떻게 확인해 달라고 요청했는지 입력합니다. 통지문에 그대로 들어가므로 주민등록번호 등 신분증이나 증명서의 번호와 이름, 연락처는 입력하지 않습니다. 예: 가입한 이메일로 회신 요청, 문의할 때 입력한 전화번호로 연락해 문의 내용 확인',
  'kasl.privacyRequests.unverified.request.add': '확인 요청 기록 추가',
  'kasl.privacyRequests.unverified.request.remove': '확인 요청 {number} 삭제',
  'kasl.privacyRequests.unverified.request.text': '{date} {channel}: {method}',
  'kasl.privacyRequests.unverified.channel.choose': '선택',
  'kasl.privacyRequests.unverified.channel.PHONE': '전화',
  'kasl.privacyRequests.unverified.channel.TEXT_MESSAGE': '문자 메시지',
  'kasl.privacyRequests.unverified.channel.EMAIL': '이메일',
  'kasl.privacyRequests.unverified.channel.LETTER': '우편',
  'kasl.privacyRequests.unverified.channel.VISIT': '방문 요청',
  'kasl.privacyRequests.unverified.channel.OTHER': '그 밖의 경로',
  'kasl.privacyRequests.unverified.field.reason': '확인되지 않은 사유',
  'kasl.privacyRequests.unverified.field.reason.help':
    '기록에만 남기고 통지문에는 포함하지 않습니다. 통지문에 포함하면 정보가 있는지를 짐작하게 할 수 있습니다.',
  'kasl.privacyRequests.unverified.reason.NO_RESPONSE': '응답 없음',
  'kasl.privacyRequests.unverified.reason.NO_RESPONSE.help': '확인을 요청했지만 답변이 없었습니다.',
  'kasl.privacyRequests.unverified.reason.INSUFFICIENT': '자료 부족',
  'kasl.privacyRequests.unverified.reason.INSUFFICIENT.help':
    '제출한 자료로는 확인할 수 없었습니다. 대리인이 위임장을 제출하지 않은 경우도 여기에 해당합니다.',
  'kasl.privacyRequests.unverified.reason.MISMATCH': '불일치',
  'kasl.privacyRequests.unverified.reason.MISMATCH.help':
    '제출한 자료가 처리하고 있는 정보와 맞지 않았습니다.',
  'kasl.privacyRequests.unverified.field.basis': '근거',
  'kasl.privacyRequests.unverified.basis.self': '개인정보 보호법 시행령 제46조 제1항',
  'kasl.privacyRequests.unverified.basis.representative':
    '개인정보 보호법 시행령 제46조 제1항, 제45조 제2항',
  'kasl.privacyRequests.unverified.basis.help':
    '근거는 정해져 있어 선택하지 않습니다. 대리인의 요구이면 위임장 제출 의무(「개인정보 보호법 시행령」 제45조 제2항)가 함께 기재됩니다.',
  'kasl.privacyRequests.unverified.field.objectionMethod.help':
    '통지문에 들어갑니다. 이의를 받는 부서와 연락처, 방법을 입력합니다.',
  'kasl.privacyRequests.unverified.field.closingNote': '지금 종결하는 사유',
  'kasl.privacyRequests.unverified.field.closingNote.help':
    '기다리는 기간이 법에 없어 담당자가 판단한 내용을 남깁니다. 예: 기한이 지나도록 두 번의 확인 요청에 응답이 없음. 개인정보 원문은 입력하지 마세요.',
  'kasl.privacyRequests.unverified.field.notifiedOn.help':
    '통지문을 보낸 날입니다. 마지막으로 확인을 요청한 날과 오늘 사이여야 합니다.',
  'kasl.privacyRequests.unverified.notice.heading': '요구한 사람에게 보낼 통지문',
  'kasl.privacyRequests.unverified.notice.help':
    '요구한 사람이 입력한 연락처로 아래 글을 보낸 뒤 보낸 날과 방법을 입력합니다. 이메일 등 전자적 방법으로 보내도 됩니다. 정보가 있는지와 개인정보는 추가하지 않습니다.',
  'kasl.privacyRequests.unverified.notice.help.basis.article': '제48조 ①',
  'kasl.privacyRequests.unverified.notice.help.basis.summary':
    '열람등요구와 그에 대한 통지를 전자적으로 처리할 수 있습니다.',
  'kasl.privacyRequests.unverified.notice.contact': '보낼 연락처: {contact}',
  'kasl.privacyRequests.unverified.notice.text': '통지문',
  'kasl.privacyRequests.unverified.notice.text.help':
    '입력한 내용으로 자동으로 만들어집니다. 복사해 보내고, 필요하면 보낼 때 다듬습니다.',
  'kasl.privacyRequests.unverified.notice.blank': '○○',
  'kasl.privacyRequests.unverified.notice.title': '개인정보 열람 등 요구에 대한 결과 통지',
  'kasl.privacyRequests.unverified.notice.request.kinds':
    '요구 내용: 개인정보 {kinds} 요구({date} 접수)',
  'kasl.privacyRequests.unverified.notice.result':
    '처리 결과: 본인(대리인) 확인이 되지 않아 처리하지 못함',
  'kasl.privacyRequests.unverified.notice.reason.self':
    '사유: 요구하신 분이 정보주체 본인인지 확인하지 못해 요구를 처리하지 못했습니다. 아래와 같이 확인을 요청드렸으나 확인되지 않았습니다.',
  'kasl.privacyRequests.unverified.notice.reason.representative':
    '사유: 요구하신 분이 정보주체의 정당한 대리인인지 확인하지 못해 요구를 처리하지 못했습니다. 아래와 같이 확인을 요청드렸으나 확인되지 않았습니다.',
  'kasl.privacyRequests.unverified.notice.request': '- {date} {channel}: {method}',
  'kasl.privacyRequests.unverified.notice.again':
    '위 방법으로 확인을 거쳐 언제든 다시 요구하실 수 있습니다.',
  'kasl.privacyRequests.unverified.notice.objection': '이의제기 방법: {method}',
  'kasl.privacyRequests.unverified.notice.basis': '근거: {basis}',
  'kasl.privacyRequests.unverified.notice.kind.ACCESS': '열람',
  'kasl.privacyRequests.unverified.notice.kind.CORRECTION': '정정',
  'kasl.privacyRequests.unverified.notice.kind.DELETION': '삭제',
  'kasl.privacyRequests.unverified.notice.kind.SUSPENSION': '처리정지',
  'kasl.privacyRequests.unverified.notice.kind.CONSENT_WITHDRAWAL': '동의 철회',
  'kasl.privacyRequests.unverified.notice.kind.OTHER': '그 밖의',
  'kasl.privacyRequests.unverified.submit': '확인되지 않아 종결',
  'kasl.privacyRequests.unverified.confirm.title': '확인되지 않아 종결',
  'kasl.privacyRequests.unverified.confirm.body':
    '"본인(대리인) 확인이 되지 않아 처리하지 못함"으로 종결하고, 요구한 사람의 이름과 연락처를 삭제합니다. 통지문을 보낸 뒤에 종결해 주세요.',
  'kasl.privacyRequests.unverified.confirm.action': '기록하고 종결',
  'kasl.privacyRequests.unverified.done':
    '확인되지 않아 처리하지 못한 것으로 기록하고 요구를 종결했습니다.',
  'kasl.privacyRequests.unverified.error.acknowledged': '안내를 읽고 확인란을 선택해 주세요.',
  'kasl.privacyRequests.unverified.error.requestedOn':
    '확인을 요청한 날을 입력해 주세요. 요구를 받은 날과 오늘 사이여야 합니다.',
  'kasl.privacyRequests.unverified.error.channel': '확인을 요청한 연락 경로를 선택해 주세요.',
  'kasl.privacyRequests.unverified.error.method': '요청한 확인 방법을 입력해 주세요.',
  'kasl.privacyRequests.unverified.error.reason': '확인되지 않은 사유를 선택해 주세요.',
  'kasl.privacyRequests.unverified.error.closingNote': '지금 종결하는 사유를 입력해 주세요.',
  'kasl.privacyRequests.unverified.error.notifiedOn':
    '통지문을 보낸 날을 입력해 주세요. 마지막으로 확인을 요청한 날과 오늘 사이여야 합니다.',
} as const;
