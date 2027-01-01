import type { Dictionary } from '../../i18n/dictionary.ts';
import { enCommerceShell } from './en.shell.ts';
import type { koCommerce } from './ko.ts';

export const enCommerce: Dictionary<typeof koCommerce> = {
  ...enCommerceShell,
  'kasl.commerce.won': 'KRW {amount}',
  'kasl.commerce.minusWon': '-KRW {amount}',
  'kasl.commerce.notFound.title': 'Order not found',
  'kasl.commerce.notFound.body':
    'The address is wrong or the order belongs to another member. Check your orders in the order history.',
  'kasl.commerce.toList': 'Go to order history',
  'kasl.commerce.toDetail': 'View order details',

  'kasl.commerce.lines.title': 'Items',
  'kasl.commerce.lines.option': 'Option',
  'kasl.commerce.lines.quantity': 'Quantity',
  'kasl.commerce.lines.unitPrice': 'Price per item',
  'kasl.commerce.lines.amount': 'Item amount',
  'kasl.commerce.lines.supplyTerms': 'How and when it is supplied',
  'kasl.commerce.lines.supply': 'Supply status',
  'kasl.commerce.supply.GOODS.before': 'The seller has not shipped it yet',
  'kasl.commerce.supply.GOODS.started': 'The seller shipped it on {date}',
  'kasl.commerce.supply.GOODS.completed': 'It was delivered to the recipient on {date}',
  'kasl.commerce.supply.SERVICE.before': 'The seller has not started providing it yet',
  'kasl.commerce.supply.SERVICE.started': 'The seller started providing it on {date}',
  'kasl.commerce.supply.SERVICE.completed': 'The seller finished providing it on {date}',
  'kasl.commerce.amounts.title': 'Amounts',
  'kasl.commerce.amounts.lines': 'Items subtotal',
  'kasl.commerce.amounts.discount': '{label} (discount)',
  'kasl.commerce.amounts.total': 'Total',
  'kasl.commerce.amounts.totalFree': 'There is nothing to pay.',
  'kasl.commerce.recurring.title': 'Recurring payment',
  'kasl.commerce.recurring.cycle': 'Payment interval',
  'kasl.commerce.recurring.cycle.MONTH': 'Every {count} month(s)',
  'kasl.commerce.recurring.cycle.YEAR': 'Every {count} year(s)',
  'kasl.commerce.recurring.first': 'Amount paid this time',
  'kasl.commerce.recurring.regular': 'Amount paid from the next cycle',
  'kasl.commerce.recurring.regularAfterIntro': 'Amount paid after the first {count} cycle(s)',

  'kasl.commerce.buyer.title': 'Buyer',
  'kasl.commerce.recipient.title': 'Recipient',
  'kasl.commerce.contact.name': 'Name',
  'kasl.commerce.contact.email': 'Email address',
  'kasl.commerce.contact.phone': 'Phone number',
  'kasl.commerce.contact.address': 'Address',
  'kasl.commerce.contact.erased': 'No information is kept.',
  'kasl.commerce.seller.title': 'Seller',
  'kasl.commerce.help.lead': 'Contact the seller:',
  'kasl.commerce.help.phone': 'Phone {phone}',
  'kasl.commerce.help.email': 'Email {email}',

  'kasl.commerce.confirm.lead':
    'Check that your order is correct. You are not charged before you pay.',
  'kasl.commerce.confirm.leadFree': 'Check that your order is correct. There is nothing to pay.',
  // Shown after the buyer closed the payment window, only once the server confirmed that nothing was paid
  'kasl.commerce.confirm.closed': 'You cancelled the payment. Nothing was charged.',
  'kasl.commerce.confirm.closed.again':
    'To pay again, check the details below and press [{button}].',
  'kasl.commerce.confirm.payableUntil':
    'You can pay until {date}. The order is cancelled if you do not pay by then.',
  'kasl.commerce.confirm.payableUntilFree':
    'You can place the order until {date}. It is cancelled if you do not place it by then.',
  'kasl.commerce.confirm.wrong':
    'If anything is wrong, do not pay. Ask the seller to change the order.',
  'kasl.commerce.confirm.wrongFree':
    'If anything is wrong, do not place the order. Ask the seller to change it.',
  'kasl.commerce.confirm.notices': 'Points for the buyer to confirm',
  'kasl.commerce.confirm.noticesLead':
    'The seller tells the buyer the important terms of the contract and asks the buyer to confirm them. Read each one and select it yourself.',
  'kasl.commerce.confirm.noticeRequired': 'Read this and select it.',
  'kasl.commerce.confirm.termsLink':
    'View the terms of use that apply to this order (version {version})',
  'kasl.commerce.confirm.pay': 'Pay KRW {amount}',
  'kasl.commerce.confirm.payHelp':
    'This takes you to the payment window of the payment service provider. You return to this site after you pay.',
  'kasl.commerce.confirm.free': 'Place order',
  'kasl.commerce.confirm.freeHelp': 'This places the order without any payment.',
  'kasl.commerce.confirm.leaving': 'Going to the payment window.',
  'kasl.commerce.confirm.cancel': 'Go to order history without paying',
  'kasl.commerce.confirm.cancelFree': 'Go to order history without placing the order',
  'kasl.commerce.confirm.unavailable.title': 'You cannot pay on this site',
  'kasl.commerce.confirm.unavailable.body':
    'This site does not take payments on screen. Ask the seller how to pay.',
  'kasl.commerce.confirm.refused': 'The seller checked this order and the payment cannot go ahead',
  'kasl.commerce.confirm.changed.title': 'The order has changed',
  'kasl.commerce.confirm.changed.link': 'Review the new order',
  'kasl.commerce.confirm.noticesChanged':
    'The notices changed after you opened this page. Read the updated notices and select them again. You have not been charged.',
  'kasl.commerce.confirm.inProgress.link': 'Check the payment result',
  'kasl.commerce.confirm.blocked.title': 'You cannot review this order now',

  'kasl.commerce.result.auto':
    'This page checks the result every 5 seconds and shows it when it is ready. You can close the window and check later in the order history.',
  'kasl.commerce.result.autoEnded':
    'Automatic checking has ended. Select [Check again] to check the result. You can close the window and check later in the order history.',
  'kasl.commerce.result.recheck': 'Check again',
  'kasl.commerce.result.rechecked': 'Checked again. {state}',
  'kasl.commerce.result.DONE.title': 'Your order is complete',
  'kasl.commerce.result.DONE.body':
    'The payment is complete and the seller has received the order.',
  'kasl.commerce.result.DONE.free':
    'There was nothing to pay for this order and the seller has received it.',
  'kasl.commerce.result.contractMail':
    'The contract document is sent to the buyer at {email}. You can also open it in the order details.',
  'kasl.commerce.result.CHECKING.title': 'Checking the payment result',
  'kasl.commerce.result.CHECKING.body':
    'You cannot pay again while the result is being checked, so that you are not charged twice.',
  'kasl.commerce.result.PROCESSING.title':
    'The payment is complete and the order is being processed',
  'kasl.commerce.result.PROCESSING.body':
    'Do not pay again. If the seller cannot process the order, the payment is cancelled and the buyer gets a full refund.',
  'kasl.commerce.result.CANCELLING.title': 'The seller is cancelling the payment',
  'kasl.commerce.result.CANCELLING.body': 'The buyer gets a full refund.',
  'kasl.commerce.result.NOT_STARTED.title': 'This order has not been paid yet',
  'kasl.commerce.result.NOT_STARTED.free': 'This order has not been placed yet',
  'kasl.commerce.result.WAITING.title': 'The payment was not finished in the payment window',
  'kasl.commerce.result.WAITING.body':
    'If the payment window is still open, finish the payment there. If you closed it, you can pay again from the order review page.',
  'kasl.commerce.result.FAILED.title': 'The payment failed',
  'kasl.commerce.result.FAILED.REJECTED': 'The card company did not approve the payment.',
  'kasl.commerce.result.FAILED.BUYER_CANCELLED':
    'The buyer cancelled the payment in the payment window.',
  'kasl.commerce.result.FAILED.WINDOW_EXPIRED': 'The time to pay in the payment window ran out.',
  'kasl.commerce.result.FAILED.PROVIDER_ERROR':
    'The payment was not completed because of an error at the payment service provider.',
  'kasl.commerce.result.FAILED.OTHER': 'The payment was not completed.',
  'kasl.commerce.result.notPaid': 'You have not been charged.',
  'kasl.commerce.result.REFUSED_BY_SITE.title': 'The payment did not go ahead',
  'kasl.commerce.result.REFUSED_BY_SITE.body':
    'No approval was requested from the card company, so you have not been charged.',
  'kasl.commerce.result.REFUSED_BY_SITE.reason': 'Reason given by the seller: {reason}',
  'kasl.commerce.result.ORDER_CHANGED.title': 'The order changed, so the payment did not go ahead',
  'kasl.commerce.result.ORDER_CHANGED.body':
    'You have not been charged. Review the new order the seller created.',
  'kasl.commerce.result.ORDER_ENDED.title': 'The order was cancelled',
  'kasl.commerce.result.toConfirm': 'Go to the order review page',

  'kasl.commerce.list.empty': 'You have no orders.',
  'kasl.commerce.list.count': '{total} in total, most recent first.',
  'kasl.commerce.list.more': '{name} and {count} more',
  'kasl.commerce.list.order': 'View details of order {number}',
  'kasl.commerce.field.number': 'Order number',
  'kasl.commerce.field.placedAt': 'Ordered at',
  'kasl.commerce.field.status': 'Status',
  'kasl.commerce.field.refunded': 'Refunded amount',
  'kasl.commerce.field.cycle': 'Recurring payment cycle',
  'kasl.commerce.field.cycleValue': 'Cycle {count}',
  'kasl.commerce.state.pending': 'Not paid',
  'kasl.commerce.state.pendingFree': 'Not placed',
  'kasl.commerce.state.checking': 'Checking the payment result',
  'kasl.commerce.state.processing': 'Paid, order being processed',
  'kasl.commerce.state.cancelling': 'Payment being cancelled',
  'kasl.commerce.state.confirmed': 'Order complete',
  'kasl.commerce.state.completed': 'Supplied',
  'kasl.commerce.state.void': 'Order cancelled',
  'kasl.commerce.state.cancelled': 'Contract cancelled',
  'kasl.commerce.void.BY_SITE': 'The seller cancelled the order. You have not been charged.',
  'kasl.commerce.void.REPLACED': 'The order was cancelled. You have not been charged.',
  'kasl.commerce.void.replacedBy': 'The seller changed the order and created a new one.',
  'kasl.commerce.void.EXPIRED':
    'The order was cancelled because the time to pay ran out. You have not been charged.',
  'kasl.commerce.void.PAYMENT_CANCELLED':
    'The seller cancelled the payment. The buyer gets a full refund.',
  'kasl.commerce.void.PAYMENT_FAILED': 'The order was cancelled because the payment failed.',
  'kasl.commerce.void.BUYER_LEFT':
    'The order was cancelled because the buyer closed the member account.',
  'kasl.commerce.detail.toConfirm': 'Review the order and pay',
  'kasl.commerce.detail.toConfirmFree': 'Review and place the order',
  'kasl.commerce.detail.payment': 'Payment',
  'kasl.commerce.paid.amount': 'Amount paid',
  'kasl.commerce.paid.method': 'Payment method',
  'kasl.commerce.paid.method.CARD': 'Card',
  'kasl.commerce.paid.installment': 'Instalments',
  'kasl.commerce.paid.installment.once': 'Paid in full',
  'kasl.commerce.paid.installment.months': '{count} months',
  'kasl.commerce.paid.approvedAt': 'Paid at',
  'kasl.commerce.paid.approvalNumber': 'Approval number',
  'kasl.commerce.refunds.title': 'Refunds',
  'kasl.commerce.refunds.completed': 'The seller refunded KRW {amount} on {date}.',
  'kasl.commerce.refunds.requested':
    'The seller requested a refund of KRW {amount} on {date} and it is being processed.',
  'kasl.commerce.refunds.correction':
    'On {date}, the seller corrected the amount to be refunded to the buyer.',
  'kasl.commerce.refunds.correction.amounts':
    'Refund amount before the correction: KRW {before}. Corrected refund amount: KRW {after}, of which KRW {refunded} had already been refunded.',
  'kasl.commerce.refunds.correction.basis':
    'Basis on which the seller corrected the amount: {basis}',
  'kasl.commerce.refunds.correction.reason':
    'Reason given by the seller for the correction: {reason}',
  'kasl.commerce.refunds.correction.ended':
    'The seller will not refund any further amount for this refund.',
  'kasl.commerce.refunds.correction.basis.ENTRY_MISTAKE':
    'The seller entered the wrong refund amount or registered the refund by mistake',
  'kasl.commerce.refunds.correction.basis.PARTIAL_USE':
    'The buyer used or consumed part of the item (E-Commerce Act, Article 18(8))',
  'kasl.commerce.refunds.correction.basis.RETURN_COST_AGREED':
    'The seller and the buyer agreed to deduct the return cost borne by the buyer (E-Commerce Act, Article 18(9))',
  'kasl.commerce.refunds.correction.basis.INITIAL_SHIPPING':
    'The initial shipping cost under the terms',
  'kasl.commerce.refunds.correction.basis.OTHER': 'Another reason',
  'kasl.commerce.refunds.correction.basis.SUPPLIED':
    'The seller registered the item as unavailable but supplied it to the buyer',
  'kasl.commerce.refunds.correction.basis.REFUNDED_BEFORE_RESTORE':
    'The amount was found to have been refunded already',
  'kasl.commerce.refunds.correction.basis.AGREED_WITH_BUYER':
    'The seller and the buyer agreed on a new refund amount',
  'kasl.commerce.refunds.amountHelp':
    'If you do not agree with the refund amount or its basis, tell the seller through the contact on this site. If you cannot resolve it with the seller, you can consult the Consumer Counseling Center (1372 in Korea).',
  'kasl.commerce.refunds.card':
    'When a card refund appears on your statement depends on the card company.',

  'kasl.commerce.contract.link': 'View the contract document',
  'kasl.commerce.contract.lead':
    'This is the contract the seller gave the buyer. You can print it or save it as a file.',
  'kasl.commerce.contract.sentAt': 'It was sent to the email address of the buyer on {date}.',
  'kasl.commerce.contract.rewritten':
    'The seller rewrote this document on {date} to add the information about the seller. The other contract terms are the same as in the document made when the order was confirmed.',
  'kasl.commerce.contract.failed':
    'It could not be sent to the email address of the buyer. Print it or save it as a file here.',
  'kasl.commerce.contract.print': 'Print',
  'kasl.commerce.contract.save': 'Save as a file',
  'kasl.commerce.contract.saved': 'Saved the contract document as a file.',
  'kasl.commerce.contract.fileName': 'Contract {number}.txt',

  'kasl.commerce.withdrawal.section': 'Withdrawal from the contract',
  'kasl.commerce.withdrawal.until': 'If you change your mind, you can withdraw until {date}.',
  'kasl.commerce.withdrawal.untilNotStarted':
    'If you change your mind, the withdrawal period starts when the buyer has received both the contract document and the goods (for a service or digital content, when it starts to be provided). You can also withdraw before then.',
  'kasl.commerce.withdrawal.untilNotAsAgreed':
    'If the item differs from the advertisement or the contract, you can withdraw until {date} and within 30 days of the day you knew or could have known about it.',
  'kasl.commerce.withdrawal.restricted':
    'Withdrawal because you change your mind may be limited for these items: {names}. It is not limited if they differ from the advertisement or the contract.',
  'kasl.commerce.withdrawal.link': 'Withdraw from the contract',
  'kasl.commerce.returnCost.BUYER_AMOUNT':
    'If you withdraw because you changed your mind, the buyer pays KRW {amount} to send the items back. This is the amount for sending back all items in the order. The seller pays if an item differs from the advertisement or the contract.',
  'kasl.commerce.returnCost.BUYER_METHOD':
    'If you withdraw because you changed your mind, the buyer pays to send the items back. How the amount is calculated: {method} The seller pays if an item differs from the advertisement or the contract.',
  'kasl.commerce.returnCost.SELLER':
    'The seller pays for sending the items back even if you withdraw because you changed your mind.',
  'kasl.commerce.withdrawal.closed.title': 'You cannot withdraw on this page',
  'kasl.commerce.withdrawal.closed.body':
    'According to the records of this site, the withdrawal period has passed or the order has already been handled. If you think this is wrong or there is a problem with the item, contact the seller.',
  'kasl.commerce.withdrawal.pending.title': 'You have already sent a withdrawal request',
  'kasl.commerce.withdrawal.pending.body':
    'The result from the seller appears in the order details.',
  'kasl.commerce.withdrawal.pending.requests': 'Requests the seller is checking',
  'kasl.commerce.withdrawal.pending.more':
    'The seller is checking a request you already sent. On this page you add a request only for the items you have not requested yet.',
  'kasl.commerce.withdrawal.items.legend': 'Items to withdraw from',
  'kasl.commerce.withdrawal.items.why':
    'We ask so that the seller knows which items to refund and take back. All items are selected at first. Clear the items you want to keep.',
  'kasl.commerce.withdrawal.items.available': 'Quantity you can withdraw from: {count}',
  'kasl.commerce.withdrawal.items.quantity': '{name}: quantity to withdraw from',
  'kasl.commerce.withdrawal.items.unit': 'items',
  'kasl.commerce.withdrawal.items.required': 'Select at least one item to withdraw from.',
  'kasl.commerce.withdrawal.items.quantityRequired': 'Enter the quantity to withdraw from.',
  'kasl.commerce.withdrawal.items.one': '{name} × {count}',
  'kasl.commerce.withdrawal.items.result':
    'Quantity requested by the buyer: {requested}, accepted by the seller: {accepted}, rejected: {rejected}',
  'kasl.commerce.withdrawal.lead':
    'When you send this form, the buyer is recorded as having told the seller today that they withdraw from the contract.',
  'kasl.commerce.withdrawal.ground': 'Reason for the withdrawal',
  'kasl.commerce.withdrawal.groundWhy':
    'We ask because the reason decides whether the buyer or the seller pays to send the item back and how long the buyer can withdraw.',
  'kasl.commerce.withdrawal.groundRequired': 'Select the reason for the withdrawal.',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND': 'I changed my mind',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND.goodsHelp':
    'The buyer pays to send the item back to the seller.',
  'kasl.commerce.withdrawal.ground.CHANGE_OF_MIND.sellerBears':
    'The seller pays for sending the item back to the seller.',
  'kasl.commerce.withdrawal.ground.NOT_AS_AGREED':
    'The item differs from the advertisement or the contract',
  'kasl.commerce.withdrawal.ground.NOT_AS_AGREED.goodsHelp':
    'The seller pays for sending the item back to the seller.',
  'kasl.commerce.withdrawal.knownOn': 'Day you found out about the difference',
  'kasl.commerce.withdrawal.knownOnHelp':
    'We ask because you can withdraw within 30 days of that day. Leave it empty if you do not remember.',
  'kasl.commerce.withdrawal.detail': 'Details',
  'kasl.commerce.withdrawal.detailHelp': 'Enter anything that helps the seller check your request.',
  'kasl.commerce.withdrawal.refund.title': 'Refund and return of the item',
  'kasl.commerce.withdrawal.refund.goods':
    'Items delivered to you: the seller refunds the price within 3 business days of receiving the item the buyer sent back. Ask the seller how to send it back.',
  'kasl.commerce.withdrawal.refund.others':
    'Items not supplied yet, services and digital content: the seller refunds the price within 3 business days of the day the buyer withdraws.',
  'kasl.commerce.withdrawal.refund.amount':
    'The seller checks the refund amount and tells the buyer. It can be lower if part of the item was already used.',
  'kasl.commerce.withdrawal.submit': 'Send withdrawal',
  'kasl.commerce.withdrawal.back': 'Go to order details without withdrawing',
  'kasl.commerce.withdrawal.leave':
    'Your withdrawal has not been sent. If you leave, what you entered is deleted.',
  'kasl.commerce.withdrawal.done.title': 'We received your withdrawal',
  'kasl.commerce.withdrawal.done.body':
    'The buyer is recorded as having told the seller on {date} that they withdraw from the contract. The result is shown in the order details after the seller checks it.',
  'kasl.commerce.withdrawal.requests': 'Your requests',
  'kasl.commerce.withdrawal.request': 'Withdrawal sent on {date}: {items}',
  'kasl.commerce.withdrawal.requestedGround': 'Reason selected by the buyer: {ground}',
  'kasl.commerce.withdrawal.acceptedGround': 'Ground accepted by the seller: {ground}',
  'kasl.commerce.withdrawal.acceptedGround.CHANGE_OF_MIND':
    'General withdrawal (the buyer pays to send the item back)',
  'kasl.commerce.withdrawal.acceptedGround.CHANGE_OF_MIND.sellerBears':
    'General withdrawal (the seller pays for sending the item back)',
  'kasl.commerce.withdrawal.acceptedGround.NOT_AS_AGREED':
    'The item differs from the advertisement or the contract (the seller pays for sending it back)',
  'kasl.commerce.withdrawal.acceptedGroundReason':
    'Why the seller accepted it on a different ground: {reason}',
  'kasl.commerce.withdrawal.status.REQUESTED': 'The seller is checking it',
  'kasl.commerce.withdrawal.status.ACCEPTED': 'The seller accepted the withdrawal',
  'kasl.commerce.withdrawal.status.PARTLY_ACCEPTED':
    'The seller accepted part of the withdrawal and rejected the rest',
  'kasl.commerce.withdrawal.status.REJECTED': 'The seller rejected the withdrawal',
  'kasl.commerce.withdrawal.status.CANCELLED_BY_BUYER': 'The buyer cancelled the request',
  'kasl.commerce.withdrawal.refundDueOn': 'The seller must refund the buyer by {date}.',
  'kasl.commerce.withdrawal.due.from':
    'The seller must refund the buyer within 3 business days from the day the buyer withdrew ({date}).',
  'kasl.commerce.withdrawal.due.goods':
    'For delivered items, the seller must refund the buyer within 3 business days from the day the seller receives them back.',
  'kasl.commerce.withdrawal.due.goodsFrom':
    'For delivered items, the seller must refund the buyer within 3 business days from the day the seller received them back ({date}).',
  'kasl.commerce.withdrawal.due.others':
    'For the other items, the seller must refund the buyer by {date}.',
  'kasl.commerce.withdrawal.due.othersFrom':
    'For the other items, the seller must refund the buyer within 3 business days from the day the buyer withdrew ({date}).',
  'kasl.commerce.withdrawal.acceptedRefund': 'Amount the seller refunds to the buyer: KRW {amount}',
  'kasl.commerce.withdrawal.shortfallBasis':
    'Why the seller refunds less than the price of the accepted items: {basis}',
  'kasl.commerce.withdrawal.shortfallReason': 'Reason given by the seller: {reason}',
  'kasl.commerce.withdrawal.shortfallBasis.PARTIAL_USE':
    'The buyer used or consumed part of the item (E-Commerce Act, Article 18(8))',
  'kasl.commerce.withdrawal.shortfallBasis.RETURN_COST_AGREED':
    'The buyer agreed to deduct the return cost borne by the buyer from the refund (E-Commerce Act, Article 18(9))',
  'kasl.commerce.withdrawal.shortfallBasis.INITIAL_SHIPPING':
    'The initial shipping cost under the terms',
  'kasl.commerce.withdrawal.shortfallBasis.OTHER': 'Another reason',
  'kasl.commerce.withdrawal.rejection': 'Reason given by the seller: {reason}',
  'kasl.commerce.withdrawal.rejectionBasis': 'Grounds on which the seller rejected it: {basis}',
  'kasl.commerce.withdrawal.ordinaryRejectionBasis':
    'Grounds on which the seller also did not accept it as a general withdrawal: {basis}',
  'kasl.commerce.withdrawal.ordinaryRejection':
    'Reason given by the seller for not accepting a general withdrawal: {reason}',
  'kasl.commerce.withdrawal.rejectionBasis.PERIOD_PASSED':
    'The withdrawal period has passed (E-Commerce Act, Article 17(1) and (3))',
  'kasl.commerce.withdrawal.rejectionBasis.DAMAGED_BY_BUYER':
    'The item was lost or damaged and the buyer is responsible (E-Commerce Act, Article 17(2)1)',
  'kasl.commerce.withdrawal.rejectionBasis.USED':
    'The value of the item fell considerably because the buyer used or partly consumed it (E-Commerce Act, Article 17(2)2)',
  'kasl.commerce.withdrawal.rejectionBasis.TIME_PASSED':
    'The value of the item fell so much over time that it is difficult to resell (E-Commerce Act, Article 17(2)3)',
  'kasl.commerce.withdrawal.rejectionBasis.PACKAGE_OPENED':
    'The packaging of a copyable item was damaged (E-Commerce Act, Article 17(2)4)',
  'kasl.commerce.withdrawal.rejectionBasis.SUPPLY_STARTED':
    'The provision of the service or digital content has started (E-Commerce Act, Article 17(2)5)',
  'kasl.commerce.withdrawal.rejectionBasis.MADE_TO_ORDER':
    'The item was made individually to order, and the buyer agreed when ordering that it cannot be withdrawn (E-Commerce Act, Article 17(2)6; Enforcement Decree, Article 21)',
  'kasl.commerce.withdrawal.rejectionBasis.AS_AGREED':
    'The seller found that the item does not differ from the description, the advertisement or the contract (E-Commerce Act, Article 17(3))',
  'kasl.commerce.withdrawal.rejectionHelp':
    'If you think the reason is not true, contact the seller. If you cannot settle it with the seller, you can ask the consumer counselling center for help (call 1372 in Korea).',
  'kasl.commerce.withdrawal.cancel': 'Cancel the withdrawal sent on {date}: {items}',
  'kasl.commerce.withdrawal.cancelTitle': 'Cancel the withdrawal request?',
  'kasl.commerce.withdrawal.cancelBody':
    'If you cancel it, the contract stays in effect. You cannot withdraw again after the withdrawal period has passed.',
  'kasl.commerce.withdrawal.cancelConfirm': 'Cancel request',
  'kasl.commerce.withdrawal.cancelStay': 'Keep request',
  'kasl.commerce.withdrawal.cancelled': 'Cancelled the withdrawal request.',

  'kasl.commerce.error.rateLimited': 'There are too many requests. Try again later.',
  'kasl.commerce.error.rateLimitedFor':
    'There are too many requests. Try again in {minutes} minute(s).',
  'kasl.commerce.error.network':
    'Could not connect to the server. Check your internet connection and try again.',
  'kasl.commerce.error.unknown': 'Something went wrong. Try again later.',
  'kasl.commerce.error.unknownTrace':
    'Something went wrong. Try again later. If it keeps happening, give the seller the trace number {traceId}.',
};
