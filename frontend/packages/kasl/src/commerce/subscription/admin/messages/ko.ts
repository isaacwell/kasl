/** 정기 결제의 관리자 화면 문구: 목록과 상세, 판매자의 해지, 금액 변경의 예고, 환급액 계산의 설정 */
export const koSubscriptionAdmin = {
  // 목록
  'kasl.subscriptionAdmin.list.title': '정기 결제',
  'kasl.subscriptionAdmin.list.menuHint': '정기 결제의 확인과 해지, 금액 변경의 예고',
  'kasl.subscriptionAdmin.list.description':
    '구매자의 정기 결제를 확인하고 해지합니다. 구매자의 이메일 주소는 일부를 가려 표시합니다.',
  'kasl.subscriptionAdmin.list.form': '정기 결제 검색 조건',
  'kasl.subscriptionAdmin.list.search.help': '첫 주문 번호의 일부를 입력합니다.',
  'kasl.subscriptionAdmin.list.caption': '정기 결제 목록',
  'kasl.subscriptionAdmin.list.summary': '모두 {total}건. 최근에 시작한 순서입니다.',
  'kasl.subscriptionAdmin.changes.summary': '모두 {total}건. 최근에 예고한 순서입니다.',
  'kasl.subscriptionAdmin.list.empty': '정기 결제가 없습니다.',
  'kasl.subscriptionAdmin.filter.ALL': '모든 정기 결제',
  'kasl.subscriptionAdmin.filter.ACTIVE': '이용 중',
  'kasl.subscriptionAdmin.filter.PAYMENT_FAILED': '결제 실패',
  'kasl.subscriptionAdmin.filter.CANCEL_SCHEDULED': '해지 예약',
  'kasl.subscriptionAdmin.filter.ENDED': '종료됨',
  'kasl.subscriptionAdmin.filter.CONSENT_REQUEST_FAILED': '동의 요청 발송 실패',
  'kasl.subscriptionAdmin.filter.RESTORE_REVIEW': '결제 확인 필요',
  'kasl.subscriptionAdmin.filter.REFUND_CHECK': '환급 여부 확인 필요',
  'kasl.subscriptionAdmin.status.ACTIVE': '이용 중',
  'kasl.subscriptionAdmin.status.PAYMENT_FAILED': '결제 실패',
  'kasl.subscriptionAdmin.status.CANCEL_SCHEDULED': '해지 예약',
  'kasl.subscriptionAdmin.status.ENDED': '종료됨',
  'kasl.subscriptionAdmin.field.firstOrder': '첫 주문 번호',
  'kasl.subscriptionAdmin.field.amount': '결제 금액',
  'kasl.subscriptionAdmin.field.next': '다음 처리',
  'kasl.subscriptionAdmin.next.charge': '{date}에 {amount} 결제',
  'kasl.subscriptionAdmin.next.none': '예정된 결제 없음',
  'kasl.subscriptionAdmin.next.review': '확인할 때까지 결제하지 않음',
  'kasl.subscriptionAdmin.next.retry': '{date}에 다시 결제',
  'kasl.subscriptionAdmin.next.end': '{date}에 종료',
  'kasl.subscriptionAdmin.failures': '{count}번 실패함',

  // 상세
  'kasl.subscriptionAdmin.detail.title': '정기 결제 상세',
  'kasl.subscriptionAdmin.detail.heading': '정기 결제 {name}',
  'kasl.subscriptionAdmin.detail.notFound': '정기 결제를 찾을 수 없습니다',
  'kasl.subscriptionAdmin.detail.notFound.body':
    '주소가 올바르지 않거나 보존 기간이 지나 삭제된 정기 결제입니다.',
  'kasl.subscriptionAdmin.detail.section': '정기 결제 정보',
  'kasl.subscriptionAdmin.detail.actions': '정기 결제 처리',
  'kasl.subscriptionAdmin.detail.noPermission': '처리하는 권한이 없어 내용만 확인할 수 있습니다.',
  'kasl.subscriptionAdmin.detail.noActions': '종료된 정기 결제라 처리할 수 있는 작업이 없습니다.',
  'kasl.subscriptionAdmin.detail.onlyChecks':
    '종료된 정기 결제입니다. 위의 확인할 내용만 처리할 수 있습니다.',
  'kasl.subscriptionAdmin.detail.held.body':
    '보류를 해제할 때까지 결제일이 지나도 이 정기 결제를 결제하지 않습니다. 정기 결제 목록에서 이유를 확인하고 해제합니다.',
  'kasl.subscriptionAdmin.detail.held.link': '보류의 이유와 해제 방법',
  'kasl.subscriptionAdmin.detail.inquiry.title':
    '결제대행 업체에 조회하지 못해 결제를 미루고 있습니다',
  'kasl.subscriptionAdmin.detail.inquiry.body':
    '{time}부터 다음 회차를 이미 결제했는지 확인하지 못했습니다. 업체가 결제를 거절한 것이 아닙니다. 두 번 결제하지 않도록 1시간마다 다시 조회하고, 확인한 뒤에 결제합니다. 하루 넘게 계속되면 서버 운영자에게 알려 주세요.',
  'kasl.subscriptionAdmin.detail.inquiry.bodyScheduled':
    '{time}부터 다음 회차를 이미 결제했는지 확인하지 못해, 구매자가 해지를 예약한 정기 결제의 종료를 미루고 있습니다. 1시간마다 다시 조회하며 새로 결제하지 않습니다. 하루 넘게 계속되면 서버 운영자에게 알려 주세요.',
  'kasl.subscriptionAdmin.detail.cycle': '지금 회차',
  'kasl.subscriptionAdmin.detail.intro': '할인·무료 기간',
  'kasl.subscriptionAdmin.detail.introValue': '처음 {count}회, 그 뒤 {amount}',
  'kasl.subscriptionAdmin.detail.introWithout': '구매자가 정상 금액에 동의하지 않으면',
  'kasl.subscriptionAdmin.withoutConsent.KEEP_PRICE': '지금 금액으로 계속 결제',
  'kasl.subscriptionAdmin.withoutConsent.END': '더 결제하지 않고 종료',
  'kasl.subscriptionAdmin.detail.method.none': '등록된 결제 수단 없음',
  'kasl.subscriptionAdmin.detail.endReason': '종료된 이유',
  'kasl.subscriptionAdmin.detail.cancelChoice': '해지한 방법',
  'kasl.subscriptionAdmin.detail.cancelChoice.PERIOD_END': '결제한 기간이 끝날 때 종료',
  'kasl.subscriptionAdmin.detail.cancelChoice.IMMEDIATE_REFUND':
    '바로 종료하고 이용하지 않은 기간의 금액을 환급',
  'kasl.subscriptionAdmin.detail.cancelledBy': '해지를 요청한 시각',
  'kasl.subscriptionAdmin.detail.cancelReason': '판매자가 해지한 이유',
  'kasl.subscriptionAdmin.detail.failed.title': '구매자의 대금을 결제하지 못했습니다',
  'kasl.subscriptionAdmin.detail.failed.body':
    '{count}번 실패했습니다. 구매자에게 결제 실패를 알렸고 {date}에 다시 결제합니다. 구매자가 결제 수단을 변경하면 바로 다시 결제합니다.',
  'kasl.subscriptionAdmin.detail.failed.noRetry':
    '{count}번 실패했습니다. 구매자가 결제 수단을 변경하면 바로 다시 결제합니다.',
  'kasl.subscriptionAdmin.detail.failed.stopped':
    '{count}번 실패했습니다. 이 화면에 함께 표시한 이유로 지금은 다시 결제하지 않습니다.',
  'kasl.subscriptionAdmin.detail.waiting.title':
    '구매자의 동의를 기다리고 있어 결제하지 않았습니다',
  'kasl.subscriptionAdmin.detail.waiting.body':
    '할인·무료 기간이 끝났지만 구매자가 정상 금액에 응답하지 않았습니다. 구매자가 동의하면 동의한 날에 결제합니다. 구매자가 응답할 {days}일은 동의를 요청하는 이메일을 발송한 날부터 시작합니다.',
  'kasl.subscriptionAdmin.detail.requestFailed.title':
    '구매자에게 동의 요청 이메일을 발송하지 못했습니다',
  'kasl.subscriptionAdmin.detail.requestFailed.body':
    '{time}에 발송하지 못했으며 하루에 한 번 자동으로 다시 보냅니다. 구매자가 응답할 {days}일은 발송한 날부터 시작합니다. 첫 주문의 상세에서 구매자의 연락처를 확인하고, 전화 등 다른 방법으로 구매자에게 정기 결제 화면에서 응답하도록 알려 주세요.',
  'kasl.subscriptionAdmin.detail.revoke.title':
    '사용하지 않는 결제 수단의 식별값을 폐기하지 못했습니다',
  'kasl.subscriptionAdmin.detail.revoke.body':
    '자동으로 다시 시도합니다. 계속 실패하면 결제대행 업체의 관리 화면에서 폐기해 주세요.',
  'kasl.subscriptionAdmin.cycles.title': '회차별 결제 내역',
  'kasl.subscriptionAdmin.cycles.number': '회차',
  'kasl.subscriptionAdmin.cycles.order': '주문 번호',
  'kasl.subscriptionAdmin.cycles.paidAt': '결제한 시각',
  'kasl.subscriptionAdmin.consents.title': '금액 변경과 구매자의 동의',
  'kasl.subscriptionAdmin.consents.empty': '금액 변경이 없습니다.',
  'kasl.subscriptionAdmin.consents.appliesOn': '적용하는 회차',
  'kasl.subscriptionAdmin.consents.appliesValue': '{count}회차({date})',
  'kasl.subscriptionAdmin.consents.postponed':
    '처음 예고한 {date}에서 옮김: 동의를 요청한 날부터 결제일까지 {days}일이 되지 않아 그 회차는 종전 금액으로 결제합니다.',
  'kasl.subscriptionAdmin.consents.kind': '변경하는 이유',
  'kasl.subscriptionAdmin.consents.kind.intro': '할인·무료 기간이 끝남',
  'kasl.subscriptionAdmin.consents.kind.announced': '판매자가 예고함',
  'kasl.subscriptionAdmin.consents.amount': '변경한 금액',
  'kasl.subscriptionAdmin.consents.status': '구매자의 응답',
  'kasl.subscriptionAdmin.consents.requestFailed': '{time}에 동의 요청 이메일을 발송하지 못함',
  'kasl.subscriptionAdmin.consents.respondedAt': '응답한 시각',
  'kasl.subscriptionAdmin.consent.PENDING': '응답하지 않음',
  'kasl.subscriptionAdmin.consent.CONSENTED': '동의함',
  'kasl.subscriptionAdmin.consent.DECLINED': '동의하지 않음',
  'kasl.subscriptionAdmin.consent.LAPSED': '응답 없이 기한이 지남',
  'kasl.subscriptionAdmin.consent.NOT_REQUIRED': '동의가 필요하지 않음(금액 인하)',

  // 판매자의 해지
  'kasl.subscriptionAdmin.cancel': '정기 결제 해지',
  'kasl.subscriptionAdmin.cancel.body':
    '판매자가 구매자의 정기 결제를 오늘 종료합니다. 이용하지 않은 기간의 금액 {amount}을 구매자가 결제한 수단으로 환급하고, 구매자에게 이메일로 알립니다. 되돌릴 수 없습니다.',
  'kasl.subscriptionAdmin.cancel.bodyNoRefund':
    '판매자가 구매자의 정기 결제를 오늘 종료하고 구매자에게 이메일로 알립니다. 환급할 금액은 없습니다. 되돌릴 수 없습니다.',
  'kasl.subscriptionAdmin.cancel.reasonHelp':
    '나중에 구매자의 문의에 답하고 처리한 근거를 확인할 수 있도록 이유를 기록합니다. 구매자에게는 표시하지 않습니다.',
  'kasl.subscriptionAdmin.cancel.done':
    '구매자의 정기 결제를 해지했습니다. 환급의 결과는 해당 회차의 주문 상세에 표시됩니다.',

  // 개발 환경의 확인용 동작
  'kasl.subscriptionAdmin.development.title': '개발 환경에서만 표시하는 작업',
  'kasl.subscriptionAdmin.development.body':
    '결제일과 통지할 날을 기다리지 않고 확인합니다. 운영 환경에는 이 구역이 없습니다.',
  'kasl.subscriptionAdmin.development.charge': '다음 회차를 지금 결제',
  'kasl.subscriptionAdmin.development.charge.done':
    '다음 회차의 결제를 요청했습니다. 결과는 회차별 결제 내역에 표시됩니다.',
  'kasl.subscriptionAdmin.development.notices': '구매자에게 보내는 통지를 지금 발송',
  'kasl.subscriptionAdmin.development.notices.done':
    '금액 변경의 동의 요청, 결제 전 알림, 이용 기간 종료일의 통지 가운데 지금 보낼 수 있는 것을 구매자에게 보내도록 요청했습니다.',
  'kasl.subscriptionAdmin.development.advance': '날짜 앞당기기',
  'kasl.subscriptionAdmin.development.advance.days': '앞당길 일수',
  'kasl.subscriptionAdmin.development.advance.unit': '일',
  'kasl.subscriptionAdmin.development.advance.required': '앞당길 일수를 입력해 주세요.',
  'kasl.subscriptionAdmin.development.advance.help':
    '이용 기간, 다음 결제일, 구매자가 아직 동의하지 않은 금액 변경의 적용일을 함께 앞당겨, 그만큼 일찍 시작한 정기 결제와 같은 상태로 변경합니다. 결제일이 오늘보다 앞이 되게 앞당길 수는 없습니다.',
  'kasl.subscriptionAdmin.development.advance.more':
    '구매자는 변경한 금액의 첫 결제일 {days}일 전부터 금액 인상에 동의하거나 거절할 수 있습니다. 판매자가 구매자에게 동의를 요청한 날부터 첫 결제일까지 {min}일이 남지 않으면 인상이 다음 회차로 옮겨지므로, 첫 결제일이 {min}일 이상 남도록 앞당겨 주세요. 달마다 일수가 달라 결제일은 입력한 일수와 며칠 다르게 앞당겨질 수 있습니다.',
  'kasl.subscriptionAdmin.development.advance.done': '정기 결제의 날짜를 앞당겼습니다.',
  'kasl.subscriptionAdmin.development.advance.doneNext':
    '정기 결제의 날짜를 앞당겼습니다. 대금을 결제하는 다음 날은 {date}입니다.',

  // 금액 변경의 예고
  'kasl.subscriptionAdmin.changes.title': '금액 변경의 예고',
  'kasl.subscriptionAdmin.changes.description':
    '판매자가 예고한 금액 변경과 구매자가 동의한 현황입니다. 구매자가 동의하지 않은 인상은 적용하지 않습니다.',
  'kasl.subscriptionAdmin.changes.caption': '금액 변경 예고 목록',
  'kasl.subscriptionAdmin.changes.empty': '예고한 금액 변경이 없습니다.',
  'kasl.subscriptionAdmin.changes.announcedAt': '예고한 시각',
  'kasl.subscriptionAdmin.changes.effectiveOn': '적용 시작일',
  'kasl.subscriptionAdmin.changes.withoutConsent': '동의하지 않을 때',
  'kasl.subscriptionAdmin.changes.targets': '대상',
  'kasl.subscriptionAdmin.changes.targetsValue': '정기 결제 {count}건',
  'kasl.subscriptionAdmin.changes.targetsItem': '상품 참조값 {reference}의 정기 결제 {count}건',
  'kasl.subscriptionAdmin.changes.answers': '구매자의 응답',
  'kasl.subscriptionAdmin.changes.answersValue':
    '동의 {consented}건, 동의하지 않음 {declined}건, 응답하지 않음 {pending}건, 기한 지남 {lapsed}건',
  'kasl.subscriptionAdmin.changes.reason': '구매자에게 알린 이유',

  // 예고 등록
  'kasl.subscriptionAdmin.announce.title': '금액 변경 예고하기',
  'kasl.subscriptionAdmin.announce.description':
    '판매자가 금액을 인상하려면 구매자의 동의를 받아야 합니다. 예고하면 구매자가 응답할 수 있는 날에 동의를 요청하는 이메일을 자동으로 보냅니다. 금액을 내리면 동의를 받지 않고 구매자에게 알리기만 합니다.',
  'kasl.subscriptionAdmin.announce.description.basis.article': '제13조 제6항',
  'kasl.subscriptionAdmin.announce.description.basis.summary':
    '판매자는 정기 결제의 금액을 인상하기 전에 변경하는 날, 변경 전후의 금액, 결제 방법에 대해 구매자의 동의를 받고, 인상을 취소하거나 해지하는 조건·방법과 그 효과를 구매자에게 알려야 합니다.',
  'kasl.subscriptionAdmin.announce.target': '변경할 대상을 지정하는 방법',
  'kasl.subscriptionAdmin.announce.target.ids': '정기 결제를 직접 선택',
  'kasl.subscriptionAdmin.announce.target.item': '상품의 참조값으로 지정',
  'kasl.subscriptionAdmin.announce.target.item.help':
    '이 상품을 이용하는 모든 구매자의 정기 결제에 적용합니다.',
  'kasl.subscriptionAdmin.announce.ids': '금액을 변경할 정기 결제',
  'kasl.subscriptionAdmin.announce.ids.type': '정기 결제',
  'kasl.subscriptionAdmin.announce.ids.help':
    '첫 주문 번호로 찾습니다. 종료되었거나 해지를 예약한 정기 결제는 선택해도 제외됩니다.',
  'kasl.subscriptionAdmin.announce.ids.required': '금액을 변경할 정기 결제를 선택해 주세요.',
  'kasl.subscriptionAdmin.announce.item': '상품의 참조값',
  'kasl.subscriptionAdmin.announce.item.help':
    '사이트가 상품을 구분하는 값입니다. 값을 모르면 “정기 결제를 직접 선택”으로 대상을 지정해 주세요.',
  'kasl.subscriptionAdmin.announce.item.required': '상품의 참조값을 입력해 주세요.',
  'kasl.subscriptionAdmin.announce.amount': '변경할 금액',
  'kasl.subscriptionAdmin.announce.amount.help': '한 회차에 결제하는 전체 금액을 입력합니다.',
  'kasl.subscriptionAdmin.announce.effectiveOn': '적용 시작일',
  'kasl.subscriptionAdmin.announce.effectiveOn.help':
    '구매자마다 이날이나 그 뒤에 처음 결제하는 회차부터 적용합니다. 구매자는 그 회차의 결제일 {days}일 전부터 응답할 수 있으므로 {days}일 뒤부터의 날짜를 지정하는 것이 좋습니다.',
  'kasl.subscriptionAdmin.announce.effectiveOn.more':
    '금액을 인상할 때 구매자에게 동의를 요청한 날부터 결제일까지 {min}일이 되지 않으면, 그 회차는 종전 금액으로 결제하고 인상은 다음 회차부터 적용합니다. 해당하는 정기 결제의 수는 [예고할 내용 확인]을 누르면 표시합니다.',
  'kasl.subscriptionAdmin.announce.effectiveOn.past': '오늘부터의 날짜를 입력해 주세요.',
  'kasl.subscriptionAdmin.announce.withoutConsent': '구매자가 인상에 동의하지 않을 때',
  'kasl.subscriptionAdmin.announce.withoutConsent.why':
    '구매자가 동의하기 전에 알아야 하는 결과이므로 동의를 요청할 때 함께 표시합니다.',
  'kasl.subscriptionAdmin.announce.withoutConsent.required':
    '구매자가 동의하지 않을 때의 처리를 선택해 주세요.',
  'kasl.subscriptionAdmin.announce.reason': '구매자에게 알릴 이유',
  'kasl.subscriptionAdmin.announce.reason.help':
    '입력한 내용을 동의를 요청하는 화면과 이메일에 그대로 표시합니다.',
  'kasl.subscriptionAdmin.announce.reason.required': '구매자에게 알릴 이유를 입력해 주세요.',
  'kasl.subscriptionAdmin.announce.submit': '금액 변경 예고',
  'kasl.subscriptionAdmin.announce.back': '예고하지 않고 목록으로 이동',
  'kasl.subscriptionAdmin.announce.done': '정기 결제 {count}건에 금액 변경을 예고했습니다.',

  // 환급액 계산의 설정
  'kasl.subscriptionAdmin.announce.check': '예고할 내용 확인',
  'kasl.subscriptionAdmin.confirm.title': '예고할 내용 확인',
  'kasl.subscriptionAdmin.confirm.body':
    '예고하면 아래의 구매자에게 이메일을 보냅니다. 예고한 뒤에는 이 화면에서 취소하거나 수정할 수 없습니다.',
  'kasl.subscriptionAdmin.confirm.back': '입력한 내용 수정',
  'kasl.subscriptionAdmin.confirm.changed':
    '확인하는 동안 대상이 달라져 예고하지 않았습니다. 새 대상은 정기 결제 {count}건입니다. 내용을 다시 확인해 주세요.',
  'kasl.subscriptionAdmin.confirm.excluded': '제외하는 정기 결제',
  'kasl.subscriptionAdmin.confirm.excluded.ended': '이미 종료됨 {count}건',
  'kasl.subscriptionAdmin.confirm.excluded.cancelScheduled': '해지를 예약함 {count}건',
  'kasl.subscriptionAdmin.confirm.excluded.sameAmount': '지금 금액이 변경할 금액과 같음 {count}건',
  'kasl.subscriptionAdmin.confirm.mails': '구매자에게 보내는 이메일',
  'kasl.subscriptionAdmin.confirm.mails.consent':
    '동의를 요청하는 이메일 {count}건. 구매자가 응답할 수 있는 날에 보냅니다.',
  'kasl.subscriptionAdmin.confirm.mails.lowered':
    '금액 인하를 알리는 이메일 {count}건. 예고하면 바로 보냅니다.',
  'kasl.subscriptionAdmin.confirm.withoutConsent': '구매자가 동의하지 않거나 응답하지 않을 때',
  'kasl.subscriptionAdmin.confirm.groups': '상품과 금액, 적용일',
  'kasl.subscriptionAdmin.confirm.group':
    '{name} {count}건: {before}에서 {after}으로 변경하고, {from}에 결제하는 회차부터 적용합니다.',
  'kasl.subscriptionAdmin.confirm.groupRange':
    '{name} {count}건: {before}에서 {after}으로 변경하고, 구매자마다 {from}부터 {to}까지의 결제일에 처음 적용합니다.',
  'kasl.subscriptionAdmin.confirm.postponed':
    '이 가운데 {count}건은 구매자가 응답할 기간이 {min}일보다 짧아, 지정한 날짜의 회차가 아니라 그 뒤의 회차부터 인상합니다.',

  'kasl.subscriptionAdmin.settings.title': '정기 결제를 바로 해지할 때의 환급액',
  'kasl.subscriptionAdmin.settings.body':
    '두 가지를 모두 선택해야 운영 환경에서 정기 결제 주문을 받을 수 있습니다. 선택한 내용은 다음 해지부터 적용됩니다.',
  'kasl.subscriptionAdmin.settings.required': '하나를 선택해 주세요.',
  'kasl.subscriptionAdmin.settings.saved': '{time}에 환급액의 계산 방법을 저장했습니다.',
  'kasl.subscriptionAdmin.settings.example': '선택에 따른 환급액의 견본',
  'kasl.subscriptionAdmin.settings.example.lead':
    '1월 1일부터 31일까지의 기간에 9,900원을 결제하고 1월 11일에 해지한 경우입니다.',
  'kasl.subscriptionAdmin.settings.example.day': '해지한 날의 처리',
  'kasl.subscriptionAdmin.settings.example.days': '이용한 일수',
  'kasl.subscriptionAdmin.settings.example.daysValue': '31일 가운데 {count}일',
  'kasl.subscriptionAdmin.settings.example.rounding': '1원 미만의 처리',
  'kasl.subscriptionAdmin.settings.example.refund': '구매자의 환급액',
  'kasl.subscriptionAdmin.settings.example.USED': '이용한 날로 계산',
  'kasl.subscriptionAdmin.settings.example.UNUSED': '이용한 날로 계산하지 않음',
  'kasl.subscriptionAdmin.settings.example.UP': '올림',
  'kasl.subscriptionAdmin.settings.example.DOWN': '버림',
  'kasl.subscriptionAdmin.settings.example.chosen':
    '지금 선택한 방법: 구매자의 환급액은 {amount}입니다.',
  'kasl.subscriptionAdmin.settings.example.undecided':
    '두 가지를 모두 선택하면 이 경우의 환급액을 여기에 표시합니다.',

  // 백업에서 복원한 뒤의 자동 결제 보류
  'kasl.subscriptionAdmin.hold.title': '자동 결제의 보류',
  'kasl.subscriptionAdmin.hold.releasedTitle': '복원한 뒤에 확인할 정기 결제',
  'kasl.subscriptionAdmin.hold.loadFailed.title': '자동 결제를 보류하고 있는지 확인하지 못했습니다',
  'kasl.subscriptionAdmin.hold.loadFailed.body':
    '보류하고 있으면 결제일이 지나도 정기 결제의 대금을 결제하지 않습니다.',
  'kasl.subscriptionAdmin.hold.loadFailed.retry': '보류 상태 다시 확인',
  'kasl.subscriptionAdmin.hold.notice.title': '정기 결제의 자동 결제를 보류하고 있습니다',
  'kasl.subscriptionAdmin.hold.source.REPLAY': '서버 운영자가 이 사이트를 백업에서 복원했습니다.',
  'kasl.subscriptionAdmin.hold.source.MARK': '백업에서 복원했거나 서버를 이전한 것으로 보입니다.',
  'kasl.subscriptionAdmin.hold.source.PROVIDER':
    '백업에서 복원했거나 서버를 이전한 것으로 보입니다. 이 사이트에 기록이 없는 정기 결제의 대금이 결제대행 업체에서 확인되었습니다.',
  'kasl.subscriptionAdmin.hold.why':
    '백업한 뒤에 구매자가 해지한 기록이 이 사이트에 없을 수 있어, 해지한 구매자에게 결제하지 않도록 보류했습니다.',
  'kasl.subscriptionAdmin.hold.operator':
    '보류를 해제하기 전에 서버 운영자에게 먼저 알려 주세요. 복원한 뒤에 서버에서 실행해야 하는 작업이 누락되었을 수 있습니다.',
  'kasl.subscriptionAdmin.hold.count': '{count}건',
  'kasl.subscriptionAdmin.hold.detectedAt': '보류를 시작한 시각',
  'kasl.subscriptionAdmin.hold.releasedAt': '보류를 해제한 시각',
  'kasl.subscriptionAdmin.hold.logUntil': '복원한 뒤 다시 반영한 해지와 결제 수단 변경',
  'kasl.subscriptionAdmin.hold.logUntil.value': '{time}까지의 기록을 다시 반영함',
  'kasl.subscriptionAdmin.hold.logUntil.none': '다시 반영한 기록 없음',
  'kasl.subscriptionAdmin.hold.adopted': '이미 결제한 것을 확인해 반영한 회차',
  'kasl.subscriptionAdmin.hold.waiting': '결제일이 지나 해제를 기다리는 정기 결제',
  'kasl.subscriptionAdmin.hold.reviews': '결제대행 업체의 결제를 확인할 정기 결제',
  'kasl.subscriptionAdmin.hold.refundChecks': '환급 여부를 확인할 정기 결제',
  'kasl.subscriptionAdmin.hold.show.RESTORE_REVIEW': '결제를 확인할 {count}건만 목록에 표시',
  'kasl.subscriptionAdmin.hold.show.REFUND_CHECK': '환급 여부를 확인할 {count}건만 목록에 표시',
  'kasl.subscriptionAdmin.hold.matchedRefunds': '복원하기 전에 처리한 것으로 확인한 환급',
  'kasl.subscriptionAdmin.hold.matchedRefunds.value':
    '{count}건. 결제대행 업체에 다시 요청하지 않았으며 환급 내역에 표시합니다.',
  'kasl.subscriptionAdmin.hold.unapplied': '주문에 반영하지 못한 직접 환급',
  'kasl.subscriptionAdmin.hold.unapplied.value':
    '{count}건. 청약철회와 환급을 처리하는 담당자에게 알려 주세요.',
  'kasl.subscriptionAdmin.hold.unapplied.show': '{count}건. 청약철회·환급 화면에서 확인',
  'kasl.subscriptionAdmin.hold.scope': '보류하는 동안의 처리',
  'kasl.subscriptionAdmin.hold.scope.stopped': '하지 않는 작업',
  'kasl.subscriptionAdmin.hold.scope.stopped.value':
    '다음 회차의 결제, 실패한 결제의 재시도, 결제 실패나 금액 변경에 동의하지 않은 것에 따른 자동 종료',
  'kasl.subscriptionAdmin.hold.scope.continued': '계속하는 작업',
  'kasl.subscriptionAdmin.hold.scope.continued.value':
    '구매자의 새 신청과 첫 결제, 해지와 환급, 해지를 예약한 정기 결제의 종료, 이미 결제한 회차의 확인',
  'kasl.subscriptionAdmin.hold.steps': '해제하기 전에 확인할 내용',
  'kasl.subscriptionAdmin.hold.step.operator':
    '서버 운영자에게 백업에서 복원했는지 서버만 이전했는지, 복원했으면 언제 백업한 것인지 확인합니다.',
  'kasl.subscriptionAdmin.hold.step.cancels':
    '{from}부터 {to}까지 구매자가 해지를 신청했는지 확인합니다. 이메일 발송 서비스의 발송 내역과 구매자의 문의 기록을 사용할 수 있습니다.',
  'kasl.subscriptionAdmin.hold.step.cancelsSinceBackup':
    '백업한 때부터 {to}까지 구매자가 해지를 신청했는지 확인합니다. 이메일 발송 서비스의 발송 내역과 구매자의 문의 기록을 사용할 수 있습니다.',
  'kasl.subscriptionAdmin.hold.step.end':
    '해지를 신청했는데 "이용 중"이나 "결제 실패"로 표시된 정기 결제가 있으면, 보류를 해제하기 전에 상세 화면에서 해지합니다. 해지하지 않고 해제하면 해지를 신청한 구매자에게 결제됩니다.',
  'kasl.subscriptionAdmin.hold.step.refunds':
    '같은 기간에 구매자에게 환급한 기록도 이 사이트에 없을 수 있습니다. 청약철회·환급 화면의 안내에 따라 이미 환급한 금액을 다시 환급하지 않도록 확인합니다.',
  'kasl.subscriptionAdmin.hold.step.moved':
    '백업을 사용하지 않고 서버만 이전했으면, 이전하는 동안 접수한 해지 신청이 모두 "해지 예약"이나 "종료됨"으로 표시되는지 확인한 뒤 해제합니다.',
  'kasl.subscriptionAdmin.hold.after': '해제한 뒤의 결제',
  'kasl.subscriptionAdmin.hold.after.waiting':
    '결제일이 지난 정기 결제 {count}건의 결제를 1시간 안에 시작합니다. 결제일이 되지 않은 정기 결제는 결제일에 결제합니다.',
  'kasl.subscriptionAdmin.hold.after.none':
    '결제일이 지난 정기 결제가 없습니다. 모두 각 결제일에 결제합니다.',
  'kasl.subscriptionAdmin.hold.after.review':
    '결제대행 업체의 결제를 확인할 정기 결제는 보류를 해제해도 확인할 때까지 결제하지 않습니다.',
  'kasl.subscriptionAdmin.hold.confirm': '위 기간에 구매자가 신청한 해지를 모두 확인했습니다',
  'kasl.subscriptionAdmin.hold.confirm.help':
    '확인하지 않고 해제하면 해지한 구매자에게 결제될 수 있어 여쭙습니다. 해제한 사람과 시각은 감사 로그에 남습니다.',
  'kasl.subscriptionAdmin.hold.confirm.required': '구매자가 신청한 해지를 확인한 뒤 선택해 주세요.',
  'kasl.subscriptionAdmin.hold.release': '자동 결제의 보류 해제',
  'kasl.subscriptionAdmin.hold.release.done':
    '자동 결제의 보류를 해제했습니다. 결제일이 지난 정기 결제의 결제를 1시간 안에 시작합니다.',
  'kasl.subscriptionAdmin.hold.noPermission':
    '보류를 해제할 권한이 없습니다. 정기 결제를 처리하는 담당자에게 알려 주세요.',

  // 복원한 뒤 결제대행 업체에서 발견한 결제의 확인
  'kasl.subscriptionAdmin.review.needed': '결제 확인 필요',
  'kasl.subscriptionAdmin.review.title': '결제대행 업체에서 발견한 결제의 확인',
  'kasl.subscriptionAdmin.review.reason.AMOUNT_MISMATCH':
    '결제대행 업체에서 결제한 금액이 이 사이트의 기록과 다릅니다',
  'kasl.subscriptionAdmin.review.reason.REFUNDED':
    '결제대행 업체에서 이 회차의 결제를 환급한 내역이 있습니다',
  'kasl.subscriptionAdmin.review.reason.MULTIPLE':
    '결제대행 업체에 이 회차의 결제가 두 건 이상 있습니다',
  'kasl.subscriptionAdmin.review.reason.ATTEMPTS_EXHAUSTED':
    '이 회차에는 더 이상 결제를 요청할 수 없습니다',
  'kasl.subscriptionAdmin.review.body':
    '백업에서 복원한 뒤 이 사이트에 기록이 없는 {count}회차의 결제를 결제대행 업체에서 발견했습니다. 구매자에게 두 번 결제하지 않도록, 관리자가 확인할 때까지 이 정기 결제를 결제하지 않습니다.',
  'kasl.subscriptionAdmin.review.bodyExhausted':
    '결제대행 업체에 {count}회차의 결제를 요청할 수 있는 횟수를 모두 사용했습니다. 이 정기 결제는 더 결제하지 않습니다.',
  'kasl.subscriptionAdmin.review.expected': '이 사이트의 기록으로 계산한 금액',
  'kasl.subscriptionAdmin.review.expected.none':
    '계산할 수 없음(금액 변경에 구매자가 동의한 기록이 없음)',
  'kasl.subscriptionAdmin.review.payments': '결제대행 업체에서 발견한 결제',
  'kasl.subscriptionAdmin.review.attemptRef': '업체에 표시되는 주문 번호',
  'kasl.subscriptionAdmin.review.providerPaymentId': '업체의 결제 번호',
  'kasl.subscriptionAdmin.review.paid': '결제한 금액',
  'kasl.subscriptionAdmin.review.refunded': '환급한 금액',
  'kasl.subscriptionAdmin.review.how': '처리하는 방법',
  'kasl.subscriptionAdmin.review.how.charge':
    '계속 이용하게 하려면 결제대행 업체의 관리 화면에서 위의 결제를 모두 환급한 뒤 [새로 결제]를 누릅니다. 결제가 남아 있으면 새로 결제하지 않습니다.',
  'kasl.subscriptionAdmin.review.how.scheduled':
    '구매자가 해지를 예약했습니다. 결제대행 업체의 관리 화면에서 위의 결제를 모두 환급한 뒤 [환급한 것을 확인]을 누릅니다. 새로 결제하지 않습니다.',
  'kasl.subscriptionAdmin.review.how.cancel':
    '더 이용하지 않게 하려면 아래의 [정기 결제 해지]를 누릅니다. 위의 결제는 해지해도 자동으로 환급되지 않으므로 결제대행 업체의 관리 화면에서 환급합니다.',
  'kasl.subscriptionAdmin.review.how.cancelOnly':
    '아래의 [정기 결제 해지]로 해지하고, 구매자에게 다시 신청하도록 안내합니다.',
  'kasl.subscriptionAdmin.review.how.ended':
    '종료된 정기 결제라 더 결제하지 않습니다. 결제대행 업체의 관리 화면에서 위의 결제 가운데 구매자에게 환급할 금액이 있는지 확인하고, 필요한 환급을 마친 뒤 [확인함]을 누릅니다. 업체에 결제가 남아 있으면 이어서 환급 여부를 확인합니다. 이 사이트는 위의 결제를 자동으로 환급하지 않습니다.',
  'kasl.subscriptionAdmin.review.clear.charge': '새로 결제',
  'kasl.subscriptionAdmin.review.clear.charge.body':
    '결제대행 업체에 조회해 발견한 결제를 모두 환급했는지 확인합니다. 모두 환급했으면 구매자가 등록한 결제 수단으로 이 회차를 1시간 안에 새로 결제합니다. 자동 결제를 보류하고 있으면 보류를 해제한 뒤에 결제합니다.',
  'kasl.subscriptionAdmin.review.clear.charge.done':
    '환급한 것을 확인했습니다. 이 회차를 1시간 안에 새로 결제합니다. 자동 결제를 보류하고 있으면 보류를 해제한 뒤에 결제합니다.',
  'kasl.subscriptionAdmin.review.clear.scheduled': '환급한 것을 확인',
  'kasl.subscriptionAdmin.review.clear.scheduled.body':
    '결제대행 업체에 조회해 발견한 결제를 모두 환급했는지 확인합니다. 구매자가 해지를 예약했으므로 새로 결제하지 않습니다.',
  'kasl.subscriptionAdmin.review.clear.scheduled.done':
    '환급한 것을 확인했습니다. 이 정기 결제는 예약한 대로 종료합니다.',
  'kasl.subscriptionAdmin.review.clear.ended': '확인함',
  'kasl.subscriptionAdmin.review.clear.ended.body':
    '결제대행 업체에 조회해 발견한 결제가 남아 있는지 확인합니다. 모두 환급했으면 확인을 마칩니다. 남아 있으면 이 화면에 환급 여부를 확인하는 내용을 표시합니다. 이 사이트는 구매자에게 환급하지 않습니다.',
  'kasl.subscriptionAdmin.review.clear.ended.done':
    '결제대행 업체에서 발견한 결제의 확인을 마쳤습니다.',
  'kasl.subscriptionAdmin.review.clear.ended.refundCheck':
    '결제대행 업체에 결제가 남아 있습니다. 구매자에게 환급했는지 확인해 주세요.',

  // 복원하면서 종료한 정기 결제의 환급 여부 확인
  'kasl.subscriptionAdmin.refundCheck.needed': '환급 여부 확인 필요',
  'kasl.subscriptionAdmin.refundCheck.title': '구매자에게 환급했는지 확인',
  'kasl.subscriptionAdmin.refundCheck.notice.title': '판매자가 구매자에게 환급했는지 확인해 주세요',
  'kasl.subscriptionAdmin.refundCheck.notice.body':
    '백업한 뒤에 종료한 정기 결제라 복원하면서 다시 종료했습니다. 이용하지 않은 기간의 금액을 구매자에게 이미 환급했을 수 있어 환급을 자동으로 요청하지 않았습니다.',
  'kasl.subscriptionAdmin.refundCheck.notice.found':
    '종료한 정기 결제인데 이 사이트에 주문이 없는 결제가 결제대행 업체에 남아 있습니다. 구매자에게 환급해야 하는 금액일 수 있으며, 이 사이트는 환급을 자동으로 요청하지 않았습니다.',
  'kasl.subscriptionAdmin.refundCheck.since': '환급 여부의 확인이 필요해진 시각',
  'kasl.subscriptionAdmin.refundCheck.order': '환급할 회차의 주문',
  'kasl.subscriptionAdmin.refundCheck.amount': '이용하지 않은 기간의 금액',
  'kasl.subscriptionAdmin.refundCheck.how':
    '결제대행 업체의 관리 화면에서 위 주문의 환급 내역을 확인합니다. 환급하지 않았으면 환급을 요청하고, 이미 환급했으면 환급한 것을 확인했다고 기록합니다. 백업한 뒤에 결제한 회차가 있으면 금액이 실제와 다를 수 있습니다.',
  'kasl.subscriptionAdmin.refundCheck.howNothing':
    '이 사이트의 기록으로 계산하면 구매자에게 환급할 금액이 없습니다. 백업한 뒤에 결제한 회차가 있는지 결제대행 업체의 관리 화면에서 확인한 뒤 [확인함]을 누릅니다.',
  'kasl.subscriptionAdmin.refundCheck.howFound':
    '이 사이트에 기록된 주문에는 구매자에게 환급할 금액이 없습니다. 발견한 결제의 확인을 마친 뒤 [확인함]을 누릅니다.',
  'kasl.subscriptionAdmin.refundCheck.found.refund':
    '결제대행 업체에서 발견한 결제 가운데 구매자에게 환급할 금액이 있으면 업체의 관리 화면에서 먼저 환급합니다. 이 사이트에 주문이 없어 이 사이트에서는 환급할 수 없습니다.',
  'kasl.subscriptionAdmin.refundCheck.found.first':
    '결제대행 업체에서 발견한 결제는 포함하지 않습니다. 필요한 환급을 업체의 관리 화면에서 마쳤는지 먼저 확인해 주세요.',
  'kasl.subscriptionAdmin.refundCheck.request': '구매자에게 환급 요청',
  'kasl.subscriptionAdmin.refundCheck.request.body':
    '구매자가 결제한 수단으로 {amount}을 환급하도록 결제대행 업체에 요청합니다. 같은 금액을 이미 환급한 내역이 업체에 있으면 다시 환급하지 않습니다. 요청한 환급은 취소할 수 없습니다.',
  'kasl.subscriptionAdmin.refundCheck.request.done':
    '환급을 요청했습니다. 환급의 결과는 해당 회차의 주문 상세에 표시됩니다.',
  'kasl.subscriptionAdmin.refundCheck.confirm': '이미 환급한 것을 확인함',
  'kasl.subscriptionAdmin.refundCheck.confirm.body':
    '판매자가 구매자에게 이미 환급한 것을 확인했다고 기록합니다. 이 사이트는 {amount}의 환급을 요청하지 않으며, 기록한 뒤에는 이 화면에서 환급을 요청할 수 없습니다.',
  'kasl.subscriptionAdmin.refundCheck.confirmNothing': '확인함',
  'kasl.subscriptionAdmin.refundCheck.confirmNothing.body':
    '구매자에게 환급할 금액이 없는 것을 확인했다고 기록합니다.',
  'kasl.subscriptionAdmin.refundCheck.confirm.done': '환급 여부를 확인한 것으로 기록했습니다.',
  'kasl.subscriptionAdmin.refundCheck.decision': '확인한 결과',
  'kasl.subscriptionAdmin.refundCheck.decision.REQUESTED': '구매자에게 환급을 요청함',
  'kasl.subscriptionAdmin.refundCheck.decision.CONFIRMED': '이미 환급했거나 환급할 금액이 없음',
  'kasl.subscriptionAdmin.refundCheck.checkedAt': '확인한 시각',
} as const;
