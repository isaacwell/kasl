import type { Dictionary } from '../../../i18n/dictionary.ts';
import type { koCommerceAdmin } from './ko.ts';

export const enCommerceAdmin: Dictionary<typeof koCommerceAdmin> = {
  'kasl.commerceAdmin.none': 'None',
  'kasl.commerceAdmin.unnamed': 'An item without a name on this screen',
  'kasl.commerceAdmin.choose': 'Select',
  'kasl.commerceAdmin.unit.won': 'KRW',
  'kasl.commerceAdmin.field.status': 'Status',
  'kasl.commerceAdmin.filter': 'Condition',
  'kasl.commerceAdmin.search': 'Search text',
  'kasl.commerceAdmin.emptyFiltered':
    'Nothing matches the conditions. Change the condition or the search text.',
  'kasl.commerceAdmin.date.required': 'Enter the date.',
  'kasl.commerceAdmin.date.future': 'Enter a date up to today.',
  'kasl.commerceAdmin.actor.admin': 'Administrator {id}',
  'kasl.commerceAdmin.actor.member': 'Member {id}',
  'kasl.commerceAdmin.actor.system': 'Automatic',
  'kasl.commerceAdmin.due.notStarted': 'Not started yet',
  'kasl.commerceAdmin.due.left': '{count} business days left',
  'kasl.commerceAdmin.due.passed': '{count} business days overdue',
  'kasl.commerceAdmin.due.notApplicable': 'Not applicable',
  'kasl.commerceAdmin.due.unknown':
    'The date could not be calculated because the public holidays of that year are not known. Refund within 3 business days.',
  'kasl.commerceAdmin.due.others': 'Other items:',
  'kasl.commerceAdmin.due.goods': 'Delivered items:',
  'kasl.commerceAdmin.due.fromReturn': '3 business days from the day the seller receives them back',
  'kasl.commerceAdmin.due.fromReturnedOn':
    '3 business days from the day the seller received them back ({date})',

  'kasl.commerceAdmin.orders.title': 'Orders',
  'kasl.commerceAdmin.orders.description':
    'Check the orders and payments of buyers and record the supply of items. Email addresses of buyers are partly masked.',
  'kasl.commerceAdmin.orders.menuHint': 'Check orders and payments, record the supply of items',
  'kasl.commerceAdmin.orders.form': 'Order search conditions',
  'kasl.commerceAdmin.orders.search.help':
    'Enter part of the order number, or of the name or email address of the buyer.',
  'kasl.commerceAdmin.orders.caption': 'Orders',
  'kasl.commerceAdmin.orders.summary': '{total} in total, latest orders first.',
  'kasl.commerceAdmin.orders.summaryOldest': '{total} in total, oldest orders first.',
  'kasl.commerceAdmin.orders.empty': 'There are no orders.',
  'kasl.commerceAdmin.orders.buyer': 'Buyer',
  'kasl.commerceAdmin.orders.filter.ALL': 'All orders',
  'kasl.commerceAdmin.orders.filter.PENDING': 'Orders not paid yet',
  'kasl.commerceAdmin.orders.filter.TO_SUPPLY': 'Orders not fully supplied',
  'kasl.commerceAdmin.orders.filter.FOLLOWUP': 'Orders paid but not processed',
  'kasl.commerceAdmin.orders.filter.CANCEL_FAILED':
    'Orders with a payment that could not be cancelled automatically',
  'kasl.commerceAdmin.orders.filter.NO_DEADLINE': 'Unpaid orders without a payment deadline',

  'kasl.commerceAdmin.order.title': 'Order details',
  'kasl.commerceAdmin.order.heading': 'Order {number}',
  'kasl.commerceAdmin.order.notFound': 'Order not found',
  'kasl.commerceAdmin.order.notFound.body':
    'The address is wrong, or the order was deleted after its retention period.',
  'kasl.commerceAdmin.order.section': 'Order information',
  'kasl.commerceAdmin.order.status.PENDING': 'Not paid',
  'kasl.commerceAdmin.order.status.PAID_PENDING': 'Paid, not processed',
  'kasl.commerceAdmin.order.status.CONFIRMED': 'Order complete',
  'kasl.commerceAdmin.order.status.COMPLETED': 'Supply complete',
  'kasl.commerceAdmin.order.status.VOID': 'Order cancelled',
  'kasl.commerceAdmin.order.status.CANCELLED': 'Contract cancelled',
  'kasl.commerceAdmin.order.flag.checking': 'Checking the payment result',
  'kasl.commerceAdmin.order.flag.followup': 'Order processing failed',
  'kasl.commerceAdmin.order.flag.cancelFailed': 'Payment cancellation failed',
  'kasl.commerceAdmin.order.flag.withdrawal': 'Withdrawal to handle',
  'kasl.commerceAdmin.order.flag.noDeadline': 'No payment deadline',
  'kasl.commerceAdmin.order.void.BY_SITE': 'The seller cancelled the order',
  'kasl.commerceAdmin.order.void.REPLACED': 'Replaced with a new order',
  'kasl.commerceAdmin.order.void.EXPIRED': 'The payment deadline passed',
  'kasl.commerceAdmin.order.void.PAYMENT_CANCELLED':
    'Paid but not processed, so an administrator cancelled the payment',
  'kasl.commerceAdmin.order.void.PAYMENT_FAILED': 'The recurring payment failed',
  'kasl.commerceAdmin.order.void.BUYER_LEFT': 'The buyer left before paying',
  'kasl.commerceAdmin.order.voidCause': 'Cause of the cancellation',
  'kasl.commerceAdmin.order.voidReason': 'Reason for the cancellation',
  'kasl.commerceAdmin.order.voidedAt': 'Cancelled at',
  'kasl.commerceAdmin.order.by': '{time}, {actor}',
  'kasl.commerceAdmin.order.placedAt': 'Ordered at',
  'kasl.commerceAdmin.order.payableUntil': 'Payment deadline',
  'kasl.commerceAdmin.order.confirmedAt': 'Order completed at',
  'kasl.commerceAdmin.order.notConfirmed': 'Not completed yet',
  'kasl.commerceAdmin.order.completedAt': 'Supply completed at',
  'kasl.commerceAdmin.order.cancelledAt': 'Contract cancelled at',
  'kasl.commerceAdmin.order.siteReference': 'Reference number of the site',
  'kasl.commerceAdmin.order.locale': 'Language used by the buyer',
  'kasl.commerceAdmin.order.replaces': 'Order replaced by this order:',
  'kasl.commerceAdmin.order.replacedBy': 'New order that replaced this order:',
  'kasl.commerceAdmin.order.related': '{number} ({amount}, ordered at {time})',
  'kasl.commerceAdmin.order.member': 'Member',
  'kasl.commerceAdmin.order.memberLeft': 'Member who left',
  'kasl.commerceAdmin.contact.erased': 'No information is kept',
  'kasl.commerceAdmin.contact.noName': 'Not entered by the buyer',
  'kasl.commerceAdmin.order.actions': 'Order processing',
  'kasl.commerceAdmin.order.noActions': 'There is nothing to process now.',
  'kasl.commerceAdmin.order.noPermission':
    'You do not have permission to process this, so you can only view it.',
  'kasl.commerceAdmin.order.checkPayment': 'Check the payment status',
  'kasl.commerceAdmin.order.checkPayment.done':
    'The payment status was checked with the payment provider. The result is shown in the payments below.',
  'kasl.commerceAdmin.order.retry': 'Process the order again',
  'kasl.commerceAdmin.order.retry.body':
    'Tries again to process an order that the buyer paid. The buyer is not charged again.',
  'kasl.commerceAdmin.order.retry.done': 'The order was processed.',
  'kasl.commerceAdmin.order.cancelPayment': 'Cancel the payment',
  'kasl.commerceAdmin.order.cancelPayment.body':
    'The seller refunds the full amount paid ({amount}) to the buyer and the order is cancelled. This cannot be undone.',
  'kasl.commerceAdmin.order.cancelPayment.reasonHelp':
    'The reason is recorded to answer questions of the buyer and to check the grounds later. It is not shown to the buyer.',
  'kasl.commerceAdmin.order.cancelPayment.done':
    'The payment of the buyer was cancelled. The result of the refund is shown in the refunds below.',
  'kasl.commerceAdmin.order.followup.body':
    'The buyer paid, but the order could not be processed. Process the order again, or cancel the payment to refund the buyer.',
  'kasl.commerceAdmin.order.followup.failed':
    'Processing failed {count} times. Last failure: {time}. Error: {error}',
  'kasl.commerceAdmin.order.guard.title': 'Error in the order check of the site',
  'kasl.commerceAdmin.order.guard.body':
    'The buyer could not pay because the order check of the site failed. Tell the developer of the site. Last error: {time}. Error: {error}',
  'kasl.commerceAdmin.order.withdrawals': 'Withdrawals',
  'kasl.commerceAdmin.order.withdrawals.empty': 'The buyer has not requested a withdrawal.',

  'kasl.commerceAdmin.line.name': 'Item',
  'kasl.commerceAdmin.line.kind': 'Type',
  'kasl.commerceAdmin.line.kind.NONE': 'Nothing to supply',
  'kasl.commerceAdmin.line.kind.GOODS': 'Goods to deliver',
  'kasl.commerceAdmin.line.kind.DIGITAL': 'Digital content',
  'kasl.commerceAdmin.line.kind.SERVICE': 'Service',
  'kasl.commerceAdmin.line.noSupply': 'Supply not started',
  'kasl.commerceAdmin.line.startedAt': 'Supply started: {time}',
  'kasl.commerceAdmin.line.rule': 'Limit on withdrawal',
  'kasl.commerceAdmin.line.withdrawn': 'Withdrawn quantity: {count}',
  'kasl.commerceAdmin.line.rule.UNRESTRICTED': 'No limit',
  'kasl.commerceAdmin.line.rule.MADE_TO_ORDER': 'Made individually to order',
  'kasl.commerceAdmin.line.rule.SERVICE_ONCE_STARTED': 'Limited once the service has started',
  'kasl.commerceAdmin.line.rule.DIGITAL_ONCE_STARTED':
    'Limited once the digital content has been provided',
  'kasl.commerceAdmin.line.rule.CONDITIONAL': 'Limited under the stated condition',
  'kasl.commerceAdmin.line.limit.USED': 'Limited if use greatly reduces the value',
  'kasl.commerceAdmin.line.limit.TIME_PASSED': 'Limited if time greatly reduces the value',
  'kasl.commerceAdmin.line.limit.PACKAGE_OPENED':
    'Limited if the packaging of a copyable item is damaged',

  'kasl.commerceAdmin.payment.title': 'Payments',
  'kasl.commerceAdmin.payment.empty': 'The buyer has not tried to pay.',
  'kasl.commerceAdmin.payment.createdAt': 'Payment started at',
  'kasl.commerceAdmin.payment.amount': 'Payment amount',
  'kasl.commerceAdmin.payment.status.READY': 'Payment window opened',
  'kasl.commerceAdmin.payment.status.CONFIRMING': 'Requesting approval',
  'kasl.commerceAdmin.payment.status.PAID': 'Paid',
  'kasl.commerceAdmin.payment.status.FAILED': 'Payment failed',
  'kasl.commerceAdmin.payment.status.UNKNOWN': 'Checking the result',
  'kasl.commerceAdmin.payment.status.EXPIRED': 'The buyer did not finish paying',
  'kasl.commerceAdmin.payment.failureCode': 'Error code of the provider: {code}',
  'kasl.commerceAdmin.payment.checkedAt': 'Last checked at: {time}',
  'kasl.commerceAdmin.payment.installment': '{count}-month installments',
  'kasl.commerceAdmin.payment.recurring': 'Recurring payment',
  'kasl.commerceAdmin.payment.reference': 'Payment numbers',
  'kasl.commerceAdmin.payment.approvalNumber': 'Approval number: {number}',
  'kasl.commerceAdmin.payment.providerId': 'Payment number of the provider: {id}',
  'kasl.commerceAdmin.payment.attemptRef': 'Payment number of the site: {ref}',

  'kasl.commerceAdmin.supply.title': 'Record the supply',
  'kasl.commerceAdmin.supply.body':
    'Record when the supply of an item started or finished. The withdrawal period of the buyer and the refund deadline of the seller are calculated from this time, and it is shown in the order details of the buyer.',
  'kasl.commerceAdmin.supply.line': 'Item to record',
  'kasl.commerceAdmin.supply.line.all': 'All items not fully supplied',
  'kasl.commerceAdmin.supply.line.required': 'Select the item to record.',
  'kasl.commerceAdmin.supply.stage': 'Step to record',
  'kasl.commerceAdmin.supply.stage.required': 'Select the step to record.',
  'kasl.commerceAdmin.supply.stage.started.GOODS': 'The seller sent the item',
  'kasl.commerceAdmin.supply.stage.completed.GOODS': 'The buyer received the item',
  'kasl.commerceAdmin.supply.stage.started.SERVICE': 'The seller started providing it to the buyer',
  'kasl.commerceAdmin.supply.stage.completed.SERVICE':
    'The seller finished providing it to the buyer',
  'kasl.commerceAdmin.supply.stage.started.MIXED':
    'The seller sent the item or started providing it',
  'kasl.commerceAdmin.supply.stage.completed.MIXED':
    'The buyer received the item or the seller finished providing it',
  'kasl.commerceAdmin.supply.at': 'Time',
  'kasl.commerceAdmin.supply.at.help': 'Enter the actual time of the supply, not the current time.',
  'kasl.commerceAdmin.supply.at.required': 'Enter both the date and the time.',
  'kasl.commerceAdmin.supply.at.future': 'Enter a time up to now.',
  'kasl.commerceAdmin.supply.submit': 'Save the record',
  'kasl.commerceAdmin.supply.done': 'The supply of the item was recorded.',

  'kasl.commerceAdmin.contract.title': 'Contract document',
  'kasl.commerceAdmin.contract.none':
    'The document has not been created. It is created and sent to the buyer when the order is completed.',
  'kasl.commerceAdmin.contract.createdAt': 'Created at',
  'kasl.commerceAdmin.contract.sentAt': 'Sent to the buyer at',
  'kasl.commerceAdmin.contract.notSent': 'Not sent yet',
  'kasl.commerceAdmin.contract.failedAt': 'Delivery result',
  'kasl.commerceAdmin.contract.failed':
    'The document could not be delivered to the email address of the buyer at {time}. Check the address and deliver it in another way.',
  'kasl.commerceAdmin.contract.noAddress':
    'The document does not include the address of the seller. The withdrawal period of the buyer does not start with this document (E-Commerce Act, Article 17(1)2). Enter the address in "Business information" and send the document again. A new document with the information about the seller is then written and sent to the buyer. The other contract terms are not changed, and this document is kept in the history.',
  'kasl.commerceAdmin.contract.rewritten':
    'This document was rewritten to add the information about the seller, because the first document did not include the address of the seller. The withdrawal period is counted from the later of the day the buyer receives this document and the day the buyer receives the item.',
  'kasl.commerceAdmin.contract.earlier':
    'Document before it was rewritten (without the address of the seller)',
  'kasl.commerceAdmin.contract.resend': 'Send the contract document again',
  'kasl.commerceAdmin.contract.resend.body':
    'Sends the contract document again to the email address of the buyer ({email}).',
  'kasl.commerceAdmin.contract.resend.rewrite':
    'The document does not include the address of the seller. A new document with the current "Business information" is written and sent to the email address of the buyer ({email}). The other contract terms are not changed.',
  'kasl.commerceAdmin.contract.resend.done':
    'The contract document was queued to be sent to the buyer again.',
  'kasl.commerceAdmin.confirmations.title': 'Confirmed by the buyer when ordering',
  'kasl.commerceAdmin.confirmations.empty': 'There is no record of confirmation by the buyer.',
  'kasl.commerceAdmin.confirmations.item': 'What was confirmed',
  'kasl.commerceAdmin.confirmations.item.contents': 'Contents and amount of the order',
  'kasl.commerceAdmin.confirmations.item.minor':
    'Notice about cancellation of contracts made by minors',
  'kasl.commerceAdmin.confirmations.item.period': 'Period and method of withdrawal',
  'kasl.commerceAdmin.confirmations.item.returnCost': 'Cost of returning withdrawn items',
  'kasl.commerceAdmin.confirmations.item.limit': 'Limit on withdrawal',
  'kasl.commerceAdmin.confirmations.item.madeToOrder':
    'Consent to the limit on withdrawal for made-to-order items',
  'kasl.commerceAdmin.confirmations.item.recurring':
    'Amount and cycle of the recurring payment, and how to end it',
  'kasl.commerceAdmin.confirmations.item.termsOfUse': 'Terms of use that apply to this order',
  'kasl.commerceAdmin.confirmations.confirmedAt': 'Confirmed at',

  'kasl.commerceAdmin.refunds.title': 'Refunds',
  'kasl.commerceAdmin.refunds.description':
    'Check the refunds from the seller to buyers and their status. Request a failed refund again in the order details.',
  'kasl.commerceAdmin.refunds.form': 'Refund search conditions',
  'kasl.commerceAdmin.refunds.search.help':
    'Enter part of the order number, or of the name or email address of the buyer.',
  'kasl.commerceAdmin.refunds.caption': 'Refunds',
  'kasl.commerceAdmin.refunds.summary': '{total} in total, latest requests first.',
  'kasl.commerceAdmin.refunds.empty': 'There are no refunds.',
  'kasl.commerceAdmin.refunds.emptyOrder': 'There are no refunds for this order.',
  'kasl.commerceAdmin.refunds.filter.ALL': 'All refunds',
  'kasl.commerceAdmin.refunds.filter.IN_PROGRESS': 'Refunds in progress',
  'kasl.commerceAdmin.refunds.filter.FAILED': 'Failed refunds',
  'kasl.commerceAdmin.refunds.filter.FOLLOWUP': 'Refunds not applied to the order',
  'kasl.commerceAdmin.refund.requestedAt': 'Refund requested at',
  'kasl.commerceAdmin.refund.amount': 'Refund amount',
  'kasl.commerceAdmin.refund.status.REQUESTED': 'In progress',
  'kasl.commerceAdmin.refund.status.SUCCEEDED': 'Refunded',
  'kasl.commerceAdmin.refund.status.FAILED': 'Refund failed',
  'kasl.commerceAdmin.refund.status.UNKNOWN': 'Checking the result',
  'kasl.commerceAdmin.refund.completedAt': 'Refund completed at: {time}',
  'kasl.commerceAdmin.refund.dueOn': 'Refund deadline: {date}',
  'kasl.commerceAdmin.refund.due.others': 'Price of the other items {amount}: {due}',
  'kasl.commerceAdmin.refund.due.goods': 'Price of the shipped items {amount}: {due}',
  'kasl.commerceAdmin.refund.due.notReturned':
    'Refund within 3 business days of the day the seller receives the items back (not received yet)',
  'kasl.commerceAdmin.refund.dismissedAt': 'Closed at: {time}, closed by: {actor}',
  'kasl.commerceAdmin.refund.dismissedReason': 'Reason for not refunding: {reason}',
  'kasl.commerceAdmin.refund.followupError': 'Not applied to the order. Error: {error}',
  'kasl.commerceAdmin.refund.failureText': 'Response of the payment provider: {text}',
  'kasl.commerceAdmin.refund.failure.REJECTED': 'The payment provider rejected the refund.',
  'kasl.commerceAdmin.refund.failure.REFUNDED_AT_PROVIDER':
    'An amount refunded by the provider was found, so this refund cannot be tried again. To refund the buyer more, request a new refund.',
  'kasl.commerceAdmin.refund.failure.REPLACED_BY_MANUAL':
    'Recorded as refunded directly by the seller. This refund is not requested again.',
  'kasl.commerceAdmin.refund.failure.DISMISSED':
    'The seller decided not to refund the buyer and closed this refund. It is not requested again.',
  'kasl.commerceAdmin.refund.failure.CORRECTED':
    'The seller corrected the refund amount and closed this refund. A new refund handles any amount that is still to be refunded.',
  'kasl.commerceAdmin.refund.correctedAt': 'Corrected at {time} by {actor}',
  'kasl.commerceAdmin.refund.correctedAmount':
    'Refund amount before the correction: {before}. Amount still to be refunded after it: {after}',
  'kasl.commerceAdmin.refund.correctedBasis': 'Basis for the correction: {basis}',
  'kasl.commerceAdmin.refund.correctedReason': 'Reason for the correction: {reason}',
  'kasl.commerceAdmin.refund.number': 'Refund number {id}',
  'kasl.commerceAdmin.refund.successor':
    'Go to the new refund for the corrected amount (refund number {id}, {amount})',
  'kasl.commerceAdmin.refund.failedRemains.title': 'A failed refund remains',
  'kasl.commerceAdmin.refund.failedRemains.body':
    'If this is for the same money as the failed refund, do not process it here. In the refund list, request that refund again or record it as refunded directly, so that the refund deadline and interest carry over.',
  'kasl.commerceAdmin.refund.failedRemains.link': 'Go to the failed refund',
  'kasl.commerceAdmin.refund.failure.AMOUNT_CHANGED':
    'The amount refunded so far by the payment provider differs from the record of this site. Check the refunds on the administration screen of the provider.',
  'kasl.commerceAdmin.refund.failure.EXCEEDED':
    'The requested amount is more than the remaining refundable amount.',
  'kasl.commerceAdmin.refund.failure.PARTIAL_UNSUPPORTED':
    'The payment provider does not support partial refunds of this payment.',
  'kasl.commerceAdmin.refund.failure.PAYMENT_MISMATCH':
    'The payment held by the provider differs from the record of this site. Check the payment on the administration screen of the provider.',
  'kasl.commerceAdmin.refund.failure.FOUND_AFTER_RESTORE':
    'This refund was not requested because the payment service provider has a refund that appears to have been made before the site was restored from a backup. Compare it with the refunds held by the provider. If it is the same refund, select "Confirm as the same refund". If it is a different refund, select "Request the refund again".',
  'kasl.commerceAdmin.refund.failure.PROVIDER_REFUND_FOUND':
    'This refund was not requested because a refund was made on the administration screen of the payment provider. Requesting the same refund would pay the buyer twice, so compare it with the refunds held by the provider. If it is the same refund, select "Confirm as the same refund". If it is a different refund, select "Request the refund again".',
  'kasl.commerceAdmin.refund.restoreMatched':
    'Confirmed as a refund made before the site was restored from a backup, so it was not requested again from the payment service provider. Confirmed at: {time}',
  'kasl.commerceAdmin.refund.providerMatch.SINGLE':
    'This amount was deducted from the failed refund.',
  'kasl.commerceAdmin.refund.providerMatch.ORDERED':
    'Several refunds had failed, so this amount was deducted from the refund with the earliest deadline first.',
  'kasl.commerceAdmin.refund.providerMatch.CONFIRMED':
    'An administrator confirmed this as the same refund as the failed one, so this amount was deducted from it.',
  'kasl.commerceAdmin.refund.providerMatch.UNMATCHED':
    'This amount was not deducted from any failed refund.',
  'kasl.commerceAdmin.refund.providerOrdered':
    'The refund of {amount} made on the administration screen of the payment provider was deducted from the refund with the earliest deadline first.',
  'kasl.commerceAdmin.refund.providerOrdered.check':
    'The provider does not say which refund it was for. Compare the refunds held by the provider with the refunds below.',
  'kasl.commerceAdmin.refund.providerOrdered.other':
    'Even if it was for a refund that still remains below, the buyer receives the same total once all remaining amounts are refunded.',
  'kasl.commerceAdmin.refund.providerOrdered.none':
    'If it was not for any of the failed refunds below, process the remaining refunds and then refund the deducted amount to the buyer as a new refund.',
  'kasl.commerceAdmin.refund.reason': 'Reason for the refund',
  'kasl.commerceAdmin.refund.reason.help':
    'The legal refund deadline and the transaction record depend on the reason. If the buyer withdrew from the contract, accept the withdrawal instead of using this form.',
  'kasl.commerceAdmin.refund.reason.required': 'Select the reason for the refund.',
  'kasl.commerceAdmin.refund.reason.WITHDRAWAL': 'Withdrawal by the buyer',
  'kasl.commerceAdmin.refund.reason.MISMATCH':
    'The item differs from the description, the advertisement or the contract',
  'kasl.commerceAdmin.refund.reason.SUPPLY_IMPOSSIBLE': 'The seller cannot supply the item',
  'kasl.commerceAdmin.refund.reason.MINOR_CANCEL': 'Cancellation of a contract made by a minor',
  'kasl.commerceAdmin.refund.reason.AGREEMENT': 'Agreement between the seller and the buyer',
  'kasl.commerceAdmin.refund.reason.AUTO_CANCEL':
    'Automatic cancellation of a payment that does not match the order',
  'kasl.commerceAdmin.refund.reason.PAYMENT_CANCEL':
    'Cancellation of the payment of an unprocessed order',
  'kasl.commerceAdmin.refund.reason.SUBSCRIPTION_CANCEL': 'End of a recurring payment',
  'kasl.commerceAdmin.refund.reason.OTHER': 'Other reason',
  'kasl.commerceAdmin.refund.law.SUPPLY_IMPOSSIBLE':
    'If it is difficult to supply the item, the seller must tell the buyer why without delay and refund an advance payment, or take the steps needed to refund it, within 3 business days from the day the buyer paid (E-Commerce Act, Article 15(2)).',
  'kasl.commerceAdmin.refund.law.MINOR_CANCEL':
    'A contract made by a minor without the consent of a legal representative can be cancelled by the minor or the legal representative (Civil Act, Articles 5 and 140). Check who cancelled it and record it in the reason.',
  'kasl.commerceAdmin.refund.reasonText': 'Details of the reason',
  'kasl.commerceAdmin.refund.reasonText.help':
    'The details are recorded to answer questions of the buyer and to check the grounds later. They are not shown to the buyer.',
  'kasl.commerceAdmin.refund.reasonText.required':
    'Enter the details if you selected "Other reason".',
  'kasl.commerceAdmin.refund.origin': 'How it was processed',
  'kasl.commerceAdmin.refund.origin.module': 'Requested on these administration screens',
  'kasl.commerceAdmin.refund.origin.providerSide':
    'Processed on the administration screen of the payment provider',
  'kasl.commerceAdmin.refund.origin.manual': 'Refunded directly by the seller ({method})',
  'kasl.commerceAdmin.refund.origin.autoCancel': 'Cancelled automatically',
  'kasl.commerceAdmin.refund.delayInterest': 'Late-payment compensation: {amount}',
  'kasl.commerceAdmin.refund.delayInterest.expected':
    'Expected late-payment compensation (if the refund is completed today): {amount}',
  'kasl.commerceAdmin.refund.delayInterest.paid': 'Interest paid on {date}, method: {method}',
  'kasl.commerceAdmin.refund.delayInterest.unpaid': 'No record of paying the interest',
  'kasl.commerceAdmin.refund.delayInterest.separate':
    'Late-payment compensation is not included in a refund that cancels the payment. The seller must pay it to the buyer separately. The amount grows every day until the refund is completed.',
  'kasl.commerceAdmin.refund.actor': 'Processed by: {actor}',
  'kasl.commerceAdmin.refund.create': 'Request a refund',
  'kasl.commerceAdmin.refund.create.body':
    'Asks the payment provider to refund the buyer on behalf of the seller. The payment of the buyer is cancelled and this cannot be undone.',
  'kasl.commerceAdmin.refund.done':
    'The refund was requested. The result is shown in the refunds below.',
  'kasl.commerceAdmin.refund.retry': 'Request the refund again',
  'kasl.commerceAdmin.refund.retry.body':
    'Asks the payment provider again for the failed refund of {amount}. The payment of the buyer is cancelled and this cannot be undone.',
  'kasl.commerceAdmin.refund.retry.found':
    'First check that the refund of {found} made on the administration screen of the payment provider is not this refund. If it is the same refund, the buyer is refunded twice. Continuing requests a refund of {amount} from the payment provider and cannot be undone.',
  'kasl.commerceAdmin.refund.retry.done':
    'The refund was requested again. The result is shown in the refunds below.',
  'kasl.commerceAdmin.amount': 'Amount to refund',
  'kasl.commerceAdmin.amount.left': 'Remaining refundable amount: {amount}',
  'kasl.commerceAdmin.amount.pending': 'Amount of refunds in progress',
  'kasl.commerceAdmin.amount.all': 'Enter the full remaining amount ({amount})',
  'kasl.commerceAdmin.amount.filled': '{amount} was entered as the amount to refund.',
  'kasl.commerceAdmin.amount.required': 'Enter the amount.',
  'kasl.commerceAdmin.amount.invalid': 'Enter an amount of {min} or more, in digits only.',
  'kasl.commerceAdmin.amount.tooMuch':
    'This is more than the remaining refundable amount. Enter {amount} or less.',
  'kasl.commerceAdmin.amount.wholeOnly':
    'The payment provider does not support partial refunds of this payment. Enter the full amount, {amount}.',

  'kasl.commerceAdmin.manual.title': 'Record a direct refund',
  'kasl.commerceAdmin.manual.body':
    'Records that the seller has already refunded the buyer, for example by bank transfer. Recording it here does not send any money.',
  'kasl.commerceAdmin.manual.card':
    'As a rule, a card payment is refunded by cancelling the payment (E-Commerce Act, Article 18(3)). Record it here only if the payment could not be cancelled and the seller has already refunded the buyer another way.',
  'kasl.commerceAdmin.manual.refundedOn': 'Date the seller refunded the buyer',
  'kasl.commerceAdmin.manual.method': 'How it was refunded',
  'kasl.commerceAdmin.manual.method.help':
    'Recorded to answer questions of the buyer. Example: bank transfer. Do not enter the account number.',
  'kasl.commerceAdmin.manual.method.required': 'Enter how it was refunded.',
  'kasl.commerceAdmin.manual.delayInterest': 'Late-payment compensation',
  'kasl.commerceAdmin.manual.delayInterest.help':
    'The compensation the seller pays to the buyer when the refund deadline has passed. If it was paid, enter it separately from the refunded amount.',
  'kasl.commerceAdmin.manual.submit': 'Save the record',
  'kasl.commerceAdmin.manual.done': 'The direct refund from the seller to the buyer was recorded.',
  'kasl.commerceAdmin.replace.title': 'Record the failed refund as refunded directly',
  'kasl.commerceAdmin.replace.body':
    'Records that the seller already refunded the buyer, for example by bank transfer, for a refund the payment provider could not process. No money is sent from this page. Once recorded, the failed refund cannot be requested again.',
  'kasl.commerceAdmin.replace.amount': 'Amount the seller refunded directly',
  'kasl.commerceAdmin.replace.remaining':
    'Part of the failed refund of {amount} was already refunded on the provider website, so only the rest is recorded.',
  'kasl.commerceAdmin.replace.divided':
    'If you refunded in several payments, record once after all of them, with the date of the last payment.',
  'kasl.commerceAdmin.replace.delayInterest.help':
    'Enter the interest if you paid it together because the refund was overdue. Leave it empty if you have not paid it yet. The amount due is calculated and recorded, and you can record the payment later.',
  'kasl.commerceAdmin.same.title': 'Confirm as the same refund',
  'kasl.commerceAdmin.same.body':
    'If the refund made on the administration screen of the payment provider is this refund, its amount is deducted. No refund is requested from the provider, and this refund is closed if nothing remains. Compare it with the refunds held by the provider first. This cannot be undone.',
  'kasl.commerceAdmin.same.failed': 'Remaining amount of this refund',
  'kasl.commerceAdmin.same.found': 'Amount to deduct for the refund of the provider',
  'kasl.commerceAdmin.same.rest': 'Amount still to be refunded to the buyer',
  'kasl.commerceAdmin.same.submit': 'Confirm as the same refund',
  'kasl.commerceAdmin.same.done':
    'Confirmed as the same refund as the one made on the administration screen of the payment provider.',
  'kasl.commerceAdmin.dismiss.title': 'Close without refunding',
  'kasl.commerceAdmin.dismiss.body':
    'Records the reason and closes a failed refund that the seller decided not to pay to the buyer. The buyer is not notified.',
  'kasl.commerceAdmin.dismiss.amount': 'Amount not refunded to the buyer',
  'kasl.commerceAdmin.dismiss.final':
    'This cannot be undone. To refund the buyer later, request a new refund.',
  'kasl.commerceAdmin.dismiss.mandatory':
    'A refund the seller must pay to the buyer by law, such as after a withdrawal, cannot be closed this way.',
  'kasl.commerceAdmin.dismiss.reason': 'Reason for not refunding',
  'kasl.commerceAdmin.dismiss.reason.help':
    'We ask so that other administrators can check it later. It stays in the audit log, so do not enter the name, contact details or account number of the buyer.',
  'kasl.commerceAdmin.dismiss.reason.required': 'Enter the reason for not refunding.',
  'kasl.commerceAdmin.dismiss.confirm.title': 'Check the decision not to refund',
  'kasl.commerceAdmin.dismiss.confirm.submit': 'Close without refunding',
  'kasl.commerceAdmin.dismiss.done': 'The failed refund was closed without refunding the buyer.',
  'kasl.commerceAdmin.interest.title': 'Record that the interest was paid',
  'kasl.commerceAdmin.interest.body':
    'Records that the seller already paid the buyer the interest for the delay, separately from the refund. No money is sent from this page.',
  'kasl.commerceAdmin.interest.amount': 'Interest paid',
  'kasl.commerceAdmin.interest.paidOn': 'Date the seller paid the interest',
  'kasl.commerceAdmin.interest.method': 'How the interest was paid',
  'kasl.commerceAdmin.interest.method.help':
    'Example: bank transfer. Do not enter account or phone numbers.',
  'kasl.commerceAdmin.interest.method.required': 'Enter how the interest was paid.',
  'kasl.commerceAdmin.interest.submit': 'Check the entries',
  'kasl.commerceAdmin.interest.confirm.title': 'Check the interest payment record',
  'kasl.commerceAdmin.interest.confirm.body':
    'It cannot be changed or deleted after it is recorded. Check that the details below are correct.',
  'kasl.commerceAdmin.interest.confirm.back': 'Go back and edit',
  'kasl.commerceAdmin.interest.done': 'Recorded that the interest was paid.',

  // Correction of refunds required by law
  'kasl.commerceAdmin.correct.title': 'Correct the amount of a failed refund',
  'kasl.commerceAdmin.correct.description':
    'Reduce the amount of a failed refund when the seller entered more than is owed to the buyer, or when it is confirmed that the seller already refunded the buyer. An amount that the law requires the seller to refund and that is not refunded yet cannot be reduced.',
  'kasl.commerceAdmin.correct.notFound': 'The refund to correct was not found',
  'kasl.commerceAdmin.correct.notFound.body': 'The address is wrong or the refund does not exist.',
  'kasl.commerceAdmin.correct.noPermission':
    'You do not have permission to correct refund amounts. Ask the person who manages administrator accounts if you need it.',
  'kasl.commerceAdmin.correct.values': 'Check before correcting',
  'kasl.commerceAdmin.correct.refunded': 'Already refunded for this refund',
  'kasl.commerceAdmin.correct.owed': 'Remaining amount before the correction',
  'kasl.commerceAdmin.correct.interest':
    'Expected late payment interest (if the remaining amount is refunded today)',
  'kasl.commerceAdmin.correct.accepted':
    'Refund amount given to the buyer when the withdrawal was accepted',
  'kasl.commerceAdmin.correct.ground': 'Ground on which the withdrawal was accepted',
  'kasl.commerceAdmin.correct.least': 'Minimum refund total when correcting an entry mistake',
  'kasl.commerceAdmin.correct.shortfall':
    'Basis and reason for refunding less, given at acceptance',
  'kasl.commerceAdmin.correct.due':
    'The refund deadline does not change. If it has passed, the seller must separately pay the buyer late payment interest on the corrected amount.',
  'kasl.commerceAdmin.correct.withdrawal':
    'This does not cancel the acceptance of the withdrawal. The seller cannot deduct penalties or damages because the buyer withdrew (Article 18(9) of the E-Commerce Act).',
  'kasl.commerceAdmin.correct.closing': 'Failed refunds closed together',
  'kasl.commerceAdmin.correct.closing.title':
    'The correction closes {count} failed refunds together',
  'kasl.commerceAdmin.correct.closing.body':
    'These are failed attempts to refund the same amount. After the correction they cannot be requested again, and one refund for the corrected amount takes over.',
  'kasl.commerceAdmin.correct.closing.one': '{amount} requested at {time}',
  'kasl.commerceAdmin.correct.closing.number': 'Refund number {id}',
  'kasl.commerceAdmin.correct.form': 'Corrected amount and basis',
  'kasl.commerceAdmin.correct.changed.title': 'The remaining amount has changed',
  'kasl.commerceAdmin.correct.changed.body':
    'The remaining amount changed from {before} to {after} after you opened this page. What you entered has been kept. Check again that the amount still to be refunded is correct.',
  'kasl.commerceAdmin.correct.amount': 'Amount still to be refunded',
  'kasl.commerceAdmin.correct.amount.help':
    'Leave out what has already been refunded. Enter 0 if nothing more will be refunded to the buyer.',
  'kasl.commerceAdmin.correct.amount.tooMuch':
    'Enter less than the remaining amount before the correction, {amount}. To refund more, finish this refund and then make a new one.',
  'kasl.commerceAdmin.correct.amount.least':
    'To correct an entry mistake, the amount already refunded plus the amount still to be refunded must be at least {amount}. Increase the amount or choose another basis.',
  'kasl.commerceAdmin.correct.capped.title': 'The payment does not have enough left to refund',
  'kasl.commerceAdmin.correct.capped.body':
    'The seller agreed to refund {before} to the buyer and has already refunded {refunded}. Because other refunds were made from the same payment, only {owed} more can be refunded here. To refund that whole amount, do not correct it: request a new refund or record a direct refund.',
  'kasl.commerceAdmin.correct.before': 'Refund total before the correction: {amount}',
  'kasl.commerceAdmin.correct.sum':
    'Refund total after the correction: {total} (already refunded {refunded} + still to be refunded {amount})',
  'kasl.commerceAdmin.correct.sum.empty':
    'Refund total after the correction: {refunded} already refunded plus the amount still to be refunded',
  'kasl.commerceAdmin.correct.total': 'Refund total after the correction',
  'kasl.commerceAdmin.correct.zero':
    'If you enter 0, the seller closes this refund without refunding anything more to the buyer.',
  'kasl.commerceAdmin.correct.basis': 'Basis for correcting the amount',
  'kasl.commerceAdmin.correct.basis.why':
    'The law requires the seller to make this refund to the buyer, so we ask why the amount is reduced. The basis you choose is recorded and given to the buyer.',
  'kasl.commerceAdmin.correct.basis.refused': 'Not available because: {reason}',
  'kasl.commerceAdmin.correct.basis.required': 'Choose the basis for correcting the amount.',
  'kasl.commerceAdmin.correct.basis.zero':
    'This basis cannot be used to close the refund without refunding anything more. Choose another basis.',
  'kasl.commerceAdmin.correct.basis.ENTRY_MISTAKE':
    'The refund amount was entered wrongly or the refund was registered by mistake',
  'kasl.commerceAdmin.correct.basis.PARTIAL_USE': 'The buyer used or consumed part of the goods',
  'kasl.commerceAdmin.correct.basis.RETURN_COST_AGREED':
    'Agreed with the buyer to deduct the return cost borne by the buyer',
  'kasl.commerceAdmin.correct.basis.INITIAL_SHIPPING': 'Initial shipping cost under the terms',
  'kasl.commerceAdmin.correct.basis.OTHER': 'Other reason',
  'kasl.commerceAdmin.correct.basis.SUPPLIED':
    'Registered as unavailable, but the goods were supplied',
  'kasl.commerceAdmin.correct.basis.AGREED_WITH_BUYER':
    'Agreed on a new refund amount with the buyer',
  'kasl.commerceAdmin.correct.basis.REFUNDED_BEFORE_RESTORE':
    'The seller already refunded the buyer before the site was restored from a backup',
  'kasl.commerceAdmin.correct.reason': 'Reason to give the buyer',
  'kasl.commerceAdmin.correct.reason.help':
    'It appears as written in the email to the buyer and in the order details the buyer sees, and stays in the audit log. Do not enter email addresses, phone numbers, or account numbers.',
  'kasl.commerceAdmin.correct.reason.required': 'Enter the reason to give the buyer.',
  'kasl.commerceAdmin.correct.settlement': 'How to handle the corrected amount',
  'kasl.commerceAdmin.correct.settlement.why':
    'If the seller has already refunded the amount directly, requesting it from the payment provider would refund the buyer twice, so we ask.',
  'kasl.commerceAdmin.correct.settlement.required': 'Choose how to handle the corrected amount.',
  'kasl.commerceAdmin.correct.settlement.REQUEST': 'Request the refund from the payment provider',
  'kasl.commerceAdmin.correct.settlement.REQUEST.help':
    "Asks the payment provider to cancel the corrected amount from the buyer's payment.",
  'kasl.commerceAdmin.correct.settlement.REQUEST.unsupported':
    'Not available because the payment provider does not support refunding part of this payment.',
  'kasl.commerceAdmin.correct.settlement.MANUAL':
    'Record that the seller has already refunded it directly',
  'kasl.commerceAdmin.correct.settlement.MANUAL.help':
    'Choose this if the seller has already refunded the corrected amount to the buyer, for example by bank transfer. Recording it here does not send any money.',
  'kasl.commerceAdmin.correct.mail':
    'When you correct the amount, the seller emails the buyer the corrected amount, the basis, and the reason you entered.',
  'kasl.commerceAdmin.correct.noMail':
    "The buyer's email address is not available, so no email can be sent. After the correction, tell the buyer directly about the corrected amount, the basis, and the reason.",
  'kasl.commerceAdmin.correct.back': 'Back to refunds',
  'kasl.commerceAdmin.correct.confirm.title': 'Check the refund amount correction',
  'kasl.commerceAdmin.correct.confirm.body':
    'The correction cannot be undone. Check that the details below are correct.',
  'kasl.commerceAdmin.correct.confirm.zero':
    'The correction cannot be undone. The seller will not return any more money to the buyer for this refund. Check that the details below are correct.',
  'kasl.commerceAdmin.correct.confirm.submit': 'Correct the refund amount',
  'kasl.commerceAdmin.correct.confirm.submitZero': 'Close without refunding more',
  'kasl.commerceAdmin.correct.done.request':
    'The refund amount was corrected and the refund was requested from the payment provider. The result appears in the refunds.',
  'kasl.commerceAdmin.correct.done.manual':
    'The refund amount was corrected and the direct refund from the seller to the buyer was recorded.',
  'kasl.commerceAdmin.correct.done.zero':
    'The refund amount was corrected. The refund was closed without refunding anything more to the buyer.',
  'kasl.commerceAdmin.correct.done.failed':
    'The refund amount was corrected, but the refund of the corrected amount also failed. Check the reason in the refunds.',
  'kasl.commerceAdmin.correct.done.tellBuyer':
    'No email was sent to the buyer. Tell the buyer directly about the corrected amount, the basis, and the reason.',

  'kasl.commerceAdmin.withdrawals.title': 'Withdrawals and refunds',
  'kasl.commerceAdmin.withdrawals.description':
    'Accept or reject withdrawals requested by buyers and check the refund deadlines. The deadline runs even if the request has not been accepted.',
  'kasl.commerceAdmin.withdrawals.menuHint': 'Handle withdrawals requested by buyers, and refunds',
  'kasl.commerceAdmin.withdrawals.form': 'Withdrawal search conditions',
  'kasl.commerceAdmin.withdrawals.search.help':
    'Enter part of the order number, or of the name or email address of the buyer.',
  'kasl.commerceAdmin.withdrawals.caption': 'Withdrawals',
  'kasl.commerceAdmin.withdrawals.name': '{number} (received {time})',
  'kasl.commerceAdmin.withdrawals.receivedAt': 'Received at',
  'kasl.commerceAdmin.withdrawals.summary': '{total} in total, latest requests first.',
  'kasl.commerceAdmin.withdrawals.summaryDue': '{total} in total, nearest refund deadline first.',
  'kasl.commerceAdmin.withdrawals.empty': 'No withdrawal has been requested by a buyer.',
  'kasl.commerceAdmin.withdrawals.filter.ALL': 'All requests',
  'kasl.commerceAdmin.withdrawals.filter.REQUESTED': 'Requests waiting to be handled',
  'kasl.commerceAdmin.withdrawals.filter.REFUNDING': 'Accepted requests not fully refunded',
  'kasl.commerceAdmin.withdrawals.filter.DELIVERY_FAILED': 'Requests not passed on to the site',

  'kasl.commerceAdmin.withdrawal.title': 'Withdrawal details',
  'kasl.commerceAdmin.withdrawal.heading': 'Withdrawal from order {number}',
  'kasl.commerceAdmin.withdrawal.notFound': 'Withdrawal not found',
  'kasl.commerceAdmin.withdrawal.notFound.body':
    'The address is wrong, or the withdrawal was deleted after its retention period.',
  'kasl.commerceAdmin.withdrawal.section': 'Request',
  'kasl.commerceAdmin.withdrawal.items': 'Items withdrawn from',
  'kasl.commerceAdmin.withdrawal.item.requested': 'Quantity requested by the buyer',
  'kasl.commerceAdmin.withdrawal.item.accepted': 'Quantity accepted',
  'kasl.commerceAdmin.withdrawal.item.rejected': 'Quantity rejected',
  'kasl.commerceAdmin.withdrawal.item.reason':
    'Basis for rejecting and the reason told to the buyer',
  'kasl.commerceAdmin.withdrawal.item.ordinary': 'Basis against a general withdrawal: {basis}',
  'kasl.commerceAdmin.withdrawal.status.REQUESTED': 'Waiting',
  'kasl.commerceAdmin.withdrawal.status.ACCEPTED': 'Accepted',
  'kasl.commerceAdmin.withdrawal.status.PARTLY_ACCEPTED': 'Partly accepted',
  'kasl.commerceAdmin.withdrawal.status.REJECTED': 'Rejected',
  'kasl.commerceAdmin.withdrawal.status.CANCELLED_BY_BUYER': 'Cancelled by the buyer',
  'kasl.commerceAdmin.withdrawal.flag.refunding': 'Refund not completed',
  'kasl.commerceAdmin.withdrawal.flag.delivery': 'Not passed on to the site',
  'kasl.commerceAdmin.withdrawal.delivery.body':
    'The withdrawal of the buyer was received, but it could not be passed on to the site, so delivery or access may not have stopped. If passing it on again also fails, tell the developer of the site about the error below.',
  'kasl.commerceAdmin.withdrawal.delivery.error': 'Last failure: {time}. Error: {error}',
  'kasl.commerceAdmin.withdrawal.ground.CHANGE_OF_MIND': 'The buyer changed their mind',
  'kasl.commerceAdmin.withdrawal.ground.NOT_AS_AGREED':
    'The item differs from the description, the advertisement or the contract',
  'kasl.commerceAdmin.withdrawal.channel': 'How the buyer notified the seller',
  'kasl.commerceAdmin.withdrawal.channel.SCREEN': 'Request form of the site',
  'kasl.commerceAdmin.withdrawal.channel.EMAIL': 'Email',
  'kasl.commerceAdmin.withdrawal.channel.POST': 'Post',
  'kasl.commerceAdmin.withdrawal.channel.PHONE': 'Phone',
  'kasl.commerceAdmin.withdrawal.channel.OTHER': 'Other',
  'kasl.commerceAdmin.withdrawal.declaredOn': 'Date the buyer withdrew',
  'kasl.commerceAdmin.withdrawal.dueOn': 'Refund deadline of the seller',
  'kasl.commerceAdmin.withdrawal.knownOn': 'Date the buyer noticed the difference',
  'kasl.commerceAdmin.withdrawal.detail': 'Details given by the buyer',
  'kasl.commerceAdmin.withdrawal.noDetail': 'Not entered',
  'kasl.commerceAdmin.withdrawal.receivedAt': 'Received at and registered by',
  'kasl.commerceAdmin.withdrawal.contactName': 'Name of the person to notify',
  'kasl.commerceAdmin.withdrawal.contactEmail': 'Email address to notify',
  'kasl.commerceAdmin.withdrawal.returnedOn': 'Date the seller got the item back',
  'kasl.commerceAdmin.withdrawal.notReturned': 'Not returned yet',
  'kasl.commerceAdmin.withdrawal.actions': 'Handle the withdrawal',
  'kasl.commerceAdmin.withdrawal.actions.body':
    'A withdrawal takes effect when the buyer gives notice. The refund deadline runs even if the seller has not accepted it, so handle it before the deadline.',
  'kasl.commerceAdmin.withdrawal.noActions': 'There is nothing to process now.',
  'kasl.commerceAdmin.withdrawal.decision': 'Result',
  'kasl.commerceAdmin.withdrawal.decided': 'This withdrawal has already been handled.',
  'kasl.commerceAdmin.withdrawal.decidedAt': 'Handled at and by',
  'kasl.commerceAdmin.withdrawal.acceptedGround': 'Grounds accepted by the seller',
  'kasl.commerceAdmin.withdrawal.acceptedGroundReason':
    'Reason for accepting on different grounds from the request',
  'kasl.commerceAdmin.withdrawal.acceptedRefund': 'Amount agreed to refund',
  'kasl.commerceAdmin.withdrawal.refunds.empty': 'There are no refunds for this withdrawal.',

  'kasl.commerceAdmin.reference.title': 'Amounts and deadline',
  'kasl.commerceAdmin.reference.left': 'Remaining refundable amount',
  'kasl.commerceAdmin.reference.late.title': 'The refund deadline has passed',
  'kasl.commerceAdmin.reference.late.body':
    'The seller must pay the buyer compensation for the period of delay (E-Commerce Act, Article 18(2)). If the full remaining amount is refunded today, the compensation is {amount}. It is not included in the refund by the payment provider, so pay it to the buyer separately.',
  'kasl.commerceAdmin.reference.late.mixed.title':
    'The refund for the items that were not delivered is overdue',
  'kasl.commerceAdmin.reference.late.mixed.body':
    'The seller must pay the buyer interest for the delay (E-Commerce Act, Article 18(2)). If the refund is completed today, the interest on the overdue amount is {amount}. It is not included in the refund by the payment provider, so pay it to the buyer separately.',
  'kasl.commerceAdmin.reference.late.unknown':
    'The seller must pay the buyer compensation for the period of delay (E-Commerce Act, Article 18(2)). It is not included in the refund by the payment provider, so pay it to the buyer separately.',
  'kasl.commerceAdmin.law.title': 'How to decide the refund amount',
  'kasl.commerceAdmin.law.used':
    'If the buyer used or consumed part of the item, the seller can claim only two amounts: the cost of supplying a consumable part, if use by the buyer made it difficult to resell or sharply lowered its resale price; or the cost of supplying the part consumed, if the item consists of several identical units.',
  'kasl.commerceAdmin.law.noPenalty':
    'The seller cannot claim a penalty or damages from the buyer because of the withdrawal.',
  'kasl.commerceAdmin.law.returnByBuyer':
    'The buyer changed their mind, so the buyer pays the cost of returning the item. Do not deduct it from the refund without the agreement of the buyer.',
  'kasl.commerceAdmin.law.returnBySellerTerms':
    'When the order was placed, the seller stated that the seller pays for sending the items back. It cannot be deducted from the refund.',
  'kasl.commerceAdmin.law.returnBySeller':
    'If the item differs from the description, the advertisement or the contract, the seller pays the cost of returning it. It cannot be deducted from the refund.',
  'kasl.commerceAdmin.law.service':
    'The law does not clearly state whether, and how much, can be deducted for services or digital content already provided. Check what was provided and record the grounds if you deduct anything.',
  'kasl.commerceAdmin.law.installment':
    'For an order of KRW 200,000 or more paid by credit card in 3 or more installments, the buyer can also withdraw in writing within 7 days under the Installment Transactions Act, except in the cases excluded by that Act, such as items made individually to order. In that case the seller pays the cost of returning the item even if the buyer changed their mind (Installment Transactions Act, Articles 8 and 10(10); Enforcement Decree, Article 6(2)).',
  'kasl.commerceAdmin.law.notCalculated':
    'This screen does not calculate the amount, because the seller must check how much was used or provided.',
  'kasl.commerceAdmin.law.basis.article':
    'Article 18(2), (8), (9) and (10), Enforcement Decree Article 24',
  'kasl.commerceAdmin.law.basis.summary':
    'Sets the deadline for refunding a buyer who withdrew, what can be claimed for partial use or consumption, and who pays the cost of returning the item.',

  'kasl.commerceAdmin.process.title': 'Process the withdrawal',
  'kasl.commerceAdmin.process.description':
    'Accept or reject each item in the withdrawal of order {number}, and set the refund for the accepted items.',
  'kasl.commerceAdmin.process.items': 'Decision for each item',
  'kasl.commerceAdmin.process.items.body':
    'Select whether to accept or reject each item the buyer requested. The contract for a rejected item stays in effect.',
  'kasl.commerceAdmin.process.labelOf': '{name}: {label}',
  'kasl.commerceAdmin.process.decision': 'Decision on the withdrawal',
  'kasl.commerceAdmin.process.decision.accept': 'Accept',
  'kasl.commerceAdmin.process.decision.reject': 'Reject',
  'kasl.commerceAdmin.process.decision.required': 'Select accept or reject.',
  'kasl.commerceAdmin.process.rejected': 'Quantity to reject',
  'kasl.commerceAdmin.process.rejected.help': 'The remaining quantity is accepted.',
  'kasl.commerceAdmin.process.rejected.required': 'Enter the quantity to reject.',
  'kasl.commerceAdmin.process.submit': 'Process the withdrawal',
  'kasl.commerceAdmin.process.refundPending.title':
    'You cannot accept yet because a refund for this order is not finished',
  'kasl.commerceAdmin.process.refundPending.body':
    'Accept again on this page after the earlier refund finishes. If it failed, handle that refund first. This withdrawal stays received and is not processed automatically.',
  'kasl.commerceAdmin.process.refundPending.link': 'Go to the refunds',
  'kasl.commerceAdmin.process.back': 'Go to the details without processing',
  'kasl.commerceAdmin.process.donePartly': 'Accepted part of the withdrawal and rejected the rest.',
  'kasl.commerceAdmin.accept.form': 'Refund for the accepted items',
  'kasl.commerceAdmin.accept.unreturned':
    'There is no record that the seller got the item back. If it has been returned, first record the date in the withdrawal details. The refund deadline is calculated from that date.',
  'kasl.commerceAdmin.accept.nothing':
    'There is nothing to refund to the buyer. Accepting completes the withdrawal without a refund.',
  'kasl.commerceAdmin.accept.price': 'Price of the accepted items: {amount}',
  'kasl.commerceAdmin.accept.as': 'Grounds for accepting',
  'kasl.commerceAdmin.accept.as.why':
    'Whether the seller or the buyer pays the cost of returning the item depends on the grounds.',
  'kasl.commerceAdmin.accept.as.required': 'Select the grounds for accepting.',
  'kasl.commerceAdmin.accept.as.requested': 'Accept for the reason given by the buyer',
  'kasl.commerceAdmin.accept.as.requested.help':
    'You agree that the item differs from the description, the advertisement or the contract. The seller pays the cost of returning the item.',
  'kasl.commerceAdmin.accept.as.changeOfMind': 'Accept as an ordinary withdrawal',
  'kasl.commerceAdmin.accept.as.changeOfMind.help':
    'You find that the item does not differ from the description, the advertisement or the contract. The buyer pays the cost of returning the item. A reason is required and is sent to the buyer.',
  'kasl.commerceAdmin.accept.as.changeOfMind.sellerBears':
    'You decide that the item does not differ from the advertisement or the contract. The seller pays for sending it back, as stated when the order was placed. You must enter the reason, and it is told to the buyer.',
  'kasl.commerceAdmin.accept.asReason': 'Reason for accepting as an ordinary withdrawal',
  'kasl.commerceAdmin.accept.asReason.help':
    'Enter what the seller found. The text is sent to the buyer as it is.',
  'kasl.commerceAdmin.accept.asReason.required':
    'Enter the reason for accepting as an ordinary withdrawal.',
  'kasl.commerceAdmin.accept.shortfall.title':
    'The refund is less than the price of the accepted items',
  'kasl.commerceAdmin.accept.shortfall.body':
    'The amount to compare with is {amount}. The seller cannot deduct penalties or damages because of the withdrawal (E-Commerce Act, Article 18(9)). Select the basis for refunding less.',
  'kasl.commerceAdmin.accept.shortfall.discount':
    'The price of the accepted items is {amount}. If you refund less because the order discount is shared across the items, you do not need to record a basis. If you refund less for another reason, select the basis.',
  'kasl.commerceAdmin.accept.shortfall':
    'Basis for refunding less than the price of the accepted items',
  'kasl.commerceAdmin.accept.shortfall.why':
    'Recorded to answer the buyer about the difference and to check it in a dispute.',
  'kasl.commerceAdmin.accept.shortfall.whySellerBears':
    'Recorded so that you can answer the buyer about the difference and check it in a dispute. When you accept for the reason the buyer gave, the seller pays the return and initial shipping costs, so those bases are not shown.',
  'kasl.commerceAdmin.accept.shortfall.NONE':
    'The order discount is shared across the items (no basis is recorded)',
  'kasl.commerceAdmin.accept.shortfall.required':
    'Select the basis for refunding less than the price of the accepted items.',
  'kasl.commerceAdmin.accept.shortfall.PARTIAL_USE': 'The buyer used or consumed part of the item',
  'kasl.commerceAdmin.accept.shortfall.RETURN_COST_AGREED':
    'Agreed with the buyer to deduct the return cost that the buyer pays',
  'kasl.commerceAdmin.accept.shortfall.INITIAL_SHIPPING':
    'The initial delivery fee is deducted under the terms of use',
  'kasl.commerceAdmin.accept.shortfall.OTHER': 'Other reason',
  'kasl.commerceAdmin.accept.shortfallReason': 'Details of the grounds',
  'kasl.commerceAdmin.accept.shortfallReason.help':
    'Enter the deducted amount and how it was calculated. The buyer sees it as written in the email and in the order details, so do not enter internal notes.',
  'kasl.commerceAdmin.accept.shortfallReason.required':
    'Enter the details if you selected "Other reason".',
  'kasl.commerceAdmin.accept.submit': 'Accept and request the refund',
  'kasl.commerceAdmin.accept.submitNothing': 'Accept without a refund',
  'kasl.commerceAdmin.accept.done': 'The withdrawal of the buyer was accepted.',

  'kasl.commerceAdmin.reject.title': 'Reject the withdrawal',
  'kasl.commerceAdmin.reject.body':
    'You can reject it only on the grounds set by law. The seller tells the buyer the grounds and the reason. This cannot be undone.',
  'kasl.commerceAdmin.reject.burden':
    'If there is a dispute, for example over who is responsible for damage to the item, the seller must prove it (E-Commerce Act, Article 17(5)).',
  'kasl.commerceAdmin.reject.notAsAgreed':
    'The buyer stated that the item differs from the description, the advertisement or the contract. If that is true, the limits on withdrawal do not apply (E-Commerce Act, Article 17(3)).',
  'kasl.commerceAdmin.reject.madeToOrder':
    'For an item made individually to order, you can reject the withdrawal only if accepting it is expected to cause serious and irreparable damage to the seller (Enforcement Decree of the E-Commerce Act, Article 21). Enter the expected damage in the reason.',
  'kasl.commerceAdmin.reject.basis': 'Grounds for rejecting',
  'kasl.commerceAdmin.reject.basis.why':
    'You must select a basis because a withdrawal cannot be rejected without one set by law. Only the bases available for this item are shown.',
  'kasl.commerceAdmin.reject.basis.required': 'Select the grounds for rejecting.',
  'kasl.commerceAdmin.reject.basis.PERIOD_PASSED':
    'The withdrawal period has passed (E-Commerce Act, Article 17(1) and (3))',
  'kasl.commerceAdmin.reject.basis.DAMAGED_BY_BUYER':
    'The item was lost or damaged through the fault of the buyer (E-Commerce Act, Article 17(2)1)',
  'kasl.commerceAdmin.reject.basis.USED':
    'Use or partial consumption by the buyer greatly reduced the value of the item (E-Commerce Act, Article 17(2)2)',
  'kasl.commerceAdmin.reject.basis.TIME_PASSED':
    'The value of the item fell so much over time that it is difficult to resell (E-Commerce Act, Article 17(2)3)',
  'kasl.commerceAdmin.reject.basis.PACKAGE_OPENED':
    'The packaging of a copyable item was damaged (E-Commerce Act, Article 17(2)4)',
  'kasl.commerceAdmin.reject.basis.SUPPLY_STARTED':
    'The provision of the service or digital content has started (E-Commerce Act, Article 17(2)5)',
  'kasl.commerceAdmin.reject.basis.MADE_TO_ORDER':
    'The item was made individually to order and the buyer agreed when ordering (E-Commerce Act, Article 17(2)6; Enforcement Decree, Article 21)',
  'kasl.commerceAdmin.reject.basis.AS_AGREED':
    'The seller found that the item does not differ from the description, the advertisement or the contract (E-Commerce Act, Article 17(3))',
  'kasl.commerceAdmin.reject.excluded': 'Bases that cannot be selected for this item',
  'kasl.commerceAdmin.reject.excluded.reason': 'Why it is not available: {reason}',
  'kasl.commerceAdmin.reject.none':
    'There is no legal basis for rejecting the withdrawal of this item, so it is accepted.',
  'kasl.commerceAdmin.reject.reason': 'Reason to give to the buyer',
  'kasl.commerceAdmin.reject.reason.help':
    'Describe in detail what the seller found. The text is sent to the buyer as it is.',
  'kasl.commerceAdmin.reject.reason.required': 'Enter the reason to give to the buyer.',
  'kasl.commerceAdmin.reject.ordinary': 'Grounds for also rejecting an ordinary withdrawal',
  'kasl.commerceAdmin.reject.ordinary.why':
    'Within the period, the buyer can withdraw without a reason even if the item matches the contract. To reject that withdrawal too, the seller needs a legal basis. If none applies, accept this item and select a general withdrawal as the basis for accepting.',
  'kasl.commerceAdmin.reject.ordinary.required':
    'Select the grounds for also rejecting an ordinary withdrawal.',
  'kasl.commerceAdmin.reject.ordinary.passed':
    'The period has passed, so an ordinary withdrawal is not possible either. These grounds are recorded automatically and the buyer is told about them.',
  'kasl.commerceAdmin.reject.ordinaryReason':
    'Reason to give to the buyer for rejecting an ordinary withdrawal',
  'kasl.commerceAdmin.reject.ordinaryReason.help':
    'Enter the facts that match the grounds the seller selected. The buyer sees this text as entered.',
  'kasl.commerceAdmin.reject.ordinaryReason.required':
    'Enter why an ordinary withdrawal is not possible either.',
  'kasl.commerceAdmin.reject.ordinary.excluded':
    'Grounds not available for rejecting an ordinary withdrawal',
  'kasl.commerceAdmin.reject.done': 'The withdrawal of the buyer was rejected.',

  'kasl.commerceAdmin.returned.title': 'Record the return date',
  'kasl.commerceAdmin.returned.body':
    'Records the date the seller received the item returned by the buyer. The refund deadline for delivered goods is 3 business days from this date.',
  'kasl.commerceAdmin.returned.help': 'Enter the date the item actually arrived, not today.',
  'kasl.commerceAdmin.returned.submit': 'Save the record',
  'kasl.commerceAdmin.returned.done': 'The date the seller got the item back was recorded.',
  'kasl.commerceAdmin.redeliver.title': 'Pass it on to the site again',
  'kasl.commerceAdmin.redeliver.body':
    'Passes the withdrawal on again to the part of the site that stops delivery or access. The buyer is not notified.',
  'kasl.commerceAdmin.redeliver.done': 'The withdrawal was passed on to the site.',

  'kasl.commerceAdmin.register.title': 'Register a withdrawal',
  'kasl.commerceAdmin.register.description':
    'Register a withdrawal that the buyer sent to the seller by phone, email or post. It has the same effect as a request on the site and the refund deadline runs, so register it on the day you receive it.',
  'kasl.commerceAdmin.register.noOrders':
    'You need permission to view the "Orders" menu to find an order. Ask the top administrator for permission.',
  'kasl.commerceAdmin.register.order': 'Order',
  'kasl.commerceAdmin.register.order.help':
    'Find and select the order the buyer withdrew from. Only completed orders can be registered.',
  'kasl.commerceAdmin.register.order.required': 'Select the order.',
  'kasl.commerceAdmin.register.items': 'Items the buyer withdrew from',
  'kasl.commerceAdmin.register.items.why':
    'We ask because the contract for the remaining items stays in effect if the buyer withdrew from only some of them. All items are selected at first. Clear the items the buyer did not withdraw from.',
  'kasl.commerceAdmin.register.items.none':
    'This order has no items left to withdraw from. Select another order.',
  'kasl.commerceAdmin.register.items.notLoaded':
    'The items of the order could not be loaded. Register after the items appear.',
  'kasl.commerceAdmin.register.channel': 'How the buyer notified the seller',
  'kasl.commerceAdmin.register.channel.help':
    'Recorded to check in a dispute whether the buyer withdrew.',
  'kasl.commerceAdmin.register.channel.required': 'Select how the buyer notified the seller.',
  'kasl.commerceAdmin.register.declaredOn.help':
    'The refund deadline is calculated from this date. If it was in writing, enter the date the buyer sent it, not the date it arrived.',
  'kasl.commerceAdmin.register.declaredOn.help.basis.article': 'Article 17(4)',
  'kasl.commerceAdmin.register.declaredOn.help.basis.summary':
    'A withdrawal in writing takes effect on the day the buyer sends it.',
  'kasl.commerceAdmin.register.ground.why':
    'The period for withdrawing and who pays the cost of returning the item depend on the reason.',
  'kasl.commerceAdmin.register.ground.required': 'Select the reason for the withdrawal.',
  'kasl.commerceAdmin.register.knownOn.help':
    'The buyer can withdraw within 30 days from the day they noticed it. Leave it empty if the buyer did not say.',
  'kasl.commerceAdmin.register.knownOn.after':
    'Enter a date on or before the date the buyer withdrew.',
  'kasl.commerceAdmin.register.detail.help': 'Enter what the buyer told the seller.',
  'kasl.commerceAdmin.register.contact': 'Contact for the result',
  'kasl.commerceAdmin.register.contact.help':
    'Enter it only for an order whose record is kept separately because the buyer left, since the result cannot be sent to the kept address. For other orders the result is sent to the email address the buyer entered when ordering.',
  'kasl.commerceAdmin.register.contactEmail.invalid':
    'Enter the email address in the form name@example.com.',
  'kasl.commerceAdmin.register.contactEmail.required':
    'Enter the email address too if you entered a name.',
  'kasl.commerceAdmin.register.submit': 'Register the request',
  'kasl.commerceAdmin.register.back': 'Go to the list without registering',
  'kasl.commerceAdmin.register.done': 'The withdrawal of the buyer was registered.',

  'kasl.commerceAdmin.restore.title': 'Check refunds after the restore from a backup',
  'kasl.commerceAdmin.restore.restTitle': 'Refunds to check after the restore',
  'kasl.commerceAdmin.restore.loadFailed.title':
    'The refunds to check after a restore from a backup could not be loaded',
  'kasl.commerceAdmin.restore.loadFailed.body':
    'If there are refunds to check, an amount that was already refunded could be refunded to the buyer again. Load them again before you make a refund.',
  'kasl.commerceAdmin.restore.loadFailed.retry': 'Load the refunds to check again',
  'kasl.commerceAdmin.restore.notice.title':
    'Refunds that were already made may be missing from this site',
  'kasl.commerceAdmin.restore.source.REPLAY':
    'The server operator restored this site from a backup.',
  'kasl.commerceAdmin.restore.source.MARK':
    'The site appears to have been restored from a backup or moved to another server.',
  'kasl.commerceAdmin.restore.source.PROVIDER':
    'The site appears to have been restored from a backup or moved to another server. The payment service provider has transactions that are not recorded on this site.',
  'kasl.commerceAdmin.restore.why':
    'Refunds that the seller made and withdrawals that buyers requested after the backup may not be recorded on this site.',
  'kasl.commerceAdmin.restore.operator':
    'Tell the server operator before you complete the check. A task that must be run on the server after a restore may have been missed.',
  'kasl.commerceAdmin.restore.detectedAt': 'Restore detected at',
  'kasl.commerceAdmin.restore.logUntil': 'Records applied again after the restore',
  'kasl.commerceAdmin.restore.logUntil.value': 'Records up to {time} were applied again',
  'kasl.commerceAdmin.restore.logUntil.none': 'No records were applied again',
  'kasl.commerceAdmin.restore.releasedAt': 'Refund check completed at',
  'kasl.commerceAdmin.restore.matched': 'Refunds confirmed as made before the restore',
  'kasl.commerceAdmin.restore.matched.value':
    '{count}. They were not requested again from the payment service provider.',
  'kasl.commerceAdmin.restore.stopped': 'Refunds not requested because they may be the same refund',
  'kasl.commerceAdmin.restore.stopped.none': '0',
  'kasl.commerceAdmin.restore.stopped.show': '{count}. Check them in the list of failed refunds',
  'kasl.commerceAdmin.restore.stopped.how':
    'The payment service provider already has a refund, so these were not requested to avoid refunding the buyer twice. Open the order from the list of failed refunds and compare it with the refunds held by the provider. If it is the same refund, select "Confirm as the same refund". If it is a different refund, select "Request the refund again".',
  'kasl.commerceAdmin.restore.steps': 'What to check',
  'kasl.commerceAdmin.restore.step.operator':
    'Ask the server operator whether the site was restored from a backup or only moved and, if it was restored, when the backup was made.',
  'kasl.commerceAdmin.restore.step.compare':
    'Compare the refunds that the seller made to buyers between {from} and {to} with the refund list of this site. Check both the refunds shown in the management screen of the payment service provider and the refunds made directly, such as by bank transfer.',
  'kasl.commerceAdmin.restore.step.compareSinceBackup':
    'Compare the refunds that the seller made to buyers between the time of the backup and {to} with the refund list of this site. Check both the refunds shown in the management screen of the payment service provider and the refunds made directly, such as by bank transfer.',
  'kasl.commerceAdmin.restore.step.withdrawals':
    'If a withdrawal that a buyer requested in the same period is not in the list below, register it again. You can use the sending history of your email service and the inquiries of buyers.',
  'kasl.commerceAdmin.restore.step.twice':
    'Make sure that an amount that was already refunded is not refunded to the buyer again. The payment service provider does not know about refunds made directly, so if one is missing from this site, record it as a direct refund in the order details.',
  'kasl.commerceAdmin.restore.step.moved':
    'If the site was only moved without using a backup, confirm that every refund made and every withdrawal received during the move is shown.',
  'kasl.commerceAdmin.restore.subscriptions':
    'This check is completed when the hold on automatic charges is released on the recurring payments screen. Check the items above before you release the hold.',
  'kasl.commerceAdmin.restore.subscriptions.link': 'See the hold on the recurring payments screen',
  'kasl.commerceAdmin.restore.confirm':
    'I checked all refunds that the seller made in the period above',
  'kasl.commerceAdmin.restore.confirm.help':
    'We ask because an amount that was already refunded could be refunded to the buyer again. Who confirmed it and when is recorded in the audit log.',
  'kasl.commerceAdmin.restore.confirm.required':
    'Check the refunds that the seller made, and then select this.',
  'kasl.commerceAdmin.restore.release': 'Complete the refund check',
  'kasl.commerceAdmin.restore.release.done': 'The refund check after the restore is complete.',
  'kasl.commerceAdmin.restore.noPermission':
    'You do not have permission to complete the check. Tell the person who handles withdrawals and refunds.',
  'kasl.commerceAdmin.restore.unapplied.title': 'Direct refunds not applied to an order',
  'kasl.commerceAdmin.restore.unapplied.body':
    'The seller recorded these as direct refunds after the backup, but they could not be applied to a payment on this site after the restore. The buyer already received these amounts, so make sure that they are not refunded again.',
  'kasl.commerceAdmin.restore.unapplied.attemptRef': 'Order number shown by the provider',
  'kasl.commerceAdmin.restore.unapplied.attemptRef.value':
    'Order number shown by the provider: {number}',
  'kasl.commerceAdmin.restore.unapplied.amount': 'Refunded amount',
  'kasl.commerceAdmin.restore.unapplied.refundedOn': 'Refunded on',
  'kasl.commerceAdmin.restore.unapplied.WAITING': 'Checking the payment',
  'kasl.commerceAdmin.restore.unapplied.WAITING.help':
    'The payment is being checked with the payment service provider. The refund is applied automatically once it is confirmed.',
  'kasl.commerceAdmin.restore.unapplied.NOT_FOUND': 'Payment not found',
  'kasl.commerceAdmin.restore.unapplied.NOT_FOUND.help':
    'This site has no matching payment. Check the payment and its refunds in the management screen of the provider.',
  'kasl.commerceAdmin.restore.unapplied.EXCEEDS': 'More than can be refunded',
  'kasl.commerceAdmin.restore.unapplied.EXCEEDS.help':
    'It is more than the amount left on the payment. The same refund may already be recorded on this site, so check the refund list.',
  'kasl.commerceAdmin.restore.unapplied.action': 'Action',
  'kasl.commerceAdmin.restore.unapplied.check': 'Checked',
  'kasl.commerceAdmin.restore.unapplied.checkOf': 'Refund of order {number}: Checked',
  'kasl.commerceAdmin.restore.unapplied.confirm': 'Confirm that the direct refund was checked',
  'kasl.commerceAdmin.restore.unapplied.confirm.body':
    'Confirm that you compared it with the payments held by the provider and made sure that the refunded amount is not refunded to the buyer again. Continuing removes this refund from the list and cannot be undone. It is not added to the refund list of this site.',
  'kasl.commerceAdmin.restore.unapplied.done': 'The direct refund was recorded as checked.',
  'kasl.commerceAdmin.restore.unapplied.gone':
    'This refund was already checked or applied automatically. The latest content was loaded.',
};
