import { koSubscriptionShell } from './ko.shell.ts';

/**
 * 정기 결제의 구매자 화면 문구. 사이트를 운영하는 회사·단체는 구매자에게 "판매자"다. 해지를 말리는 문구를 두지 않는다.
 * 금액 변경에 동의하는 내용은 서버가 내려 주므로 여기에 없다.
 */
export const koSubscription = {
  ...koSubscriptionShell,
  'kasl.subscription.notFound.title': '정기 결제를 찾을 수 없습니다',
  'kasl.subscription.notFound.body':
    '주소가 잘못되었거나 다른 회원의 정기 결제입니다. 정기 결제 목록에서 확인해 주세요.',
  'kasl.subscription.toList': '정기 결제 목록으로 이동',
  'kasl.subscription.toDetail': '정기 결제 상세 보기',
  'kasl.subscription.toDetailOf': '{name} 정기 결제 상세 보기',
  'kasl.subscription.toCancel': '정기 결제 해지하기',
  'kasl.subscription.toCancelOf': '{name} 정기 결제 해지하기',
  'kasl.subscription.toCancelNow': '바로 해지하고 환급받기',
  'kasl.subscription.fromOrders': '정기 결제 확인과 해지',

  // 상태와 값
  'kasl.subscription.status.ACTIVE': '이용 중',
  'kasl.subscription.status.PAYMENT_FAILED': '결제하지 못함',
  'kasl.subscription.status.CANCEL_SCHEDULED': '해지 예약됨',
  'kasl.subscription.status.ENDED': '종료됨',
  'kasl.subscription.field.name': '상품',
  'kasl.subscription.field.amount': '결제 금액',
  'kasl.subscription.field.cycle': '결제 주기',
  'kasl.subscription.field.period': '이번 이용 기간',
  'kasl.subscription.field.lastPeriod': '마지막 이용 기간',
  'kasl.subscription.field.periodValue': '{from} ~ {to}',
  'kasl.subscription.field.nextCharge': '다음 결제일',
  'kasl.subscription.field.nextChargeValue': '{date}, {amount}원',
  'kasl.subscription.field.awaitingConsent': '구매자가 금액 변경에 동의하면 결제합니다',
  'kasl.subscription.field.notScheduled': '지금 예정된 결제가 없습니다',
  'kasl.subscription.field.noCharge': '더 결제하지 않습니다',
  'kasl.subscription.field.retry': '다시 결제하는 날',
  'kasl.subscription.field.endsOn': '종료 예정일',
  'kasl.subscription.field.endedAt': '종료된 시각',
  'kasl.subscription.field.method': '결제 수단',
  'kasl.subscription.method.unnamed': '구매자가 등록한 결제 수단',
  'kasl.subscription.endReason.BUYER_PERIOD_END':
    '구매자가 해지를 예약한 대로 이용 기간이 끝나 종료되었습니다.',
  'kasl.subscription.endReason.BUYER_REFUND': '구매자가 바로 해지했습니다.',
  'kasl.subscription.endReason.SELLER': '판매자가 정기 결제를 해지했습니다.',
  'kasl.subscription.endReason.PAYMENT_FAILED':
    '대금을 여러 번 결제하지 못해 종료되었습니다. 판매자는 결제하지 못한 회차의 대금을 청구하지 않습니다.',
  'kasl.subscription.endReason.NO_CONSENT': '구매자가 금액 변경에 동의하지 않아 종료되었습니다.',
  'kasl.subscription.endReason.MEMBER_LEFT': '구매자가 회원에서 탈퇴해 종료되었습니다.',
  'kasl.subscription.endReason.WITHDRAWAL':
    '판매자가 구매자의 청약철회를 수락해 종료되었습니다. 환급은 주문 상세에서 확인할 수 있습니다.',

  // 주문 확인
  'kasl.subscription.terms.first': '이번에 결제하는 금액',
  'kasl.subscription.terms.regular': '다음 회차부터 결제하는 금액',
  'kasl.subscription.terms.afterIntro': '처음 {count}회가 끝난 뒤 결제하는 금액',
  'kasl.subscription.terms.nextCharge': '오늘 시작할 때의 다음 결제일',
  'kasl.subscription.terms.nextChargeValue': '{date}, {amount}원',
  'kasl.subscription.terms.free': '무료 기간',
  'kasl.subscription.terms.freeValue': '처음 {count}회 동안 결제할 금액이 없습니다',
  'kasl.subscription.terms.firstCharge': '오늘 시작할 때의 첫 결제일',
  'kasl.subscription.terms.regularCharge': '정상 금액을 처음 결제하는 날',
  'kasl.subscription.terms.auto':
    '다음 결제일부터 구매자가 등록한 결제 수단으로 주기마다 자동으로 결제됩니다.',
  'kasl.subscription.terms.intro.KEEP_PRICE':
    '처음 {count}회가 끝나기 전에 판매자가 구매자에게 정상 금액의 동의를 요청합니다. 구매자가 동의하지 않으면 그 전의 금액이 계속 적용됩니다.',
  'kasl.subscription.terms.intro.END':
    '처음 {count}회가 끝나기 전에 판매자가 구매자에게 정상 금액의 동의를 요청합니다. 구매자가 동의하지 않으면 더 결제하지 않고 정기 결제가 종료됩니다.',
  'kasl.subscription.terms.cancel.both':
    '구매자는 언제든지 "주문 내역"의 "정기 결제"에서 해지할 수 있습니다. 결제한 기간이 끝날 때 종료하거나, 바로 종료하고 이용하지 않은 기간의 금액을 환급받는 방법 가운데 구매자가 선택합니다. 해지하면 더 결제되지 않습니다.',
  'kasl.subscription.terms.cancel.refund':
    '구매자는 언제든지 "주문 내역"의 "정기 결제"에서 해지할 수 있습니다. 해지하면 바로 종료되고, 판매자가 이용하지 않은 기간의 금액을 환급합니다. 해지하면 더 결제되지 않습니다.',
  'kasl.subscription.confirm.lead':
    '주문한 내용이 맞는지 확인해 주세요. 결제 수단을 등록하기 전에는 대금이 청구되지 않습니다.',
  'kasl.subscription.confirm.pay': '결제 수단 등록하고 {amount}원 결제',
  'kasl.subscription.confirm.payFree': '결제 수단 등록하고 시작',
  'kasl.subscription.confirm.payHelp':
    '누르면 결제대행 업체의 결제 수단 등록 창으로 이동합니다. 등록을 마치면 이번 금액이 결제되고 이 사이트로 돌아옵니다.',
  'kasl.subscription.confirm.payFreeHelp':
    '누르면 결제대행 업체의 결제 수단 등록 창으로 이동합니다. 등록을 마치면 이 사이트로 돌아옵니다. 이번에 결제하는 금액은 없습니다.',
  'kasl.subscription.leaving': '결제 수단 등록 창으로 이동하고 있습니다.',

  // 결제 결과
  'kasl.subscription.result.title': '결제 수단을 등록하지 못했습니다',
  'kasl.subscription.result.REJECTED': '카드사가 결제 수단의 등록을 승인하지 않았습니다.',
  'kasl.subscription.result.BUYER_CANCELLED': '구매자가 등록 창에서 등록을 취소했습니다.',
  'kasl.subscription.result.WINDOW_EXPIRED': '등록 창에서 등록할 수 있는 시간이 지났습니다.',
  'kasl.subscription.result.PROVIDER_ERROR':
    '결제대행 업체의 오류로 결제 수단이 등록되지 않았습니다.',
  'kasl.subscription.result.OTHER': '결제 수단의 등록이 완료되지 않았습니다.',

  // 등록 창을 닫고 돌아온 때
  'kasl.subscription.closed': '결제 수단의 등록을 취소했습니다. 결제된 금액은 없습니다.',
  'kasl.subscription.closed.again':
    '다시 등록하려면 아래의 내용을 확인하고 [{button}] 버튼을 눌러 주세요.',
  'kasl.subscription.closed.change':
    '결제 수단의 등록을 취소했습니다. 이번에 결제된 금액은 없습니다.',
  'kasl.subscription.closed.changeAgain': '다시 등록하려면 아래의 [{button}] 버튼을 눌러 주세요.',
  'kasl.subscription.closed.consent':
    '금액 변경에 동의하려면 아래의 동의 요청을 확인한 뒤 다시 진행해 주세요.',
  'kasl.subscription.result.unchanged': '이전에 등록한 결제 수단을 계속 사용합니다.',

  // 목록
  'kasl.subscription.list.empty': '이용 중이거나 종료된 정기 결제가 없습니다.',
  'kasl.subscription.list.name': '"{name}"',
  'kasl.subscription.list.sameName': '"{name}"(이용 기간 {from}부터)',
  'kasl.subscription.list.sameNameAndStart': '"{name}"(이용 기간 {from}부터, 번호 {id})',
  'kasl.subscription.list.consent': '판매자가 금액 변경에 대한 동의를 요청했습니다',

  // 상세
  'kasl.subscription.detail.actions': '정기 결제 변경',
  'kasl.subscription.failed.title': '이번 회차의 대금을 결제하지 못했습니다',
  'kasl.subscription.failed.body':
    '구매자가 결제 수단을 변경하면 바로 다시 결제합니다. 변경하지 않으면 {date}에 다시 결제하고, 계속 결제하지 못하면 정기 결제가 종료됩니다.',
  'kasl.subscription.failed.noRetry':
    '구매자가 결제 수단을 변경하면 바로 다시 결제합니다. 계속 결제하지 못하면 정기 결제가 종료됩니다.',
  'kasl.subscription.scheduled.title': '{date}에 종료되도록 해지를 예약했습니다',
  'kasl.subscription.scheduled.body':
    '종료 예정일까지 이용할 수 있고 더 결제되지 않습니다. 종료 예정일까지는 해지 예약을 취소할 수 있습니다.',
  'kasl.subscription.undo': '해지 예약 취소',
  'kasl.subscription.undo.help':
    '[해지 예약 취소]를 누르면 정기 결제가 계속되고, 다음 기간이 시작되는 날에 다시 자동으로 결제됩니다.',
  'kasl.subscription.undo.done':
    '해지 예약을 취소했습니다. 다음 결제일부터 다시 자동으로 결제됩니다.',
  'kasl.subscription.method.change': '결제 수단 변경',
  'kasl.subscription.method.help':
    '[결제 수단 변경]을 누르면 결제대행 업체의 결제 수단 등록 창으로 이동합니다. 등록을 마치면 다음 결제부터 새 결제 수단을 사용하고, 이전 결제 수단은 판매자가 폐기합니다.',
  'kasl.subscription.consent.title': '판매자가 금액 변경에 대한 구매자의 동의를 요청했습니다',
  'kasl.subscription.consent.waiting.title': '구매자의 동의를 기다리고 있어 결제하지 않았습니다',
  'kasl.subscription.consent.waiting.body':
    '할인·무료 기간이 끝나 정상 금액 {next}원을 결제하기로 한 날({date})이 지났습니다. 구매자가 동의하면 동의한 날에 바로 결제합니다.',
  'kasl.subscription.consent.body':
    '{date}에 결제하는 회차부터 {current}원을 {next}원으로 변경하는 내용입니다.',
  'kasl.subscription.consent.link': '변경 내용을 확인하고 응답하기',
  'kasl.subscription.consent.linkOf': '{name} 변경 내용을 확인하고 응답하기',
  'kasl.subscription.consent.view': '금액 변경 내용 보기',
  'kasl.subscription.consent.consented':
    '구매자가 금액 변경에 동의했습니다. {date}에 결제하는 회차부터 {next}원이 결제됩니다.',
  'kasl.subscription.consent.declined': '구매자가 금액 변경에 동의하지 않는다고 응답했습니다.',
  'kasl.subscription.cycles.title': '회차별 결제 내역',
  'kasl.subscription.cycles.row': '{count}회차 주문 {number}',
  'kasl.subscription.cycles.paid': '{amount}원, {date}에 결제함',
  'kasl.subscription.cycles.free': '결제할 금액 없음',
  'kasl.subscription.cycles.unpaid': '{amount}원, 결제하지 않음',

  // 해지
  'kasl.subscription.cancel.lead':
    '해지하는 방법을 하나 선택하면 바로 처리됩니다. 이유는 묻지 않습니다.',
  'kasl.subscription.cancel.leadOne': '아래 버튼을 누르면 바로 해지됩니다. 이유는 묻지 않습니다.',
  'kasl.subscription.cancel.options': '해지하는 방법',
  'kasl.subscription.cancel.PERIOD_END.title': '이용 기간이 끝날 때 종료',
  'kasl.subscription.cancel.PERIOD_END.body':
    '종료일까지 계속 이용할 수 있고 더 결제되지 않습니다. 이번 기간의 대금은 환급되지 않습니다.',
  'kasl.subscription.cancel.PERIOD_END.submit': '기간이 끝날 때 해지',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.title': '바로 종료',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.body':
    '오늘 종료되어 더 이용할 수 없고 더 결제되지 않습니다. 판매자가 이용하지 않은 기간의 금액을 오늘부터 3영업일 안에 결제한 수단으로 환급합니다.',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.noRefund':
    '오늘 종료되어 더 이용할 수 없고 더 결제되지 않습니다. 환급할 금액은 없습니다.',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.submit': '바로 해지',
  'kasl.subscription.cancel.endsOn': '종료일',
  'kasl.subscription.cancel.refund': '환급액',
  'kasl.subscription.cancel.calculation': '바로 종료할 때 환급액의 계산',
  'kasl.subscription.cancel.calculation.body':
    '결제한 금액에서 이용한 일수만큼의 금액과 이미 환급한 금액을 제외합니다. 오늘 해지할 때의 금액이며, 해지하는 날에 따라 달라집니다.',
  'kasl.subscription.cancel.calculation.unpaid':
    '이번 기간에 결제한 금액이 없어 환급할 금액이 없습니다.',
  'kasl.subscription.cancel.calculation.paid': '이번 기간에 결제한 금액',
  'kasl.subscription.cancel.calculation.days': '이용한 일수',
  'kasl.subscription.cancel.calculation.daysValue': '{period}일 가운데 {used}일',
  'kasl.subscription.cancel.calculation.day': '해지하는 날',
  'kasl.subscription.cancel.calculation.day.used': '이용한 날에 포함',
  'kasl.subscription.cancel.calculation.day.unused': '이용한 날에 포함하지 않음',
  'kasl.subscription.cancel.calculation.refunded': '이미 환급한 금액',
  'kasl.subscription.cancel.calculation.rounding': '1원 미만의 금액',
  'kasl.subscription.cancel.calculation.rounding.up': '올림',
  'kasl.subscription.cancel.calculation.rounding.down': '버림',
  'kasl.subscription.cancel.undecided':
    '판매자가 환급액의 계산 방법을 아직 선택하지 않았습니다. 구매자의 환급액이 더 많은 방법으로 계산했습니다.',
  'kasl.subscription.cancel.back': '해지하지 않고 정기 결제 상세로 이동',
  'kasl.subscription.cancel.changed.title': '환급액이 달라져 해지하지 않았습니다',
  'kasl.subscription.cancel.changed.days':
    '날짜가 변경되어 이용한 일수가 {from}일에서 {to}일로 늘었습니다.',
  'kasl.subscription.cancel.changed.other':
    '이 화면을 연 뒤에 날짜가 변경되었거나 판매자가 구매자에게 환급한 금액이 있습니다.',
  'kasl.subscription.cancel.changed.body':
    '바로 종료할 때의 환급액은 이제 {amount}원입니다. 아래에 종료일과 환급액, 계산 내역을 새로 표시했습니다. 확인한 뒤 “{button}” 버튼을 다시 눌러 주세요.',
  'kasl.subscription.cancel.working': '해지하고 있습니다.',
  'kasl.subscription.cancel.done.PERIOD_END': '해지를 예약했습니다',
  'kasl.subscription.cancel.done.PERIOD_END.body':
    '{date}까지 이용할 수 있고 더 결제되지 않습니다. 그날까지 정기 결제 상세에서 해지 예약을 취소할 수 있습니다.',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND': '정기 결제를 해지했습니다',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND.body':
    '판매자가 {amount}원을 오늘부터 3영업일 안에 결제한 수단으로 환급합니다. 더 결제되지 않습니다.',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND.noRefund':
    '더 결제되지 않습니다. 환급할 금액은 없습니다.',
  'kasl.subscription.cancel.done.mail': '해지한 내용은 구매자의 이메일 주소로도 보냅니다.',
  'kasl.subscription.cancel.ended.title': '이미 종료된 정기 결제입니다',

  // 금액 변경의 동의
  'kasl.subscription.price.none.title': '응답할 금액 변경이 없습니다',
  'kasl.subscription.price.none.body':
    '이미 적용되었거나 정기 결제가 종료되었습니다. 지금의 금액은 정기 결제 상세에서 확인할 수 있습니다.',
  'kasl.subscription.price.current': '지금 금액',
  'kasl.subscription.price.next': '변경한 금액',
  'kasl.subscription.price.appliesOn': '변경한 금액으로 처음 결제하는 날',
  'kasl.subscription.price.respondBy': '응답 기한',
  'kasl.subscription.price.text': '구매자가 동의하는 내용',
  'kasl.subscription.price.answer': '구매자의 응답',
  'kasl.subscription.price.consent': '금액 변경에 동의',
  'kasl.subscription.price.decline': '동의하지 않음',
  'kasl.subscription.price.methodRequired':
    '[금액 변경에 동의]를 누르면 결제대행 업체의 결제 수단 등록 창으로 이동합니다. 결제 수단을 다시 등록해야 동의가 끝납니다.',
  'kasl.subscription.price.optional':
    '응답하지 않고 화면을 닫아도 {date}까지 다시 응답할 수 있습니다.',
  'kasl.subscription.price.answerFrom': '{date}부터 이 화면에서 응답할 수 있습니다.',
  'kasl.subscription.price.changed':
    '화면을 연 뒤에 변경 내용이 달라졌습니다. 다시 표시한 내용을 확인하고 응답해 주세요. 구매자의 응답은 기록되지 않았습니다.',
  'kasl.subscription.price.done.CONSENTED': '금액 변경에 동의했습니다',
  'kasl.subscription.price.done.CONSENTED.body':
    '{date}에 결제하는 회차부터 {next}원이 결제됩니다. 원하지 않으면 정기 결제를 언제든지 해지할 수 있습니다.',
  'kasl.subscription.price.done.DECLINED': '금액 변경에 동의하지 않는다고 응답했습니다',
  'kasl.subscription.price.done.DECLINED.until':
    '{date}까지는 이 화면에서 동의로 변경할 수 있습니다.',
  'kasl.subscription.price.done.DECLINED.KEEP_PRICE':
    '지금 금액인 {current}원으로 계속 결제됩니다.',
  'kasl.subscription.price.done.DECLINED.END':
    '{date}부터 더 결제하지 않고, 이용 중인 기간이 끝나면 정기 결제가 종료됩니다.',
} as const;
