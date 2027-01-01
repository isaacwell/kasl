import { koCommerceShell } from './ko.shell.ts';

/**
 * 구매자 화면의 문구. 사이트를 운영하는 회사·단체는 구매자에게 "판매자"다. 고지와 동의의 문구는 서버가 내려 주므로 여기에 없다.
 */
export const koCommerce = {
  ...koCommerceShell,
  'kasl.commerce.won': '{amount}원',
  'kasl.commerce.minusWon': '-{amount}원',
  'kasl.commerce.notFound.title': '주문을 찾을 수 없습니다',
  'kasl.commerce.notFound.body':
    '주소가 잘못되었거나 다른 회원의 주문입니다. 주문 내역에서 내 주문을 확인해 주세요.',
  'kasl.commerce.toList': '주문 내역으로 이동',
  'kasl.commerce.toDetail': '주문 상세 보기',

  // 주문한 상품과 금액
  'kasl.commerce.lines.title': '주문 상품',
  'kasl.commerce.lines.option': '옵션',
  'kasl.commerce.lines.quantity': '수량',
  'kasl.commerce.lines.unitPrice': '상품 1개의 금액',
  'kasl.commerce.lines.amount': '상품 금액',
  'kasl.commerce.lines.supplyTerms': '공급 방법과 시기',
  'kasl.commerce.lines.supply': '공급 상태',
  'kasl.commerce.supply.GOODS.before': '판매자가 발송하기 전입니다',
  'kasl.commerce.supply.GOODS.started': '{date}에 판매자가 발송했습니다',
  'kasl.commerce.supply.GOODS.completed': '{date}에 받는 사람에게 배송을 마쳤습니다',
  'kasl.commerce.supply.SERVICE.before': '판매자가 제공을 시작하기 전입니다',
  'kasl.commerce.supply.SERVICE.started': '{date}에 판매자가 제공을 시작했습니다',
  'kasl.commerce.supply.SERVICE.completed': '{date}에 판매자가 제공을 마쳤습니다',
  'kasl.commerce.amounts.title': '금액',
  'kasl.commerce.amounts.lines': '상품 금액 합계',
  'kasl.commerce.amounts.discount': '{label}(할인)',
  'kasl.commerce.amounts.total': '총금액',
  'kasl.commerce.amounts.totalFree': '결제할 금액이 없습니다.',
  'kasl.commerce.recurring.title': '정기 결제',
  'kasl.commerce.recurring.cycle': '결제 주기',
  'kasl.commerce.recurring.cycle.MONTH': '{count}개월마다',
  'kasl.commerce.recurring.cycle.YEAR': '{count}년마다',
  'kasl.commerce.recurring.first': '이번에 결제하는 금액',
  'kasl.commerce.recurring.regular': '다음 회차부터 결제하는 금액',
  'kasl.commerce.recurring.regularAfterIntro': '처음 {count}회가 끝난 뒤 결제하는 금액',

  // 구매자와 받는 사람, 판매자
  'kasl.commerce.buyer.title': '구매자 정보',
  'kasl.commerce.recipient.title': '받는 사람 정보',
  'kasl.commerce.contact.name': '이름',
  'kasl.commerce.contact.email': '이메일',
  'kasl.commerce.contact.phone': '전화번호',
  'kasl.commerce.contact.address': '주소',
  'kasl.commerce.contact.erased': '보관하고 있는 정보가 없습니다.',
  'kasl.commerce.seller.title': '판매자 정보',
  'kasl.commerce.help.lead': '판매자의 문의처:',
  'kasl.commerce.help.phone': '전화 {phone}',
  'kasl.commerce.help.email': '이메일 {email}',

  // 주문 확인
  'kasl.commerce.confirm.lead':
    '주문한 내용이 맞는지 확인해 주세요. 결제하기 전에는 대금이 청구되지 않습니다.',
  'kasl.commerce.confirm.leadFree': '주문한 내용이 맞는지 확인해 주세요. 결제할 금액은 없습니다.',
  // 결제창을 닫고 돌아온 때. 서버가 결제된 금액이 없는 것을 확인한 뒤에만 표시한다
  'kasl.commerce.confirm.closed': '결제를 취소했습니다. 결제된 금액은 없습니다.',
  'kasl.commerce.confirm.closed.again':
    '다시 결제하려면 아래의 내용을 확인하고 [{button}] 버튼을 눌러 주세요.',
  'kasl.commerce.confirm.payableUntil':
    '{date}까지 결제할 수 있습니다. 이때까지 결제하지 않으면 주문이 취소됩니다.',
  'kasl.commerce.confirm.payableUntilFree':
    '{date}까지 확정할 수 있습니다. 이때까지 확정하지 않으면 주문이 취소됩니다.',
  'kasl.commerce.confirm.wrong':
    '주문한 내용이 다르면 결제하지 말고 판매자에게 변경을 요청해 주세요.',
  'kasl.commerce.confirm.wrongFree':
    '주문한 내용이 다르면 확정하지 말고 판매자에게 변경을 요청해 주세요.',
  'kasl.commerce.confirm.notices': '구매자가 확인할 내용',
  'kasl.commerce.confirm.noticesLead':
    '판매자가 구매자에게 계약의 중요한 내용을 알리고 확인받는 항목입니다. 내용을 읽고 직접 선택해 주세요.',
  'kasl.commerce.confirm.noticeRequired': '내용을 확인하고 선택해 주세요.',
  'kasl.commerce.confirm.termsLink': '이 주문에 적용될 이용약관(버전 {version}) 보기',
  'kasl.commerce.confirm.pay': '{amount}원 결제',
  'kasl.commerce.confirm.payHelp':
    '누르면 결제대행 업체의 결제창으로 이동합니다. 결제창에서 결제를 마치면 이 사이트로 돌아옵니다.',
  'kasl.commerce.confirm.free': '주문 확정',
  'kasl.commerce.confirm.freeHelp': '누르면 결제 없이 주문이 확정됩니다.',
  'kasl.commerce.confirm.leaving': '결제창으로 이동하고 있습니다.',
  'kasl.commerce.confirm.cancel': '결제하지 않고 주문 내역으로 이동',
  'kasl.commerce.confirm.cancelFree': '확정하지 않고 주문 내역으로 이동',
  'kasl.commerce.confirm.unavailable.title': '이 사이트에서 결제할 수 없습니다',
  'kasl.commerce.confirm.unavailable.body':
    '이 사이트는 화면에서 대금을 결제하는 기능을 제공하지 않습니다. 판매자에게 결제 방법을 문의해 주세요.',
  'kasl.commerce.confirm.refused': '판매자가 이 주문을 확인한 결과 결제를 진행할 수 없습니다',
  'kasl.commerce.confirm.changed.title': '주문 내용이 변경되었습니다',
  'kasl.commerce.confirm.changed.link': '새 주문 확인하기',
  'kasl.commerce.confirm.noticesChanged':
    '화면을 연 뒤에 안내의 내용이 변경되었습니다. 다시 표시한 내용을 확인하고 선택해 주세요. 대금은 결제되지 않았습니다.',
  'kasl.commerce.confirm.inProgress.link': '결제 결과 확인하기',
  'kasl.commerce.confirm.blocked.title': '지금은 이 주문을 확인할 수 없습니다',

  // 결제 결과
  'kasl.commerce.result.auto':
    '이 화면은 결과를 5초마다 자동으로 확인하고, 결과가 나오면 표시합니다. 창을 닫아도 주문 내역에서 결과를 확인할 수 있습니다.',
  'kasl.commerce.result.autoEnded':
    '자동 확인을 마쳤습니다. 결과를 다시 확인하려면 [다시 확인]을 눌러 주세요. 창을 닫아도 주문 내역에서 결과를 확인할 수 있습니다.',
  'kasl.commerce.result.recheck': '다시 확인',
  'kasl.commerce.result.rechecked': '다시 확인했습니다. {state}',
  'kasl.commerce.result.DONE.title': '주문이 완료되었습니다',
  'kasl.commerce.result.DONE.body': '결제가 완료되었고 판매자가 주문을 접수했습니다.',
  'kasl.commerce.result.DONE.free': '결제할 금액이 없는 주문이며 판매자가 주문을 접수했습니다.',
  'kasl.commerce.result.contractMail':
    '계약 내용을 적은 문서를 구매자의 이메일 주소 {email} 앞으로 보냅니다. 주문 상세에서도 볼 수 있습니다.',
  'kasl.commerce.result.CHECKING.title': '결제 결과를 확인하고 있습니다',
  'kasl.commerce.result.CHECKING.body':
    '대금이 두 번 결제되지 않게, 결과를 확인하는 동안에는 다시 결제할 수 없습니다.',
  'kasl.commerce.result.PROCESSING.title': '결제는 완료되었고 주문을 처리하고 있습니다',
  'kasl.commerce.result.PROCESSING.body':
    '다시 결제하지 마세요. 판매자가 주문을 처리하지 못하면 결제를 취소하고 구매자에게 전액을 환급합니다.',
  'kasl.commerce.result.CANCELLING.title': '판매자가 결제를 취소하고 있습니다',
  'kasl.commerce.result.CANCELLING.body': '결제한 금액 전액이 구매자에게 환급됩니다.',
  'kasl.commerce.result.NOT_STARTED.title': '아직 결제하지 않은 주문입니다',
  'kasl.commerce.result.NOT_STARTED.free': '아직 확정하지 않은 주문입니다',
  'kasl.commerce.result.WAITING.title': '결제창에서 결제를 마치지 않았습니다',
  'kasl.commerce.result.WAITING.body':
    '결제창이 열려 있으면 그 창에서 결제를 마쳐 주세요. 결제창을 닫았으면 주문 확인 화면에서 다시 결제할 수 있습니다.',
  'kasl.commerce.result.FAILED.title': '결제하지 못했습니다',
  'kasl.commerce.result.FAILED.REJECTED': '카드사가 결제를 승인하지 않았습니다.',
  'kasl.commerce.result.FAILED.BUYER_CANCELLED': '구매자가 결제창에서 결제를 취소했습니다.',
  'kasl.commerce.result.FAILED.WINDOW_EXPIRED': '결제창에서 결제할 수 있는 시간이 지났습니다.',
  'kasl.commerce.result.FAILED.PROVIDER_ERROR':
    '결제대행 업체의 오류로 결제가 완료되지 않았습니다.',
  'kasl.commerce.result.FAILED.OTHER': '결제가 완료되지 않았습니다.',
  'kasl.commerce.result.notPaid': '대금은 결제되지 않았습니다.',
  'kasl.commerce.result.REFUSED_BY_SITE.title': '결제를 진행하지 않았습니다',
  'kasl.commerce.result.REFUSED_BY_SITE.body':
    '카드사에 승인을 요청하지 않았으므로 대금은 결제되지 않았습니다.',
  'kasl.commerce.result.REFUSED_BY_SITE.reason': '판매자가 알린 이유: {reason}',
  'kasl.commerce.result.ORDER_CHANGED.title': '주문 내용이 변경되어 결제하지 않았습니다',
  'kasl.commerce.result.ORDER_CHANGED.body':
    '대금은 결제되지 않았습니다. 판매자가 만든 새 주문을 확인해 주세요.',
  'kasl.commerce.result.ORDER_ENDED.title': '주문이 취소되었습니다',
  'kasl.commerce.result.toConfirm': '주문 확인 화면으로 이동',

  // 주문 내역과 상세
  'kasl.commerce.list.empty': '주문한 내역이 없습니다.',
  'kasl.commerce.list.count': '모두 {total}건. 최근에 주문한 순서입니다.',
  'kasl.commerce.list.more': '{name} 외 {count}개',
  'kasl.commerce.list.order': '주문 {number} 상세 보기',
  'kasl.commerce.field.number': '주문 번호',
  'kasl.commerce.field.placedAt': '주문한 시각',
  'kasl.commerce.field.status': '상태',
  'kasl.commerce.field.refunded': '환급한 금액',
  'kasl.commerce.field.cycle': '정기 결제 회차',
  'kasl.commerce.field.cycleValue': '{count}회차',
  'kasl.commerce.state.pending': '결제 전',
  'kasl.commerce.state.pendingFree': '확정 전',
  'kasl.commerce.state.checking': '결제 결과 확인 중',
  'kasl.commerce.state.processing': '결제 완료, 주문 처리 중',
  'kasl.commerce.state.cancelling': '결제 취소 중',
  'kasl.commerce.state.confirmed': '주문 완료',
  'kasl.commerce.state.completed': '공급 완료',
  'kasl.commerce.state.void': '주문 취소됨',
  'kasl.commerce.state.cancelled': '계약 취소됨',
  'kasl.commerce.void.BY_SITE': '판매자가 주문을 취소했습니다. 대금은 결제되지 않았습니다.',
  'kasl.commerce.void.REPLACED': '주문이 취소되었습니다. 대금은 결제되지 않았습니다.',
  'kasl.commerce.void.replacedBy': '판매자가 주문의 내용을 변경해 새 주문을 만들었습니다.',
  'kasl.commerce.void.EXPIRED':
    '결제할 수 있는 기한이 지나 주문이 취소되었습니다. 대금은 결제되지 않았습니다.',
  'kasl.commerce.void.PAYMENT_CANCELLED':
    '판매자가 결제를 취소했습니다. 결제한 금액 전액이 구매자에게 환급됩니다.',
  'kasl.commerce.void.PAYMENT_FAILED': '결제하지 못해 주문이 취소되었습니다.',
  'kasl.commerce.void.BUYER_LEFT': '구매자가 회원에서 탈퇴해 주문이 취소되었습니다.',
  'kasl.commerce.detail.toConfirm': '주문 확인하고 결제하기',
  'kasl.commerce.detail.toConfirmFree': '주문 확인하고 확정하기',
  'kasl.commerce.detail.payment': '결제 내용',
  'kasl.commerce.paid.amount': '결제한 금액',
  'kasl.commerce.paid.method': '결제 방법',
  'kasl.commerce.paid.method.CARD': '카드',
  'kasl.commerce.paid.installment': '할부',
  'kasl.commerce.paid.installment.once': '일시불',
  'kasl.commerce.paid.installment.months': '{count}개월',
  'kasl.commerce.paid.approvedAt': '결제한 시각',
  'kasl.commerce.paid.approvalNumber': '승인 번호',
  'kasl.commerce.refunds.title': '환급',
  'kasl.commerce.refunds.completed': '{date}에 판매자가 {amount}원의 환급을 마쳤습니다.',
  'kasl.commerce.refunds.requested':
    '{date}에 판매자가 {amount}원의 환급을 요청해 처리하고 있습니다.',
  'kasl.commerce.refunds.correction': '판매자가 {date}에 구매자에게 환급할 금액을 정정했습니다.',
  'kasl.commerce.refunds.correction.amounts':
    '정정하기 전 환급 금액: {before}원, 정정한 환급 금액: {after}원, 그 가운데 정정할 때까지 환급한 금액: {refunded}원',
  'kasl.commerce.refunds.correction.basis': '판매자가 금액을 정정한 근거: {basis}',
  'kasl.commerce.refunds.correction.reason': '판매자가 작성한 정정 이유: {reason}',
  'kasl.commerce.refunds.correction.ended': '판매자는 이 환급에서 구매자에게 더 환급하지 않습니다.',
  'kasl.commerce.refunds.correction.basis.ENTRY_MISTAKE':
    '판매자가 환급 금액을 잘못 입력했거나 환급을 잘못 등록함',
  'kasl.commerce.refunds.correction.basis.PARTIAL_USE':
    '구매자가 상품의 일부를 사용하거나 소비함(전자상거래법 제18조 제8항)',
  'kasl.commerce.refunds.correction.basis.RETURN_COST_AGREED':
    '구매자가 부담하는 반환 비용을 환급액에서 제외하기로 판매자와 구매자가 합의함(전자상거래법 제18조 제9항)',
  'kasl.commerce.refunds.correction.basis.INITIAL_SHIPPING': '약관에 따른 처음 배송비',
  'kasl.commerce.refunds.correction.basis.OTHER': '그 밖의 이유',
  'kasl.commerce.refunds.correction.basis.SUPPLIED':
    '판매자가 공급할 수 없다고 등록했지만 구매자에게 상품을 공급함',
  'kasl.commerce.refunds.correction.basis.REFUNDED_BEFORE_RESTORE': '이미 환급한 금액을 확인함',
  'kasl.commerce.refunds.correction.basis.AGREED_WITH_BUYER':
    '판매자와 구매자가 환급 금액을 다시 합의함',
  'kasl.commerce.refunds.amountHelp':
    '환급할 금액이나 그 근거에 동의하지 않으면 사이트의 문의처로 판매자에게 알려 주세요. 판매자와 해결하지 못하면 소비자상담센터(국번 없이 1372)에 상담을 신청할 수 있습니다.',
  'kasl.commerce.refunds.card': '카드 결제의 취소가 이용 대금에 반영되는 날은 카드사마다 다릅니다.',

  // 계약 문서
  'kasl.commerce.contract.link': '계약 내용을 적은 문서 보기',
  'kasl.commerce.contract.lead':
    '판매자가 구매자에게 교부한 계약 내용입니다. 인쇄하거나 파일로 저장해 보관할 수 있습니다.',
  'kasl.commerce.contract.sentAt': '{date}에 구매자의 이메일 주소로 보냈습니다.',
  'kasl.commerce.contract.rewritten':
    '판매자가 판매자의 정보를 추가하여 {date}에 다시 작성한 문서입니다. 그 밖의 계약 내용은 주문이 확인된 때에 작성한 문서와 같습니다.',
  'kasl.commerce.contract.failed':
    '구매자의 이메일 주소로 보내지 못했습니다. 이 화면에서 인쇄하거나 파일로 저장해 주세요.',
  'kasl.commerce.contract.print': '인쇄',
  'kasl.commerce.contract.save': '파일로 저장',
  'kasl.commerce.contract.saved': '계약 내용을 적은 문서를 파일로 저장했습니다.',
  'kasl.commerce.contract.fileName': '계약 내용 {number}.txt',

  // 청약철회
  'kasl.commerce.withdrawal.section': '청약철회',
  'kasl.commerce.withdrawal.until': '마음이 바뀌어 하는 청약철회는 {date}까지 신청할 수 있습니다.',
  'kasl.commerce.withdrawal.untilNotStarted':
    '마음이 바뀌어 하는 청약철회의 기간은 구매자가 계약 내용을 적은 문서와 상품을 모두 받은 때(용역이나 디지털 콘텐츠는 제공이 시작된 때)부터 셉니다. 그 전에도 신청할 수 있습니다.',
  'kasl.commerce.withdrawal.untilNotAsAgreed':
    '상품이 표시·광고나 계약의 내용과 다른 경우에는 {date}까지, 그 사실을 알았거나 알 수 있었던 날부터 30일 안에 신청할 수 있습니다.',
  'kasl.commerce.withdrawal.restricted':
    '다음 상품은 마음이 바뀌어 하는 청약철회가 제한될 수 있습니다: {names}. 표시·광고나 계약의 내용과 다르면 제한되지 않습니다.',
  'kasl.commerce.withdrawal.link': '청약철회 신청하기',
  'kasl.commerce.returnCost.BUYER_AMOUNT':
    '마음이 바뀌어 청약철회를 하면 구매자가 상품을 돌려보내는 비용 {amount}원을 부담합니다. 주문한 상품을 모두 돌려보낼 때의 금액입니다. 상품이 표시·광고나 계약의 내용과 다르면 판매자가 부담합니다.',
  'kasl.commerce.returnCost.BUYER_METHOD':
    '마음이 바뀌어 청약철회를 하면 구매자가 상품을 돌려보내는 비용을 부담합니다. 금액을 산정하는 방법: {method} 상품이 표시·광고나 계약의 내용과 다르면 판매자가 부담합니다.',
  'kasl.commerce.returnCost.SELLER':
    '마음이 바뀌어 청약철회를 해도 판매자가 상품을 돌려보내는 비용을 부담합니다.',
  'kasl.commerce.withdrawal.closed.title': '이 화면에서 청약철회를 신청할 수 없습니다',
  'kasl.commerce.withdrawal.closed.body':
    '이 사이트의 기록으로 계산하면 청약철회를 할 수 있는 기간이 지났거나 이미 처리한 주문입니다. 계산이 다르다고 생각하거나 상품에 문제가 있으면 판매자에게 알려 주세요.',
  'kasl.commerce.withdrawal.pending.title': '이미 접수한 청약철회 신청이 있습니다',
  'kasl.commerce.withdrawal.pending.body': '판매자가 확인한 결과는 주문 상세에 표시됩니다.',
  'kasl.commerce.withdrawal.pending.requests': '판매자가 확인하는 중인 신청',
  'kasl.commerce.withdrawal.pending.more':
    '판매자가 확인하는 중인 신청이 있습니다. 이 화면에서는 아직 신청하지 않은 상품만 추가로 신청합니다.',
  'kasl.commerce.withdrawal.items.legend': '청약철회할 상품',
  'kasl.commerce.withdrawal.items.why':
    '판매자가 환급하고 돌려받을 상품을 확인할 수 있도록 여쭙습니다. 처음에는 모두 선택되어 있습니다. 계약을 유지할 상품은 선택을 해제해 주세요.',
  'kasl.commerce.withdrawal.items.available': '청약철회할 수 있는 수량: {count}개',
  'kasl.commerce.withdrawal.items.quantity': '{name}: 청약철회할 수량',
  'kasl.commerce.withdrawal.items.unit': '개',
  'kasl.commerce.withdrawal.items.required': '청약철회할 상품을 하나 이상 선택해 주세요.',
  'kasl.commerce.withdrawal.items.quantityRequired': '청약철회할 수량을 입력해 주세요.',
  'kasl.commerce.withdrawal.items.one': '{name} {count}개',
  'kasl.commerce.withdrawal.items.result':
    '구매자가 신청한 수량 {requested}개, 판매자가 수락한 수량 {accepted}개, 거절한 수량 {rejected}개',
  'kasl.commerce.withdrawal.lead':
    '이 화면에서 신청하면 구매자가 오늘 판매자에게 청약철회의 뜻을 알린 것으로 접수합니다.',
  'kasl.commerce.withdrawal.ground': '청약철회의 이유',
  'kasl.commerce.withdrawal.groundWhy':
    '상품을 돌려보내는 비용을 구매자와 판매자 가운데 누가 부담하는지, 언제까지 신청할 수 있는지가 이유에 따라 달라 여쭙습니다.',
  'kasl.commerce.withdrawal.groundRequired': '청약철회의 이유를 선택해 주세요.',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND': '마음이 바뀌었습니다',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND.goodsHelp':
    '상품을 판매자에게 돌려보내는 비용은 구매자가 부담합니다.',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND.sellerBears':
    '상품을 판매자에게 돌려보내는 비용은 판매자가 부담합니다.',
  'kasl.commerce.withdrawal.ground.NOT_AS_AGREED': '상품이 표시·광고나 계약의 내용과 다릅니다',
  'kasl.commerce.withdrawal.ground.NOT_AS_AGREED.goodsHelp':
    '상품을 판매자에게 돌려보내는 비용은 판매자가 부담합니다.',
  'kasl.commerce.withdrawal.knownOn': '내용이 다르다는 것을 알게 된 날',
  'kasl.commerce.withdrawal.knownOnHelp':
    '알게 된 날부터 30일 안에 신청할 수 있어 여쭙습니다. 기억나지 않으면 비워 두세요.',
  'kasl.commerce.withdrawal.detail': '상세 내용',
  'kasl.commerce.withdrawal.detailHelp':
    '판매자가 확인하는 데 도움이 되는 내용이 있으면 입력해 주세요.',
  'kasl.commerce.withdrawal.refund.title': '환급과 상품의 반환',
  'kasl.commerce.withdrawal.refund.goods':
    '배송받은 상품: 판매자는 구매자가 돌려보낸 상품을 받은 날부터 3영업일 안에 대금을 환급합니다. 상품을 돌려보내는 방법은 판매자에게 문의해 주세요.',
  'kasl.commerce.withdrawal.refund.others':
    '아직 공급받지 않은 상품, 용역과 디지털 콘텐츠: 판매자는 구매자가 청약철회를 한 날부터 3영업일 안에 대금을 환급합니다.',
  'kasl.commerce.withdrawal.refund.amount':
    '환급할 금액은 판매자가 확인한 뒤 구매자에게 알립니다. 이미 사용했거나 일부 소비한 부분이 있으면 그만큼 적을 수 있습니다.',
  'kasl.commerce.withdrawal.submit': '청약철회 신청',
  'kasl.commerce.withdrawal.back': '신청하지 않고 주문 상세로 이동',
  'kasl.commerce.withdrawal.leave':
    '작성한 청약철회 신청이 접수되지 않았습니다. 나가면 입력한 내용이 삭제됩니다.',
  'kasl.commerce.withdrawal.done.title': '청약철회 신청을 접수했습니다',
  'kasl.commerce.withdrawal.done.body':
    '구매자가 {date}에 판매자에게 청약철회의 뜻을 알린 것으로 접수했습니다. 판매자가 확인한 결과는 주문 상세에 표시됩니다.',
  'kasl.commerce.withdrawal.requests': '신청 내역',
  'kasl.commerce.withdrawal.request': '{date}에 신청한 청약철회: {items}',
  'kasl.commerce.withdrawal.requestedGround': '구매자가 선택한 이유: {ground}',
  'kasl.commerce.withdrawal.acceptedGround': '판매자가 수락한 근거: {ground}',
  'kasl.commerce.withdrawal.acceptedGround.CHANGE_OF_MIND':
    '일반 청약철회(상품을 돌려보내는 비용은 구매자가 부담)',
  'kasl.commerce.withdrawal.acceptedGround.CHANGE_OF_MIND.sellerBears':
    '일반 청약철회(상품을 돌려보내는 비용은 판매자가 부담)',
  'kasl.commerce.withdrawal.acceptedGround.NOT_AS_AGREED':
    '상품이 표시·광고나 계약의 내용과 다름(상품을 돌려보내는 비용은 판매자가 부담)',
  'kasl.commerce.withdrawal.acceptedGroundReason':
    '판매자가 구매자의 신청과 다른 근거로 수락한 이유: {reason}',
  'kasl.commerce.withdrawal.status.REQUESTED': '판매자가 확인하고 있습니다',
  'kasl.commerce.withdrawal.status.ACCEPTED': '판매자가 청약철회를 수락했습니다',
  'kasl.commerce.withdrawal.status.PARTLY_ACCEPTED':
    '판매자가 청약철회의 일부를 수락하고 나머지를 거절했습니다',
  'kasl.commerce.withdrawal.status.REJECTED': '판매자가 청약철회를 거절했습니다',
  'kasl.commerce.withdrawal.status.CANCELLED_BY_BUYER': '구매자가 신청을 취소했습니다',
  'kasl.commerce.withdrawal.refundDueOn': '판매자는 {date}까지 구매자에게 대금을 환급해야 합니다.',
  'kasl.commerce.withdrawal.due.from':
    '판매자는 구매자가 청약철회를 한 날({date})부터 3영업일 안에 대금을 환급해야 합니다.',
  'kasl.commerce.withdrawal.due.goods':
    '배송받은 상품의 대금은 판매자가 상품을 돌려받은 날부터 3영업일 안에 구매자에게 환급해야 합니다.',
  'kasl.commerce.withdrawal.due.goodsFrom':
    '배송받은 상품의 대금은 판매자가 상품을 돌려받은 날({date})부터 3영업일 안에 구매자에게 환급해야 합니다.',
  'kasl.commerce.withdrawal.due.others':
    '그 밖의 상품의 대금은 판매자가 {date}까지 구매자에게 환급해야 합니다.',
  'kasl.commerce.withdrawal.due.othersFrom':
    '그 밖의 상품의 대금은 구매자가 청약철회를 한 날({date})부터 3영업일 안에 판매자가 구매자에게 환급해야 합니다.',
  'kasl.commerce.withdrawal.acceptedRefund': '판매자가 구매자에게 환급할 금액: {amount}원',
  'kasl.commerce.withdrawal.shortfallBasis':
    '판매자가 수락한 상품의 대금보다 적게 환급하는 근거: {basis}',
  'kasl.commerce.withdrawal.shortfallReason': '판매자가 작성한 이유: {reason}',
  'kasl.commerce.withdrawal.shortfallBasis.PARTIAL_USE':
    '구매자가 상품의 일부를 사용하거나 소비함(전자상거래법 제18조 제8항)',
  'kasl.commerce.withdrawal.shortfallBasis.RETURN_COST_AGREED':
    '구매자가 부담하는 반환 비용을 환급액에서 제외하기로 구매자와 합의함(전자상거래법 제18조 제9항)',
  'kasl.commerce.withdrawal.shortfallBasis.INITIAL_SHIPPING': '약관에 따른 처음 배송비',
  'kasl.commerce.withdrawal.shortfallBasis.OTHER': '그 밖의 이유',
  'kasl.commerce.withdrawal.rejection': '판매자가 알린 거절 이유: {reason}',
  'kasl.commerce.withdrawal.rejectionBasis': '판매자가 거절한 근거: {basis}',
  'kasl.commerce.withdrawal.ordinaryRejectionBasis':
    '판매자가 일반 청약철회로도 수락하지 않은 근거: {basis}',
  'kasl.commerce.withdrawal.ordinaryRejection': '판매자가 알린 일반 청약철회의 거절 이유: {reason}',
  'kasl.commerce.withdrawal.rejectionBasis.PERIOD_PASSED':
    '청약철회를 할 수 있는 기간이 지났습니다(전자상거래법 제17조 제1항·제3항)',
  'kasl.commerce.withdrawal.rejectionBasis.DAMAGED_BY_BUYER':
    '구매자의 책임으로 상품이 없어지거나 훼손되었습니다(전자상거래법 제17조 제2항 제1호)',
  'kasl.commerce.withdrawal.rejectionBasis.USED':
    '구매자가 사용하거나 일부를 소비해 상품의 가치가 현저히 감소했습니다(전자상거래법 제17조 제2항 제2호)',
  'kasl.commerce.withdrawal.rejectionBasis.TIME_PASSED':
    '시간이 지나 다시 판매하기 어려울 정도로 상품의 가치가 현저히 감소했습니다(전자상거래법 제17조 제2항 제3호)',
  'kasl.commerce.withdrawal.rejectionBasis.PACKAGE_OPENED':
    '복제할 수 있는 상품의 포장이 훼손되었습니다(전자상거래법 제17조 제2항 제4호)',
  'kasl.commerce.withdrawal.rejectionBasis.SUPPLY_STARTED':
    '용역이나 디지털 콘텐츠의 제공이 시작되었습니다(전자상거래법 제17조 제2항 제5호)',
  'kasl.commerce.withdrawal.rejectionBasis.MADE_TO_ORDER':
    '주문에 따라 개별적으로 만든 상품이고, 구매자가 주문할 때 청약철회를 할 수 없다는 데 동의했습니다(전자상거래법 제17조 제2항 제6호, 시행령 제21조)',
  'kasl.commerce.withdrawal.rejectionBasis.AS_AGREED':
    '판매자가 확인한 결과 상품이 표시·광고나 계약의 내용과 다르지 않습니다(전자상거래법 제17조 제3항)',
  'kasl.commerce.withdrawal.rejectionHelp':
    '거절 이유가 사실과 다르다고 생각하면 판매자에게 알려 주세요. 판매자와 해결하지 못하면 소비자상담센터(국번 없이 1372)에 상담을 신청할 수 있습니다.',
  'kasl.commerce.withdrawal.cancel': '{date}에 신청한 청약철회 취소: {items}',
  'kasl.commerce.withdrawal.cancelTitle': '청약철회 신청을 취소할까요?',
  'kasl.commerce.withdrawal.cancelBody':
    '취소하면 계약이 그대로 유지됩니다. 청약철회를 할 수 있는 기간이 지나면 다시 신청할 수 없습니다.',
  'kasl.commerce.withdrawal.cancelConfirm': '신청 취소',
  'kasl.commerce.withdrawal.cancelStay': '신청 유지',
  'kasl.commerce.withdrawal.cancelled': '청약철회 신청을 취소했습니다.',

  // 실패
  'kasl.commerce.error.rateLimited': '요청이 많아 잠시 받지 않습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.commerce.error.rateLimitedFor':
    '요청이 많아 잠시 받지 않습니다. {minutes}분 뒤 다시 시도해 주세요.',
  'kasl.commerce.error.network':
    '서버에 연결하지 못했습니다. 인터넷 연결을 확인한 뒤 다시 시도해 주세요.',
  'kasl.commerce.error.unknown': '처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요.',
  'kasl.commerce.error.unknownTrace':
    '처리하지 못했습니다. 잠시 뒤 다시 시도해 주세요. 계속되면 판매자에게 추적 번호 {traceId}를 알려 주세요.',
} as const;
