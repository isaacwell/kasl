/** 제공 기록·대장 화면의 문구. 법적 근거의 호 이름(`kasl.privacyProvisions.basis.*`)도 여기 둔다 */
export const koPrivacyProvisions = {
  'kasl.privacyProvisions.title': '제공 기록·대장',
  'kasl.privacyProvisions.new': '제공 기록 등록',
  'kasl.privacyProvisions.ledgerSubject': '대장 기록',
  'kasl.privacyProvisions.detail.title': '제공 기록',
  'kasl.privacyProvisions.duty':
    '정보주체가 열람을 요구하면 그 사람에게 제3자 제공 현황을 알려야 합니다. 제공할 때마다 이 대장에 기록해 두면 답할 수 있습니다.',
  'kasl.privacyProvisions.duty.basis.article': '제41조 ① 제4호',
  'kasl.privacyProvisions.duty.basis.summary':
    '정보주체는 개인정보의 제3자 제공 현황의 열람을 요구할 수 있습니다. 대장이 없어도 누구에게 무엇을 제공했는지 답할 수 있어야 합니다.',
  'kasl.privacyProvisions.retention':
    '제공 기록은 제공한 날부터 {years}년이 지나면 자동으로 파기됩니다. 이 기간은 사이트를 만들 때 정했고 처리방침에 기재되어 있습니다.',
  'kasl.privacyProvisions.retention.more':
    '기간은 시스템 설정에서 정하므로 이 화면에서 변경할 수 없습니다. 변경하려면 사이트 개발자에게 요청하고 처리방침도 함께 수정합니다.',
  'kasl.privacyProvisions.list.help':
    '수사기관의 요청(영장·임의제출)과 법에 따른 목적 외 이용·제3자 제공을 하나의 대장에 기록합니다. 제공하지 않고 거절하거나 영장을 요구한 것도 기록합니다. 법적 보류 화면에서 기록한 제공 자료도 여기에 함께 표시됩니다.',
  'kasl.privacyProvisions.list.caption': '제공 대장',
  'kasl.privacyProvisions.list.summary': '모두 {total}건.',
  'kasl.privacyProvisions.list.empty': '아직 제공 기록이 없습니다.',
  'kasl.privacyProvisions.column.name': '기록',
  'kasl.privacyProvisions.column.kind': '구분과 처리',
  'kasl.privacyProvisions.column.hold': '법적 보류',
  'kasl.privacyProvisions.name': '제공 기록 {id}번',
  'kasl.privacyProvisions.none': '없음',
  'kasl.privacyProvisions.hold.name': '보류 {id}번',

  'kasl.privacyProvisions.useType.PURPOSE_OUT_USE': '목적 외 이용',
  'kasl.privacyProvisions.useType.PURPOSE_OUT_USE.help':
    '수집한 목적과 다른 목적으로 내부에서 이용했습니다(다른 부서가 이용한 것 포함).',
  'kasl.privacyProvisions.useType.THIRD_PARTY': '제3자 제공',
  'kasl.privacyProvisions.useType.THIRD_PARTY.help': '외부의 다른 곳에 제공했습니다.',
  'kasl.privacyProvisions.status.PROVIDED': '제공(이용)함',
  'kasl.privacyProvisions.status.WARRANT_REQUESTED': '영장을 요구함',
  'kasl.privacyProvisions.status.REFUSED': '거절함',
  'kasl.privacyProvisions.requestType.NONE': '수사기관의 요청이 아님',
  'kasl.privacyProvisions.requestType.NONE.help':
    '다른 기관의 요청이나 내부의 필요로 목적 외로 이용·제공했습니다.',
  'kasl.privacyProvisions.requestType.WARRANT': '영장',
  'kasl.privacyProvisions.requestType.WARRANT.help':
    '압수·수색 영장 등 법원이 발부한 것에 따른 요청입니다.',
  'kasl.privacyProvisions.requestType.VOLUNTARY': '임의제출',
  'kasl.privacyProvisions.requestType.VOLUNTARY.help':
    '수사기관이 영장 없이 자료를 요청했습니다. 「개인정보 보호법」 제18조 제2항의 근거와 해당 조문이 있어야 제공할 수 있습니다.',
  'kasl.privacyProvisions.voluntary.title': '임의제출은 근거가 있어야 제공할 수 있습니다',
  'kasl.privacyProvisions.voluntary.privateNoI7':
    '「개인정보 보호법」 제18조 ② 7호(범죄 수사)는 공공기관에만 적용되어 이 사이트는 근거로 사용할 수 없습니다. 요청서가 7호를 들었더라도 다른 법률의 특별한 규정(2호) 등 다른 근거가 있어야 하고, 없으면 영장을 요구하거나 거절합니다.',

  'kasl.privacyProvisions.choice.required': '하나를 선택해 주세요.',
  'kasl.privacyProvisions.field.useType': '이용·제공의 구분',
  'kasl.privacyProvisions.field.useType.help':
    '대장에는 목적 외 이용과 제3자 제공을 구분해 기재합니다.',
  'kasl.privacyProvisions.ledgerBasis.article': '제41조 ①, 제15조',
  'kasl.privacyProvisions.ledgerBasis.summary':
    '제3자 제공 현황의 열람 요구(「개인정보 보호법 시행령」 제41조 ① 4호)에 답할 수 있게 기록합니다. 기록하는 항목은 공공기관의 목적 외 이용·제공 대장(같은 시행령 제15조: 이용·제공받는 기관, 목적, 법적 근거, 항목, 날짜·주기·기간, 형태, 요청한 제한·조치)을 따랐고, 개인정보파일의 명칭은 제외했습니다. 이 사이트는 제15조의 의무 대상이 아닙니다.',
  'kasl.privacyProvisions.field.requestType': '요청의 종류',
  'kasl.privacyProvisions.field.requestType.help':
    '수사기관의 요청이면 영장인지 임의제출인지에 따라 제공할 수 있는 근거와 본인에게 알리는 방식이 다릅니다.',
  'kasl.privacyProvisions.field.requestedOn': '요청을 받은 날',
  'kasl.privacyProvisions.field.requestedOn.invalid':
    '요청을 받은 날은 오늘이거나 그 전이어야 합니다.',
  'kasl.privacyProvisions.field.requester': '요청한 곳',
  'kasl.privacyProvisions.field.requester.help': '요청한 수사기관과 부서를 입력합니다.',
  'kasl.privacyProvisions.field.status': '처리',
  'kasl.privacyProvisions.field.status.help': '요청마다 제공할 수 있는지 확인한 결과를 남깁니다.',
  'kasl.privacyProvisions.field.status.help.more':
    '거절했거나 영장을 요구한 것도 기록해 두어야 나중에 확인할 수 있습니다. 영장은 수사기관이 영장 없이 요청했을 때(임의제출)만 요구합니다.',
  'kasl.privacyProvisions.field.status.help.more.other':
    '거절한 것도 기록해 두어야 나중에 확인할 수 있습니다.',
  'kasl.privacyProvisions.field.recipientOrg': '이용 부서·제공받는 기관',
  'kasl.privacyProvisions.field.recipientOrg.help':
    '목적 외로 이용한 부서나 제공받는 기관입니다. 대장에 꼭 기재하는 항목입니다.',
  'kasl.privacyProvisions.field.recipientOrg.required':
    '이용한 부서나 제공받는 기관을 입력해 주세요.',
  'kasl.privacyProvisions.field.recipientContact': '제공받는 기관의 담당자',
  'kasl.privacyProvisions.field.recipientContact.help':
    '담당자의 소속, 이름, 전화번호를 입력합니다.',
  'kasl.privacyProvisions.field.purpose': '목적',
  'kasl.privacyProvisions.field.purpose.help':
    '무엇을 하려고 이용·제공했는지 입력합니다. 대장에 꼭 기재하는 항목입니다. 예: 요청서에 기재된 사건의 수사',
  'kasl.privacyProvisions.field.purpose.required': '이용·제공의 목적을 입력해 주세요.',
  'kasl.privacyProvisions.field.legalBasis': '법적 근거',
  'kasl.privacyProvisions.field.legalBasis.help':
    '목적 외로 이용하거나 제공할 수 있는 것은 개인정보 보호법 제18조 제2항의 경우뿐입니다. 제5호부터 제9호까지는 공공기관에만 적용되어 목록에 없습니다(제4호는 삭제된 호입니다). 요청서가 목록에 없는 호를 들었더라도 실제로 해당하는 호가 있을 때만 이용하거나 제공합니다.',
  'kasl.privacyProvisions.field.legalBasis.help.basis.article': '제18조 ②',
  'kasl.privacyProvisions.field.legalBasis.help.basis.summary':
    '정보주체의 별도 동의, 다른 법률의 특별한 규정 등 각 호에 해당할 때만 목적 외로 이용하거나 제3자에게 제공할 수 있습니다. 제5호부터 제9호까지는 공공기관의 경우로 한정합니다.',
  'kasl.privacyProvisions.field.legalBasis.warrant':
    '영장에 따른 제공은 근거가 영장입니다. 영장이 아니면 요청의 종류를 변경하고 「개인정보 보호법」 제18조 제2항의 호를 선택합니다.',
  'kasl.privacyProvisions.field.legalBasis.required':
    '법적 근거(「개인정보 보호법」 제18조 제2항의 호)를 선택해 주세요. 근거 없이는 목적 외로 이용·제공할 수 없습니다.',
  'kasl.privacyProvisions.basis.WARRANT': '영장',
  'kasl.privacyProvisions.basis.none': '해당 없음(제공하지 않음)',
  'kasl.privacyProvisions.basis.notProvided':
    '제공하지 않았으므로 법적 근거를 선택하지 않습니다. 요청서에 기재된 근거가 있으면 목적에 함께 입력합니다.',
  'kasl.privacyProvisions.basis.A17_1_1': '「개인정보 보호법」 제17조 제1항 제1호(정보주체의 동의)',
  'kasl.privacyProvisions.basis.A17_1_2':
    '「개인정보 보호법」 제17조 제1항 제2호(제15조 제1항 제{n}호)',
  'kasl.privacyProvisions.basis.A17_4':
    '「개인정보 보호법」 제17조 제4항(수집 목적과 합리적으로 관련된 제공)',
  'kasl.privacyProvisions.basis.A18_2': '「개인정보 보호법」 제18조 제2항 {item}',
  'kasl.privacyProvisions.basis.contract':
    '계약을 이행하려고 모은 정보는 이 근거로 제공할 수 없습니다. 제공하려면 정보주체의 동의를 받습니다.',
  'kasl.privacyProvisions.basisItem.A18_2.1': '제1호(별도 동의)',
  'kasl.privacyProvisions.basisItem.A18_2.2': '제2호(다른 법률의 특별한 규정)',
  'kasl.privacyProvisions.basisItem.A18_2.3': '제3호(급박한 생명·신체·재산의 이익)',
  'kasl.privacyProvisions.basisItem.A18_2.5': '제5호(소관 업무, 개인정보보호위원회 심의·의결)',
  'kasl.privacyProvisions.basisItem.A18_2.6': '제6호(조약·국제협정의 이행)',
  'kasl.privacyProvisions.basisItem.A18_2.7': '제7호(범죄의 수사와 공소의 제기·유지)',
  'kasl.privacyProvisions.basisItem.A18_2.8': '제8호(법원의 재판업무)',
  'kasl.privacyProvisions.basisItem.A18_2.9': '제9호(형·감호·보호처분의 집행)',
  'kasl.privacyProvisions.basisItem.A18_2.10': '제10호(공중위생 등 공공의 안전과 안녕)',
  'kasl.privacyProvisions.basisItem.A17_1_2.2':
    '제15조 제1항 제2호(법률의 특별한 규정, 법령상 의무 준수)',
  'kasl.privacyProvisions.basisItem.A17_1_2.3': '제15조 제1항 제3호(공공기관의 소관 업무)',
  'kasl.privacyProvisions.basisItem.A17_1_2.4': '제15조 제1항 제4호(계약의 체결·이행)',
  'kasl.privacyProvisions.basisItem.A17_1_2.5': '제15조 제1항 제5호(급박한 생명·신체·재산의 이익)',
  'kasl.privacyProvisions.basisItem.A17_1_2.6': '제15조 제1항 제6호(개인정보처리자의 정당한 이익)',
  'kasl.privacyProvisions.basisItem.A17_1_2.7':
    '제15조 제1항 제7호(공중위생 등 공공의 안전과 안녕)',
  'kasl.privacyProvisions.judgement.relevance': '당초 수집 목적과의 관련성',
  'kasl.privacyProvisions.judgement.relevance.help':
    '처음 수집한 목적과 이 제공이 어떻게 관련되는지 입력합니다. 계속 제공하면 처리방침 초안에 그대로 들어갑니다. 예: 신청받은 행사를 함께 운영하는 데 필요한 제공임',
  'kasl.privacyProvisions.judgement.predictability': '예측 가능성',
  'kasl.privacyProvisions.judgement.predictability.help':
    '정보를 모은 정황이나 처리 관행에 비추어 정보주체가 이 제공을 예상할 수 있는 이유를 입력합니다. 계속 제공하면 처리방침 초안에 그대로 들어갑니다. 예: 신청 화면에서 공동 주최하는 곳을 안내함',
  'kasl.privacyProvisions.judgement.harm': '정보주체의 이익 침해 여부',
  'kasl.privacyProvisions.judgement.harm.help':
    '이 제공이 정보주체의 이익을 부당하게 침해하지 않는다고 판단한 이유를 입력합니다. 계속 제공하면 처리방침 초안에 그대로 들어갑니다. 예: 행사 안내에만 사용하고 다른 곳에 넘기지 않기로 함',
  'kasl.privacyProvisions.judgement.safeguards': '안전성 확보 조치',
  'kasl.privacyProvisions.judgement.safeguards.help':
    '가명처리, 암호화 등 제공할 때 하는 안전성 확보 조치를 입력합니다. 계속 제공하면 처리방침 초안에 그대로 들어갑니다. 예: 파일을 암호화해 보내고 비밀번호는 따로 알림',
  'kasl.privacyProvisions.judgement.legitimateInterest': '정당한 이익',
  'kasl.privacyProvisions.judgement.legitimateInterest.help':
    '달성하려는 이익이 무엇이고, 그 이익이 정보주체의 권리보다 명백하게 우선하며 합리적인 범위를 넘지 않는다고 판단한 이유를 입력합니다. 예: 되풀이되는 부정 신청을 방지하는 데 꼭 필요하고, 확인에 사용하는 항목만 제공함',

  'kasl.privacyProvisions.tab.label': '제공 대장의 화면',
  'kasl.privacyProvisions.tab.records': '제공 기록',
  'kasl.privacyProvisions.tab.recipients': '제공받는 자 목록',
  'kasl.privacyProvisions.field.entry': '무엇을 기록하나요?',
  'kasl.privacyProvisions.field.entry.help':
    '기록할 제공의 종류를 선택합니다. 종류에 따라 입력란과 근거가 달라집니다.',
  'kasl.privacyProvisions.field.entry.help.more':
    '처음 수집한 목적 안에서 정해진 곳에 제공하는 것은 제공받는 자 목록에 먼저 등록하고, 여기서는 회차만 입력합니다. 목록에 없는 목적 외 이용·제공은 그 밖의 목적 외 이용·제공으로 입력합니다.',
  'kasl.privacyProvisions.entry.REQUEST': '수사기관의 요청',
  'kasl.privacyProvisions.entry.REQUEST.help':
    '영장이나 임의제출 요청을 받고 제공했거나, 거절했거나, 영장을 요구했습니다.',
  'kasl.privacyProvisions.entry.RECIPIENT': '제공받는 자 목록의 제공',
  'kasl.privacyProvisions.entry.RECIPIENT.help':
    '제공받는 자 목록에 등록한 곳에 한 회차를 제공했습니다. 받는 자, 목적, 항목, 근거는 목록에서 가져옵니다.',
  'kasl.privacyProvisions.entry.OTHER': '그 밖의 목적 외 이용·제공',
  'kasl.privacyProvisions.entry.OTHER.help':
    '수사기관의 요청이 아닌 목적 외 이용이나 제3자 제공입니다. 「개인정보 보호법」 제18조 제2항의 호가 근거입니다.',
  'kasl.privacyProvisions.field.legalBasis.help.more':
    '처음 수집한 목적 안에서 하는 제3자 제공은 목적 외 제공이 아닙니다. 그런 제공은 제공받는 자 목록에 등록하고 회차로 기재합니다.',
  'kasl.privacyProvisions.field.recipientId': '제공받는 자 목록의 항목',
  'kasl.privacyProvisions.field.recipientId.help':
    '사용하는 중인 항목에서 이번에 제공한 곳을 선택합니다. 끝난 항목은 표시되지 않습니다.',
  'kasl.privacyProvisions.field.recipientId.choose': '선택',
  'kasl.privacyProvisions.field.recipientId.option': '{name}: {purpose}',
  'kasl.privacyProvisions.field.recipientId.required': '제공받는 자 목록의 항목을 선택해 주세요.',
  'kasl.privacyProvisions.field.providedOn.period':
    '제공한 날은 그 항목의 시작일과 끝난 날 사이여야 합니다.',
  'kasl.privacyProvisions.field.providedOn.round.help':
    '이번 회차를 제공한 날을 입력합니다. 항목의 시작일보다 앞설 수 없습니다.',
  'kasl.privacyProvisions.field.safeguards': '제공받는 자와 약정한 보호 조치',
  'kasl.privacyProvisions.field.safeguards.help':
    '이번 회차에 제공받는 자와 따로 약정한 보호 조치가 있으면 입력합니다. 없으면 비워 둡니다.',
  'kasl.privacyProvisions.round.recipientsFailed':
    '제공받는 자 목록을 불러오지 못했습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.privacyProvisions.round.empty.title': '사용하는 중인 제공받는 자가 없습니다',
  'kasl.privacyProvisions.round.empty.body':
    '회차를 입력하려면 먼저 제공받는 자 목록에 받는 자를 등록합니다.',
  'kasl.privacyProvisions.round.period': '이 항목은 {from}부터 {to}까지 제공했습니다.',
  'kasl.privacyProvisions.round.summary': '목록에 기재된 내용(버전 {revision})',
  'kasl.privacyProvisions.round.copied': '목록에서 가져온 내용(버전 {revision})',
  'kasl.privacyProvisions.round.continuous':
    '이 항목은 계속 제공합니다. 정보주체의 열람에는 목록의 기간으로 표시되므로, 회차는 따로 입력할 일이 있을 때만 입력합니다.',
  'kasl.privacyProvisions.round.recipientGone': '가져온 목록 항목을 찾을 수 없습니다.',
  'kasl.privacyProvisions.round.recipientLink': '제공받는 자 목록의 항목 보기',
  'kasl.privacyProvisions.scope.rule.unlisted':
    '이 항목은 기록 밖의 사람에게 제공하므로 원본 명단을 확인하는 방식만 사용할 수 있습니다.',
  'kasl.privacyProvisions.scope.rule.consent':
    '이 항목은 회원의 동의가 근거이므로 {kind} 중 제공한 날에 동의한 사람만 담깁니다. 원본 명단 방식은 사용할 수 없습니다.',
  'kasl.privacyProvisions.scope.rule.kind': '이 항목은 {kind}에게만 제공합니다.',
  'kasl.privacyProvisions.field.legalBasisNote': '근거 조문',
  'kasl.privacyProvisions.field.legalBasisNote.help':
    '근거가 된 법률과 조문을 입력합니다. 임의제출이거나 다른 법률의 특별한 규정이 근거이면 꼭 입력합니다.',
  'kasl.privacyProvisions.field.legalBasisNote.required':
    '근거 조문을 입력해 주세요. 임의제출이거나 다른 법률의 특별한 규정이 근거이면 꼭 입력합니다.',
  'kasl.privacyProvisions.field.items': '항목과 범위',
  'kasl.privacyProvisions.field.items.help':
    '어떤 개인정보를 얼마나 이용·제공했는지 입력합니다. 대장에는 항목과 범위만 기재하므로 개인정보 자체는 입력하지 않습니다. 예: 2026년 1월에 가입한 회원 3명의 성명과 이메일',
  'kasl.privacyProvisions.field.items.required': '이용·제공한 항목과 범위를 입력해 주세요.',
  'kasl.privacyProvisions.field.providedOn': '제공(이용)한 날',
  'kasl.privacyProvisions.field.providedOn.help':
    '대장에 남는 날짜입니다. 실제로 제공하거나 이용한 날을 입력합니다.',
  'kasl.privacyProvisions.field.providedOn.required':
    '제공(이용)한 날을 오늘이거나 그 전의 날로 입력해 주세요.',
  'kasl.privacyProvisions.field.periodNote': '주기·기간',
  'kasl.privacyProvisions.field.periodNote.help':
    '여러 번이나 정기적으로 제공하면 그 주기와 기간을 입력합니다.',
  'kasl.privacyProvisions.field.form': '제공 형태',
  'kasl.privacyProvisions.field.form.help':
    '문서, 파일, 열람 등 어떤 형태로 제공했는지 입력합니다.',
  'kasl.privacyProvisions.field.limitationRequest': '받는 자에게 요청한 제한·안전 조치',
  'kasl.privacyProvisions.field.limitationRequest.help':
    '제3자에게 제공할 때는 받는 자에게 이용 목적·방법을 제한하거나 안전성 확보에 필요한 조치를 하도록 문서로 요청해야 합니다. 요청한 내용과 방법을 입력합니다. 예: 요청한 목적으로만 사용하고 끝나면 파기하도록 공문으로 요청함',
  'kasl.privacyProvisions.field.limitationRequest.help.basis.article': '제18조 ⑤',
  'kasl.privacyProvisions.field.limitationRequest.help.basis.summary':
    '목적 외로 제3자에게 제공하면 제공받는 자에게 이용 목적·방법 등을 제한하거나 안전성 확보에 필요한 조치를 마련하도록 요청해야 합니다.',
  'kasl.privacyProvisions.field.limitationRequest.warrant':
    '영장에 따른 제공은 개인정보처리자가 제공하기로 정한 것이 아니어서 입력하지 않아도 됩니다. 요청한 것이 있으면 입력합니다. 예: 수사가 끝나면 파기하도록 요청함',
  'kasl.privacyProvisions.field.limitationRequest.required':
    '받는 자에게 요청한 이용 제한이나 안전성 확보 조치를 입력해 주세요(「개인정보 보호법」 제18조 제5항).',
  'kasl.privacyProvisions.field.visibility': '본인이 열람을 요구할 때 표시 여부',
  'kasl.privacyProvisions.field.visibility.help':
    '본인이 열람을 요구하면 "제3자 제공 현황"에 이 제공을 표시할지 선택합니다. 법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
  'kasl.privacyProvisions.field.visibility.help.more':
    '법은 수사기관에 제공한 사실을 열람에서 제외해도 되는지 정하지 않았습니다. 통신사의 사례에서 법원은, 비밀유지를 정한 규정이 없으면 공개를 거부한 것을 위법하다고 보았고, 비밀유지 규정이 있으면 거부를 허용했습니다.',
  'kasl.privacyProvisions.field.hiddenBasis': '숨기는 법적 근거',
  'kasl.privacyProvisions.field.hiddenBasis.help':
    '비밀유지를 정한 법률과 조문을 입력합니다. 근거 없이 숨기면 열람권을 침해할 수 있습니다. 예: ○○법 제○조 제○항(비밀유지 의무)',
  'kasl.privacyProvisions.field.hiddenBasis.required': '숨기는 법적 근거를 입력해 주세요.',
  'kasl.privacyProvisions.field.choiceReason': '선택한 사유',
  'kasl.privacyProvisions.field.choiceReason.required':
    '그렇게 선택한 사유를 입력해 주세요. 감사 로그에 남습니다.',

  'kasl.privacyProvisions.new.help':
    '요청을 받아 처리할 때마다 기록합니다. "(필수)"가 붙은 항목은 정보주체의 열람 요구에 답하거나 법에 맞게 제공했는지 확인하는 데 필요해 비워 둘 수 없습니다. 각 항목의 설명에 입력받는 이유를 함께 안내합니다.',
  'kasl.privacyProvisions.save.new': '대장에 기록',
  'kasl.privacyProvisions.save.edit': '수정 내용 저장',
  'kasl.privacyProvisions.saved.new': '제공 기록 {id}번을 대장에 기록했습니다.',
  'kasl.privacyProvisions.saved.edit': '제공 기록 {id}번을 수정했습니다.',
  'kasl.privacyProvisions.notFound.title': '제공 기록을 찾을 수 없습니다',
  'kasl.privacyProvisions.notFound.body': '주소를 확인하거나 대장에서 다시 선택해 주세요.',
  'kasl.privacyProvisions.detail.created': '{name}이(가) {at}에 기록했습니다.',
  'kasl.privacyProvisions.detail.updated': '{name}이(가) {at}에 마지막으로 수정했습니다.',
  'kasl.privacyProvisions.record.title': '대장에 기록한 내용',
  'kasl.privacyProvisions.edit.action': '수정',
  'kasl.privacyProvisions.edit.page': '제공 기록 {id}번 수정',
  'kasl.privacyProvisions.edit.document': '제공 기록 수정',
  'kasl.privacyProvisions.hold.title': '법적 보류에 이어진 기록입니다',
  'kasl.privacyProvisions.hold.body':
    '법적 보류 {id}번에서 제공한 자료입니다. 보류를 해제하거나 보류가 만료되기 전에는 이 기록은 파기되지 않습니다.',
  'kasl.privacyProvisions.hold.link': '법적 보류 화면으로',

  'kasl.privacyProvisions.export.help':
    '선택한 기간에 기록한 내역을 대장 서식의 항목대로 CSV 파일(엑셀로 열 수 있는 표 파일)에 담습니다. 대상 정보주체는 선택한 방법과 인원만 담깁니다. 한 번에 1년까지 다운로드할 수 있고, 다운로드한 사실은 사유와 함께 감사 로그에 남습니다.',
  'kasl.privacyProvisions.export.action': '대장 다운로드',
  'kasl.privacyProvisions.column.subjects': '대상 정보주체',
  'kasl.privacyProvisions.field.reason': '수정 사유',
  'kasl.privacyProvisions.field.reason.help':
    '무엇을 왜 수정하는지 입력합니다. 감사 로그에 남습니다.',
  'kasl.privacyProvisions.field.reason.required':
    '수정 사유를 입력해 주세요. 감사 로그에 남습니다.',

  'kasl.privacyProvisions.scope.title': '대상 정보주체',
  'kasl.privacyProvisions.scope.help':
    '어떤 정보주체의 개인정보를 제공했는지 기록합니다. 정보주체가 열람을 요구하면 이 기록으로 제3자 제공 현황에 답합니다.',
  'kasl.privacyProvisions.scope.help.more':
    '회원과 폼 제출자처럼 종류가 다르거나 선택하는 방법이 다르면 [대상 정보주체 추가]로 나눠 기록합니다. 이 사이트에 기록이 없는 사람(종이 명부, 다른 시스템)은 이름·연락처 대신 원본 명단이 있는 곳을 기록합니다. 처리 위탁(수탁자에게 맡긴 것)은 제3자 제공이 아니므로 여기에 기록하지 않습니다.',
  'kasl.privacyProvisions.scope.detail.help':
    '정보주체가 열람을 요구하면 이 명단에 있는 사람에게 이 제공이 표시됩니다. 원천 기록이 파기된 사람은 명단에서 제외되고 인원만 남습니다.',
  'kasl.privacyProvisions.scope.none': '기록한 대상 정보주체가 없습니다.',
  'kasl.privacyProvisions.scope.required': '대상 정보주체를 하나 이상 추가해 주세요.',
  'kasl.privacyProvisions.scope.limit': '대상 정보주체는 {max}개까지 추가할 수 있습니다.',
  'kasl.privacyProvisions.scope.add': '대상 정보주체 추가',
  'kasl.privacyProvisions.scope.name': '대상 정보주체 {n}',
  'kasl.privacyProvisions.scope.heading': '대상 정보주체 {n}: {method}',
  'kasl.privacyProvisions.scope.remove': '대상 정보주체 {n} 제거',
  'kasl.privacyProvisions.scope.method': '선택하는 방법',
  'kasl.privacyProvisions.scope.method.PICKED': '선택한 사람',
  'kasl.privacyProvisions.scope.method.PICKED.help':
    '몇 명을 특정해 제공했습니다. 찾아 선택합니다.',
  'kasl.privacyProvisions.scope.method.GROUP': '묶음',
  'kasl.privacyProvisions.scope.method.GROUP.help':
    '전체나 조건에 맞는 사람 모두를 제공했습니다. 명단 기준일에 해당하는 사람의 명단을 저장하며, 그 뒤에 해당하는 사람이 달라져도 저장한 명단은 변경되지 않습니다.',
  'kasl.privacyProvisions.scope.method.UNLISTED': '사이트 기록 밖의 사람',
  'kasl.privacyProvisions.scope.method.UNLISTED.help':
    '종이 명부나 다른 시스템처럼 이 사이트에 기록이 없는 사람입니다.',
  'kasl.privacyProvisions.scope.kind': '정보주체 종류',
  'kasl.privacyProvisions.scope.kind.help':
    '회원, 폼 제출처럼 어떤 기록의 정보주체인지 선택합니다.',
  'kasl.privacyProvisions.scope.kind.choose': '선택',
  'kasl.privacyProvisions.scope.kind.required': '정보주체 종류를 선택해 주세요.',
  'kasl.privacyProvisions.scope.picked': '개인정보가 제공된 사람',
  'kasl.privacyProvisions.scope.picked.help':
    '{kind}에서 이번에 개인정보가 제공된 사람을 찾아서 선택합니다.',
  'kasl.privacyProvisions.scope.picked.required':
    '개인정보가 제공된 사람을 한 명 이상 선택해 주세요.',
  'kasl.privacyProvisions.scope.condition': '조건',
  'kasl.privacyProvisions.scope.confirm': '이 {count}명의 정보를 제공했습니다',
  'kasl.privacyProvisions.scope.confirm.help':
    '{summary}. 인원이 맞는지 확인합니다. 확인한 명단이 고정됩니다.',
  'kasl.privacyProvisions.scope.confirm.required':
    '인원을 미리 보고, 그 인원의 정보를 제공했는지 확인해 주세요.',
  'kasl.privacyProvisions.scope.countChanged':
    '확인한 뒤에 명단이 변경되었습니다. 인원을 다시 미리 보고 확인해 주세요.',
  'kasl.privacyProvisions.scope.group.fixed':
    '묶음의 조건과 명단은 여기서 수정하지 않습니다. 잘못 기록했으면 위의 대상 정보주체에서 명단을 다시 만듭니다.',
  'kasl.privacyProvisions.scope.description': '누구인지',
  'kasl.privacyProvisions.scope.description.help':
    '어떤 사람들인지 설명을 입력합니다. 이름·연락처는 입력하지 않습니다.',
  'kasl.privacyProvisions.scope.description.required': '누구인지 설명을 입력해 주세요.',
  'kasl.privacyProvisions.scope.sourceLocation': '원본 명단이 있는 곳',
  'kasl.privacyProvisions.scope.sourceLocation.help':
    '원본 명단을 보관하는 곳을 입력합니다. 정보주체가 열람을 요구하면 이 원본에 그 사람이 있는지 확인합니다.',
  'kasl.privacyProvisions.scope.sourceLocation.required':
    '원본 명단이 있는 곳을 입력해 주세요. 열람 요구에 답할 때 확인할 곳입니다.',
  'kasl.privacyProvisions.scope.approxCount': '대략의 인원',
  'kasl.privacyProvisions.scope.approxCount.help': '알면 숫자로 입력합니다.',
  'kasl.privacyProvisions.scope.approxCount.invalid':
    '대략의 인원은 0 이상의 숫자로 입력해 주세요.',
  'kasl.privacyProvisions.scope.people': '인원',
  'kasl.privacyProvisions.scope.count': '등록 당시 {atRecord}명 · 지금 {now}명',
  'kasl.privacyProvisions.scope.count.gone': '(파기 {gone}명)',
  'kasl.privacyProvisions.scope.count.approx': '대략 {count}명',
  'kasl.privacyProvisions.scope.count.unknown': '인원을 기록하지 않음',
  'kasl.privacyProvisions.scope.line.PICKED': '{kind} {count}명',
  'kasl.privacyProvisions.scope.line.GROUP': '{summary}: {count}명',
  'kasl.privacyProvisions.scope.line.UNLISTED': '사이트 기록 밖의 사람',

  'kasl.privacyProvisions.rebuild.action': '대상 정보주체 {n}의 명단 다시 만들기',
  'kasl.privacyProvisions.rebuild.title': '명단 다시 만들기',
  'kasl.privacyProvisions.rebuild.help':
    '지금 명단({summary})을 잘못 만들었으면 같은 조건이나 새 조건과 새 기준일로 다시 만듭니다. 옛 인원과 새 인원이 감사 로그에 남습니다.',
  'kasl.privacyProvisions.rebuild.reason.help':
    '왜 다시 만드는지 입력합니다. 감사 로그에 남습니다.',
  'kasl.privacyProvisions.rebuild.submit': '명단 다시 만들기',
  'kasl.privacyProvisions.rebuild.noKind':
    '이 정보주체 종류를 지금은 사용할 수 없어 명단을 다시 만들 수 없습니다.',
  'kasl.privacyProvisions.rebuild.done': '명단을 다시 만들었습니다. 지금 {count}명입니다.',

  'kasl.privacyProvisions.series.title': '정기 제공의 회차',
  'kasl.privacyProvisions.series.help':
    '정기적으로 제공하면 회차마다 따로 기록합니다. 회차마다 대상이 다르고, 정보주체가 열람을 요구하면 그 사람이 포함된 회차만 표시됩니다.',
  'kasl.privacyProvisions.series.list': '이 제공의 회차',
  'kasl.privacyProvisions.series.item': '제공 기록 {id}번 ({on})',
  'kasl.privacyProvisions.series.current': '(이 기록)',
  'kasl.privacyProvisions.next.action': '이 기록으로 다음 회차 기록',
  'kasl.privacyProvisions.next.title': '제공 기록 {id}번의 다음 회차를 기록합니다',
  'kasl.privacyProvisions.next.body':
    '받는 곳, 목적, 근거, 항목, 제한 요청, 대상 정보주체를 복사했습니다. 제공한 날과 묶음의 명단 기준일을 새로 입력하고 인원을 다시 확인합니다.',

  'kasl.provisionRecipients.title': '제공받는 자 목록',
  'kasl.provisionRecipients.new': '제공받는 자 등록',
  'kasl.provisionRecipients.description':
    '정해진 곳에 개인정보를 되풀이해 제공하면 여기에 등록합니다. 등록한 항목은 대장의 회차, 회원 동의 항목, 열람 답변에 사용합니다.',
  'kasl.provisionRecipients.description.more':
    '수사기관의 요청이나 한 번뿐인 목적 외 이용·제공은 목록에 등록하지 않고 제공 기록에 바로 기재합니다.',
  'kasl.provisionRecipients.description.basis.article': '제17조 ①',
  'kasl.provisionRecipients.description.basis.summary':
    '정보주체의 동의를 받은 경우, 또는 법률의 특별한 규정 등으로 개인정보를 수집한 목적 범위에서 제공하는 경우에 개인정보를 제3자에게 제공할 수 있습니다.',
  'kasl.provisionRecipients.list.caption': '제공받는 자 목록',
  'kasl.provisionRecipients.list.summary': '모두 {total}곳.',
  'kasl.provisionRecipients.list.empty': '아직 등록한 제공받는 자가 없습니다.',
  'kasl.provisionRecipients.column.period': '기간',
  'kasl.provisionRecipients.column.rounds': '대장 회차',
  'kasl.provisionRecipients.column.revision': '버전',
  'kasl.provisionRecipients.period.active': '{from}부터 제공 중',
  'kasl.provisionRecipients.period.ended': '{from}부터 {to}까지(끝남)',
  'kasl.provisionRecipients.rounds': '{count}회',
  'kasl.provisionRecipients.revision': '버전 {revision}',

  'kasl.provisionRecipients.field.thirdParty.short': '제3자 확인',
  'kasl.provisionRecipients.field.thirdParty': '받는 곳이 수탁자가 아니라 제3자임을 확인했습니다',
  'kasl.provisionRecipients.field.thirdParty.help':
    '우리 업무를 맡겨 처리하게 하는 곳은 수탁자라서 이 목록이 아니라 처리방침의 위탁 사항에 기재합니다. 받는 곳이 제3자인지 확인한 뒤 체크합니다.',
  'kasl.provisionRecipients.field.thirdParty.help.more':
    '대법원은 위탁을 위탁자 본인의 업무 처리와 이익을 위하여 개인정보가 이전되는 경우로 보았습니다(2016도13263). 받는 곳의 업무와 이익을 위해 넘기면 제3자 제공입니다.',
  'kasl.provisionRecipients.field.thirdParty.help.basis.article': '제7조 ②',
  'kasl.provisionRecipients.field.thirdParty.help.basis.summary':
    '「개인정보 보호법」 제17조의 제3자는 정보주체와 개인정보처리자를 제외한 모든 자이고, 정보주체의 대리인과 수탁자는 제외합니다.',
  'kasl.provisionRecipients.field.thirdParty.required':
    '받는 곳이 수탁자가 아니라 제3자인지 확인해 주세요.',
  'kasl.provisionRecipients.field.name': '제공받는 자',
  'kasl.provisionRecipients.field.name.help': '제공받는 기관이나 회사의 이름을 입력합니다.',
  'kasl.provisionRecipients.field.name.help.more':
    '정보주체가 알아볼 수 있게 정식 이름을 입력합니다. 받는 곳이 여럿이면 곳마다 따로 등록합니다.',
  'kasl.provisionRecipients.field.name.required': '제공받는 자를 입력해 주세요.',
  'kasl.provisionRecipients.field.contact': '제공받는 자의 연락처',
  'kasl.provisionRecipients.field.contact.help':
    '정보주체가 문의할 수 있는 부서, 전화번호, 이메일 등을 입력합니다. 동의를 받는 제공이면 꼭 입력합니다.',
  'kasl.provisionRecipients.field.contact.required': '제공받는 자의 연락처를 입력해 주세요.',
  'kasl.provisionRecipients.field.purpose': '제공받는 자의 이용 목적',
  'kasl.provisionRecipients.field.purpose.help':
    '받는 곳이 그 정보를 무엇에 이용하는지 입력합니다. 처리방침 초안에, 회원 동의로 제공하면 동의 안내에도 그대로 들어갑니다. 예: 공동으로 여는 행사의 참가자 확인과 일정 안내',
  'kasl.provisionRecipients.field.purpose.required': '제공받는 자의 이용 목적을 입력해 주세요.',
  'kasl.provisionRecipients.field.items': '제공하는 항목',
  'kasl.provisionRecipients.field.items.help':
    '제공하는 개인정보의 항목 이름을 "등"으로 줄이지 않고 빠짐없이 입력합니다. 처리방침 초안에, 회원 동의로 제공하면 동의 안내에도 그대로 들어갑니다. 예: 성명, 전화번호, 이메일',
  'kasl.provisionRecipients.field.items.required': '제공하는 항목을 입력해 주세요.',
  'kasl.provisionRecipients.field.recipientRetention': '제공받는 자의 보유·이용 기간',
  'kasl.provisionRecipients.field.recipientRetention.help':
    '받는 곳이 정보를 언제까지 보유하고 이용하는지 입력합니다. 동의를 받는 제공이면 꼭 입력합니다. 처리방침 초안과 회원 동의 안내에 그대로 들어갑니다. 예: 행사가 끝난 날부터 3개월까지',
  'kasl.provisionRecipients.field.recipientRetention.required':
    '제공받는 자의 보유·이용 기간을 입력해 주세요.',
  'kasl.provisionRecipients.field.basisArticle': '제공의 근거',
  'kasl.provisionRecipients.field.basisArticle.help':
    '이 제공이 따르는 「개인정보 보호법」의 조문을 선택합니다. 등록한 뒤에는 변경할 수 없습니다.',
  'kasl.provisionRecipients.field.basisArticle.help.more':
    '처음 수집한 목적 안의 제공은 「개인정보 보호법」 제17조, 목적 외의 제공은 같은 법 제18조 제2항이 근거입니다. 수사기관의 요청은 이 목록이 아니라 제공 기록에 기재합니다.',
  'kasl.provisionRecipients.field.basisArticle.help.basis.article': '제17조 ①·④, 제18조 ②',
  'kasl.provisionRecipients.field.basisArticle.help.basis.summary':
    '동의를 받았거나 법률의 특별한 규정 등으로 모은 목적 범위이면 제공할 수 있고, 수집 목적과 합리적으로 관련된 범위에서는 동의 없이 제공할 수 있습니다. 목적 외 제공은 제18조 제2항 각 호의 경우에만 할 수 있습니다.',
  'kasl.provisionRecipients.article.A17_1_1': '제17조 제1항 제1호: 정보주체의 동의',
  'kasl.provisionRecipients.article.A17_1_1.help':
    '받는 자, 목적, 항목, 기간, 거부할 권리와 불이익을 알리고 동의를 받아 제공합니다.',
  'kasl.provisionRecipients.article.A17_1_2': '제17조 제1항 제2호: 수집한 목적 범위의 제공',
  'kasl.provisionRecipients.article.A17_1_2.help':
    '법률의 특별한 규정 등 동의 없이 모은 정보를 그 목적 범위에서 제공합니다.',
  'kasl.provisionRecipients.article.A17_4': '제17조 제4항: 수집 목적과 합리적으로 관련된 제공',
  'kasl.provisionRecipients.article.A17_4.help':
    '동의 없이 제공하므로 네 가지 고려 사항을 판단한 내용을 입력합니다.',
  'kasl.provisionRecipients.article.A18_2': '제18조 제2항: 목적 외 제공',
  'kasl.provisionRecipients.article.A18_2.help':
    '처음 수집한 목적 외로 정해진 곳에 되풀이해 제공합니다. 해당하는 호를 선택합니다.',
  'kasl.provisionRecipients.fixed.help':
    '등록한 뒤에는 변경할 수 없습니다. 변경하려면 이 항목을 끝내고 새로 등록합니다.',
  'kasl.provisionRecipients.field.consentSource': '동의를 받는 곳',
  'kasl.provisionRecipients.field.consentSource.help':
    '정보주체에게 어디서 동의를 받는지 선택합니다.',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM': '회원 가입과 내 정보의 동의 항목',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM.help':
    '저장하면 회원 동의 항목이 만들어집니다. 다음 가입부터 표시되고, 가입한 회원은 내 정보에서 동의할 수 있습니다.',
  'kasl.provisionRecipients.consentSource.MEMBER_ITEM.unavailable':
    '이 사이트는 회원 기능을 사용하지 않아 선택할 수 없습니다.',
  'kasl.provisionRecipients.consentSource.OUTSIDE': '그 밖의 곳(서면, 다른 시스템 등)',
  'kasl.provisionRecipients.consentSource.OUTSIDE.help':
    '이 사이트 밖에서 받은 동의입니다. 받은 곳과 동의 기록을 보관하는 곳을 입력합니다.',
  'kasl.provisionRecipients.field.consentOutsideNote': '동의를 받은 곳과 기록을 보관하는 곳',
  'kasl.provisionRecipients.field.consentOutsideNote.help':
    '동의서 양식이나 시스템의 이름, 동의 기록을 보관하는 곳을 입력합니다. 정보주체가 열람을 요구하면 그 사람이 동의했는지 이 기록으로 확인합니다.',
  'kasl.provisionRecipients.field.consentOutsideNote.required':
    '동의를 받은 곳과 기록을 보관하는 곳을 입력해 주세요.',
  'kasl.provisionRecipients.field.refusal': '동의를 거부할 때의 불이익',
  'kasl.provisionRecipients.field.refusal.help':
    '동의를 받을 때 정보주체에게 동의를 거부할 수 있다는 것과, 거부하면 불이익이 있을 때 그 내용을 알려야 합니다. 불이익이 있는지 선택합니다.',
  'kasl.provisionRecipients.field.refusal.help.basis.article': '제17조 ② 제5호',
  'kasl.provisionRecipients.field.refusal.help.basis.summary':
    '동의를 받을 때는 동의를 거부할 권리가 있다는 사실과, 동의 거부에 따른 불이익이 있으면 그 내용을 알려야 합니다.',
  'kasl.provisionRecipients.refusal.NONE': '거부해도 불이익이 없음',
  'kasl.provisionRecipients.refusal.EXISTS': '거부하면 불이익이 있음',
  'kasl.provisionRecipients.field.refusalDisadvantage': '불이익의 내용',
  'kasl.provisionRecipients.field.refusalDisadvantage.help':
    '정보주체가 동의하지 않으면 이용할 수 없는 것만 입력합니다. 회원 동의로 제공하면 동의 안내에 그대로 표시됩니다. 예: 공동으로 여는 행사에 신청할 수 없음',
  'kasl.provisionRecipients.field.refusalDisadvantage.required': '불이익의 내용을 입력해 주세요.',
  'kasl.provisionRecipients.contract':
    '계약을 이행하려고 모은 정보는 이 근거로 제3자에게 제공할 수 없어 그 호는 선택할 수 없습니다. 제공하려면 정보주체의 동의를 받습니다.',
  'kasl.provisionRecipients.field.basisItem.A17_1_2': '처음 그 정보를 모은 근거',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help':
    '이 근거로는 아래에 있는 「개인정보 보호법」의 호에 따라 모은 정보만 그 목적 범위에서 제공할 수 있습니다. 해당하는 호를 선택합니다. 제3호(공공기관의 소관 업무)는 공공기관에만 적용되어 목록에 없습니다.',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help.basis.article': '제17조 ① 제2호',
  'kasl.provisionRecipients.field.basisItem.A17_1_2.help.basis.summary':
    '제15조 제1항 제2호, 제3호, 제5호부터 제7호까지에 따라 개인정보를 수집한 목적 범위에서 제공할 수 있습니다.',
  'kasl.provisionRecipients.field.basisItem.A18_2': '목적 외 제공의 호',
  'kasl.provisionRecipients.field.basisItem.A18_2.help':
    '해당하는 호를 선택합니다. 제5호부터 제9호까지는 공공기관에만 적용되어 목록에 없습니다.',
  'kasl.provisionRecipients.field.basisItem.A18_2.help.basis.article': '제18조 ②',
  'kasl.provisionRecipients.field.basisItem.A18_2.help.basis.summary':
    '정보주체 또는 제3자의 이익을 부당하게 침해할 우려가 있을 때를 제외하고, 각 호에 해당하면 목적 외로 제공할 수 있습니다. 제5호부터 제9호까지는 공공기관의 경우로 한정합니다.',
  'kasl.provisionRecipients.field.basisItem.required': '해당하는 호를 선택해 주세요.',
  'kasl.provisionRecipients.separateConsent.subject': '별도 동의',
  'kasl.provisionRecipients.separateConsent':
    '목적 외 제공의 동의는 다른 동의와 구분해 받고, 받는 자, 목적, 항목, 기간, 거부할 권리와 불이익을 정보주체에게 알려야 합니다.',
  'kasl.provisionRecipients.separateConsent.basis.article': '제18조 ③',
  'kasl.provisionRecipients.separateConsent.basis.summary':
    '별도의 동의를 받을 때는 제공받는 자, 이용 목적, 항목, 보유 및 이용 기간, 동의를 거부할 권리와 불이익을 알려야 합니다.',
  'kasl.provisionRecipients.field.legalBasisNote.help':
    '근거가 된 법률의 이름과 조·항을 입력합니다. 처리방침 초안의 근거에 그대로 들어갑니다. 예: ○○법 제○조 제○항',
  'kasl.provisionRecipients.judgement.subject': '판단 기록',
  'kasl.provisionRecipients.judgement.A17_4.help':
    '동의 없이 제공하려면 아래 네 가지를 고려해야 합니다. 각각 어떻게 판단했는지 입력합니다.',
  'kasl.provisionRecipients.judgement.A17_4.basis.article': '제14조의2 ①',
  'kasl.provisionRecipients.judgement.A17_4.basis.summary':
    '수집 목적과의 관련성, 예측 가능성, 정보주체의 이익을 부당하게 침해하는지, 가명처리·암호화 등 안전성 확보 조치를 고려해야 합니다.',
  'kasl.provisionRecipients.judgement.legitimate.help':
    '정당한 이익을 위해 모은 정보입니다. 그 이익이 정보주체의 권리보다 명백하게 우선한다고 판단한 이유를 입력합니다.',
  'kasl.provisionRecipients.judgement.legitimate.basis.article': '제15조 ① 제6호',
  'kasl.provisionRecipients.judgement.legitimate.basis.summary':
    '개인정보처리자의 정당한 이익을 달성하기 위해 필요하고 명백하게 정보주체의 권리보다 우선하는 경우로, 상당한 관련이 있고 합리적인 범위를 넘지 않아야 합니다.',
  'kasl.provisionRecipients.judgement.required': '{field} 항목을 입력해 주세요.',
  'kasl.provisionRecipients.continuousCheck.subject': '계속 제공',
  'kasl.provisionRecipients.continuousCheck':
    '동의 없는 제공이 계속되면 판단 기준을 처리방침에 공개하고, 개인정보 보호책임자가 그 기준대로 제공하는지 점검해야 합니다.',
  'kasl.provisionRecipients.continuousCheck.basis.article': '제14조의2 ②',
  'kasl.provisionRecipients.continuousCheck.basis.summary':
    '추가적인 제공이 지속적으로 발생하면 고려사항의 판단 기준을 처리방침에 공개하고, 보호책임자가 그 기준에 따라 제공하는지 점검해야 합니다.',
  'kasl.provisionRecipients.field.basisReason': '이 근거를 선택한 사유',
  'kasl.provisionRecipients.field.basisReason.help':
    '법령에 정해진 기준이 없어 직접 정하는 항목입니다. 이 제공이 선택한 근거에 맞는다고 판단한 이유를 입력합니다. 예: 신청할 때 이 제공만 따로 동의를 받음',
  'kasl.provisionRecipients.field.deliveryReason.help':
    '법령에 정해진 기준이 없어 직접 정하는 항목입니다. 그 방식으로 제공하는 이유를 입력합니다. 예: 행사가 있을 때마다 명단을 한 번 보냄',
  'kasl.provisionRecipients.field.basisReason.help.more':
    '이 제공이 왜 그 근거에 해당한다고 보았는지 입력해 두면, 정보주체가 열람을 요구하거나 감독 기관이 점검할 때 설명할 수 있습니다.',
  'kasl.provisionRecipients.field.basisReason.required': '이 근거를 선택한 사유를 입력해 주세요.',
  'kasl.provisionRecipients.field.subjectType': '개인정보가 제공되는 사람의 종류',
  'kasl.provisionRecipients.field.subjectType.help':
    '누구의 개인정보를 제공하는지 선택합니다. 대장 회차에는 이 종류의 사람만 담을 수 있습니다.',
  'kasl.provisionRecipients.field.subjectType.consent':
    '회원 동의 항목으로 동의를 받으려면 회원 동의 항목을 설정할 수 있는 종류를 선택해 주세요.',
  'kasl.provisionRecipients.subjectType.UNLISTED': '사이트 기록 밖의 사람',
  'kasl.provisionRecipients.subjectType.UNLISTED.help':
    '이 사이트에 기록이 없는 사람입니다. 회차에는 원본 명단이 있는 곳만 입력합니다.',
  'kasl.provisionRecipients.field.delivery': '제공 방식',
  'kasl.provisionRecipients.field.delivery.help':
    '회차마다 제공하는지, 정해진 기간 동안 계속 제공하는지 선택합니다.',
  'kasl.provisionRecipients.field.delivery.help.more':
    '계속 제공하면 정보주체의 열람에 기간으로 표시되고, 대장 회차는 따로 입력할 일이 있을 때만 입력합니다. 법령에 정해진 기준이 없어 사유를 함께 입력합니다.',
  'kasl.provisionRecipients.delivery.PER_ROUND': '회차마다 제공',
  'kasl.provisionRecipients.delivery.PER_ROUND.help':
    '제공할 때마다 대장에 회차를 기재하고, 열람에는 회차마다 표시됩니다.',
  'kasl.provisionRecipients.delivery.CONTINUOUS': '계속 제공',
  'kasl.provisionRecipients.delivery.CONTINUOUS.help':
    '시스템 연계처럼 기간 동안 계속 제공합니다. 열람에는 제공한 기간으로 표시됩니다.',
  'kasl.provisionRecipients.field.deliveryReason': '제공 방식을 선택한 사유',
  'kasl.provisionRecipients.field.deliveryReason.required':
    '제공 방식을 선택한 사유를 입력해 주세요.',
  'kasl.provisionRecipients.field.overseas': '국외 제공',
  'kasl.provisionRecipients.field.overseas.help':
    '받는 곳이 국외에 있거나 국외에서 조회하면 국외 이전입니다. 해당하는지 선택합니다.',
  'kasl.provisionRecipients.field.overseas.help.basis.article': '제28조의8 ①',
  'kasl.provisionRecipients.field.overseas.help.basis.summary':
    '개인정보를 국외로 제공(조회되는 경우를 포함)하려면 국외 이전에 관한 별도의 동의 등 각 호의 어느 하나에 해당해야 합니다.',
  'kasl.provisionRecipients.overseas.NO': '국외로 제공하지 않음',
  'kasl.provisionRecipients.overseas.YES': '국외로 제공함',
  'kasl.provisionRecipients.field.visibility.help':
    '본인이 열람을 요구하면 이 제공을 표시할지 선택합니다. 숨기면 근거를 입력합니다.',
  'kasl.provisionRecipients.field.startedOn': '제공 시작일',
  'kasl.provisionRecipients.field.startedOn.help':
    '처음 제공하는 날을 입력합니다. 대장 회차는 이날부터 입력할 수 있습니다.',
  'kasl.provisionRecipients.field.startedOn.required': '제공 시작일을 입력해 주세요.',
  'kasl.provisionRecipients.field.reason.help':
    '수정하는 사유를 입력합니다. 수정하면 버전이 올라가고, 이미 입력한 회차는 그때의 버전을 그대로 가집니다.',
  'kasl.provisionRecipients.save.new': '등록',
  'kasl.provisionRecipients.save.edit': '수정 내용 저장',
  'kasl.provisionRecipients.saved.new': '{name}을(를) 제공받는 자 목록에 등록했습니다.',
  'kasl.provisionRecipients.saved.edit': '{name} 항목을 수정했습니다.',
  'kasl.provisionRecipients.notFound.title': '제공받는 자를 찾을 수 없습니다',
  'kasl.provisionRecipients.notFound.body': '주소가 잘못되었습니다. 목록에서 다시 선택해 주세요.',
  'kasl.provisionRecipients.detail.title': '제공받는 자',
  'kasl.provisionRecipients.detail.meta':
    '버전 {revision}, 대장 회차 {rounds}회. {name}이(가) {at}에 등록했습니다.',
  'kasl.provisionRecipients.policy.title': '개인정보 처리방침에 반영해야 합니다',
  'kasl.provisionRecipients.policy.body':
    '제3자 제공에 관한 사항은 개인정보 처리방침에 기재해야 합니다. 등록하거나 수정한 내용을 처리방침에 반영합니다.',
  'kasl.provisionRecipients.policy.memberConsent':
    '다음 가입부터 동의 항목이 표시됩니다. 가입한 회원은 내 정보에서 동의할 수 있습니다.',
  'kasl.provisionRecipients.policy.link': '개인정보 처리방침 초안 작성 도우미로',
  'kasl.provisionRecipients.ended.title': '끝난 항목입니다',
  'kasl.provisionRecipients.ended.body': '{on}에 끝냈습니다. 사유: {reason}',
  'kasl.provisionRecipients.ended.summary': '등록한 내용',
  'kasl.provisionRecipients.edit.title': '수정',
  'kasl.provisionRecipients.edit.page': '{name} 수정',
  'kasl.provisionRecipients.edit.document': '제공받는 자 수정',
  'kasl.provisionRecipients.edit.help':
    '조문, 동의를 받는 곳, 개인정보가 제공되는 사람의 종류는 변경할 수 없습니다. 변경하려면 이 항목을 끝내고 새로 등록합니다.',
  'kasl.provisionRecipients.end.title': '끝내기',
  'kasl.provisionRecipients.end.help':
    '더 제공하지 않으면 끝난 날과 사유를 입력해 끝냅니다. 끝난 항목은 삭제하지 않고 열람 답변에 기간으로 남습니다.',
  'kasl.provisionRecipients.end.action': '이 항목 끝내기',
  'kasl.provisionRecipients.end.dialog':
    '{name}에 더 제공하지 않습니까? 끝낸 항목은 다시 열 수 없습니다.',
  'kasl.provisionRecipients.end.endedOn': '끝난 날',
  'kasl.provisionRecipients.end.endedOn.help': '마지막으로 제공한 날을 입력합니다.',
  'kasl.provisionRecipients.end.endedOn.invalid':
    '끝난 날은 시작일 이후이고 오늘이거나 그 전이어야 합니다.',
  'kasl.provisionRecipients.end.reason': '끝내는 사유',
  'kasl.provisionRecipients.end.reason.help': '계약 종료 등 끝내는 사유를 입력합니다.',
  'kasl.provisionRecipients.end.reason.required': '끝내는 사유를 입력해 주세요.',
  'kasl.provisionRecipients.end.done': '{name} 항목을 끝냈습니다.',

  'kasl.noticeReview.title': '통지에 포함할 제3자 제공 점검',
  'kasl.noticeReview.help':
    '{from}부터 {to}까지 대장에 기재한 제3자 제공과 그 기간에 계속 제공한 곳입니다. 통지에서 제외할 수 있는 후보는 포함할지 선택하고 사유를 입력합니다.',
  'kasl.noticeReview.help.more':
    '수사기관에 제공한 것과 법령상 의무로 제공한 것을 통지에서 제외할 수 있는지는 법이 모든 경우를 정하지 않았습니다. 포함할지 직접 정하고 사유를 남깁니다.',
  'kasl.noticeReview.help.basis.article': '제15조의3 ②·③',
  'kasl.noticeReview.help.basis.summary':
    '법률의 특별한 규정이나 법령상 의무를 지키려고 제공한 정보의 정보주체는 통지 대상에서 빠지고, 통신비밀보호법 등에 따라 제공한 정보는 통지할 정보에서 빠집니다.',
  'kasl.noticeReview.caption': '통지 기간의 제3자 제공',
  'kasl.noticeReview.summary': '{count}묶음',
  'kasl.noticeReview.empty': '이 기간에 입력한 제3자 제공이 없습니다.',
  'kasl.noticeReview.column.recipients': '제공받는 자',
  'kasl.noticeReview.column.count': '건수',
  'kasl.noticeReview.column.candidate': '통지에서 제외할 수 있는 후보',
  'kasl.noticeReview.continuous': '계속 제공',
  'kasl.noticeReview.count': '{count}건',
  'kasl.noticeReview.candidate.none': '후보 아님',
  'kasl.noticeReview.candidate.INVESTIGATION': '후보: 수사기관 제공',
  'kasl.noticeReview.candidate.INVESTIGATION.help':
    '수사기관에 제공한 것입니다. 통신비밀보호법 등에 따른 제공이면 통지할 정보에서 제외할 수 있습니다.',
  'kasl.noticeReview.candidate.LEGAL_DUTY': '후보: 법령상 의무의 제공',
  'kasl.noticeReview.candidate.LEGAL_DUTY.help':
    '법률의 특별한 규정이나 법령상 의무로 제공한 것입니다. 그 정보주체는 통지 대상에서 제외할 수 있습니다.',
  'kasl.noticeReview.group.name': '{basis}: {recipients}',
  'kasl.noticeReview.checks.legend': '후보를 통지에 포함했는지',
  'kasl.noticeReview.checks.help': '후보마다 이번 통지에 포함했는지 선택하고 사유를 입력합니다.',
  'kasl.noticeReview.checks.choose': '통지에 포함했는지 선택해 주세요.',
  'kasl.noticeReview.checks.in': '통지에 포함함',
  'kasl.noticeReview.checks.out': '통지에 포함하지 않음',
  'kasl.noticeReview.checks.reason': '{name}의 사유',
  'kasl.noticeReview.checks.reason.help':
    '포함하거나 제외한 이유를 입력합니다. 통지 기록에 함께 남습니다.',
  'kasl.noticeReview.checks.reason.required': '사유를 입력해 주세요.',
  'kasl.noticeReview.checks.required': '모든 후보에 대해 통지에 포함했는지와 사유를 입력해 주세요.',
} as const;
