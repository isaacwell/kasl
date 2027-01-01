/** 주문·결제 모듈(선택 모듈 `kasl-commerce`)의 관리자 화면 문구: 주문, 청약철회와 환급 */
export const koCommerceAdmin = {
  'kasl.commerceAdmin.none': '없음',
  'kasl.commerceAdmin.unnamed': '이 화면에 이름이 등록되지 않은 항목',
  'kasl.commerceAdmin.choose': '선택',
  'kasl.commerceAdmin.unit.won': '원',
  'kasl.commerceAdmin.field.status': '상태',
  'kasl.commerceAdmin.filter': '조건',
  'kasl.commerceAdmin.search': '검색어',
  'kasl.commerceAdmin.emptyFiltered':
    '조건에 맞는 내역이 없습니다. 조건이나 검색어를 변경해 주세요.',
  'kasl.commerceAdmin.date.required': '날짜를 입력해 주세요.',
  'kasl.commerceAdmin.date.future': '오늘까지의 날짜를 입력해 주세요.',
  'kasl.commerceAdmin.actor.admin': '관리자 {id}번',
  'kasl.commerceAdmin.actor.member': '회원 {id}번',
  'kasl.commerceAdmin.actor.system': '자동 처리',
  'kasl.commerceAdmin.due.notStarted': '아직 시작하지 않음',
  'kasl.commerceAdmin.due.left': '{count}영업일 남음',
  'kasl.commerceAdmin.due.passed': '{count}영업일 지남',
  'kasl.commerceAdmin.due.notApplicable': '해당 없음',
  'kasl.commerceAdmin.due.unknown':
    '공휴일을 확인할 수 없는 해라서 날짜를 계산하지 못했습니다. 3영업일 안에 환급해 주세요.',
  'kasl.commerceAdmin.due.others': '그 밖의 상품:',
  'kasl.commerceAdmin.due.goods': '배송한 상품:',
  'kasl.commerceAdmin.due.fromReturn': '판매자가 돌려받은 날부터 3영업일',
  'kasl.commerceAdmin.due.fromReturnedOn': '판매자가 돌려받은 날({date})부터 3영업일',

  // 주문 목록
  'kasl.commerceAdmin.orders.title': '주문',
  'kasl.commerceAdmin.orders.description':
    '구매자의 주문과 결제를 확인하고, 상품의 공급을 기록합니다. 구매자의 이메일 주소는 일부를 가려 표시합니다.',
  'kasl.commerceAdmin.orders.menuHint': '주문과 결제의 확인, 상품의 공급 기록',
  'kasl.commerceAdmin.orders.form': '주문 검색 조건',
  'kasl.commerceAdmin.orders.search.help':
    '주문 번호나 구매자의 이름, 이메일 주소의 일부를 입력합니다.',
  'kasl.commerceAdmin.orders.caption': '주문 목록',
  'kasl.commerceAdmin.orders.summary': '모두 {total}건. 최근 주문 순서입니다.',
  'kasl.commerceAdmin.orders.summaryOldest': '모두 {total}건. 오래된 주문 순서입니다.',
  'kasl.commerceAdmin.orders.empty': '주문이 없습니다.',
  'kasl.commerceAdmin.orders.buyer': '구매자',
  'kasl.commerceAdmin.orders.filter.ALL': '모든 주문',
  'kasl.commerceAdmin.orders.filter.PENDING': '결제 전인 주문',
  'kasl.commerceAdmin.orders.filter.TO_SUPPLY': '공급을 마치지 않은 주문',
  'kasl.commerceAdmin.orders.filter.FOLLOWUP': '결제되었지만 처리하지 못한 주문',
  'kasl.commerceAdmin.orders.filter.CANCEL_FAILED': '자동으로 취소하지 못한 결제가 있는 주문',
  'kasl.commerceAdmin.orders.filter.NO_DEADLINE': '결제 기한이 없는 결제 전 주문',

  // 주문 상세
  'kasl.commerceAdmin.order.title': '주문 상세',
  'kasl.commerceAdmin.order.heading': '주문 {number}',
  'kasl.commerceAdmin.order.notFound': '주문을 찾을 수 없습니다',
  'kasl.commerceAdmin.order.notFound.body':
    '주소가 올바르지 않거나 보존 기간이 지나 삭제된 주문입니다.',
  'kasl.commerceAdmin.order.section': '주문 정보',
  'kasl.commerceAdmin.order.status.PENDING': '결제 전',
  'kasl.commerceAdmin.order.status.PAID_PENDING': '결제됨, 처리하지 못함',
  'kasl.commerceAdmin.order.status.CONFIRMED': '주문 완료',
  'kasl.commerceAdmin.order.status.COMPLETED': '공급 완료',
  'kasl.commerceAdmin.order.status.VOID': '주문 취소됨',
  'kasl.commerceAdmin.order.status.CANCELLED': '계약 취소됨',
  'kasl.commerceAdmin.order.flag.checking': '결제 결과 확인 중',
  'kasl.commerceAdmin.order.flag.followup': '주문 처리 실패',
  'kasl.commerceAdmin.order.flag.cancelFailed': '결제 취소 실패',
  'kasl.commerceAdmin.order.flag.withdrawal': '청약철회 처리 필요',
  'kasl.commerceAdmin.order.flag.noDeadline': '결제 기한 없음',
  'kasl.commerceAdmin.order.void.BY_SITE': '판매자가 주문을 취소함',
  'kasl.commerceAdmin.order.void.REPLACED': '새 주문으로 대체함',
  'kasl.commerceAdmin.order.void.EXPIRED': '결제 기한이 지남',
  'kasl.commerceAdmin.order.void.PAYMENT_CANCELLED':
    '결제되었지만 처리하지 못해 관리자가 결제를 취소함',
  'kasl.commerceAdmin.order.void.PAYMENT_FAILED': '정기 결제의 대금을 결제하지 못함',
  'kasl.commerceAdmin.order.void.BUYER_LEFT': '구매자가 결제하기 전에 탈퇴함',
  'kasl.commerceAdmin.order.voidCause': '취소된 원인',
  'kasl.commerceAdmin.order.voidReason': '취소한 이유',
  'kasl.commerceAdmin.order.voidedAt': '취소된 시각',
  'kasl.commerceAdmin.order.by': '{time}, {actor}',
  'kasl.commerceAdmin.order.placedAt': '주문한 시각',
  'kasl.commerceAdmin.order.payableUntil': '결제 기한',
  'kasl.commerceAdmin.order.confirmedAt': '주문이 완료된 시각',
  'kasl.commerceAdmin.order.notConfirmed': '아직 완료되지 않음',
  'kasl.commerceAdmin.order.completedAt': '공급을 마친 시각',
  'kasl.commerceAdmin.order.cancelledAt': '계약이 취소된 시각',
  'kasl.commerceAdmin.order.siteReference': '사이트의 참조 번호',
  'kasl.commerceAdmin.order.locale': '구매자가 사용한 언어',
  'kasl.commerceAdmin.order.replaces': '이 주문으로 대체하기 전의 주문:',
  'kasl.commerceAdmin.order.replacedBy': '이 주문을 대체한 새 주문:',
  'kasl.commerceAdmin.order.related': '{number}({amount}, {time}에 주문)',
  'kasl.commerceAdmin.order.member': '회원',
  'kasl.commerceAdmin.order.memberLeft': '탈퇴한 회원',
  'kasl.commerceAdmin.contact.erased': '보관하고 있는 정보가 없음',
  'kasl.commerceAdmin.contact.noName': '구매자가 입력하지 않음',
  'kasl.commerceAdmin.order.actions': '주문 처리',
  'kasl.commerceAdmin.order.noActions': '지금 처리할 수 있는 작업이 없습니다.',
  'kasl.commerceAdmin.order.noPermission': '처리하는 권한이 없어 내용만 확인할 수 있습니다.',
  'kasl.commerceAdmin.order.checkPayment': '결제 상태 확인',
  'kasl.commerceAdmin.order.checkPayment.done':
    '결제대행 업체에 결제 상태를 확인했습니다. 결과는 아래 결제 내역에 표시됩니다.',
  'kasl.commerceAdmin.order.retry': '주문 다시 처리',
  'kasl.commerceAdmin.order.retry.body':
    '구매자가 결제한 주문의 처리를 다시 시도합니다. 구매자의 대금은 다시 결제되지 않습니다.',
  'kasl.commerceAdmin.order.retry.done': '주문을 처리했습니다.',
  'kasl.commerceAdmin.order.cancelPayment': '결제 취소',
  'kasl.commerceAdmin.order.cancelPayment.body':
    '판매자가 구매자에게 결제한 금액 전액({amount})을 환급하고 주문을 취소합니다. 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.order.cancelPayment.reasonHelp':
    '나중에 구매자의 문의에 답하고 처리한 근거를 확인할 수 있도록 이유를 기록합니다. 구매자에게는 표시하지 않습니다.',
  'kasl.commerceAdmin.order.cancelPayment.done':
    '구매자의 결제를 취소했습니다. 환급의 결과는 아래 환급 내역에 표시됩니다.',
  'kasl.commerceAdmin.order.followup.body':
    '구매자의 대금은 결제되었지만 주문을 처리하지 못했습니다. 주문을 다시 처리하거나, 처리할 수 없으면 결제를 취소해 구매자에게 환급해 주세요.',
  'kasl.commerceAdmin.order.followup.failed':
    '처리에 {count}번 실패했습니다. 마지막 실패: {time}. 오류: {error}',
  'kasl.commerceAdmin.order.guard.title': '사이트의 주문 확인 오류',
  'kasl.commerceAdmin.order.guard.body':
    '구매자가 결제하려고 할 때 사이트의 주문 확인에서 오류가 발생해 결제하지 못했습니다. 사이트 개발자에게 알려 주세요. 마지막 오류: {time}. 오류: {error}',
  'kasl.commerceAdmin.order.withdrawals': '청약철회 내역',
  'kasl.commerceAdmin.order.withdrawals.empty': '구매자가 신청한 청약철회가 없습니다.',

  // 상품
  'kasl.commerceAdmin.line.name': '상품',
  'kasl.commerceAdmin.line.kind': '종류',
  'kasl.commerceAdmin.line.kind.NONE': '공급할 것이 없음',
  'kasl.commerceAdmin.line.kind.GOODS': '배송하는 물건',
  'kasl.commerceAdmin.line.kind.DIGITAL': '디지털 콘텐츠',
  'kasl.commerceAdmin.line.kind.SERVICE': '용역',
  'kasl.commerceAdmin.line.noSupply': '공급을 시작하지 않음',
  'kasl.commerceAdmin.line.startedAt': '공급 시작: {time}',
  'kasl.commerceAdmin.line.rule': '청약철회의 제한',
  'kasl.commerceAdmin.line.withdrawn': '청약철회한 수량 {count}',
  'kasl.commerceAdmin.line.rule.UNRESTRICTED': '제한 없음',
  'kasl.commerceAdmin.line.rule.MADE_TO_ORDER': '주문에 따라 개별적으로 만드는 상품',
  'kasl.commerceAdmin.line.rule.SERVICE_ONCE_STARTED': '용역의 제공을 시작하면 제한',
  'kasl.commerceAdmin.line.rule.DIGITAL_ONCE_STARTED': '디지털 콘텐츠의 제공을 시작하면 제한',
  'kasl.commerceAdmin.line.rule.CONDITIONAL': '표시한 조건에 해당하면 제한',
  'kasl.commerceAdmin.line.limit.USED': '사용해 가치가 현저히 감소하면 제한',
  'kasl.commerceAdmin.line.limit.TIME_PASSED': '시간이 지나 가치가 현저히 감소하면 제한',
  'kasl.commerceAdmin.line.limit.PACKAGE_OPENED': '복제할 수 있는 상품의 포장을 훼손하면 제한',

  // 결제
  'kasl.commerceAdmin.payment.title': '결제 내역',
  'kasl.commerceAdmin.payment.empty': '구매자가 결제를 시도하지 않았습니다.',
  'kasl.commerceAdmin.payment.createdAt': '결제를 시작한 시각',
  'kasl.commerceAdmin.payment.amount': '결제 금액',
  'kasl.commerceAdmin.payment.status.READY': '결제 창을 연 상태',
  'kasl.commerceAdmin.payment.status.CONFIRMING': '승인 요청 중',
  'kasl.commerceAdmin.payment.status.PAID': '결제됨',
  'kasl.commerceAdmin.payment.status.FAILED': '결제 실패',
  'kasl.commerceAdmin.payment.status.UNKNOWN': '결과 확인 중',
  'kasl.commerceAdmin.payment.status.EXPIRED': '구매자가 결제를 마치지 않음',
  'kasl.commerceAdmin.payment.failureCode': '업체의 오류 코드: {code}',
  'kasl.commerceAdmin.payment.checkedAt': '마지막으로 확인한 시각: {time}',
  'kasl.commerceAdmin.payment.installment': '할부 {count}개월',
  'kasl.commerceAdmin.payment.recurring': '정기 결제',
  'kasl.commerceAdmin.payment.reference': '결제 번호',
  'kasl.commerceAdmin.payment.approvalNumber': '승인 번호: {number}',
  'kasl.commerceAdmin.payment.providerId': '업체의 결제 번호: {id}',
  'kasl.commerceAdmin.payment.attemptRef': '사이트의 결제 번호: {ref}',

  // 공급
  'kasl.commerceAdmin.supply.title': '공급 기록',
  'kasl.commerceAdmin.supply.body':
    '상품의 공급을 시작하거나 마친 시각을 기록합니다. 구매자의 청약철회 기간과 판매자의 환급 기한을 이 시각으로 계산하고, 구매자의 주문 상세에 표시합니다.',
  'kasl.commerceAdmin.supply.line': '기록할 상품',
  'kasl.commerceAdmin.supply.line.all': '공급을 마치지 않은 상품 모두',
  'kasl.commerceAdmin.supply.line.required': '기록할 상품을 선택해 주세요.',
  'kasl.commerceAdmin.supply.stage': '기록할 단계',
  'kasl.commerceAdmin.supply.stage.required': '기록할 단계를 선택해 주세요.',
  'kasl.commerceAdmin.supply.stage.started.GOODS': '판매자가 상품을 발송함',
  'kasl.commerceAdmin.supply.stage.completed.GOODS': '구매자가 상품을 받음',
  'kasl.commerceAdmin.supply.stage.started.SERVICE': '판매자가 구매자에게 제공을 시작함',
  'kasl.commerceAdmin.supply.stage.completed.SERVICE': '판매자가 구매자에게 제공을 마침',
  'kasl.commerceAdmin.supply.stage.started.MIXED': '판매자가 상품을 발송했거나 제공을 시작함',
  'kasl.commerceAdmin.supply.stage.completed.MIXED':
    '구매자가 상품을 받았거나 판매자가 제공을 마침',
  'kasl.commerceAdmin.supply.at': '시각',
  'kasl.commerceAdmin.supply.at.help': '기록하는 시각이 아니라 실제로 공급한 시각을 입력합니다.',
  'kasl.commerceAdmin.supply.at.required': '날짜와 시각을 모두 입력해 주세요.',
  'kasl.commerceAdmin.supply.at.future': '지금까지의 시각을 입력해 주세요.',
  'kasl.commerceAdmin.supply.submit': '기록 저장',
  'kasl.commerceAdmin.supply.done': '상품의 공급을 기록했습니다.',

  // 계약 문서와 확인 기록
  'kasl.commerceAdmin.contract.title': '계약 내용을 적은 문서',
  'kasl.commerceAdmin.contract.none':
    '문서를 아직 만들지 않았습니다. 주문이 완료되면 자동으로 만들어 구매자에게 보냅니다.',
  'kasl.commerceAdmin.contract.createdAt': '만든 시각',
  'kasl.commerceAdmin.contract.sentAt': '구매자에게 보낸 시각',
  'kasl.commerceAdmin.contract.notSent': '아직 보내지 않음',
  'kasl.commerceAdmin.contract.failedAt': '발송 결과',
  'kasl.commerceAdmin.contract.failed':
    '{time}에 구매자의 이메일 주소로 전달하지 못했습니다. 주소를 확인하고 다른 방법으로 전달해 주세요.',
  'kasl.commerceAdmin.contract.noAddress':
    '문서에 판매자의 주소가 없습니다. 이 문서로는 구매자의 청약철회 기간이 시작하지 않습니다(전자상거래법 제17조 제1항 제2호). "사업자 정보"에 주소를 입력한 뒤 문서를 다시 보내면, 판매자의 정보를 추가한 새 문서를 작성해 구매자에게 보냅니다. 그 밖의 계약 내용은 변경하지 않으며 이 문서는 이력으로 보존합니다.',
  'kasl.commerceAdmin.contract.rewritten':
    '처음 작성한 문서에 판매자의 주소가 없어 판매자의 정보를 추가하여 다시 작성한 문서입니다. 청약철회 기간은 구매자가 이 문서를 받은 날과 상품을 받은 날 가운데 늦은 날부터 계산합니다.',
  'kasl.commerceAdmin.contract.earlier': '다시 작성하기 전의 문서(판매자의 주소 없음)',
  'kasl.commerceAdmin.contract.resend': '계약 문서 다시 보내기',
  'kasl.commerceAdmin.contract.resend.body':
    '계약 내용을 적은 문서를 구매자의 이메일 주소({email})로 다시 보냅니다.',
  'kasl.commerceAdmin.contract.resend.rewrite':
    '작성한 문서에 판매자의 주소가 없으므로, 현재의 "사업자 정보"를 추가한 새 문서를 작성해 구매자의 이메일 주소({email})로 보냅니다. 그 밖의 계약 내용은 변경하지 않습니다.',
  'kasl.commerceAdmin.contract.resend.done':
    '계약 내용을 적은 문서를 구매자에게 다시 보내도록 요청했습니다.',
  'kasl.commerceAdmin.confirmations.title': '구매자가 주문할 때 확인한 내용',
  'kasl.commerceAdmin.confirmations.empty': '구매자가 확인한 기록이 없습니다.',
  'kasl.commerceAdmin.confirmations.item': '확인한 내용',
  'kasl.commerceAdmin.confirmations.item.contents': '주문의 내용과 금액',
  'kasl.commerceAdmin.confirmations.item.minor': '미성년자의 계약 취소에 관한 안내',
  'kasl.commerceAdmin.confirmations.item.period': '청약철회를 할 수 있는 기간과 방법',
  'kasl.commerceAdmin.confirmations.item.returnCost': '청약철회한 상품을 돌려보내는 비용',
  'kasl.commerceAdmin.confirmations.item.limit': '청약철회의 제한',
  'kasl.commerceAdmin.confirmations.item.madeToOrder':
    '주문에 따라 만드는 상품의 청약철회 제한에 대한 동의',
  'kasl.commerceAdmin.confirmations.item.recurring': '정기 결제의 금액과 주기, 해지 방법',
  'kasl.commerceAdmin.confirmations.item.termsOfUse': '이 주문에 적용되는 이용약관',
  'kasl.commerceAdmin.confirmations.confirmedAt': '확인한 시각',

  // 환급
  'kasl.commerceAdmin.refunds.title': '환급 내역',
  'kasl.commerceAdmin.refunds.description':
    '판매자가 구매자에게 환급한 내역과 처리 상태를 확인합니다. 실패한 환급은 주문 상세에서 다시 요청합니다.',
  'kasl.commerceAdmin.refunds.form': '환급 검색 조건',
  'kasl.commerceAdmin.refunds.search.help':
    '주문 번호나 구매자의 이름, 이메일 주소의 일부를 입력합니다.',
  'kasl.commerceAdmin.refunds.caption': '환급 목록',
  'kasl.commerceAdmin.refunds.summary': '모두 {total}건. 최근 요청 순서입니다.',
  'kasl.commerceAdmin.refunds.empty': '환급한 내역이 없습니다.',
  'kasl.commerceAdmin.refunds.emptyOrder': '이 주문에서 환급한 내역이 없습니다.',
  'kasl.commerceAdmin.refunds.filter.ALL': '모든 환급',
  'kasl.commerceAdmin.refunds.filter.IN_PROGRESS': '처리 중인 환급',
  'kasl.commerceAdmin.refunds.filter.FAILED': '실패한 환급',
  'kasl.commerceAdmin.refunds.filter.FOLLOWUP': '환급했지만 주문에 반영하지 못한 환급',
  'kasl.commerceAdmin.refund.requestedAt': '환급을 요청한 시각',
  'kasl.commerceAdmin.refund.amount': '환급 금액',
  'kasl.commerceAdmin.refund.status.REQUESTED': '처리 중',
  'kasl.commerceAdmin.refund.status.SUCCEEDED': '환급 완료',
  'kasl.commerceAdmin.refund.status.FAILED': '환급 실패',
  'kasl.commerceAdmin.refund.status.UNKNOWN': '결과 확인 중',
  'kasl.commerceAdmin.refund.completedAt': '환급을 마친 시각: {time}',
  'kasl.commerceAdmin.refund.dueOn': '환급 기한: {date}',
  'kasl.commerceAdmin.refund.due.others': '그 밖의 상품의 대금 {amount}: {due}',
  'kasl.commerceAdmin.refund.due.goods': '배송한 상품의 대금 {amount}: {due}',
  'kasl.commerceAdmin.refund.due.notReturned':
    '판매자가 상품을 돌려받은 날부터 3영업일 안에 환급(아직 돌려받은 기록 없음)',
  'kasl.commerceAdmin.refund.dismissedAt': '끝낸 시각: {time}, 끝낸 사람: {actor}',
  'kasl.commerceAdmin.refund.dismissedReason': '환급하지 않기로 한 이유: {reason}',
  'kasl.commerceAdmin.refund.followupError': '주문에 반영하지 못했습니다. 오류: {error}',
  'kasl.commerceAdmin.refund.failureText': '결제대행 업체의 응답: {text}',
  'kasl.commerceAdmin.refund.failure.REJECTED': '결제대행 업체가 환급을 거절했습니다.',
  'kasl.commerceAdmin.refund.failure.REFUNDED_AT_PROVIDER':
    '업체에서 환급한 금액이 확인되어 이 환급은 다시 시도할 수 없습니다. 구매자에게 더 환급하려면 환급을 새로 요청해 주세요.',
  'kasl.commerceAdmin.refund.failure.REPLACED_BY_MANUAL':
    '판매자가 직접 환급한 것으로 기록했습니다. 이 환급은 다시 요청하지 않습니다.',
  'kasl.commerceAdmin.refund.failure.DISMISSED':
    '판매자가 구매자에게 환급하지 않기로 하고 끝냈습니다. 이 환급은 다시 요청하지 않습니다.',
  'kasl.commerceAdmin.refund.failure.CORRECTED':
    '판매자가 환급 금액을 정정하고 끝냈습니다. 더 환급할 금액이 있으면 새 환급이 이어서 처리합니다.',
  'kasl.commerceAdmin.refund.correctedAt': '정정한 시각: {time}, 정정한 사람: {actor}',
  'kasl.commerceAdmin.refund.correctedAmount':
    '정정하기 전의 환급 금액: {before}, 정정한 뒤 더 환급할 금액: {after}',
  'kasl.commerceAdmin.refund.correctedBasis': '정정한 근거: {basis}',
  'kasl.commerceAdmin.refund.correctedReason': '정정한 이유: {reason}',
  'kasl.commerceAdmin.refund.number': '환급 번호 {id}',
  'kasl.commerceAdmin.refund.successor': '정정한 금액의 새 환급(환급 번호 {id}, {amount})으로 이동',
  'kasl.commerceAdmin.refund.failedRemains.title': '실패한 환급이 남아 있습니다',
  'kasl.commerceAdmin.refund.failedRemains.body':
    '실패한 환급과 같은 대금이면 여기에서 새로 처리하지 말고, 환급 내역에서 그 환급을 다시 요청하거나 직접 환급한 것으로 기록해 주세요. 그래야 환급 기한과 지연배상금이 이어집니다.',
  'kasl.commerceAdmin.refund.failedRemains.link': '실패한 환급 내역으로 이동',
  'kasl.commerceAdmin.refund.failure.AMOUNT_CHANGED':
    '결제대행 업체가 지금까지 환급한 금액이 이 사이트의 기록과 다릅니다. 업체의 관리 화면에서 환급 내역을 확인해 주세요.',
  'kasl.commerceAdmin.refund.failure.EXCEEDED':
    '요청한 금액이 환급할 수 있는 남은 금액보다 많습니다.',
  'kasl.commerceAdmin.refund.failure.PARTIAL_UNSUPPORTED':
    '결제대행 업체가 이 결제의 일부만 환급하는 것을 지원하지 않습니다.',
  'kasl.commerceAdmin.refund.failure.PAYMENT_MISMATCH':
    '결제대행 업체의 결제 정보가 이 사이트의 기록과 다릅니다. 업체의 관리 화면에서 결제를 확인해 주세요.',
  'kasl.commerceAdmin.refund.failure.FOUND_AFTER_RESTORE':
    '백업에서 복원하기 전에 처리한 것으로 보이는 환급이 결제대행 업체에서 확인되어 이 환급을 요청하지 않았습니다. 업체의 환급 내역과 대조해 주세요. 같은 환급이면 "업체의 환급과 같은 환급으로 확인"을, 다른 환급이면 "환급 다시 요청"을 선택합니다.',
  'kasl.commerceAdmin.refund.failure.PROVIDER_REFUND_FOUND':
    '결제대행 업체의 관리 화면에서 한 환급이 있어 이 환급을 요청하지 않았습니다. 같은 환급을 요청하면 구매자에게 두 번 환급되므로 업체의 환급 내역과 대조해 주세요. 같은 환급이면 "업체의 환급과 같은 환급으로 확인"을, 다른 환급이면 "환급 다시 요청"을 선택합니다.',
  'kasl.commerceAdmin.refund.restoreMatched':
    '백업에서 복원하기 전에 이미 처리한 환급으로 확인해 결제대행 업체에 다시 요청하지 않았습니다. 확인한 시각: {time}',
  'kasl.commerceAdmin.refund.providerMatch.SINGLE': '실패한 환급에서 이 금액을 제외했습니다.',
  'kasl.commerceAdmin.refund.providerMatch.ORDERED':
    '실패한 환급이 여럿이어서 기한이 빠른 환급부터 이 금액을 제외했습니다.',
  'kasl.commerceAdmin.refund.providerMatch.CONFIRMED':
    '관리자가 실패한 환급과 같은 환급으로 확인해 이 금액을 제외했습니다.',
  'kasl.commerceAdmin.refund.providerMatch.UNMATCHED': '이 금액을 제외한 실패한 환급은 없습니다.',
  'kasl.commerceAdmin.refund.providerOrdered':
    '결제대행 업체의 관리 화면에서 처리한 환급 {amount}을 기한이 빠른 환급부터 제외했습니다.',
  'kasl.commerceAdmin.refund.providerOrdered.check':
    '업체는 어느 환급을 처리한 것인지 알려 주지 않습니다. 업체의 환급 내역과 아래 환급 내역을 대조해 주세요.',
  'kasl.commerceAdmin.refund.providerOrdered.other':
    '아래에 남아 있는 환급을 먼저 처리한 것이었어도, 남은 금액을 모두 환급하면 구매자가 받는 합계는 같습니다.',
  'kasl.commerceAdmin.refund.providerOrdered.none':
    '아래의 실패한 환급과 관계없이 환급한 것이었으면, 남아 있는 환급을 처리한 뒤 제외한 금액을 구매자에게 새로 환급해 주세요.',
  'kasl.commerceAdmin.refund.reason': '환급하는 이유',
  'kasl.commerceAdmin.refund.reason.help':
    '이유에 따라 법정 환급 기한과 거래 기록이 달라져 선택합니다. 구매자가 청약철회를 한 경우에는 이 화면 대신 청약철회를 수락해 환급합니다.',
  'kasl.commerceAdmin.refund.reason.required': '환급하는 이유를 선택해 주세요.',
  'kasl.commerceAdmin.refund.reason.WITHDRAWAL': '구매자의 청약철회',
  'kasl.commerceAdmin.refund.reason.MISMATCH': '상품이 표시·광고나 계약의 내용과 다름',
  'kasl.commerceAdmin.refund.reason.SUPPLY_IMPOSSIBLE': '판매자가 상품을 공급할 수 없음',
  'kasl.commerceAdmin.refund.reason.MINOR_CANCEL': '미성년자의 계약 취소',
  'kasl.commerceAdmin.refund.reason.AGREEMENT': '판매자와 구매자의 합의',
  'kasl.commerceAdmin.refund.reason.AUTO_CANCEL': '주문과 맞지 않는 결제의 자동 취소',
  'kasl.commerceAdmin.refund.reason.PAYMENT_CANCEL': '처리하지 못한 주문의 결제 취소',
  'kasl.commerceAdmin.refund.reason.SUBSCRIPTION_CANCEL': '정기 결제의 해지',
  'kasl.commerceAdmin.refund.reason.OTHER': '그 밖의 이유',
  'kasl.commerceAdmin.refund.law.SUPPLY_IMPOSSIBLE':
    '상품을 공급하기 곤란하면 판매자는 그 이유를 구매자에게 지체 없이 알리고, 미리 받은 대금은 구매자가 지급한 날부터 3영업일 안에 환급하거나 환급에 필요한 조치를 해야 합니다(전자상거래법 제15조 제2항).',
  'kasl.commerceAdmin.refund.law.MINOR_CANCEL':
    '미성년자가 법정대리인의 동의 없이 한 계약은 미성년자 본인이나 법정대리인이 취소할 수 있습니다(민법 제5조, 제140조). 취소한 사람이 누구인지 확인하고 이유에 기록해 주세요.',
  'kasl.commerceAdmin.refund.reasonText': '이유의 상세 내용',
  'kasl.commerceAdmin.refund.reasonText.help':
    '나중에 구매자의 문의에 답하고 환급한 근거를 확인할 수 있도록 기록합니다. 구매자에게는 표시하지 않습니다.',
  'kasl.commerceAdmin.refund.reasonText.required':
    '"그 밖의 이유"를 선택했으면 상세 내용을 입력해 주세요.',
  'kasl.commerceAdmin.refund.origin': '처리 방법',
  'kasl.commerceAdmin.refund.origin.module': '이 관리자 화면에서 요청',
  'kasl.commerceAdmin.refund.origin.providerSide': '결제대행 업체의 관리 화면에서 처리',
  'kasl.commerceAdmin.refund.origin.manual': '판매자가 직접 환급({method})',
  'kasl.commerceAdmin.refund.origin.autoCancel': '자동 취소',
  'kasl.commerceAdmin.refund.delayInterest': '지연배상금: {amount}',
  'kasl.commerceAdmin.refund.delayInterest.expected':
    '예상 지연배상금(오늘 환급을 마치는 경우): {amount}',
  'kasl.commerceAdmin.refund.delayInterest.paid': '지연배상금을 지급한 날: {date}, 방법: {method}',
  'kasl.commerceAdmin.refund.delayInterest.unpaid': '지연배상금을 지급한 기록 없음',
  'kasl.commerceAdmin.refund.delayInterest.separate':
    '지연배상금은 결제를 취소하는 환급에 포함되지 않습니다. 판매자가 구매자에게 따로 지급해 주세요. 환급을 마치지 않은 동안에는 금액이 날마다 늘어납니다.',
  'kasl.commerceAdmin.refund.actor': '처리한 사람: {actor}',
  'kasl.commerceAdmin.refund.create': '환급 요청',
  'kasl.commerceAdmin.refund.create.body':
    '판매자가 구매자에게 환급하도록 결제대행 업체에 요청합니다. 구매자가 결제한 내역이 취소되며 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.refund.done': '환급을 요청했습니다. 처리 결과는 아래 환급 내역에 표시됩니다.',
  'kasl.commerceAdmin.refund.retry': '환급 다시 요청',
  'kasl.commerceAdmin.refund.retry.body':
    '실패한 환급 {amount}을 결제대행 업체에 다시 요청합니다. 구매자가 결제한 내역이 취소되며 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.refund.retry.found':
    '업체의 관리 화면에서 한 환급 {found}이 이 환급과 다른 환급인지 먼저 확인해 주세요. 같은 환급이면 구매자에게 두 번 환급됩니다. 계속하면 {amount}의 환급을 결제대행 업체에 요청하고, 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.refund.retry.done':
    '환급을 다시 요청했습니다. 처리 결과는 아래 환급 내역에 표시됩니다.',
  'kasl.commerceAdmin.amount': '환급할 금액',
  'kasl.commerceAdmin.amount.left': '환급할 수 있는 남은 금액: {amount}',
  'kasl.commerceAdmin.amount.pending': '환급을 요청해 처리 중인 금액',
  'kasl.commerceAdmin.amount.all': '남은 금액 전액 입력({amount})',
  'kasl.commerceAdmin.amount.filled': '환급할 금액에 {amount}을 입력했습니다.',
  'kasl.commerceAdmin.amount.required': '금액을 입력해 주세요.',
  'kasl.commerceAdmin.amount.invalid': '{min} 이상의 금액을 숫자로만 입력해 주세요.',
  'kasl.commerceAdmin.amount.tooMuch':
    '환급할 수 있는 남은 금액보다 많습니다. {amount} 이하로 입력해 주세요.',
  'kasl.commerceAdmin.amount.wholeOnly':
    '결제대행 업체가 이 결제의 일부만 환급하는 것을 지원하지 않습니다. 전액인 {amount}을 입력해 주세요.',

  // 직접 환급한 사실의 기록
  'kasl.commerceAdmin.manual.title': '직접 환급한 사실의 기록',
  'kasl.commerceAdmin.manual.body':
    '판매자가 계좌 이체 등으로 구매자에게 이미 환급한 사실을 기록합니다. 이 화면에서 기록해도 대금은 보내지 않습니다.',
  'kasl.commerceAdmin.manual.card':
    '구매자가 카드로 결제한 대금은 결제를 취소해 환급하는 것이 원칙입니다(전자상거래법 제18조 제3항). 결제를 취소할 수 없어 판매자가 다른 방법으로 이미 환급한 경우에만 기록해 주세요.',
  'kasl.commerceAdmin.manual.refundedOn': '판매자가 구매자에게 환급한 날',
  'kasl.commerceAdmin.manual.method': '환급한 방법',
  'kasl.commerceAdmin.manual.method.help':
    '구매자의 문의에 답할 수 있도록 기록합니다. 예: 계좌 이체. 계좌 번호는 입력하지 않습니다.',
  'kasl.commerceAdmin.manual.method.required': '환급한 방법을 입력해 주세요.',
  'kasl.commerceAdmin.manual.delayInterest': '지연배상금',
  'kasl.commerceAdmin.manual.delayInterest.help':
    '환급 기한이 지났을 때 판매자가 구매자에게 지급하는 지연배상금입니다. 지급했으면 환급한 금액과 구분해 입력합니다.',
  'kasl.commerceAdmin.manual.submit': '기록 저장',
  'kasl.commerceAdmin.manual.done': '판매자가 구매자에게 직접 환급한 사실을 기록했습니다.',
  'kasl.commerceAdmin.replace.title': '실패한 환급을 직접 환급한 것으로 기록',
  'kasl.commerceAdmin.replace.body':
    '결제대행 업체가 처리하지 못한 환급을 판매자가 계좌 이체 등으로 이미 환급한 사실을 기록합니다. 이 화면에서 기록해도 대금은 보내지 않습니다. 기록하면 실패한 환급은 다시 요청할 수 없습니다.',
  'kasl.commerceAdmin.replace.amount': '판매자가 직접 환급한 금액',
  'kasl.commerceAdmin.replace.remaining':
    '실패한 환급 {amount} 가운데 일부를 업체의 관리 화면에서 이미 환급해 나머지 금액만 기록합니다.',
  'kasl.commerceAdmin.replace.divided':
    '여러 번에 나누어 환급했으면 모두 환급한 뒤에, 마지막으로 환급한 날로 한 번만 기록해 주세요.',
  'kasl.commerceAdmin.replace.delayInterest.help':
    '환급 기한이 지나 함께 지급한 지연배상금이 있으면 입력합니다. 아직 지급하지 않았으면 비워 둡니다. 지급해야 하는 금액을 계산해 기록하고, 지급한 뒤에 따로 기록할 수 있습니다.',
  'kasl.commerceAdmin.same.title': '업체의 환급과 같은 환급으로 확인',
  'kasl.commerceAdmin.same.body':
    '결제대행 업체의 관리 화면에서 한 환급이 이 환급과 같은 것이면 그 금액을 제외합니다. 업체에 환급을 요청하지 않고, 남은 금액이 없으면 이 환급을 끝냅니다. 업체의 환급 내역과 대조한 뒤 선택해 주세요. 확인한 뒤에는 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.same.failed': '이 환급에서 남은 금액',
  'kasl.commerceAdmin.same.found': '업체의 환급에서 제외할 금액',
  'kasl.commerceAdmin.same.rest': '확인한 뒤 구매자에게 더 환급할 금액',
  'kasl.commerceAdmin.same.submit': '같은 환급으로 확인',
  'kasl.commerceAdmin.same.done': '업체의 관리 화면에서 한 환급과 같은 환급으로 확인했습니다.',
  'kasl.commerceAdmin.dismiss.title': '환급하지 않기로 하고 끝내기',
  'kasl.commerceAdmin.dismiss.body':
    '실패한 환급을 판매자가 구매자에게 환급하지 않기로 했을 때 이유를 기록하고 끝냅니다. 구매자에게는 알림을 보내지 않습니다.',
  'kasl.commerceAdmin.dismiss.amount': '구매자에게 환급하지 않는 금액',
  'kasl.commerceAdmin.dismiss.final':
    '끝낸 뒤에는 되돌릴 수 없습니다. 구매자에게 다시 환급하려면 환급을 새로 요청해야 합니다.',
  'kasl.commerceAdmin.dismiss.mandatory':
    '청약철회처럼 판매자가 법에 따라 구매자에게 돌려주어야 하는 환급은 이렇게 끝낼 수 없습니다.',
  'kasl.commerceAdmin.dismiss.reason': '환급하지 않기로 한 이유',
  'kasl.commerceAdmin.dismiss.reason.help':
    '나중에 다른 관리자가 확인할 수 있도록 여쭙습니다. 감사 로그에 남으므로 구매자의 이름, 연락처, 계좌번호는 입력하지 않습니다.',
  'kasl.commerceAdmin.dismiss.reason.required': '환급하지 않기로 한 이유를 입력해 주세요.',
  'kasl.commerceAdmin.dismiss.confirm.title': '환급하지 않기로 한 내용 확인',
  'kasl.commerceAdmin.dismiss.confirm.submit': '환급하지 않고 끝내기',
  'kasl.commerceAdmin.dismiss.done': '실패한 환급을 구매자에게 환급하지 않기로 하고 끝냈습니다.',
  'kasl.commerceAdmin.interest.title': '지연배상금을 지급한 사실의 기록',
  'kasl.commerceAdmin.interest.body':
    '판매자가 구매자에게 환급과 별도로 지연배상금을 이미 지급한 사실을 기록합니다. 이 화면에서 기록해도 돈은 보내지 않습니다.',
  'kasl.commerceAdmin.interest.amount': '지급한 지연배상금',
  'kasl.commerceAdmin.interest.paidOn': '판매자가 지연배상금을 지급한 날',
  'kasl.commerceAdmin.interest.method': '지연배상금을 지급한 방법',
  'kasl.commerceAdmin.interest.method.help':
    '예: 계좌 이체. 계좌번호와 전화번호는 입력하지 않습니다.',
  'kasl.commerceAdmin.interest.method.required': '지연배상금을 지급한 방법을 입력해 주세요.',
  'kasl.commerceAdmin.interest.submit': '입력한 내용 확인',
  'kasl.commerceAdmin.interest.confirm.title': '지연배상금 지급 기록 내용 확인',
  'kasl.commerceAdmin.interest.confirm.body':
    '기록한 뒤에는 변경하거나 삭제할 수 없습니다. 아래의 내용이 맞는지 확인해 주세요.',
  'kasl.commerceAdmin.interest.confirm.back': '돌아가서 수정',
  'kasl.commerceAdmin.interest.done': '지연배상금을 지급한 사실을 기록했습니다.',

  // 법에 따라 돌려주어야 하는 환급의 금액 정정
  'kasl.commerceAdmin.correct.title': '실패한 환급의 금액 정정',
  'kasl.commerceAdmin.correct.description':
    '판매자가 구매자에게 돌려주어야 하는 금액보다 많이 입력했거나 이미 환급한 것이 확인된 경우에, 실패한 환급의 금액을 줄입니다. 법에 따라 돌려주어야 하고 아직 환급하지 않은 금액은 줄일 수 없습니다.',
  'kasl.commerceAdmin.correct.notFound': '정정할 환급을 찾을 수 없습니다',
  'kasl.commerceAdmin.correct.notFound.body': '주소가 잘못되었거나 없는 환급입니다.',
  'kasl.commerceAdmin.correct.noPermission':
    '환급 금액을 정정할 권한이 없습니다. 권한이 필요하면 관리자 계정을 관리하는 담당자에게 요청해 주세요.',
  'kasl.commerceAdmin.correct.values': '정정하기 전에 확인할 값',
  'kasl.commerceAdmin.correct.refunded': '이 환급에서 이미 환급한 금액',
  'kasl.commerceAdmin.correct.owed': '정정하기 전의 남은 금액',
  'kasl.commerceAdmin.correct.interest': '예상 지연배상금(남은 금액을 오늘 환급하는 경우)',
  'kasl.commerceAdmin.correct.accepted': '청약철회를 수락할 때 구매자에게 알린 환급액',
  'kasl.commerceAdmin.correct.ground': '청약철회를 수락한 근거',
  'kasl.commerceAdmin.correct.least': '입력 오류로 정정할 때 환급 합계의 최소 금액',
  'kasl.commerceAdmin.correct.shortfall': '수락할 때 적게 환급한 근거와 이유',
  'kasl.commerceAdmin.correct.due':
    '금액을 정정해도 환급 기한은 달라지지 않습니다. 기한이 지났으면 판매자가 구매자에게 정정한 금액에 대한 지연배상금을 따로 지급해야 합니다.',
  'kasl.commerceAdmin.correct.withdrawal':
    '청약철회의 수락을 취소하는 기능이 아닙니다. 판매자는 구매자의 청약철회를 이유로 위약금이나 손해배상을 환급액에서 제외할 수 없습니다(전자상거래법 제18조 제9항).',
  'kasl.commerceAdmin.correct.closing': '함께 끝나는 실패한 환급',
  'kasl.commerceAdmin.correct.closing.title': '정정하면 실패한 환급 {count}건이 함께 끝납니다',
  'kasl.commerceAdmin.correct.closing.body':
    '같은 대금을 환급하려다 실패한 내역입니다. 정정한 뒤에는 아래의 환급을 다시 요청할 수 없고, 정정한 금액의 환급 한 건이 이어서 처리합니다.',
  'kasl.commerceAdmin.correct.closing.one': '{time}에 요청한 {amount}',
  'kasl.commerceAdmin.correct.closing.number': '환급 번호 {id}',
  'kasl.commerceAdmin.correct.form': '정정할 금액과 근거',
  'kasl.commerceAdmin.correct.changed.title': '남은 금액이 달라졌습니다',
  'kasl.commerceAdmin.correct.changed.body':
    '화면을 연 뒤에 남은 금액이 {before}에서 {after}으로 달라졌습니다. 입력한 내용은 그대로입니다. 앞으로 더 환급할 금액이 맞는지 다시 확인해 주세요.',
  'kasl.commerceAdmin.correct.amount': '앞으로 더 환급할 금액',
  'kasl.commerceAdmin.correct.amount.help':
    '이미 환급한 금액은 제외하고 입력합니다. 구매자에게 더 환급하지 않으면 0을 입력합니다.',
  'kasl.commerceAdmin.correct.amount.tooMuch':
    '정정하기 전의 남은 금액 {amount}보다 적은 금액을 입력해 주세요. 더 많이 환급해야 하면 이 환급을 처리한 뒤 새로 환급해 주세요.',
  'kasl.commerceAdmin.correct.amount.least':
    '입력 오류로 정정하려면 이미 환급한 금액과 더 환급할 금액의 합계가 {amount} 이상이어야 합니다. 금액을 늘리거나 다른 근거를 선택해 주세요.',
  'kasl.commerceAdmin.correct.capped.title': '결제에서 더 환급할 수 있는 금액이 부족합니다',
  'kasl.commerceAdmin.correct.capped.body':
    '판매자가 구매자에게 환급하기로 한 금액은 {before}이고 이미 {refunded}을 환급했습니다. 같은 결제에서 다른 환급을 먼저 했으므로 이 환급으로 더 환급할 수 있는 금액은 {owed}입니다. 이 금액을 모두 환급하려면 정정하지 말고, 환급을 새로 요청하거나 직접 환급한 것으로 기록해 주세요.',
  'kasl.commerceAdmin.correct.before': '정정하기 전의 환급 합계: {amount}',
  'kasl.commerceAdmin.correct.sum':
    '정정한 뒤의 환급 합계: {total}(이미 환급한 금액 {refunded} + 앞으로 더 환급할 금액 {amount})',
  'kasl.commerceAdmin.correct.sum.empty':
    '정정한 뒤의 환급 합계: 이미 환급한 금액 {refunded}에 앞으로 더 환급할 금액을 더한 금액',
  'kasl.commerceAdmin.correct.total': '정정한 뒤의 환급 합계',
  'kasl.commerceAdmin.correct.zero':
    '0원을 입력하면 판매자가 구매자에게 더 환급하지 않고 이 환급을 끝냅니다.',
  'kasl.commerceAdmin.correct.basis': '금액을 정정하는 근거',
  'kasl.commerceAdmin.correct.basis.why':
    '판매자가 법에 따라 구매자에게 돌려주어야 하는 환급이므로 금액을 줄이는 근거를 여쭙습니다. 선택한 근거는 기록에 남고 구매자에게 안내됩니다.',
  'kasl.commerceAdmin.correct.basis.refused': '선택할 수 없는 이유: {reason}',
  'kasl.commerceAdmin.correct.basis.required': '금액을 정정하는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.correct.basis.zero':
    '더 환급하지 않고 끝내는 정정에는 사용할 수 없는 근거입니다. 다른 근거를 선택해 주세요.',
  'kasl.commerceAdmin.correct.basis.ENTRY_MISTAKE': '환급 금액을 잘못 입력했거나 잘못 등록함',
  'kasl.commerceAdmin.correct.basis.PARTIAL_USE': '구매자가 상품의 일부를 사용하거나 소비함',
  'kasl.commerceAdmin.correct.basis.RETURN_COST_AGREED':
    '구매자가 부담하는 반환 비용을 제외하기로 구매자와 합의함',
  'kasl.commerceAdmin.correct.basis.INITIAL_SHIPPING': '약관에 따른 처음 배송비',
  'kasl.commerceAdmin.correct.basis.OTHER': '그 밖의 이유',
  'kasl.commerceAdmin.correct.basis.SUPPLIED': '공급할 수 없다고 등록했지만 상품을 공급함',
  'kasl.commerceAdmin.correct.basis.AGREED_WITH_BUYER': '구매자와 환급 금액을 다시 합의함',
  'kasl.commerceAdmin.correct.basis.REFUNDED_BEFORE_RESTORE':
    '백업에서 복원하기 전에 판매자가 이미 환급함',
  'kasl.commerceAdmin.correct.reason': '구매자에게 알릴 정정 이유',
  'kasl.commerceAdmin.correct.reason.help':
    '구매자가 받는 이메일과 구매자의 주문 상세에 그대로 표시되고 감사 로그에 남습니다. 이메일 주소, 전화번호, 계좌번호는 입력하지 않습니다.',
  'kasl.commerceAdmin.correct.reason.required': '구매자에게 알릴 정정 이유를 입력해 주세요.',
  'kasl.commerceAdmin.correct.settlement': '정정한 금액의 처리 방법',
  'kasl.commerceAdmin.correct.settlement.why':
    '판매자가 이미 직접 환급한 금액을 결제대행 업체에 다시 요청하면 구매자에게 두 번 환급되므로 여쭙습니다.',
  'kasl.commerceAdmin.correct.settlement.required': '정정한 금액의 처리 방법을 선택해 주세요.',
  'kasl.commerceAdmin.correct.settlement.REQUEST': '결제대행 업체에 환급을 요청',
  'kasl.commerceAdmin.correct.settlement.REQUEST.help':
    '구매자가 결제한 내역에서 정정한 금액만큼 취소하도록 결제대행 업체에 요청합니다.',
  'kasl.commerceAdmin.correct.settlement.REQUEST.unsupported':
    '결제대행 업체가 이 결제의 일부만 환급하는 것을 지원하지 않아 선택할 수 없습니다.',
  'kasl.commerceAdmin.correct.settlement.MANUAL': '판매자가 이미 직접 환급한 사실을 기록',
  'kasl.commerceAdmin.correct.settlement.MANUAL.help':
    '판매자가 계좌 이체 등으로 구매자에게 정정한 금액을 이미 환급한 경우에 선택합니다. 이 화면에서 기록해도 대금은 보내지 않습니다.',
  'kasl.commerceAdmin.correct.mail':
    '정정하면 판매자가 구매자에게 정정한 금액과 근거, 입력한 이유를 이메일로 알립니다.',
  'kasl.commerceAdmin.correct.noMail':
    '구매자의 이메일 주소가 없어 이메일을 보낼 수 없습니다. 정정한 뒤 판매자가 구매자에게 정정한 금액과 근거, 이유를 직접 알려 주세요.',
  'kasl.commerceAdmin.correct.back': '환급 내역으로 돌아가기',
  'kasl.commerceAdmin.correct.confirm.title': '환급 금액을 정정할 내용 확인',
  'kasl.commerceAdmin.correct.confirm.body':
    '정정한 뒤에는 되돌릴 수 없습니다. 아래의 내용이 맞는지 확인해 주세요.',
  'kasl.commerceAdmin.correct.confirm.zero':
    '정정한 뒤에는 되돌릴 수 없습니다. 판매자는 이 환급에서 구매자에게 대금을 더 돌려주지 않습니다. 아래의 내용이 맞는지 확인해 주세요.',
  'kasl.commerceAdmin.correct.confirm.submit': '환급 금액 정정',
  'kasl.commerceAdmin.correct.confirm.submitZero': '더 환급하지 않고 끝내기',
  'kasl.commerceAdmin.correct.done.request':
    '환급 금액을 정정하고 결제대행 업체에 환급을 요청했습니다. 처리 결과는 환급 내역에 표시됩니다.',
  'kasl.commerceAdmin.correct.done.manual':
    '환급 금액을 정정하고 판매자가 구매자에게 직접 환급한 사실을 기록했습니다.',
  'kasl.commerceAdmin.correct.done.zero':
    '환급 금액을 정정했습니다. 판매자가 구매자에게 더 환급하지 않고 이 환급을 끝냈습니다.',
  'kasl.commerceAdmin.correct.done.failed':
    '환급 금액은 정정했지만 정정한 금액의 환급도 실패했습니다. 환급 내역에서 실패한 이유를 확인해 주세요.',
  'kasl.commerceAdmin.correct.done.tellBuyer':
    '구매자에게 이메일을 보내지 못했습니다. 정정한 금액과 근거, 이유를 구매자에게 직접 알려 주세요.',

  // 청약철회 목록
  'kasl.commerceAdmin.withdrawals.title': '청약철회·환급',
  'kasl.commerceAdmin.withdrawals.description':
    '구매자가 신청한 청약철회를 수락하거나 거절하고 환급 기한을 확인합니다. 수락하지 않은 신청도 환급 기한은 진행됩니다.',
  'kasl.commerceAdmin.withdrawals.menuHint': '구매자가 신청한 청약철회의 처리와 환급 내역',
  'kasl.commerceAdmin.withdrawals.form': '청약철회 검색 조건',
  'kasl.commerceAdmin.withdrawals.search.help':
    '주문 번호나 구매자의 이름, 이메일 주소의 일부를 입력합니다.',
  'kasl.commerceAdmin.withdrawals.caption': '청약철회 목록',
  'kasl.commerceAdmin.withdrawals.name': '{number} ({time} 접수)',
  'kasl.commerceAdmin.withdrawals.receivedAt': '접수한 시각',
  'kasl.commerceAdmin.withdrawals.summary': '모두 {total}건. 최근 신청 순서입니다.',
  'kasl.commerceAdmin.withdrawals.summaryDue': '모두 {total}건. 환급 기한이 가까운 순서입니다.',
  'kasl.commerceAdmin.withdrawals.empty': '구매자가 신청한 청약철회가 없습니다.',
  'kasl.commerceAdmin.withdrawals.filter.ALL': '모든 신청',
  'kasl.commerceAdmin.withdrawals.filter.REQUESTED': '처리를 기다리는 신청',
  'kasl.commerceAdmin.withdrawals.filter.REFUNDING': '수락했지만 환급을 마치지 않은 신청',
  'kasl.commerceAdmin.withdrawals.filter.DELIVERY_FAILED': '사이트 처리에 전달하지 못한 신청',

  // 청약철회 상세
  'kasl.commerceAdmin.withdrawal.title': '청약철회 상세',
  'kasl.commerceAdmin.withdrawal.heading': '주문 {number}의 청약철회',
  'kasl.commerceAdmin.withdrawal.notFound': '청약철회를 찾을 수 없습니다',
  'kasl.commerceAdmin.withdrawal.notFound.body':
    '주소가 올바르지 않거나 보존 기간이 지나 삭제된 청약철회입니다.',
  'kasl.commerceAdmin.withdrawal.section': '신청 내용',
  'kasl.commerceAdmin.withdrawal.items': '청약철회한 상품',
  'kasl.commerceAdmin.withdrawal.item.requested': '구매자가 신청한 수량',
  'kasl.commerceAdmin.withdrawal.item.accepted': '수락한 수량',
  'kasl.commerceAdmin.withdrawal.item.rejected': '거절한 수량',
  'kasl.commerceAdmin.withdrawal.item.reason': '거절한 근거와 구매자에게 알린 이유',
  'kasl.commerceAdmin.withdrawal.item.ordinary': '일반 청약철회도 할 수 없는 근거: {basis}',
  'kasl.commerceAdmin.withdrawal.status.REQUESTED': '처리 대기',
  'kasl.commerceAdmin.withdrawal.status.ACCEPTED': '수락함',
  'kasl.commerceAdmin.withdrawal.status.PARTLY_ACCEPTED': '일부 수락',
  'kasl.commerceAdmin.withdrawal.status.REJECTED': '거절함',
  'kasl.commerceAdmin.withdrawal.status.CANCELLED_BY_BUYER': '구매자가 신청을 취소함',
  'kasl.commerceAdmin.withdrawal.flag.refunding': '환급을 마치지 않음',
  'kasl.commerceAdmin.withdrawal.flag.delivery': '사이트 처리에 전달하지 못함',
  'kasl.commerceAdmin.withdrawal.delivery.body':
    '구매자의 청약철회는 접수되었습니다. 다만 사이트의 처리에 전달하지 못해 배송이나 이용 권한이 중지되지 않았을 수 있습니다. 다시 전달해도 실패하면 아래 오류를 사이트 개발자에게 알려 주세요.',
  'kasl.commerceAdmin.withdrawal.delivery.error': '마지막 실패: {time}. 오류: {error}',
  'kasl.commerceAdmin.withdrawal.ground.CHANGE_OF_MIND': '구매자의 단순 변심',
  'kasl.commerceAdmin.withdrawal.ground.NOT_AS_AGREED': '상품이 표시·광고나 계약의 내용과 다름',
  'kasl.commerceAdmin.withdrawal.channel': '구매자가 알린 방법',
  'kasl.commerceAdmin.withdrawal.channel.SCREEN': '사이트의 신청 화면',
  'kasl.commerceAdmin.withdrawal.channel.EMAIL': '이메일',
  'kasl.commerceAdmin.withdrawal.channel.POST': '우편',
  'kasl.commerceAdmin.withdrawal.channel.PHONE': '전화',
  'kasl.commerceAdmin.withdrawal.channel.OTHER': '그 밖의 방법',
  'kasl.commerceAdmin.withdrawal.declaredOn': '구매자가 청약철회를 한 날',
  'kasl.commerceAdmin.withdrawal.dueOn': '판매자의 환급 기한',
  'kasl.commerceAdmin.withdrawal.knownOn': '구매자가 내용이 다르다는 것을 안 날',
  'kasl.commerceAdmin.withdrawal.detail': '구매자가 알린 상세 내용',
  'kasl.commerceAdmin.withdrawal.noDetail': '입력하지 않음',
  'kasl.commerceAdmin.withdrawal.receivedAt': '접수한 시각과 등록한 사람',
  'kasl.commerceAdmin.withdrawal.contactName': '결과를 받을 사람의 이름',
  'kasl.commerceAdmin.withdrawal.contactEmail': '결과를 받을 이메일',
  'kasl.commerceAdmin.withdrawal.returnedOn': '판매자가 상품을 돌려받은 날',
  'kasl.commerceAdmin.withdrawal.notReturned': '아직 돌려받지 않음',
  'kasl.commerceAdmin.withdrawal.actions': '청약철회 처리',
  'kasl.commerceAdmin.withdrawal.actions.body':
    '구매자의 청약철회는 구매자가 알린 때에 효력이 발생합니다. 판매자가 수락하지 않아도 환급 기한은 진행되므로 기한 안에 처리해 주세요.',
  'kasl.commerceAdmin.withdrawal.noActions': '지금 처리할 수 있는 작업이 없습니다.',
  'kasl.commerceAdmin.withdrawal.decision': '처리 결과',
  'kasl.commerceAdmin.withdrawal.decided': '이미 처리가 끝난 청약철회입니다.',
  'kasl.commerceAdmin.withdrawal.decidedAt': '처리한 시각과 사람',
  'kasl.commerceAdmin.withdrawal.acceptedGround': '판매자가 수락한 근거',
  'kasl.commerceAdmin.withdrawal.acceptedGroundReason': '신청과 다른 근거로 수락한 이유',
  'kasl.commerceAdmin.withdrawal.acceptedRefund': '환급하기로 한 금액',
  'kasl.commerceAdmin.withdrawal.refunds.empty': '이 청약철회로 환급한 내역이 없습니다.',

  // 환급할 금액을 정할 때 확인할 내용
  'kasl.commerceAdmin.reference.title': '금액과 기한',
  'kasl.commerceAdmin.reference.left': '환급할 수 있는 남은 금액',
  'kasl.commerceAdmin.reference.late.title': '환급 기한이 지났습니다',
  'kasl.commerceAdmin.reference.late.body':
    '판매자는 지연한 기간의 지연배상금을 구매자에게 지급해야 합니다(전자상거래법 제18조 제2항). 오늘 남은 금액을 모두 환급하면 지연배상금은 {amount}입니다. 결제대행 업체의 환급에는 포함되지 않으므로 구매자에게 따로 지급해 주세요.',
  'kasl.commerceAdmin.reference.late.mixed.title': '배송하지 않은 상품의 환급 기한이 지났습니다',
  'kasl.commerceAdmin.reference.late.mixed.body':
    '판매자는 지연한 기간의 지연배상금을 구매자에게 지급해야 합니다(전자상거래법 제18조 제2항). 오늘 환급을 마치면 기한이 지난 대금의 지연배상금은 {amount}입니다. 결제대행 업체의 환급에는 포함되지 않으므로 구매자에게 따로 지급해 주세요.',
  'kasl.commerceAdmin.reference.late.unknown':
    '판매자는 지연한 기간의 지연배상금을 구매자에게 지급해야 합니다(전자상거래법 제18조 제2항). 결제대행 업체의 환급에는 포함되지 않으므로 구매자에게 따로 지급해 주세요.',
  'kasl.commerceAdmin.law.title': '환급할 금액을 정하는 기준',
  'kasl.commerceAdmin.law.used':
    '구매자가 상품의 일부를 사용하거나 소비했을 때 판매자가 청구할 수 있는 금액은 두 가지로 제한됩니다. 구매자의 사용으로 소모성 부품을 다시 판매하기 곤란하거나 다시 판매하는 가격이 현저히 하락했으면 그 부품을 공급하는 데 든 비용, 같은 상품 여러 개로 이루어진 상품이면 구매자가 소비한 부분을 공급하는 데 든 비용입니다.',
  'kasl.commerceAdmin.law.noPenalty':
    '판매자는 청약철회를 이유로 구매자에게 위약금이나 손해배상을 청구할 수 없습니다.',
  'kasl.commerceAdmin.law.returnByBuyer':
    '구매자의 단순 변심이므로 상품을 돌려보내는 비용은 구매자가 부담합니다. 구매자와 합의하지 않고 환급할 금액에서 제외하지 마세요.',
  'kasl.commerceAdmin.law.returnBySellerTerms':
    '판매자가 주문할 때 상품을 돌려보내는 비용을 부담한다고 표시했습니다. 환급할 금액에서 제외할 수 없습니다.',
  'kasl.commerceAdmin.law.returnBySeller':
    '상품이 표시·광고나 계약의 내용과 다르면 상품을 돌려보내는 비용은 판매자가 부담합니다. 환급할 금액에서 제외할 수 없습니다.',
  'kasl.commerceAdmin.law.service':
    '이미 제공한 용역이나 디지털 콘텐츠의 대가를 환급할 금액에서 제외할 수 있는지와 그 금액은 법령이 명확히 정하지 않았습니다. 제공한 범위를 확인하고, 제외하면 그 근거를 기록해 주세요.',
  'kasl.commerceAdmin.law.installment':
    '신용카드로 3회 이상 나누어 내는 총금액 20만 원 이상의 할부 주문은 구매자가 「할부거래에 관한 법률」에 따라서도 7일 안에 서면으로 청약철회를 할 수 있습니다. 주문에 따라 개별적으로 만든 상품처럼 같은 법이 정한 예외는 제외합니다. 이때는 단순 변심이어도 상품을 돌려보내는 비용을 판매자가 부담합니다(같은 법 제8조, 제10조 제10항, 같은 법 시행령 제6조 제2항).',
  'kasl.commerceAdmin.law.notCalculated':
    '이 화면은 환급할 금액을 계산하지 않습니다. 사용한 정도와 제공한 범위는 판매자가 확인해야 하기 때문입니다.',
  'kasl.commerceAdmin.law.basis.article': '제18조 제2항·제8항·제9항·제10항, 같은 법 시행령 제24조',
  'kasl.commerceAdmin.law.basis.summary':
    '청약철회를 한 구매자에게 환급하는 기한, 일부를 사용하거나 소비한 때 청구할 수 있는 범위, 상품을 돌려보내는 비용을 부담하는 사람을 정합니다.',

  // 수락
  'kasl.commerceAdmin.process.title': '청약철회 처리',
  'kasl.commerceAdmin.process.description':
    '주문 {number}의 청약철회를 상품마다 수락하거나 거절하고, 수락한 상품의 환급할 금액을 정합니다.',
  'kasl.commerceAdmin.process.items': '상품별 처리',
  'kasl.commerceAdmin.process.items.body':
    '구매자가 신청한 상품마다 수락할지 거절할지 선택합니다. 거절한 상품의 계약은 그대로 유지됩니다.',
  'kasl.commerceAdmin.process.labelOf': '{name}: {label}',
  'kasl.commerceAdmin.process.decision': '청약철회의 처리',
  'kasl.commerceAdmin.process.decision.accept': '수락',
  'kasl.commerceAdmin.process.decision.reject': '거절',
  'kasl.commerceAdmin.process.decision.required': '수락 또는 거절을 선택해 주세요.',
  'kasl.commerceAdmin.process.rejected': '거절할 수량',
  'kasl.commerceAdmin.process.rejected.help': '나머지 수량은 수락합니다.',
  'kasl.commerceAdmin.process.rejected.required': '거절할 수량을 입력해 주세요.',
  'kasl.commerceAdmin.process.submit': '청약철회 처리',
  'kasl.commerceAdmin.process.refundPending.title':
    '이 주문에 끝나지 않은 환급이 있어 아직 수락할 수 없습니다',
  'kasl.commerceAdmin.process.refundPending.body':
    '앞의 환급이 끝난 뒤에 이 화면에서 다시 수락해 주세요. 환급에 실패했으면 그 환급을 먼저 처리해야 합니다. 이 청약철회는 접수된 상태로 유지되고 자동으로 처리되지 않습니다.',
  'kasl.commerceAdmin.process.refundPending.link': '환급 내역으로 이동',
  'kasl.commerceAdmin.process.back': '처리하지 않고 상세로 이동',
  'kasl.commerceAdmin.process.donePartly':
    '구매자의 청약철회를 일부 수락하고 나머지를 거절했습니다.',
  'kasl.commerceAdmin.accept.form': '수락한 상품의 환급',
  'kasl.commerceAdmin.accept.unreturned':
    '판매자가 상품을 돌려받은 기록이 없습니다. 이미 돌려받았으면 청약철회 상세에서 돌려받은 날을 먼저 기록해 주세요. 환급 기한을 그날부터 계산합니다.',
  'kasl.commerceAdmin.accept.nothing':
    '구매자에게 환급할 금액이 없습니다. 수락하면 환급하지 않고 청약철회만 처리합니다.',
  'kasl.commerceAdmin.accept.price': '수락한 상품의 대금: {amount}',
  'kasl.commerceAdmin.accept.as': '수락하는 근거',
  'kasl.commerceAdmin.accept.as.why':
    '상품을 돌려보내는 비용을 판매자와 구매자 가운데 누가 부담하는지가 근거에 따라 달라 선택합니다.',
  'kasl.commerceAdmin.accept.as.required': '수락하는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.accept.as.requested': '구매자가 신청한 이유대로 수락',
  'kasl.commerceAdmin.accept.as.requested.help':
    '상품이 표시·광고나 계약의 내용과 다르다고 인정합니다. 상품을 돌려보내는 비용은 판매자가 부담합니다.',
  'kasl.commerceAdmin.accept.as.changeOfMind': '일반 청약철회로 수락',
  'kasl.commerceAdmin.accept.as.changeOfMind.help':
    '상품이 표시·광고나 계약의 내용과 다르지 않다고 판단합니다. 상품을 돌려보내는 비용은 구매자가 부담합니다. 이유를 입력해야 하고 구매자에게 알립니다.',
  'kasl.commerceAdmin.accept.as.changeOfMind.sellerBears':
    '상품이 표시·광고나 계약의 내용과 다르지 않다고 판단합니다. 상품을 돌려보내는 비용은 주문할 때 표시한 대로 판매자가 부담합니다. 이유를 입력해야 하고 구매자에게 알립니다.',
  'kasl.commerceAdmin.accept.asReason': '일반 청약철회로 수락하는 이유',
  'kasl.commerceAdmin.accept.asReason.help':
    '판매자가 확인한 사실을 입력합니다. 입력한 내용은 구매자에게 그대로 알립니다.',
  'kasl.commerceAdmin.accept.asReason.required': '일반 청약철회로 수락하는 이유를 입력해 주세요.',
  'kasl.commerceAdmin.accept.shortfall.title': '환급할 금액이 수락한 상품의 대금보다 적습니다',
  'kasl.commerceAdmin.accept.shortfall.body':
    '기준이 되는 금액은 {amount}입니다. 판매자는 청약철회를 이유로 위약금이나 손해배상을 제외할 수 없습니다(전자상거래법 제18조 제9항). 적게 환급하는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.accept.shortfall.discount':
    '수락한 상품의 대금은 {amount}입니다. 주문의 할인을 상품에 나누어 적용해 적게 환급하는 것이면 근거를 기록하지 않아도 됩니다. 다른 이유로 적게 환급하면 근거를 선택해 주세요.',
  'kasl.commerceAdmin.accept.shortfall': '수락한 상품의 대금보다 적게 환급하는 근거',
  'kasl.commerceAdmin.accept.shortfall.why':
    '구매자가 차액의 이유를 물으면 답하고, 다툼이 있을 때 확인할 수 있도록 기록합니다.',
  'kasl.commerceAdmin.accept.shortfall.whySellerBears':
    '구매자가 차액의 이유를 물으면 답하고, 다툼이 있을 때 확인할 수 있도록 기록합니다. 구매자가 신청한 이유대로 수락하면 반환 비용과 처음 배송비를 판매자가 부담하므로 그 근거는 표시하지 않습니다.',
  'kasl.commerceAdmin.accept.shortfall.NONE': '주문의 할인을 나누어 적용함(근거를 기록하지 않음)',
  'kasl.commerceAdmin.accept.shortfall.required':
    '수락한 상품의 대금보다 적게 환급하는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.accept.shortfall.PARTIAL_USE': '구매자가 상품의 일부를 사용하거나 소비함',
  'kasl.commerceAdmin.accept.shortfall.RETURN_COST_AGREED':
    '구매자가 부담하는 반환 비용을 제외하기로 구매자와 합의함',
  'kasl.commerceAdmin.accept.shortfall.INITIAL_SHIPPING': '이용약관에 따라 처음 배송비를 제외함',
  'kasl.commerceAdmin.accept.shortfall.OTHER': '그 밖의 이유',
  'kasl.commerceAdmin.accept.shortfallReason': '근거의 상세 내용',
  'kasl.commerceAdmin.accept.shortfallReason.help':
    '제외한 금액과 계산한 방법을 입력합니다. 구매자가 받는 이메일과 구매자의 주문 상세에 그대로 표시되므로 내부 메모는 입력하지 않습니다.',
  'kasl.commerceAdmin.accept.shortfallReason.required':
    '"그 밖의 이유"를 선택했으면 상세 내용을 입력해 주세요.',
  'kasl.commerceAdmin.accept.submit': '수락하고 환급 요청',
  'kasl.commerceAdmin.accept.submitNothing': '환급 없이 수락',
  'kasl.commerceAdmin.accept.done': '구매자의 청약철회를 수락했습니다.',

  // 거절
  'kasl.commerceAdmin.reject.title': '청약철회 거절',
  'kasl.commerceAdmin.reject.body':
    '법령이 정한 근거가 있을 때만 거절할 수 있습니다. 거절한 근거와 이유는 판매자가 구매자에게 알립니다. 되돌릴 수 없습니다.',
  'kasl.commerceAdmin.reject.burden':
    '상품이 훼손된 책임이 구매자에게 있는지 등에 다툼이 있으면 판매자가 증명해야 합니다(전자상거래법 제17조 제5항).',
  'kasl.commerceAdmin.reject.notAsAgreed':
    '구매자는 상품이 표시·광고나 계약의 내용과 다르다고 신청했습니다. 그 내용이 사실이면 청약철회의 제한이 적용되지 않습니다(전자상거래법 제17조 제3항).',
  'kasl.commerceAdmin.reject.madeToOrder':
    '주문에 따라 개별적으로 만든 상품은, 청약철회를 받아들이면 판매자에게 회복할 수 없는 중대한 피해가 예상되는 경우에만 거절할 수 있습니다(전자상거래법 시행령 제21조). 이유에 예상되는 피해를 입력해 주세요.',
  'kasl.commerceAdmin.reject.basis': '거절하는 근거',
  'kasl.commerceAdmin.reject.basis.why':
    '법령이 정한 근거가 없으면 청약철회를 거절할 수 없어 선택합니다. 이 상품에서 선택할 수 있는 근거만 표시합니다.',
  'kasl.commerceAdmin.reject.basis.required': '거절하는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.reject.basis.PERIOD_PASSED':
    '청약철회를 할 수 있는 기간이 지남(전자상거래법 제17조 제1항·제3항)',
  'kasl.commerceAdmin.reject.basis.DAMAGED_BY_BUYER':
    '구매자의 책임으로 상품이 없어지거나 훼손됨(전자상거래법 제17조 제2항 제1호)',
  'kasl.commerceAdmin.reject.basis.USED':
    '구매자가 사용하거나 일부를 소비해 상품의 가치가 현저히 감소함(전자상거래법 제17조 제2항 제2호)',
  'kasl.commerceAdmin.reject.basis.TIME_PASSED':
    '시간이 지나 다시 판매하기 곤란할 정도로 상품의 가치가 현저히 감소함(전자상거래법 제17조 제2항 제3호)',
  'kasl.commerceAdmin.reject.basis.PACKAGE_OPENED':
    '복제할 수 있는 상품의 포장이 훼손됨(전자상거래법 제17조 제2항 제4호)',
  'kasl.commerceAdmin.reject.basis.SUPPLY_STARTED':
    '용역이나 디지털 콘텐츠의 제공이 시작됨(전자상거래법 제17조 제2항 제5호)',
  'kasl.commerceAdmin.reject.basis.MADE_TO_ORDER':
    '주문에 따라 개별적으로 만든 상품이고 구매자가 주문할 때 동의함(전자상거래법 제17조 제2항 제6호, 시행령 제21조)',
  'kasl.commerceAdmin.reject.basis.AS_AGREED':
    '판매자가 확인한 결과 상품이 표시·광고나 계약의 내용과 다르지 않음(전자상거래법 제17조 제3항)',
  'kasl.commerceAdmin.reject.excluded': '이 상품에서 선택할 수 없는 근거',
  'kasl.commerceAdmin.reject.excluded.reason': '선택할 수 없는 이유: {reason}',
  'kasl.commerceAdmin.reject.none':
    '이 상품의 청약철회를 거절할 수 있는 법령의 근거가 없어 수락합니다.',
  'kasl.commerceAdmin.reject.reason': '구매자에게 알릴 거절 이유',
  'kasl.commerceAdmin.reject.reason.help':
    '판매자가 확인한 사실을 구체적으로 입력합니다. 입력한 내용은 구매자에게 그대로 알립니다.',
  'kasl.commerceAdmin.reject.reason.required': '구매자에게 알릴 거절 이유를 입력해 주세요.',
  'kasl.commerceAdmin.reject.ordinary': '일반 청약철회도 할 수 없는 근거',
  'kasl.commerceAdmin.reject.ordinary.why':
    '구매자는 상품이 계약의 내용과 같아도 기간 안에는 이유 없이 청약철회를 할 수 있습니다. 판매자가 그 청약철회도 거절하려면 법령이 정한 근거가 필요해 선택합니다. 해당하는 근거가 없으면 이 상품을 수락하고, 수락하는 근거에서 일반 청약철회를 선택해 주세요.',
  'kasl.commerceAdmin.reject.ordinary.required': '일반 청약철회도 할 수 없는 근거를 선택해 주세요.',
  'kasl.commerceAdmin.reject.ordinary.passed':
    '기간이 지나 일반 청약철회도 할 수 없습니다. 이 근거는 자동으로 기록하고 구매자에게 함께 알립니다.',
  'kasl.commerceAdmin.reject.ordinaryReason': '구매자에게 알릴 일반 청약철회의 거절 이유',
  'kasl.commerceAdmin.reject.ordinaryReason.help':
    '판매자가 선택한 근거에 해당하는 사실을 입력합니다. 입력한 내용은 구매자에게 그대로 알립니다.',
  'kasl.commerceAdmin.reject.ordinaryReason.required':
    '일반 청약철회도 할 수 없는 이유를 입력해 주세요.',
  'kasl.commerceAdmin.reject.ordinary.excluded': '일반 청약철회의 거절에 선택할 수 없는 근거',
  'kasl.commerceAdmin.reject.done': '구매자의 청약철회를 거절했습니다.',

  // 돌려받은 날, 다시 전달
  'kasl.commerceAdmin.returned.title': '상품을 돌려받은 날 기록',
  'kasl.commerceAdmin.returned.body':
    '구매자가 돌려보낸 상품을 판매자가 받은 날을 기록합니다. 배송한 상품의 환급 기한을 이날부터 3영업일로 계산합니다.',
  'kasl.commerceAdmin.returned.help': '기록하는 날이 아니라 상품이 실제로 도착한 날을 입력합니다.',
  'kasl.commerceAdmin.returned.submit': '기록 저장',
  'kasl.commerceAdmin.returned.done': '판매자가 상품을 돌려받은 날을 기록했습니다.',
  'kasl.commerceAdmin.redeliver.title': '사이트 처리에 다시 전달',
  'kasl.commerceAdmin.redeliver.body':
    '배송이나 이용 권한을 중지하는 사이트의 처리에 청약철회를 다시 전달합니다. 구매자에게는 알림을 보내지 않습니다.',
  'kasl.commerceAdmin.redeliver.done': '사이트의 처리에 청약철회를 전달했습니다.',

  // 등록
  'kasl.commerceAdmin.register.title': '청약철회 신청 등록',
  'kasl.commerceAdmin.register.description':
    '구매자가 전화, 이메일, 우편으로 판매자에게 알린 청약철회를 등록합니다. 구매자가 화면에서 신청하지 않아도 청약철회의 효력은 같고 환급 기한이 진행되므로 받은 날 바로 등록해 주세요.',
  'kasl.commerceAdmin.register.noOrders':
    '주문을 찾으려면 "주문" 메뉴의 열람 권한이 필요합니다. 최고관리자에게 권한을 요청해 주세요.',
  'kasl.commerceAdmin.register.order': '주문',
  'kasl.commerceAdmin.register.order.help':
    '구매자가 청약철회를 한 주문을 찾아 선택합니다. 완료된 주문만 등록할 수 있습니다.',
  'kasl.commerceAdmin.register.order.required': '주문을 선택해 주세요.',
  'kasl.commerceAdmin.register.items': '구매자가 청약철회한 상품',
  'kasl.commerceAdmin.register.items.why':
    '구매자가 상품의 일부만 청약철회했으면 나머지 상품의 계약은 유지되므로 확인합니다. 처음에는 모두 선택되어 있습니다. 구매자가 철회하지 않은 상품은 선택을 해제해 주세요.',
  'kasl.commerceAdmin.register.items.none':
    '이 주문에는 청약철회할 수 있는 상품이 남아 있지 않습니다. 다른 주문을 선택해 주세요.',
  'kasl.commerceAdmin.register.items.notLoaded':
    '주문의 상품을 불러오지 못했습니다. 상품이 표시된 뒤에 등록해 주세요.',
  'kasl.commerceAdmin.register.channel': '구매자가 알린 방법',
  'kasl.commerceAdmin.register.channel.help':
    '구매자가 청약철회를 했는지 다툼이 있을 때 확인할 수 있도록 기록합니다.',
  'kasl.commerceAdmin.register.channel.required': '구매자가 알린 방법을 선택해 주세요.',
  'kasl.commerceAdmin.register.declaredOn.help':
    '환급 기한을 이날부터 계산합니다. 서면으로 받았으면 도착한 날이 아니라 구매자가 보낸 날을 입력합니다.',
  'kasl.commerceAdmin.register.declaredOn.help.basis.article': '제17조 제4항',
  'kasl.commerceAdmin.register.declaredOn.help.basis.summary':
    '서면으로 한 청약철회는 구매자가 서면을 보낸 날에 효력이 발생합니다.',
  'kasl.commerceAdmin.register.ground.why':
    '신청할 수 있는 기간과 상품을 돌려보내는 비용을 부담하는 사람이 이유에 따라 달라 선택합니다.',
  'kasl.commerceAdmin.register.ground.required': '청약철회의 이유를 선택해 주세요.',
  'kasl.commerceAdmin.register.knownOn.help':
    '구매자가 그 사실을 안 날부터 30일 안에 청약철회를 할 수 있어 기록합니다. 구매자가 알리지 않았으면 입력하지 않습니다.',
  'kasl.commerceAdmin.register.knownOn.after':
    '구매자가 청약철회를 한 날과 같거나 그 전의 날짜를 입력해 주세요.',
  'kasl.commerceAdmin.register.detail.help': '구매자가 알린 내용을 입력합니다.',
  'kasl.commerceAdmin.register.contact': '처리 결과를 받을 연락처',
  'kasl.commerceAdmin.register.contact.help':
    '구매자가 탈퇴해 거래 기록을 분리 보관한 주문에만 입력합니다. 보관한 주소로는 처리 결과를 보낼 수 없기 때문입니다. 다른 주문은 구매자가 주문할 때 입력한 이메일 주소로 알립니다.',
  'kasl.commerceAdmin.register.contactEmail.invalid':
    '이메일 주소를 name@example.com 형식으로 입력해 주세요.',
  'kasl.commerceAdmin.register.contactEmail.required':
    '이름을 입력했으면 이메일 주소도 입력해 주세요.',
  'kasl.commerceAdmin.register.submit': '신청 등록',
  'kasl.commerceAdmin.register.back': '등록하지 않고 목록으로 이동',
  'kasl.commerceAdmin.register.done': '구매자의 청약철회 신청을 등록했습니다.',

  // 백업에서 복원한 뒤의 환급 확인
  'kasl.commerceAdmin.restore.title': '백업에서 복원한 뒤의 환급 확인',
  'kasl.commerceAdmin.restore.restTitle': '복원한 뒤에 확인할 환급',
  'kasl.commerceAdmin.restore.loadFailed.title':
    '백업에서 복원한 뒤에 확인할 환급이 있는지 불러오지 못했습니다',
  'kasl.commerceAdmin.restore.loadFailed.body':
    '확인할 환급이 있으면 이미 환급한 금액을 구매자에게 다시 환급할 수 있습니다. 다시 확인한 뒤 환급해 주세요.',
  'kasl.commerceAdmin.restore.loadFailed.retry': '확인할 환급 다시 불러오기',
  'kasl.commerceAdmin.restore.notice.title':
    '이미 처리한 환급의 기록이 이 사이트에 없을 수 있습니다',
  'kasl.commerceAdmin.restore.source.REPLAY': '서버 운영자가 이 사이트를 백업에서 복원했습니다.',
  'kasl.commerceAdmin.restore.source.MARK': '백업에서 복원했거나 서버를 이전한 것으로 보입니다.',
  'kasl.commerceAdmin.restore.source.PROVIDER':
    '백업에서 복원했거나 서버를 이전한 것으로 보입니다. 이 사이트에 기록이 없는 거래가 결제대행 업체에서 확인되었습니다.',
  'kasl.commerceAdmin.restore.why':
    '백업한 뒤에 판매자가 구매자에게 환급했거나 구매자가 신청한 청약철회의 기록이 이 사이트에 없을 수 있습니다.',
  'kasl.commerceAdmin.restore.operator':
    '확인을 마치기 전에 서버 운영자에게 먼저 알려 주세요. 복원한 뒤에 서버에서 실행해야 하는 작업이 누락되었을 수 있습니다.',
  'kasl.commerceAdmin.restore.detectedAt': '복원을 확인한 시각',
  'kasl.commerceAdmin.restore.logUntil': '복원한 뒤 다시 반영한 기록',
  'kasl.commerceAdmin.restore.logUntil.value': '{time}까지의 기록을 다시 반영함',
  'kasl.commerceAdmin.restore.logUntil.none': '다시 반영한 기록 없음',
  'kasl.commerceAdmin.restore.releasedAt': '환급의 확인을 마친 시각',
  'kasl.commerceAdmin.restore.matched': '복원하기 전에 처리한 것으로 확인한 환급',
  'kasl.commerceAdmin.restore.matched.value':
    '{count}건. 결제대행 업체에 다시 요청하지 않았습니다.',
  'kasl.commerceAdmin.restore.stopped': '같은 환급인지 알 수 없어 요청하지 않은 환급',
  'kasl.commerceAdmin.restore.stopped.none': '0건',
  'kasl.commerceAdmin.restore.stopped.show': '{count}건. 실패한 환급 목록에서 확인',
  'kasl.commerceAdmin.restore.stopped.how':
    '결제대행 업체에 이미 처리한 환급이 있어 구매자에게 두 번 환급하지 않도록 요청하지 않았습니다. 실패한 환급 목록에서 주문을 열고 업체의 환급 내역과 대조해 주세요. 같은 환급이면 "업체의 환급과 같은 환급으로 확인"을, 다른 환급이면 "환급 다시 요청"을 선택합니다.',
  'kasl.commerceAdmin.restore.steps': '확인할 내용',
  'kasl.commerceAdmin.restore.step.operator':
    '서버 운영자에게 백업에서 복원했는지 서버만 이전했는지, 복원했으면 언제 백업한 것인지 확인합니다.',
  'kasl.commerceAdmin.restore.step.compare':
    '{from}부터 {to}까지 판매자가 구매자에게 환급한 내역을 이 사이트의 환급 내역과 대조합니다. 결제대행 업체의 관리 화면에 표시된 환급과, 계좌 이체 등으로 직접 환급한 기록을 모두 확인합니다.',
  'kasl.commerceAdmin.restore.step.compareSinceBackup':
    '백업한 때부터 {to}까지 판매자가 구매자에게 환급한 내역을 이 사이트의 환급 내역과 대조합니다. 결제대행 업체의 관리 화면에 표시된 환급과, 계좌 이체 등으로 직접 환급한 기록을 모두 확인합니다.',
  'kasl.commerceAdmin.restore.step.withdrawals':
    '같은 기간에 구매자가 신청한 청약철회가 아래 목록에 없으면 다시 등록합니다. 이메일 발송 서비스의 발송 내역과 구매자의 문의 기록을 사용할 수 있습니다.',
  'kasl.commerceAdmin.restore.step.twice':
    '이미 환급한 금액을 구매자에게 다시 환급하지 않도록 합니다. 직접 환급한 내역은 결제대행 업체에서 확인되지 않으므로, 이 사이트에 기록이 없으면 주문 상세에서 직접 환급한 것으로 기록합니다.',
  'kasl.commerceAdmin.restore.step.moved':
    '백업을 사용하지 않고 서버만 이전했으면, 이전하는 동안 처리한 환급과 접수한 청약철회가 모두 표시되는지 확인합니다.',
  'kasl.commerceAdmin.restore.subscriptions':
    '이 확인은 정기 결제 화면에서 자동 결제의 보류를 해제하면 함께 끝납니다. 보류를 해제하기 전에 위의 내용을 확인해 주세요.',
  'kasl.commerceAdmin.restore.subscriptions.link': '정기 결제 화면에서 보류 확인',
  'kasl.commerceAdmin.restore.confirm': '위 기간에 판매자가 처리한 환급을 모두 확인했습니다',
  'kasl.commerceAdmin.restore.confirm.help':
    '확인하지 않으면 이미 환급한 금액을 구매자에게 다시 환급할 수 있어 여쭙습니다. 확인한 사람과 시각은 감사 로그에 남습니다.',
  'kasl.commerceAdmin.restore.confirm.required': '판매자가 처리한 환급을 확인한 뒤 선택해 주세요.',
  'kasl.commerceAdmin.restore.release': '환급의 확인 마치기',
  'kasl.commerceAdmin.restore.release.done': '복원한 뒤의 환급 확인을 마쳤습니다.',
  'kasl.commerceAdmin.restore.noPermission':
    '확인을 마칠 권한이 없습니다. 청약철회와 환급을 처리하는 담당자에게 알려 주세요.',
  'kasl.commerceAdmin.restore.unapplied.title': '주문에 반영하지 못한 직접 환급',
  'kasl.commerceAdmin.restore.unapplied.body':
    '백업한 뒤에 판매자가 직접 환급한 것으로 기록했지만, 복원한 뒤 이 사이트의 결제에 반영하지 못했습니다. 이 금액은 구매자에게 이미 환급한 것이므로 다시 환급하지 않도록 확인해 주세요.',
  'kasl.commerceAdmin.restore.unapplied.attemptRef': '업체에 표시되는 주문 번호',
  'kasl.commerceAdmin.restore.unapplied.attemptRef.value': '업체에 표시되는 주문 번호: {number}',
  'kasl.commerceAdmin.restore.unapplied.amount': '환급한 금액',
  'kasl.commerceAdmin.restore.unapplied.refundedOn': '환급한 날',
  'kasl.commerceAdmin.restore.unapplied.WAITING': '결제 확인 중',
  'kasl.commerceAdmin.restore.unapplied.WAITING.help':
    '결제대행 업체에 결제를 확인하고 있습니다. 확인되면 자동으로 반영합니다.',
  'kasl.commerceAdmin.restore.unapplied.NOT_FOUND': '결제를 찾지 못함',
  'kasl.commerceAdmin.restore.unapplied.NOT_FOUND.help':
    '이 사이트에 해당하는 결제가 없습니다. 업체의 관리 화면에서 결제와 환급 내역을 확인해 주세요.',
  'kasl.commerceAdmin.restore.unapplied.EXCEEDS': '환급할 수 있는 금액을 초과함',
  'kasl.commerceAdmin.restore.unapplied.EXCEEDS.help':
    '결제에 남은 금액보다 많습니다. 같은 환급을 이 사이트에 이미 기록했을 수 있으므로 환급 내역을 확인해 주세요.',
  'kasl.commerceAdmin.restore.unapplied.action': '처리',
  'kasl.commerceAdmin.restore.unapplied.check': '확인함',
  'kasl.commerceAdmin.restore.unapplied.checkOf': '주문 {number}의 환급 확인함',
  'kasl.commerceAdmin.restore.unapplied.confirm': '직접 환급한 내역을 확인함',
  'kasl.commerceAdmin.restore.unapplied.confirm.body':
    '업체의 결제 내역과 대조했고, 이미 환급한 금액을 구매자에게 다시 환급하지 않게 했는지 확인해 주세요. 계속하면 이 환급을 목록에서 삭제하며, 되돌릴 수 없습니다. 이 사이트의 환급 내역에는 기록하지 않습니다.',
  'kasl.commerceAdmin.restore.unapplied.done': '직접 환급한 내역을 확인한 것으로 기록했습니다.',
  'kasl.commerceAdmin.restore.unapplied.gone':
    '이미 확인했거나 자동으로 반영한 환급입니다. 최신 내용을 다시 불러왔습니다.',
} as const;
