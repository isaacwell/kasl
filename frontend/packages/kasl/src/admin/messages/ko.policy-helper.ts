/**
 * 초안 작성 도우미를 칸으로 나눈 화면의 문구. 질문의 칸·선택지 문구는 키 이름으로 찾는다:
 * `kasl.policy.questions.q.<질문>.f.<칸>`(칸 이름), `….f.<칸>.help`(늘 보이는 도움말), `….f.<칸>.o.<선택지>`(선택지),
 * `….f.<칸>.c.<목록의 칸>`(되풀이 목록의 칸), `….f.<칸>.o.<선택지>.help`(선택지 안내), `….f.<칸>.other.help`(직접 입력 칸),
 * `….f.<칸>.c.<목록의 칸>.help`(목록의 칸), `kasl.policy.questions.q.<질문>.reason.help`(사유 칸), 선택지의 키 뒤에 `.reason`(그 선택지를 고르면 사유 칸을 채우는 문장). 직접 입력하는 칸에는 무엇을 적는지와
 * 예를 도움말로 꼭 둔다(`test/policy-field-guides.test.ts`가 빠진 칸을 찾는다). 선택지 `other`는 공용 키를 쓴다.
 * 새 질문을 칸으로 나누면 이 파일에 문구를 더한다
 */
export const koPolicyHelper = {
  // 미리보기: 알리지 않는다(aria-live 없음). 제목으로 찾아가 읽는다
  'kasl.policy.questions.preview.title': '미리 보기: {label}',
  'kasl.policy.questions.preview.fixedCount': '이 호에 늘 들어가는 문장 {count}문단',
  'kasl.policy.questions.preview.answer': '이 답변으로 만든 문장',
  'kasl.policy.questions.preview.unanswered': '[작성 필요: {label}]',
  'kasl.policy.questions.preview.missing': '아직 정하지 않은 항목 {count}개:',
  'kasl.policy.questions.progress': '{total}개 가운데 {count}개를 답함',
  // 공용 선택지와 칸
  'kasl.policy.questions.option.other': '그 밖에(직접 입력)',
  'kasl.policy.questions.otherText': '{label}: 직접 입력',
  'kasl.policy.questions.select.none': '선택하지 않음',
  'kasl.policy.questions.trustee.empty':
    '선택할 업체가 없습니다. 수탁자 질문에 일을 맡긴 업체를 먼저 입력해 주세요.',
  'kasl.policy.questions.trustee.staleOption': '{name}(수탁자 목록에 없음)',
  'kasl.policy.questions.trustee.staleError':
    '수탁자 목록에 없는 업체입니다. 업체 이름이 변경되었거나 목록에 없으면 다시 선택해 주세요.',
  // 수탁자는 없다고, 홈페이지 운영은 맡겼다고 답했을 때의 경고
  'kasl.policy.questions.agencyMismatch.title': '수탁자와 운영 위탁의 답변이 서로 어긋납니다',
  'kasl.policy.questions.agencyMismatch.body':
    '수탁자는 없다고 하고, 홈페이지 운영은 외부에 맡겼다고 답했습니다. 이대로 두면 처리방침의 위탁 항목에는 운영 업체가 누락되고, 내부 관리계획에는 수탁자가 홈페이지를 운영한다고 기재됩니다.',
  'kasl.policy.questions.agencyMismatch.outsourced':
    '운영을 맡겼으면 수탁자 질문에 운영 업체의 이름과 맡긴 일을 입력합니다.',
  'kasl.policy.questions.agencyMismatch.outsourced.link': '수탁자 질문으로 가기',
  'kasl.policy.questions.agencyMismatch.child.body':
    '일을 맡긴 곳은 없다고 하고, 홈페이지 운영은 외부에 맡겼다고 답했습니다. 이대로 두면 아동용 안내에는 운영 업체에 맡긴 일이 누락되고, 내부 관리계획에는 수탁자가 홈페이지를 운영한다고 기재됩니다.',
  'kasl.policy.questions.agencyMismatch.child.outsourced':
    '운영을 맡겼으면 "일을 맡긴 곳" 질문에 맡긴 일을 쉬운 말로 입력합니다.',
  'kasl.policy.questions.agencyMismatch.child.outsourced.link': '"일을 맡긴 곳" 질문으로 가기',
  'kasl.policy.questions.agencyMismatch.own':
    '맡기지 않았으면 운영 위탁 질문의 답변을 "맡기지 않았습니다"로 변경합니다.',
  'kasl.policy.questions.agencyMismatch.own.link': '운영 위탁 질문으로 가기',
  'kasl.policy.questions.rows.row': '{label} {number}번째',
  'kasl.policy.questions.rows.add': '{label} 추가',
  // 되풀이 목록: 추가한 항목은 표, 추가와 수정은 대화상자
  'kasl.policy.questions.rows.named': '{row}({name})',
  'kasl.policy.questions.rows.number': '번호',
  'kasl.policy.questions.rows.status': '입력 상태',
  'kasl.policy.questions.rows.complete': '입력 완료',
  'kasl.policy.questions.rows.toWrite': '입력할 항목 있음',
  'kasl.policy.questions.rows.toFix': '수정할 항목 있음',
  'kasl.policy.questions.rows.blankCell': '입력 안 함',
  'kasl.policy.questions.rows.empty': '아직 추가한 항목이 없습니다.',
  'kasl.policy.questions.rows.emptyRequired':
    '아직 추가한 항목이 없습니다. 하나 이상 추가해 주세요.',
  'kasl.policy.questions.rows.edit': '수정',
  'kasl.policy.questions.rows.editOf': '{row} 수정',
  'kasl.policy.questions.rows.remove': '삭제',
  'kasl.policy.questions.rows.removeOf': '{row} 삭제',
  'kasl.policy.questions.rows.dialog':
    '입력한 내용은 먼저 표에 반영되고, 이 화면의 답변을 저장할 때 함께 저장됩니다. 아직 모르는 필수 항목은 비워 두고 나중에 입력해도 됩니다. 비워 둔 필수 항목은 표에 표시됩니다.',
  'kasl.policy.questions.rows.submitAdd': '표에 추가',
  'kasl.policy.questions.rows.submitEdit': '표에 반영',
  'kasl.policy.questions.rows.allBlank': '입력한 내용이 없습니다. 하나 이상 입력해 주세요.',
  'kasl.policy.questions.rows.added': '표에 추가했습니다: {row}',
  'kasl.policy.questions.rows.edited': '표에 반영했습니다: {row}',
  'kasl.policy.questions.rows.removed': '표에서 삭제했습니다: {row}',
  // 칸으로 나누지 않은 질문(근거 고르기, 수탁자인지, AI 학습 활용)의 선택지 안내
  'kasl.policy.questions.q.identity-basis.o.contract':
    '서비스를 이용하려면 본인확인이 필요할 때 (계약의 체결·이행, 제4호)',
  'kasl.policy.questions.q.identity-basis.o.contract.help':
    '본인확인을 한 회원만 사용할 수 있는 서비스가 있고, 그 서비스를 제공하려면 본인확인이 필요할 때 선택합니다.',
  'kasl.policy.questions.q.identity-basis.o.law': '법에 따라 확인해야 할 때 (법령상 의무, 제2호)',
  'kasl.policy.questions.q.identity-basis.o.law.help':
    '법에 따라 성인 확인 등을 해야 할 때 선택합니다. 개인정보보호위원회의 통합 안내서에 비슷한 예가 있습니다.',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest':
    '부정 이용을 막으려고 확인할 때 (정당한 이익, 제6호)',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest.help':
    '한 사람이 여러 번 가입하는 것 같은 부정 이용을 막으려고 확인할 때 선택합니다. 개인정보보호위원회의 통합 안내서에 비슷한 예가 있습니다.',
  'kasl.policy.questions.q.identity-basis.o.consent':
    '회원에게 동의를 받고 확인할 때 (정보주체의 동의, 제1호)',
  'kasl.policy.questions.q.identity-basis.o.consent.help':
    '본인확인을 할지 회원이 정하고, 본인확인을 하는 회원에게 동의를 따로 받는 사이트만 선택합니다. 기본 본인확인 화면은 회원에게 동의를 받지 않습니다.',
  'kasl.policy.questions.q.identity-basis.o.vital-interest':
    '생명, 신체, 재산이 급하게 위험할 때 (급박한 이익, 제5호)',
  'kasl.policy.questions.q.identity-basis.o.vital-interest.help':
    '홈페이지 운영에서는 드문 경우입니다.',
  'kasl.policy.questions.q.identity-basis.o.public-safety':
    '감염병이나 재난으로 긴급할 때 (공공의 안전과 안녕, 제7호)',
  'kasl.policy.questions.q.identity-basis.o.public-safety.help':
    '홈페이지 운영에서는 드문 경우입니다.',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest':
    '이미 관계가 있는 사람을 초대할 때 (정당한 이익, 제6호)',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest.help':
    '직원이나 단체 구성원처럼 이미 관계가 있는 사람을 초대할 때 선택합니다.',
  'kasl.policy.questions.q.invite-basis.o.contract':
    '초대받을 사람이 먼저 가입을 요청했을 때 (계약의 체결·이행, 제4호)',
  'kasl.policy.questions.q.invite-basis.o.contract.help':
    '초대받을 사람이 먼저 가입을 요청했을 때 선택합니다.',
  'kasl.policy.questions.q.invite-basis.o.consent':
    '가입을 권유하려고 초대할 때 (정보주체의 동의, 제1호)',
  'kasl.policy.questions.q.invite-basis.o.consent.help':
    '홍보나 가입 권유로 초대할 때 선택합니다. 초대 화면은 초대할 사람에게 동의를 받지 않으므로, 이메일 주소를 받을 때 그 사람에게 미리 동의를 받아 두어야 합니다.',
  'kasl.policy.questions.q.invite-basis.o.law':
    '법에 따라 회원으로 받아야 할 때 (법령상 의무, 제2호)',
  'kasl.policy.questions.q.invite-basis.o.law.help':
    '법에 따라 그 사람을 회원으로 받아야 할 때 선택합니다. 드문 경우입니다.',
  'kasl.policy.questions.q.invite-basis.o.vital-interest':
    '생명, 신체, 재산이 급하게 위험할 때 (급박한 이익, 제5호)',
  'kasl.policy.questions.q.invite-basis.o.vital-interest.help':
    '홈페이지 운영에서는 드문 경우입니다.',
  'kasl.policy.questions.q.invite-basis.o.public-safety':
    '감염병이나 재난으로 긴급할 때 (공공의 안전과 안녕, 제7호)',
  'kasl.policy.questions.q.invite-basis.o.public-safety.help':
    '홈페이지 운영에서는 드문 경우입니다.',
  'kasl.policy.questions.q.identity-trustee.o.trustee.help':
    '본인확인을 업체에 맡긴 것으로 볼 때 선택합니다. 처리방침 작성지침의 예시도 맡긴 일로 입력합니다.',
  'kasl.policy.questions.q.identity-trustee.o.not-trustee.help':
    '계약서에 업체가 본인확인기관으로서 직접 처리한다고 되어 있을 때 선택합니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.trustee.help':
    '계약서나 업체의 안내에 결제 처리를 맡긴다("위탁")고 되어 있을 때 선택합니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-trustee.help':
    '계약서나 업체의 안내에 업체가 자기 책임으로 결제 정보를 처리한다고 되어 있을 때 선택합니다. 위탁 목록에 결제대행 업체를 기재하지 않고, 구매자가 결제 화면에 입력하는 정보는 그 업체의 개인정보 처리방침에 따른다고 처리방침에 기재합니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-used.help':
    '계좌로 직접 입금받는 등 결제대행 업체를 거치지 않을 때 선택합니다. 위탁 목록에 결제대행 업체를 기재하지 않습니다.',
  'kasl.policy.questions.q.trustees.o.rows.help':
    '회원 정보가 저장되는 클라우드 서버·데이터베이스·백업 저장소, 이메일·문자 발송 업체, 서버나 사이트를 관리하는 유지보수 업체가 있을 때 선택합니다. 서버나 저장소가 해외에 있을 때는 처리방침의 "해외로 보내는 개인정보" 단계의 질문에도 답해 주세요.',
  'kasl.policy.questions.q.trustees.o.none.help':
    '개인정보를 다루는 업체가 없을 때 선택합니다. 직접 가진 서버에서 운영하거나, 업체가 서버를 설치할 장소만 제공하고 저장된 정보에 접근하거나 관여할 수 없을 때입니다.',
  'kasl.policy.questions.q.ai-training-role.o.entrustment.help':
    '처리방침의 위탁 목록에 AI 업체를 수탁자로 기재합니다.',
  'kasl.policy.questions.q.ai-training-role.o.third-party.help':
    '처리방침의 제3자 제공에 AI 업체를 제공받는 자로 기재하고, 아래에서 선택하는 법적 근거도 함께 기재합니다.',
  'kasl.policy.questions.q.ai-training-role.f.basis': '제3자 제공의 법적 근거',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.consent':
    '입력하는 사람에게 동의를 받습니다 (정보주체의 동의, 「개인정보 보호법」 제17조 제1항 제1호)',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.consent.help':
    'AI 기능을 사용하는 화면에서 AI 업체에 제공하는 것에 따로 동의를 받을 때 선택합니다.',
  'kasl.policy.questions.q.ai-training-role.f.basis.o.other':
    '그 밖의 근거(법령과 조문을 직접 입력)',
  'kasl.policy.questions.q.ai-training-role.f.basis.other.help':
    'AI 업체에 제공할 수 있는 법령과 조문을 입력합니다. 예: 개인정보 보호법 제17조 제1항 제2호',
  // 칸으로 나누지 않은 질문의 글 칸·목록의 칸(`.f.<칸>…`)과 사유 칸에 무엇을 적는지
  'kasl.policy.questions.q.identity-basis.f.text.help':
    '이 사이트에 적용되는 법령의 이름과 조문을 입력합니다. 예: 「청소년 보호법」 제16조',
  'kasl.policy.questions.q.invite-basis.f.text.help':
    '이 사이트에 적용되는 법령의 이름과 조문을 입력합니다. 예: 「○○법」 제5조 제1항',
  'kasl.policy.questions.q.identity-trustee.f.text.help':
    '계약서에 기재된 이름을 줄이지 않고 입력합니다. 예: 주식회사 ○○인증',
  'kasl.policy.questions.q.identity-trustee.providers':
    '지금 설정된 본인확인 수단: {providers}. 그 업체와 맺은 계약서에 기재된 이름을 줄이지 않고 입력합니다.',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides':
    '이 사이트가 구매자의 이름, 연락처 등을 결제대행 업체에 넘기나요?',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.help':
    '위탁이 아니면 이 사이트가 업체에 넘기는 구매자의 정보는 개인정보의 제3자 제공입니다. 누구에게 무엇을 왜 제공하는지 처리방침에 기재해야 해서 묻습니다. 결제 연동을 만든 개발자에게 확인해 주세요.',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.o.yes':
    '넘깁니다(주문자 이름, 전화번호, 이메일 등을 결제 요청에 포함합니다)',
  'kasl.policy.questions.q.payment-agent-trustee.f.provides.o.no':
    '넘기지 않습니다(구매자가 업체의 화면에 직접 입력합니다)',
  'kasl.policy.questions.q.payment-agent-trustee.f.recipient':
    '구매자의 정보를 제공받는 결제대행 업체의 법인 이름',
  'kasl.policy.questions.q.payment-agent-trustee.f.recipient.help':
    '계약서에 기재된 정식 이름을 입력합니다. 제공하는 목적과 항목, 보유 기간, 근거는 "제공받는 자 목록" 화면에 같은 이름으로 등록하면 처리방침에 들어갑니다. 업체가 둘 이상이면 쉼표로 이어 입력합니다. 예: 주식회사 ○○페이먼츠',
  'kasl.policy.questions.q.payment-agent-trustee.f.text.help':
    '계약서에 기재된 정식 이름을 입력합니다. 업체가 둘 이상이면 쉼표로 이어 모두 입력합니다. 예: 주식회사 ○○페이먼츠',
  'kasl.policy.questions.q.trustees.f.rows.c.name.help':
    '계약서에 기재된 이름을 줄이지 않고 입력합니다. 예: 주식회사 ○○호스팅',
  'kasl.policy.questions.q.trustees.f.rows.c.task.help':
    '그 업체에 맡긴 일을 입력합니다. 예: 서버 운영과 유지보수',
  'kasl.policy.questions.q.child-trustees.f.rows.c.name.help':
    '회사 이름을 입력합니다. 비워 두면 맡긴 일만 표시됩니다. 예: ○○호스팅',
  'kasl.policy.questions.q.child-trustees.f.rows.c.task.help':
    '맡긴 일을 쉬운 말로 입력합니다. 예: 홈페이지 서버 돌보기',
  // 법의 빈틈인 질문의 사유 칸을 채우는 문장(선택지마다). 고른 사람의 판단으로 적고, 앱이 모르는 사실을 단정하지 않는다
  'kasl.policy.questions.q.identity-basis.o.consent.reason':
    '본인확인을 하는 회원에게 동의를 받아 처리하는 것으로 정했습니다.',
  'kasl.policy.questions.q.identity-basis.o.law.reason':
    '입력한 법령에 따라 본인확인을 해야 한다고 판단했습니다.',
  'kasl.policy.questions.q.identity-basis.o.contract.reason':
    '회원이 이용하려는 서비스를 제공하는 데 본인확인이 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.identity-basis.o.vital-interest.reason':
    '회원이나 다른 사람의 급박한 생명, 신체, 재산의 이익을 위해 본인확인이 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.identity-basis.o.legitimate-interest.reason':
    '한 사람이 여러 번 가입하는 것 같은 부정 이용을 막는 데 본인확인이 필요하고, 그 이익이 회원의 권리보다 명백하게 우선한다고 판단했습니다.',
  'kasl.policy.questions.q.identity-basis.o.public-safety.reason':
    '공공의 안전과 안녕을 위해 긴급히 본인확인이 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.invite-basis.o.consent.reason':
    '초대할 사람에게 이메일 이용 동의를 받아 초대하는 것으로 정했습니다.',
  'kasl.policy.questions.q.invite-basis.o.law.reason':
    '입력한 법령에 따라 초대할 사람의 이메일을 처리해야 한다고 판단했습니다.',
  'kasl.policy.questions.q.invite-basis.o.contract.reason':
    '초대받을 사람이 요청한 회원 가입을 진행하는 데 이메일이 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.invite-basis.o.vital-interest.reason':
    '초대받을 사람이나 다른 사람의 급박한 생명, 신체, 재산의 이익을 위해 초대가 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.invite-basis.o.legitimate-interest.reason':
    '이미 관계가 있는 사람에게 가입을 안내하는 데 이메일이 필요하고, 그 이익이 초대받을 사람의 권리보다 명백하게 우선한다고 판단했습니다.',
  'kasl.policy.questions.q.invite-basis.o.public-safety.reason':
    '공공의 안전과 안녕을 위해 긴급히 초대가 필요하다고 판단했습니다.',
  'kasl.policy.questions.q.identity-trustee.o.trustee.reason':
    '본인확인 업무를 업체에 맡긴 것으로 판단했습니다.',
  'kasl.policy.questions.q.identity-trustee.o.not-trustee.reason':
    '업체가 본인확인기관으로서 직접 처리하는 것으로 판단했습니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.trustee.reason':
    '계약서나 업체의 안내에 따라 결제 처리를 업체에 맡긴 것으로 판단했습니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-trustee.reason':
    '계약서나 업체의 안내에 따라 업체가 자기 책임으로 결제 정보를 처리하는 것으로 판단했습니다.',
  'kasl.policy.questions.q.payment-agent-trustee.o.not-used.reason':
    '결제대행 업체를 사용하지 않습니다.',
  'kasl.policy.questions.q.ai-training-role.o.entrustment.reason':
    '업체가 우리 사이트의 일을 처리하는 데만 입력 내용을 사용하는 것으로 판단했습니다.',
  'kasl.policy.questions.q.ai-training-role.o.third-party.reason':
    '업체가 제품 개선 등 자기 이익을 위해 입력 내용을 사용하는 것으로 판단했습니다.',
  'kasl.policy.questions.q.identity-basis.reason.help':
    '왜 이 근거를 선택했는지 입력합니다. 예: 본인확인을 한 회원만 예약할 수 있으므로',
  'kasl.policy.questions.q.invite-basis.reason.help':
    '왜 이 근거를 선택했는지 입력합니다. 예: 소속 직원만 초대하므로',
  'kasl.policy.questions.q.payment-agent-trustee.reason.help':
    '예: 계약서에 결제 처리 업무를 맡긴다고 적혀 있음',
  'kasl.policy.questions.q.identity-trustee.reason.help':
    '무엇을 보고 정했는지 입력합니다. 예: 계약서에 본인확인 업무를 맡긴다고 적혀 있음',
  'kasl.policy.questions.q.ai-training-role.reason.help':
    '무엇을 보고 정했는지 입력합니다. 예: 약관에 업체의 제품 개선에 사용한다고 적혀 있음',
  // 처리방침. 선택지의 낱말은 조문과 작성지침의 작성 예시에서 왔다
  'kasl.policy.questions.q.sensitive-items.f.items': '드러나는 민감정보',
  'kasl.policy.questions.q.sensitive-items.f.items.help': '종교는 "사상·신념"에 해당합니다.',
  'kasl.policy.questions.q.sensitive-items.f.items.o.belief': '사상·신념 (종교 포함)',
  'kasl.policy.questions.q.sensitive-items.f.items.o.union': '노동조합 가입',
  'kasl.policy.questions.q.sensitive-items.f.items.o.party': '정당 가입',
  'kasl.policy.questions.q.sensitive-items.f.items.o.politics': '정치적 견해',
  'kasl.policy.questions.q.sensitive-items.f.items.o.health': '건강',
  'kasl.policy.questions.q.sensitive-items.f.items.o.sex-life': '성생활',
  'kasl.policy.questions.q.sensitive-items.f.items.other.help':
    '법이 정한 다른 민감정보를 입력합니다. 예: 인종이나 민족에 관한 정보',
  'kasl.policy.questions.q.other-processing.f.choice': '사이트 밖에서 받는 개인정보',
  'kasl.policy.questions.q.other-processing.f.choice.o.none': '없습니다',
  'kasl.policy.questions.q.other-processing.f.choice.o.rows': '있습니다',
  'kasl.policy.questions.q.other-processing.f.rows': '사이트 밖에서 받는 개인정보',
  'kasl.policy.questions.q.other-processing.f.rows.c.purpose': '처리 목적',
  'kasl.policy.questions.q.other-processing.f.rows.c.purpose.help':
    '이 개인정보로 무엇을 하는지 입력합니다. 예: 종이 신청서로 받는 행사 참가 신청의 접수와 안내',
  'kasl.policy.questions.q.other-processing.f.rows.c.items': '처리 항목',
  'kasl.policy.questions.q.other-processing.f.rows.c.items.help':
    '받는 개인정보를 쉼표로 나눠 모두 입력합니다. 예: 이름, 전화번호, 소속',
  'kasl.policy.questions.q.other-processing.f.rows.c.basis':
    '법적 근거(「개인정보 보호법」 제15조 제1항)',
  'kasl.policy.questions.q.other-processing.f.rows.c.law': '근거 법령과 조문',
  'kasl.policy.questions.q.other-processing.f.rows.c.law.help':
    '법령 이름과 조문을 입력합니다. 예: 「국세기본법」 제85조의3',
  'kasl.policy.questions.q.other-processing.f.rows.c.retention': '보유 기간',
  'kasl.policy.questions.q.other-processing.f.rows.c.retention.help':
    '언제 삭제하는지 입력합니다. 예: 행사가 끝난 날부터 30일',
  'kasl.policy.questions.q.other-processing.f.rows.o.consent':
    '동의를 받아 처리할 때 (정보주체의 동의, 제1호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.consent.help':
    '신청서에서 실제로 동의를 받고 있을 때만 선택합니다. 동의하지 않을 수도 있어야 합니다. 예: 상품이나 서비스의 홍보, 판매 권유',
  'kasl.policy.questions.q.other-processing.f.rows.o.law':
    '법에서 보관하거나 처리하라고 정했을 때 (법령상 의무, 제2호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.law.help':
    '근거가 되는 법령과 조문을 입력할 수 있을 때 선택합니다. 예: 국세기본법이나 전자상거래법이 정한 의무',
  'kasl.policy.questions.q.other-processing.f.rows.o.contract':
    '신청이나 주문을 받아 처리할 때 (계약의 체결·이행, 제4호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.contract.help':
    '신청하거나 주문한 사람에게 그 일을 해 주는 데 필요할 때 선택합니다. 예: 주문한 상품의 결제와 배송, 교육 수강 관리, 시설 대관, 뉴스레터 구독 신청',
  'kasl.policy.questions.q.other-processing.f.rows.o.vital-interest':
    '생명, 신체, 재산이 급하게 위험할 때 (급박한 이익, 제5호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.vital-interest.help':
    '홈페이지 운영에서는 드문 경우입니다. 예: 조난된 사람의 구조, 화재가 났을 때의 연락',
  'kasl.policy.questions.q.other-processing.f.rows.o.legitimate-interest':
    '분쟁이나 민원에 대비하거나 부정 이용을 막을 때 (정당한 이익, 제6호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.legitimate-interest.help':
    '운영 주체에게 꼭 필요하고 그 이익이 정보주체의 권리보다 명백히 클 때만, 필요한 만큼만 처리할 수 있습니다. 예: 요금 정산 자료, 반복되는 민원의 처리 기록, 부정 이용을 찾기 위한 접속 기록',
  'kasl.policy.questions.q.other-processing.f.rows.o.public-safety':
    '감염병이나 재난으로 긴급할 때 (공공의 안전과 안녕, 제7호)',
  'kasl.policy.questions.q.other-processing.f.rows.o.public-safety.help':
    '홈페이지 운영에서는 드문 경우입니다. 감염병이 퍼지거나 재난이 일어난 상황에서 긴급하게 필요한 처리만 해당합니다.',
  // 법의 빈틈: 선택지는 조문 차례이고 기본값이 없다
  'kasl.policy.questions.q.subcontract.f.choice': '다시 맡긴 업체(재수탁자)',
  'kasl.policy.questions.q.subcontract.f.choice.o.none': '재위탁이 없습니다',
  'kasl.policy.questions.q.subcontract.f.choice.o.rows': '있습니다',
  'kasl.policy.questions.q.subcontract.f.choice.o.rows.help':
    '맡긴 업체 가운데 하나라도 일을 다시 맡겼을 때 선택합니다. 아래 두 목록을 함께 사용할 수 있고, 하나 이상 채워야 합니다.',
  'kasl.policy.questions.q.subcontract.f.rows': '직접 입력하는 재수탁자',
  'kasl.policy.questions.q.subcontract.f.rows.help':
    '재수탁자를 공개한 페이지가 없는 업체만 입력합니다. 재위탁이 있는지는 그 업체에 물어봐 주세요.',
  'kasl.policy.questions.q.subcontract.f.rows.c.trustee': '수탁자 이름',
  'kasl.policy.questions.q.subcontract.f.rows.c.trustee.help':
    '수탁자 질문에 입력한 업체 가운데 일을 다시 맡긴 업체를 선택합니다. 예: 주식회사 ○○호스팅',
  'kasl.policy.questions.q.subcontract.f.rows.c.subcontractor': '재수탁자 이름',
  'kasl.policy.questions.q.subcontract.f.rows.c.subcontractor.help':
    '수탁자에게 일을 다시 받은 업체(재수탁자)의 이름을 입력합니다. 예: 주식회사 ○○클라우드',
  'kasl.policy.questions.q.subcontract.f.rows.c.task': '재위탁 업무',
  'kasl.policy.questions.q.subcontract.f.rows.c.task.help':
    '다시 맡긴 일을 입력합니다. 예: 서버 시설 운영',
  'kasl.policy.questions.q.subcontract.f.links': '재수탁자를 공개한 페이지',
  'kasl.policy.questions.q.subcontract.f.links.help':
    '권장하는 방법입니다. 업체의 개인정보 처리방침이나 재수탁자 목록 페이지의 주소를 입력합니다. 업체가 목록을 변경해도 처리방침을 수정하지 않아도 됩니다.',
  'kasl.policy.questions.q.subcontract.f.links.c.trustee': '수탁자 이름',
  'kasl.policy.questions.q.subcontract.f.links.c.trustee.help':
    '수탁자 질문에 입력한 업체 가운데 페이지를 공개한 업체를 선택합니다. 예: 주식회사 ○○호스팅',
  'kasl.policy.questions.q.subcontract.f.links.c.url': '페이지 주소',
  'kasl.policy.questions.q.subcontract.f.links.c.url.help':
    '재수탁자가 기재되어 있는 페이지의 주소를 입력합니다. 예: https://example.com/subprocessors',
  'kasl.policy.questions.q.overseas-other.f.rows.o.consent': '정보주체의 별도 동의 (제1호)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.consent.help':
    '회원이나 방문자에게 국외 이전 동의를 따로 받았을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.law': '법률·조약 등의 특별한 규정 (제2호)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.law.help':
    '법률이나 조약에 국외 이전에 관한 특별한 규정이 있을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.contract':
    '계약의 체결·이행을 위한 처리위탁·보관 (제3호)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.contract.help':
    '방문자나 회원에게 서비스를 제공하는 데 필요해서 해외 업체의 서비스를 사용할 때 선택합니다. 이전 내용을 처리방침에 공개하면 회원에게 동의를 따로 받지 않아도 됩니다.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.certification':
    '이전받는 자의 개인정보 보호 인증 (제4호)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.certification.help':
    '받는 업체가 개인정보보호위원회가 고시한 인증을 받았고, 필요한 보호 조치도 했을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.adequacy':
    '개인정보보호위원회가 동등한 보호 수준을 인정한 국가·국제기구 (제5호)',
  'kasl.policy.questions.q.overseas-other.f.rows.o.adequacy.help':
    '받는 국가의 보호 수준을 개인정보보호위원회가 인정했을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-backup.f.choice': '백업의 해외 보관',
  'kasl.policy.questions.q.overseas-backup.f.choice.o.none.help':
    '백업을 한국에 있는 저장소에만 보관하거나 백업을 하지 않을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-backup.f.choice.o.rows.help':
    '백업 저장소가 해외에 있거나, 한국으로 위치를 정할 수 없는 저장소일 때 선택합니다.',
  'kasl.policy.questions.q.overseas-backup.f.rows': '백업을 보관하는 해외 업체',
  'kasl.policy.questions.q.overseas-backup.f.rows.c.retention.help':
    '받는 업체가 백업을 언제까지 보관하는지 입력합니다. 예: 백업마다 60일, 계약이 끝날 때까지',
  'kasl.policy.questions.q.overseas-backup.f.rows.c.retention-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: Up to 60 days per backup',
  'kasl.policy.questions.q.overseas-backup.f.records':
    '접속기록도 서버 밖의 해외 저장소에 보관하나요?',
  'kasl.policy.questions.q.overseas-backup.f.records.o.none.help':
    '접속기록을 서버 밖에 따로 보관하지 않거나 한국에 있는 저장소에 보관할 때 선택합니다.',
  'kasl.policy.questions.q.overseas-backup.f.records.o.rows.help':
    '접속기록을 해외에 있거나 한국으로 위치를 정할 수 없는 저장소에 보관할 때 선택합니다.',
  'kasl.policy.questions.q.overseas-backup.f.record-rows': '접속기록을 보관하는 해외 업체',
  'kasl.policy.questions.q.overseas-backup.f.records.help':
    '관리자가 언제 접속해 무엇을 했는지의 기록과 서버 접속기록을, 삭제하거나 수정할 수 없게 서버 밖 저장소에 따로 보관하는 사이트가 있습니다. 백업과 다른 저장소일 수 있어 따로 묻습니다. 모르면 서버를 관리하는 담당자에게 확인하여 선택합니다.',
  'kasl.policy.questions.q.overseas-hosting.f.choice': '서버나 데이터베이스가 해외에 있는지',
  'kasl.policy.questions.q.overseas-hosting.f.choice.o.none.help':
    '서버와 데이터베이스가 모두 한국에 있을 때 선택합니다. 해외 업체의 서비스라도 한국에 있는 서버(예: 서울 리전)만 사용하면 여기에 해당합니다. 다만 다른 나라로 복제하게 설정했거나, 해외에 있는 업체 직원이 저장된 개인정보를 열람할 수 있게 맡겼으면 "예"를 선택합니다.',
  'kasl.policy.questions.q.overseas-hosting.f.choice.o.rows.help':
    '서버나 데이터베이스가 다른 나라에 있을 때 선택합니다. 다른 나라로 복제하거나, 해외에 있는 업체 직원이 저장된 개인정보를 열람할 수 있을 때도 선택합니다.',
  'kasl.policy.questions.q.overseas-hosting.f.rows': '서버나 데이터베이스가 있는 해외 업체',
  'kasl.policy.questions.q.overseas-relay.f.choice': '해외 업체의 접속 중계 서비스',
  'kasl.policy.questions.q.overseas-relay.f.choice.o.none.help':
    '접속을 중계하는 서비스를 사용하지 않거나, 한국 안에서만 처리하는 서비스를 사용할 때 선택합니다.',
  'kasl.policy.questions.q.overseas-relay.f.choice.o.rows.help':
    '방문자의 접속을 해외 업체의 서비스가 중계할 때 선택합니다.',
  'kasl.policy.questions.q.overseas-relay.f.rows': '접속을 중계하는 해외 업체',
  'kasl.policy.questions.q.overseas-mail.f.choice': '해외에서 처리하는 이메일 발송 서비스',
  'kasl.policy.questions.q.overseas-mail.f.choice.o.none.help':
    '한국에 있는 이메일 서버나 한국 안에서 처리하는 발송 서비스(예: 해외 업체의 한국 리전)로 보낼 때 선택합니다. 사이트가 이메일을 보내지 않을 때도 선택합니다.',
  'kasl.policy.questions.q.overseas-mail.f.choice.o.rows.help':
    '해외에서 처리하는 발송 서비스로 보낼 때 선택합니다.',
  'kasl.policy.questions.q.overseas-mail.f.rows': '이메일을 발송하는 해외 업체',
  'kasl.policy.questions.q.overseas-other.f.choice': '그 밖에 해외 업체로 보내는 개인정보',
  'kasl.policy.questions.q.overseas-other.f.choice.o.none.help':
    '해외 업체로 보내는 다른 개인정보가 없을 때 선택합니다.',
  'kasl.policy.questions.q.overseas-other.f.choice.o.rows.help':
    '해외 업체로 보내는 다른 개인정보가 있을 때 선택합니다. 개인정보를 받는 업체마다 아래 표에 한 행씩 추가합니다.',
  'kasl.policy.questions.q.overseas-other.f.rows': '개인정보를 받는 해외 업체',
  'kasl.policy.questions.overseas.o.none': '아니요',
  'kasl.policy.questions.overseas.o.rows': '예',
  'kasl.policy.questions.overseas.o.us': '미국',
  'kasl.policy.questions.overseas.o.jp': '일본',
  'kasl.policy.questions.overseas.o.sg': '싱가포르',
  'kasl.policy.questions.overseas.o.hk': '홍콩',
  'kasl.policy.questions.overseas.o.tw': '대만',
  'kasl.policy.questions.overseas.o.in': '인도',
  'kasl.policy.questions.overseas.o.id': '인도네시아',
  'kasl.policy.questions.overseas.o.au': '오스트레일리아',
  'kasl.policy.questions.overseas.o.gb': '영국',
  'kasl.policy.questions.overseas.o.ie': '아일랜드',
  'kasl.policy.questions.overseas.o.de': '독일',
  'kasl.policy.questions.overseas.o.fr': '프랑스',
  'kasl.policy.questions.overseas.o.nl': '네덜란드',
  'kasl.policy.questions.overseas.o.se': '스웨덴',
  'kasl.policy.questions.overseas.o.ca': '캐나다',
  'kasl.policy.questions.overseas.o.br': '브라질',
  'kasl.policy.questions.overseas.o.eu': '유럽연합(EU) 회원국',
  'kasl.policy.questions.overseas.c.recipient': '받는 업체의 이름',
  'kasl.policy.questions.overseas.c.recipient.help':
    '이 사이트가 사용하는 서비스의 계약서나 요금 청구서에 기재된 회사 이름을 입력합니다. 예: ○○ Cloud, Inc.',
  'kasl.policy.questions.overseas.c.contact': '받는 업체의 연락처',
  'kasl.policy.questions.overseas.c.contact.help':
    '그 업체가 개인정보 문의를 받는 이메일이나 전화번호를 입력합니다. 업체의 개인정보 처리방침에 나와 있습니다. 예: privacy@example.com',
  'kasl.policy.questions.overseas.c.country': '받는 나라',
  'kasl.policy.questions.overseas.c.country.help':
    '개인정보가 저장되거나 처리되는 나라를 선택합니다. 여러 나라이거나 목록에 없으면 "그 밖에(직접 입력)"를 선택해 모두 입력합니다.',
  'kasl.policy.questions.overseas.c.country-text': '받는 나라: 직접 입력',
  'kasl.policy.questions.overseas.c.country-text.help':
    '받는 나라를 빠짐없이 입력합니다. 예: 미국, 일본, 싱가포르',
  'kasl.policy.questions.overseas.c.country-text-en': '받는 나라 (영어)',
  'kasl.policy.questions.overseas.c.country-text-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: United States, Japan, Singapore',
  'kasl.policy.questions.overseas.c.retention': '받는 업체가 보관하는 기간',
  'kasl.policy.questions.overseas.c.retention.help':
    '받는 업체가 개인정보를 언제까지 보관하는지 입력합니다. 예: 받은 날부터 60일, 계약이 끝날 때까지',
  'kasl.policy.questions.overseas.c.retention-en': '받는 업체가 보관하는 기간 (영어)',
  'kasl.policy.questions.overseas.c.retention-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: 60 days from receipt',
  'kasl.policy.questions.overseas.c.items': '보내는 정보',
  'kasl.policy.questions.overseas.c.items.help':
    '받는 업체로 가는 개인정보를 쉼표로 나눠 모두 입력합니다. 예: 이메일, 닉네임',
  'kasl.policy.questions.overseas.c.purpose': '받는 업체의 이용 목적',
  'kasl.policy.questions.overseas.c.purpose.help':
    '받는 업체가 그 개인정보로 하는 일을 입력합니다. 예: 설문 응답의 수집과 집계',
  'kasl.policy.questions.overseas.c.purpose-en': '받는 업체의 이용 목적 (영어)',
  'kasl.policy.questions.overseas.c.purpose-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: Collecting and counting survey responses',
  'kasl.policy.questions.overseas.c.when-how': '보내는 시기와 방법',
  'kasl.policy.questions.overseas.c.when-how.help':
    '개인정보를 언제, 어떤 방법으로 보내는지 입력합니다. 예: 설문에 응답할 때마다 네트워크로 전송',
  'kasl.policy.questions.overseas.c.when-how-en': '보내는 시기와 방법 (영어)',
  'kasl.policy.questions.overseas.c.when-how-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: Sent over the network each time a survey is answered',
  'kasl.policy.questions.overseas.c.refusal': '방문자와 회원이 이전을 거부하는 방법',
  'kasl.policy.questions.overseas.c.refusal.help':
    '거부하는 방법과 거부하면 어떻게 되는지 입력합니다. 예: 보호책임자에게 이메일로 요청합니다. 거부하면 서비스를 이용할 수 없습니다.',
  'kasl.policy.questions.overseas.c.refusal-en': '방문자와 회원이 이전을 거부하는 방법 (영어)',
  'kasl.policy.questions.overseas.c.refusal-en.help':
    '이 사이트는 영어 화면도 제공하므로, 영어 화면에서 양식을 작성하는 방문자에게 표시할 안내를 영어로 입력합니다. 예: Ask the privacy officer by email. You then cannot use the service.',
  'kasl.policy.questions.q.overseas-other.f.rows.c.scope': '보내는 정보의 범위',
  'kasl.policy.questions.q.overseas-other.f.rows.c.scope.help':
    '받는 업체로 가는 개인정보에 가장 가까운 것을 선택합니다. 방문자가 양식에 입력한 정보가 들어 있으면 그 양식에서 방문자에게 안내하고 동의를 받습니다.',
  'kasl.policy.questions.q.overseas-other.f.rows.o.all': '사이트가 저장하는 모든 개인정보',
  'kasl.policy.questions.q.overseas-other.f.rows.o.members': '회원 정보',
  'kasl.policy.questions.q.overseas-other.f.rows.o.forms': '방문자가 양식에 입력한 정보',
  'kasl.policy.questions.q.overseas-other.f.rows.o.visitors': '방문자의 접속 기록',
  'kasl.policy.questions.q.overseas-other.f.rows.c.basis':
    '이전 근거(「개인정보 보호법」 제28조의8 제1항)',
  'kasl.policy.questions.q.overseas-other.f.rows.c.refusal.help':
    '정보주체가 국외 이전을 거부하는 방법과 거부한 결과를 입력합니다. 방문자나 회원에게 따로 동의를 받으면 동의하지 않을 때의 결과도 입력합니다. 예: 동의하지 않아도 가입할 수 있고, 설문에만 참여할 수 없습니다.',
  'kasl.policy.questions.auto.title': '자동으로 작성하는 내용 보기와 수정',
  'kasl.policy.questions.auto.help':
    '처리방침과 양식에는 아래와 같이 기재합니다. 이 사이트의 사정과 다르면 [직접 수정]을 눌러 변경합니다.',
  'kasl.policy.questions.auto.edit': '직접 수정',
  'kasl.policy.questions.auto.editOf': '{row}, {label} 직접 수정',
  'kasl.policy.questions.auto.reset': '자동 문장으로 되돌리기',
  'kasl.policy.questions.auto.resetOf': '{row}, {label} 자동 문장으로 되돌리기',
  'kasl.policy.questions.contractor':
    '사이트를 관리해 주는 업체가 있으면 그 업체도 수탁자로 입력합니다. 서버 같은 서비스는 누가 계약했는지에 따라 다릅니다. 이 사이트의 운영 주체가 직접 계약했으면 그 서비스 업체는 수탁자이고, 관리 업체가 자기 이름으로 계약해 이용하면 재수탁자입니다.',
  'kasl.policy.questions.examples.hint':
    '답변이 "{answer}"인 경우 다음 업체의 정보를 예시로 채울 수 있습니다: {names}',
  'kasl.policy.questions.examples.open': '예시로 채우기',
  'kasl.policy.questions.examples.openOf': '{list}: 예시로 채우기',
  'kasl.policy.questions.examples.names': '예시가 있는 업체: {names}',
  'kasl.policy.questions.examples.legend': '업체 예시',
  'kasl.policy.questions.examples.guide':
    '이 사이트가 이용하는 업체를 선택하면 업체가 공개한 내용으로 채운 항목을 표에 추가합니다. 예시마다 한 항목을 추가하고, 이미 입력한 내용은 변경하지 않습니다.',
  'kasl.policy.questions.examples.guideOne':
    '이 사이트가 다음 업체를 이용하면 업체가 공개한 내용으로 채운 항목을 표에 추가할 수 있습니다. 이미 입력한 내용은 변경하지 않습니다.',
  'kasl.policy.questions.examples.allEntered': '예시의 내용이 모두 이미 입력되어 있습니다.',
  'kasl.policy.questions.examples.note.trustees':
    '예시는 이 사이트의 운영 주체가 업체와 직접 계약한 경우의 내용입니다. 사이트를 관리해 주는 업체가 자기 이름으로 계약해 이용하는 서비스는 재수탁자 질문에 입력합니다.',
  'kasl.policy.questions.examples.note.subcontract':
    '예시는 이 사이트의 운영 주체가 직접 계약한 업체가 자기 재수탁자를 공개한 페이지입니다. 사이트를 관리해 주는 업체가 자기 이름으로 계약해 이용하는 서비스는 "직접 입력하는 재수탁자"에 입력합니다.',
  'kasl.policy.questions.examples.note.overseas':
    '예시는 이 사이트의 운영 주체가 업체와 직접 계약한 경우의 내용입니다.',
  'kasl.policy.questions.examples.entered': '이미 입력되어 있습니다: {row}',
  'kasl.policy.questions.examples.required': '채울 예시를 하나 이상 선택해 주세요.',
  'kasl.policy.questions.examples.tooMany':
    '이 목록에는 {max}개까지 추가할 수 있어 선택한 예시를 모두 채울 수 없습니다. 예시를 줄이거나, 대화상자를 닫고 필요 없는 항목을 표에서 삭제해 주세요.',
  'kasl.policy.questions.examples.choiceRequired': '선택해 주세요: {choice}',
  'kasl.policy.questions.examples.choiceEntered':
    '같은 내용이 이미 입력되어 있습니다: {row}. 다른 값을 선택해 주세요: {choice}',
  'kasl.policy.questions.examples.cells': '다음 내용으로 채웁니다.',
  'kasl.policy.questions.examples.notes':
    '이 사이트를 운영하는 회사·단체에 맞게 확인하거나 직접 입력할 항목입니다.',
  'kasl.policy.questions.examples.sources':
    '{date}에 업체가 공개한 다음 문서에서 확인한 내용입니다.',
  'kasl.policy.questions.examples.fill': '선택한 예시로 채우기',
  'kasl.policy.questions.examples.fillOne': '이 예시로 채우기',
  'kasl.policy.questions.examples.close': '닫기',
  'kasl.policy.questions.examples.filled': '예시 {count}개로 채웠습니다: {rows}',
  'kasl.policy.questions.examples.filledBlank':
    '예시 {count}개로 채웠습니다: {rows}. 더 입력할 항목이 있습니다. 표의 [수정]을 눌러 입력해 주세요.',
  'kasl.policy.questions.examples.result': '채운 예시에서 확인할 항목과 근거 문서',
  // 아동용 개인정보 안내: 처리방침과 칸 이름이 같아 처리방침의 답으로 미리 채운다
  'kasl.policy.questions.q.child-other-processing.f.choice':
    '사이트 밖에서 받는 개인정보를 이용하는 일',
  'kasl.policy.questions.q.child-other-processing.f.choice.o.none': '없습니다',
  'kasl.policy.questions.q.child-other-processing.f.choice.o.rows': '있습니다',
  'kasl.policy.questions.q.child-other-processing.f.rows':
    '사이트 밖에서 받는 개인정보를 이용하는 일 (쉬운 말)',
  'kasl.policy.questions.q.child-other-processing.f.rows.help':
    '처리방침의 처리 목적으로 미리 채웠습니다. 어린이가 읽기 쉬운 말로 수정합니다.',
  'kasl.policy.questions.q.child-other-processing.f.rows.c.purpose': '이용',
  'kasl.policy.questions.q.child-other-processing.f.rows.c.purpose.help':
    '무엇에 사용하는지 쉬운 말로 입력합니다. 예: 행사에 오는 친구들에게 안내하기',
  'kasl.policy.questions.q.child-overseas-other.f.rows': '다른 나라로 가는 정보 (쉬운 말)',
  'kasl.policy.questions.q.child-overseas-other.f.rows.help':
    '처리방침의 국외 이전으로 미리 채웠습니다. 어린이가 읽기 쉬운 말로 수정합니다.',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.country': '나라',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.country.help':
    '나라 이름을 입력합니다. 예: 미국',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.recipient': '받는 곳',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.recipient.help':
    '어떤 일을 하는 곳인지 알 수 있게 입력합니다. 예: 사진을 보관하는 회사',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.items': '가는 정보',
  'kasl.policy.questions.q.child-overseas-other.f.rows.c.items.help':
    '보내는 정보를 쉬운 말로 모두 입력합니다. 예: 별명, 이메일 주소',
  'kasl.policy.questions.q.child-admin-ai.f.choice': 'AI에 어린이의 정보를 입력하는지',
  'kasl.policy.questions.q.child-admin-ai.f.choice.o.none': '입력하지 않습니다',
  'kasl.policy.questions.q.child-admin-ai.f.choice.o.yes': '입력합니다',
  'kasl.policy.questions.q.child-admin-ai.f.items': 'AI에 입력하는 어린이의 정보 (쉬운 말)',
  'kasl.policy.questions.q.child-admin-ai.f.items.help':
    'AI에 입력하는 정보를 쉬운 말로 모두 입력합니다. 예: 글에 적힌 이름',
  // 이용약관
  'kasl.policy.questions.q.terms-automated-signup.o.disallow.help':
    '사람만 회원으로 받으려 할 때 선택합니다. 약관에 금지 조항이 들어가고, 자동 프로그램으로 확인된 계정의 이용을 정지하거나 이용계약을 해지하는 근거가 됩니다. 화면 낭독기 같은 보조기술, 비밀번호 관리자, 번역·글쓰기 보조 도구는 금지 대상이 아니라고 함께 기재합니다.',
  'kasl.policy.questions.q.terms-automated-signup.o.allow.help':
    "AI 에이전트 같은 자동 프로그램의 가입과 활동을 받으려 할 때 선택합니다. 약관에 '계정의 책임은 프로그램을 사용하는 사람이나 단체에 있다', '닉네임에 자동 프로그램임을 표시한다', '사람인 척하지 않는다'는 조항이 들어갑니다.",
  'kasl.policy.questions.q.terms-eligibility.f.text': '가입할 수 있는 사람의 기준',
  'kasl.policy.questions.q.terms-eligibility.f.text.help':
    '약관의 "가입할 수 있는 사람은 다음과 같습니다:" 뒤에 그대로 들어갑니다. 예: 데모재단의 회원사 임직원',
  'kasl.policy.questions.q.terms-post-kind.f.text': '게시물의 종류',
  'kasl.policy.questions.q.terms-post-kind.f.text.help':
    '약관의 "작성자가 사이트에 올린" 뒤에 그대로 들어갑니다. 예: 이용 후기와 질문',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice': '청약철회 기간',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice.o.statutory': '7일(법이 정한 기간)',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.choice.o.longer': '더 길게',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.withdrawal-days':
    '청약철회를 할 수 있는 기간(일)',
  'kasl.policy.questions.q.terms-sales-withdrawal.f.withdrawal-days.help':
    '법이 정한 7일보다 긴 일수를 숫자로 입력합니다. 예: 14',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice': '주문할 때 낸 배송비',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.refund': '구매자에게 돌려줍니다',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.refund.help':
    '구매자는 상품을 돌려보내는 비용만 부담합니다.',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.keep': '구매자에게 돌려주지 않습니다',
  'kasl.policy.questions.q.terms-sales-shipping.f.choice.o.keep.help':
    '약관에 굵은 글씨로 들어갑니다. 구매자가 주문하기 전에 알 수 있게 상품 화면에도 같은 내용을 표시해야 합니다.',
  // 내부 관리계획: 묻지 않으면 계획이 사실과 달라지는 다섯 가지만 묻는다. 나머지는 초안에 미리 적어 두고 편집기에서 고친다
  'kasl.policy.questions.q.plan-solo': '홈페이지를 혼자 운영하나요?',
  'kasl.policy.questions.q.plan-solo.short': '혼자 운영하는지',
  'kasl.policy.questions.q.plan-solo.help':
    '직원 없이 대표자 한 사람이 관리자 계정을 모두 사용하는 경우에 "혼자 운영합니다"를 선택합니다.',
  'kasl.policy.questions.q.plan-solo.more':
    '혼자 운영해도 보호책임자(소상공인이 따로 지정하지 않으면 대표자)와 교육, 안전조치의 의무는 그대로이고, 교육의 대상은 대표자 본인입니다. 이 선택은 법적 지위를 판정하지 않고 문장만 선택합니다.',
  'kasl.policy.questions.q.plan-solo.accounts': '지금 사용하는 관리자 계정: {count}개.',
  'kasl.policy.questions.q.plan-solo.severalAccounts':
    '관리자 계정이 {count}개입니다. 혼자 사용하는 것이 맞는지 확인해 주세요.',
  'kasl.policy.questions.q.plan-solo.o.solo': '혼자 운영합니다',
  'kasl.policy.questions.q.plan-solo.o.team': '여러 사람이 운영합니다',
  'kasl.policy.questions.q.plan-agency':
    '홈페이지의 서버 운영이나 유지보수를 외부 업체에 맡겼나요?',
  'kasl.policy.questions.q.plan-agency.short': '홈페이지 운영을 외부에 맡겼는지',
  'kasl.policy.questions.q.plan-agency.help':
    '맡긴 경우 초안에 그 업체가 지킬 일(권한의 범위, 서버 접속, 점검 자료, 유출을 알리는 일, 교육과 감독)이 들어갑니다. 그 업체는 수탁자 질문에도 입력합니다.',
  'kasl.policy.questions.q.plan-agency.o.agency': '맡겼습니다',
  'kasl.policy.questions.q.plan-agency.o.none': '맡기지 않았습니다 (직접 운영합니다)',
  'kasl.policy.questions.q.plan-2': '개인정보 보호책임자를 누가 담당하고 있나요?',
  'kasl.policy.questions.q.plan-2.short': '보호책임자의 지정 근거',
  'kasl.policy.questions.q.plan-2.help':
    '"개인정보 처리방침에 기재하는 정보"에 입력한 보호책임자가 아래의 어디에 해당하는지 선택합니다. 대표자가 담당하고 있으면 "대표자"로 시작하는 두 가지 중 하나를 선택합니다. 어느 쪽이든 보호책임자는 대표자이고, 초안에 기재되는 지정 근거와 지정 절차만 다릅니다.',
  'kasl.policy.questions.q.plan-2.more':
    '소상공인은 「소상공인기본법」 제2조 ①의 소상공인입니다: 「중소기업기본법」의 소기업 가운데 상시 근로자가 5명 미만(광업·제조업·건설업·운수업은 10명 미만)인 곳(「소상공인기본법 시행령」 제3조 ①). 사회적기업·협동조합 등이 아닌 비영리 법인·단체는 근로자가 적어도 소상공인이 아니므로 대표자나 임원 등을 지정합니다.',
  'kasl.policy.questions.q.plan-2.o.small-business':
    '대표자 (소상공인이라 따로 지정하지 않았습니다)',
  'kasl.policy.questions.q.plan-2.o.small-business.help':
    '1인 사업장과 직원이 5명 미만(광업·제조업·건설업·운수업은 10명 미만)인 작은 사업자는 보통 이것을 선택합니다. 개인사업자도 같습니다. 보호책임자를 따로 정하지 않아도 법에 따라 대표자(개인사업자는 사업주)가 보호책임자가 됩니다. 비영리 법인·단체는 직원이 적어도 대부분 소상공인이 아닙니다.',
  'kasl.policy.questions.q.plan-2.o.representative': '대표자 (보호책임자로 지정했습니다)',
  'kasl.policy.questions.q.plan-2.o.representative.help':
    '소상공인이 아닌 곳에서 대표자(개인사업자는 사업주)를 보호책임자로 정했을 때 선택합니다. 소상공인은 대표자를 보호책임자로 정한 임명장이나 내부 문서가 있을 때만 선택합니다.',
  'kasl.policy.questions.q.plan-2.o.executive': '임원',
  'kasl.policy.questions.q.plan-2.o.executive.help':
    '이사나 감사 같은 임원을 지정했을 때 선택합니다. 등기하지 않았어도 회사의 업무를 집행하는 사람과 집행임원은 임원에 해당됩니다.',
  'kasl.policy.questions.q.plan-2.o.department-head':
    '개인정보 업무를 담당하는 부서의 장 (임원이 없을 때만)',
  'kasl.policy.questions.q.plan-2.o.department-head.help':
    '임원이 한 사람도 없을 때만 선택할 수 있습니다. 임원이 있으면 대표자나 임원 가운데서 지정해야 합니다.',
  'kasl.policy.questions.q.plan-7': '백업 파일을 암호화하나요?',
  'kasl.policy.questions.q.plan-7.short': '백업 파일의 암호화',
  'kasl.policy.questions.q.plan-7.help':
    '서버를 관리하는 담당자에게 확인하여 선택합니다. 이용자의 주민등록번호, 계좌번호, 생체인식정보 등이 들어 있는 백업은 암호화해야 합니다.',
  'kasl.policy.questions.q.plan-7.more':
    '암호화해야 하는 정보는 주민등록번호, 여권번호, 운전면허번호, 외국인등록번호, 신용카드번호, 계좌번호, 생체인식정보입니다(개인정보의 안전성 확보조치 기준 제7조 ②). 이용자는 정보통신서비스 제공자의 서비스를 이용하는 사람입니다(같은 기준 제2조 제2호).',
  'kasl.policy.questions.q.plan-7.o.server': '보내기 전에 암호화합니다',
  'kasl.policy.questions.q.plan-7.o.server.help':
    '서버가 백업 파일을 암호화한 뒤 보관 장소로 보낼 때 선택합니다.',
  'kasl.policy.questions.q.plan-7.o.storage': '보관하는 서비스가 암호화합니다',
  'kasl.policy.questions.q.plan-7.o.storage.help':
    '암호화하지 않고 보내지만, 보관하는 서비스가 저장하면서 암호화하면 선택합니다.',
  'kasl.policy.questions.q.plan-7.o.plain': '암호화하지 않습니다',
  'kasl.policy.questions.q.plan-11': '홈페이지 서버 기계가 어디에 있나요?',
  'kasl.policy.questions.q.plan-11.short': '홈페이지 서버가 있는 곳',
  'kasl.policy.questions.q.plan-11.help': '내부에 두면 출입통제 절차가 초안에 들어갑니다.',
  'kasl.policy.questions.q.plan-11.o.cloud': '클라우드나 데이터센터 업체의 시설',
  'kasl.policy.questions.q.plan-11.o.cloud.help':
    '서버를 업체에서 빌려 사용할 때 선택합니다. 대부분 이쪽입니다.',
  'kasl.policy.questions.q.plan-11.o.own-room': '우리 건물 안(전산실 등)',
  'kasl.policy.questions.q.plan-11.o.own-room.help':
    '서버 기계가 직접 사용하는 건물 안에 있을 때 선택합니다.',
  // 초안에 미리 적어 둔 운영 방법: 읽기만 하는 목록
  'kasl.policy.questions.duties.title': '이 계획을 시행하면 하기로 하는 일',
  'kasl.policy.questions.duties.intro':
    '아래는 초안에 미리 작성해 둔 운영 방법입니다. 실제와 다르면 초안을 만든 뒤 편집기에서 그 문장을 수정합니다.',
  'kasl.policy.questions.duties.training':
    '개인정보취급자 교육 화면에서 정한 일정대로 개인정보를 다루는 관리자를 교육하고, 그 화면에 교육 기록을 남깁니다. 일정은 "이미 정한 항목"에 있습니다.',
  'kasl.policy.questions.duties.devices':
    '관리자 화면에 접속하는 PC와 스마트폰에 화면 잠금, 자동 업데이트, 백신을 활성화해 둡니다.',
  'kasl.policy.questions.duties.server':
    '서버에 백신이 설치되어 업데이트되고 있는지 서버를 관리하는 담당자에게 확인합니다.',
  'kasl.policy.questions.duties.download':
    '개인정보를 파일로 다운로드하면 암호를 걸어 저장하고, 업무가 끝나면 삭제합니다.',
  'kasl.policy.questions.duties.paper':
    '개인정보를 인쇄하거나 USB에 담으면 잠가서 보관하고, 복원할 수 없게 파기합니다.',
  'kasl.policy.questions.duties.vulnerability':
    '해마다 한 번 이상 홈페이지와 서버의 취약점을 점검하고 결과를 문서로 남깁니다.',
  'kasl.policy.questions.duties.breach': '유출이 의심되면 바로 개인정보 보호책임자에게 알립니다.',
  'kasl.policy.questions.duties.trustees':
    '일을 맡긴 업체를 해마다 교육하고 점검해 결과를 문서로 남깁니다.',
  'kasl.policy.questions.duties.ownRoom':
    '서버가 있는 방을 잠그고, 들어갈 수 있는 사람을 정하고, 출입 기록을 남깁니다.',
  'kasl.policy.questions.duties.officer':
    '담당자를 따로 지정하지 않은 일(권한 승인, 유출 통지와 신고 등)은 개인정보 보호책임자가 담당하는 것으로 기재했습니다.',
  'kasl.policy.questions.duties.solo':
    '법령에 1인 사업자용 문장이 따로 없어 이 문장은 일반적인 읽기로 정했습니다. 실제에 맞는지 확인해 주세요.',
} as const;
