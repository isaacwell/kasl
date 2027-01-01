import type { Dictionary } from '../../../../i18n/dictionary.ts';
import type { koSubscriptionAdmin } from './ko.ts';

export const enSubscriptionAdmin: Dictionary<typeof koSubscriptionAdmin> = {
  'kasl.subscriptionAdmin.list.title': 'Recurring payments',
  'kasl.subscriptionAdmin.list.menuHint':
    'Check and cancel recurring payments, announce changes of the amount',
  'kasl.subscriptionAdmin.list.description':
    'Check and cancel the recurring payments of buyers. Email addresses of buyers are partly masked.',
  'kasl.subscriptionAdmin.list.form': 'Recurring payment search conditions',
  'kasl.subscriptionAdmin.list.search.help': 'Enter part of the first order number.',
  'kasl.subscriptionAdmin.list.caption': 'Recurring payments',
  'kasl.subscriptionAdmin.list.summary': '{total} in total, most recently started first.',
  'kasl.subscriptionAdmin.changes.summary': '{total} in total, most recently announced first.',
  'kasl.subscriptionAdmin.list.empty': 'There are no recurring payments.',
  'kasl.subscriptionAdmin.filter.ALL': 'All recurring payments',
  'kasl.subscriptionAdmin.filter.ACTIVE': 'Active',
  'kasl.subscriptionAdmin.filter.PAYMENT_FAILED': 'Payment failed',
  'kasl.subscriptionAdmin.filter.CANCEL_SCHEDULED': 'Cancellation scheduled',
  'kasl.subscriptionAdmin.filter.ENDED': 'Ended',
  'kasl.subscriptionAdmin.filter.CONSENT_REQUEST_FAILED': 'Consent request not sent',
  'kasl.subscriptionAdmin.filter.RESTORE_REVIEW': 'Payment check needed',
  'kasl.subscriptionAdmin.filter.REFUND_CHECK': 'Refund check needed',
  'kasl.subscriptionAdmin.status.ACTIVE': 'Active',
  'kasl.subscriptionAdmin.status.PAYMENT_FAILED': 'Payment failed',
  'kasl.subscriptionAdmin.status.CANCEL_SCHEDULED': 'Cancellation scheduled',
  'kasl.subscriptionAdmin.status.ENDED': 'Ended',
  'kasl.subscriptionAdmin.field.firstOrder': 'First order number',
  'kasl.subscriptionAdmin.field.amount': 'Amount',
  'kasl.subscriptionAdmin.field.next': 'What happens next',
  'kasl.subscriptionAdmin.next.charge': '{amount} charged on {date}',
  'kasl.subscriptionAdmin.next.none': 'No payment scheduled',
  'kasl.subscriptionAdmin.next.review': 'Not charged until checked',
  'kasl.subscriptionAdmin.next.retry': 'Charged again on {date}',
  'kasl.subscriptionAdmin.next.end': 'Ends on {date}',
  'kasl.subscriptionAdmin.failures': 'Failed {count} time(s)',

  'kasl.subscriptionAdmin.detail.title': 'Recurring payment details',
  'kasl.subscriptionAdmin.detail.heading': 'Recurring payment {name}',
  'kasl.subscriptionAdmin.detail.notFound': 'Recurring payment not found',
  'kasl.subscriptionAdmin.detail.notFound.body':
    'The address is wrong, or the recurring payment was deleted after its retention period.',
  'kasl.subscriptionAdmin.detail.section': 'Recurring payment information',
  'kasl.subscriptionAdmin.detail.actions': 'Process the recurring payment',
  'kasl.subscriptionAdmin.detail.noPermission':
    'You do not have permission to process it. You can only view it.',
  'kasl.subscriptionAdmin.detail.noActions':
    'This recurring payment has ended, so there is nothing to process.',
  'kasl.subscriptionAdmin.detail.onlyChecks':
    'This recurring payment has ended. Only the checks above can be processed.',
  'kasl.subscriptionAdmin.detail.held.body':
    'This recurring payment is not charged until the hold is released, even after the payment date. See the reason and release the hold in the list of recurring payments.',
  'kasl.subscriptionAdmin.detail.held.link': 'Reason for the hold and how to release it',
  'kasl.subscriptionAdmin.detail.inquiry.title':
    'The payment is postponed because the payment service provider could not be reached',
  'kasl.subscriptionAdmin.detail.inquiry.body':
    'Since {time}, it could not be confirmed whether the next cycle was already paid. The provider did not decline the payment. To avoid charging twice, the provider is asked again every hour and the payment is made after that. If this lasts more than a day, tell the server operator.',
  'kasl.subscriptionAdmin.detail.inquiry.bodyScheduled':
    'Since {time}, it could not be confirmed whether the next cycle was already paid, so ending this recurring payment, which the buyer scheduled to cancel, is postponed. The provider is asked again every hour and nothing is charged. If this lasts more than a day, tell the server operator.',
  'kasl.subscriptionAdmin.detail.cycle': 'Current cycle',
  'kasl.subscriptionAdmin.detail.intro': 'Discounted or free period',
  'kasl.subscriptionAdmin.detail.introValue': 'First {count} cycle(s), then {amount}',
  'kasl.subscriptionAdmin.detail.introWithout': 'If the buyer does not agree to the regular amount',
  'kasl.subscriptionAdmin.withoutConsent.KEEP_PRICE': 'Keep charging the current amount',
  'kasl.subscriptionAdmin.withoutConsent.END': 'Stop charging and end',
  'kasl.subscriptionAdmin.detail.method.none': 'No registered payment method',
  'kasl.subscriptionAdmin.detail.endReason': 'Reason it ended',
  'kasl.subscriptionAdmin.detail.cancelChoice': 'How it was cancelled',
  'kasl.subscriptionAdmin.detail.cancelChoice.PERIOD_END': 'End when the paid period ends',
  'kasl.subscriptionAdmin.detail.cancelChoice.IMMEDIATE_REFUND':
    'End immediately and refund the unused period',
  'kasl.subscriptionAdmin.detail.cancelledBy': 'Cancellation requested at',
  'kasl.subscriptionAdmin.detail.cancelReason': 'Reason the seller cancelled it',
  'kasl.subscriptionAdmin.detail.failed.title': 'The payment of the buyer failed',
  'kasl.subscriptionAdmin.detail.failed.body':
    'It failed {count} time(s). The buyer was notified and it is attempted again on {date}. If the buyer changes the payment method, it is attempted again immediately.',
  'kasl.subscriptionAdmin.detail.failed.noRetry':
    'It failed {count} time(s). If the buyer changes the payment method, it is attempted again immediately.',
  'kasl.subscriptionAdmin.detail.failed.stopped':
    'It failed {count} times. It is not charged again for now for the reason also shown on this page.',
  'kasl.subscriptionAdmin.detail.waiting.title':
    'Nothing was charged because the consent of the buyer is pending',
  'kasl.subscriptionAdmin.detail.waiting.body':
    'The discounted or free period ended, but the buyer has not responded to the regular amount. If the buyer agrees, it is charged on that day. The {days} days to respond start on the day the email asking for consent is sent.',
  'kasl.subscriptionAdmin.detail.requestFailed.title':
    'The email asking the buyer for consent could not be sent',
  'kasl.subscriptionAdmin.detail.requestFailed.body':
    'Sending failed at {time}. It is sent again automatically once a day. The {days} days to respond start on the day it is sent. Check the contact details of the buyer in the first order and tell the buyer by phone or another way to respond on the recurring payment page.',
  'kasl.subscriptionAdmin.detail.revoke.title':
    'The identifier of an unused payment method could not be discarded',
  'kasl.subscriptionAdmin.detail.revoke.body':
    'It is attempted again automatically. If it keeps failing, discard it in the management screen of the payment service provider.',
  'kasl.subscriptionAdmin.cycles.title': 'Payments by cycle',
  'kasl.subscriptionAdmin.cycles.number': 'Cycle',
  'kasl.subscriptionAdmin.cycles.order': 'Order number',
  'kasl.subscriptionAdmin.cycles.paidAt': 'Paid at',
  'kasl.subscriptionAdmin.consents.title': 'Changes of the amount and consent of the buyer',
  'kasl.subscriptionAdmin.consents.empty': 'There are no changes of the amount.',
  'kasl.subscriptionAdmin.consents.appliesOn': 'Applies from',
  'kasl.subscriptionAdmin.consents.appliesValue': 'Cycle {count} ({date})',
  'kasl.subscriptionAdmin.consents.postponed':
    'Moved from {date} as first announced: fewer than {days} days remained between the request for consent and the payment date, so that cycle is charged at the previous amount.',
  'kasl.subscriptionAdmin.consents.kind': 'Reason for the change',
  'kasl.subscriptionAdmin.consents.kind.intro': 'The discounted or free period ends',
  'kasl.subscriptionAdmin.consents.kind.announced': 'Announced by the seller',
  'kasl.subscriptionAdmin.consents.amount': 'New amount',
  'kasl.subscriptionAdmin.consents.status': 'Response of the buyer',
  'kasl.subscriptionAdmin.consents.requestFailed':
    'The email asking for consent could not be sent at {time}',
  'kasl.subscriptionAdmin.consents.respondedAt': 'Responded at',
  'kasl.subscriptionAdmin.consent.PENDING': 'No response',
  'kasl.subscriptionAdmin.consent.CONSENTED': 'Agreed',
  'kasl.subscriptionAdmin.consent.DECLINED': 'Did not agree',
  'kasl.subscriptionAdmin.consent.LAPSED': 'Deadline passed without a response',
  'kasl.subscriptionAdmin.consent.NOT_REQUIRED': 'Consent not required (lower amount)',

  'kasl.subscriptionAdmin.cancel': 'Cancel the recurring payment',
  'kasl.subscriptionAdmin.cancel.body':
    'The seller ends the recurring payment of the buyer today. {amount} for the unused period is refunded to the payment method of the buyer, and the buyer is notified by email. This cannot be undone.',
  'kasl.subscriptionAdmin.cancel.bodyNoRefund':
    'The seller ends the recurring payment of the buyer today and notifies the buyer by email. There is nothing to refund. This cannot be undone.',
  'kasl.subscriptionAdmin.cancel.reasonHelp':
    'The reason is recorded so that you can answer questions from the buyer and check the grounds later. It is not shown to the buyer.',
  'kasl.subscriptionAdmin.cancel.done':
    'The recurring payment of the buyer was cancelled. The result of the refund is shown in the order details of that cycle.',

  'kasl.subscriptionAdmin.development.title': 'Actions shown only in the development environment',
  'kasl.subscriptionAdmin.development.body':
    'Check the behaviour without waiting for the payment or notice date. This section does not exist in the production environment.',
  'kasl.subscriptionAdmin.development.charge': 'Charge the next cycle now',
  'kasl.subscriptionAdmin.development.charge.done':
    'The payment of the next cycle was requested. The result is shown in the payments by cycle.',
  'kasl.subscriptionAdmin.development.notices': 'Send the notices to the buyer now',
  'kasl.subscriptionAdmin.development.notices.done':
    'Requested to send the buyer the notices that can be sent now: the request to agree to a price change, the notice before the payment and the notice of the end date.',
  'kasl.subscriptionAdmin.development.advance': 'Move the dates earlier',
  'kasl.subscriptionAdmin.development.advance.days': 'Number of days to move',
  'kasl.subscriptionAdmin.development.advance.unit': 'days',
  'kasl.subscriptionAdmin.development.advance.required': 'Enter the number of days to move.',
  'kasl.subscriptionAdmin.development.advance.help':
    'Moves the current period, the next payment date and the effective date of any price change that the buyer has not agreed to, as if the recurring payment had started that many days earlier. The payment date cannot be moved to before today.',
  'kasl.subscriptionAdmin.development.advance.more':
    'The buyer can agree to or decline a price increase from {days} days before the first payment at the new price. If fewer than {min} days are left when the seller asks the buyer to agree, the increase moves to the next cycle, so leave at least {min} days before the first payment. Months differ in length, so the payment date may move by a few days more or less than the number you enter.',
  'kasl.subscriptionAdmin.development.advance.done':
    'The dates of the recurring payment were moved earlier.',
  'kasl.subscriptionAdmin.development.advance.doneNext':
    'The dates of the recurring payment were moved earlier. The next payment date is {date}.',

  'kasl.subscriptionAdmin.changes.title': 'Announced changes of the amount',
  'kasl.subscriptionAdmin.changes.description':
    'Changes of the amount announced by the seller and the consent of buyers. An increase the buyer did not agree to is not applied.',
  'kasl.subscriptionAdmin.changes.caption': 'Announced changes of the amount',
  'kasl.subscriptionAdmin.changes.empty': 'No changes of the amount have been announced.',
  'kasl.subscriptionAdmin.changes.announcedAt': 'Announced at',
  'kasl.subscriptionAdmin.changes.effectiveOn': 'Applies from',
  'kasl.subscriptionAdmin.changes.withoutConsent': 'Without consent',
  'kasl.subscriptionAdmin.changes.targets': 'Targets',
  'kasl.subscriptionAdmin.changes.targetsValue': '{count} recurring payment(s)',
  'kasl.subscriptionAdmin.changes.targetsItem':
    '{count} recurring payment(s) of the item reference {reference}',
  'kasl.subscriptionAdmin.changes.answers': 'Responses of buyers',
  'kasl.subscriptionAdmin.changes.answersValue':
    'Agreed: {consented}, did not agree: {declined}, no response: {pending}, deadline passed: {lapsed}',
  'kasl.subscriptionAdmin.changes.reason': 'Reason told to buyers',

  'kasl.subscriptionAdmin.announce.title': 'Announce a change of the amount',
  'kasl.subscriptionAdmin.announce.description':
    'The seller needs the consent of the buyer to raise the amount. After you announce it, an email asking for consent is sent automatically on the day the buyer can start responding. If you lower the amount, the buyer is only notified and no consent is needed.',
  'kasl.subscriptionAdmin.announce.description.basis.article': 'Article 13 (6)',
  'kasl.subscriptionAdmin.announce.description.basis.summary':
    'Before raising the amount of a recurring payment, the seller must obtain the consent of the buyer to the date of the change, the amounts before and after it, and the payment method, and must inform the buyer of the conditions, method, and effect of canceling the increase or the recurring payment.',
  'kasl.subscriptionAdmin.announce.target': 'How to specify the targets',
  'kasl.subscriptionAdmin.announce.target.ids': 'Select recurring payments',
  'kasl.subscriptionAdmin.announce.target.item': 'By item reference',
  'kasl.subscriptionAdmin.announce.target.item.help':
    'It applies to the recurring payments of all buyers of this item.',
  'kasl.subscriptionAdmin.announce.ids': 'Recurring payments to change',
  'kasl.subscriptionAdmin.announce.ids.type': 'Recurring payment',
  'kasl.subscriptionAdmin.announce.ids.help':
    'Search by the first order number. Recurring payments that ended or are scheduled to be cancelled are excluded even if selected.',
  'kasl.subscriptionAdmin.announce.ids.required': 'Select the recurring payments to change.',
  'kasl.subscriptionAdmin.announce.item': 'Item reference',
  'kasl.subscriptionAdmin.announce.item.help':
    'The value the site uses to identify the item. If you do not know it, specify the targets with “Select recurring payments” instead.',
  'kasl.subscriptionAdmin.announce.item.required': 'Enter the item reference.',
  'kasl.subscriptionAdmin.announce.amount': 'New amount',
  'kasl.subscriptionAdmin.announce.amount.help': 'Enter the total amount charged per cycle.',
  'kasl.subscriptionAdmin.announce.effectiveOn': 'Applies from',
  'kasl.subscriptionAdmin.announce.effectiveOn.help':
    'It applies from the first cycle of each buyer charged on or after this date. Buyers can respond from {days} days before the payment date of that cycle, so choose a date at least {days} days ahead.',
  'kasl.subscriptionAdmin.announce.effectiveOn.more':
    'For an increase, if fewer than {min} days remain between the day the buyer is asked for consent and the payment date, that cycle is charged at the previous amount and the increase applies from the next cycle. Select [Review the announcement] to see how many recurring payments this affects.',
  'kasl.subscriptionAdmin.announce.effectiveOn.past': 'Enter a date from today onwards.',
  'kasl.subscriptionAdmin.announce.withoutConsent': 'If the buyer does not agree to the increase',
  'kasl.subscriptionAdmin.announce.withoutConsent.why':
    'The buyer needs to know this result before agreeing, so it is shown when consent is requested.',
  'kasl.subscriptionAdmin.announce.withoutConsent.required':
    'Select what happens if the buyer does not agree.',
  'kasl.subscriptionAdmin.announce.reason': 'Reason to tell the buyer',
  'kasl.subscriptionAdmin.announce.reason.help':
    'What you enter is shown as is on the consent page and in the email.',
  'kasl.subscriptionAdmin.announce.reason.required': 'Enter the reason to tell the buyer.',
  'kasl.subscriptionAdmin.announce.submit': 'Announce the change',
  'kasl.subscriptionAdmin.announce.back': 'Go to the list without announcing',
  'kasl.subscriptionAdmin.announce.done':
    'The change of the amount was announced for {count} recurring payment(s).',

  'kasl.subscriptionAdmin.announce.check': 'Review the announcement',
  'kasl.subscriptionAdmin.confirm.title': 'Review the announcement',
  'kasl.subscriptionAdmin.confirm.body':
    'The buyers below will receive an email. After you announce the change, you cannot cancel or edit it on this page.',
  'kasl.subscriptionAdmin.confirm.back': 'Edit what you entered',
  'kasl.subscriptionAdmin.confirm.changed':
    'The change was not announced because the recurring payments it applies to changed while you were reviewing. It now applies to {count} recurring payment(s). Review it again.',
  'kasl.subscriptionAdmin.confirm.excluded': 'Recurring payments left out',
  'kasl.subscriptionAdmin.confirm.excluded.ended': 'Already ended: {count}',
  'kasl.subscriptionAdmin.confirm.excluded.cancelScheduled': 'Cancellation scheduled: {count}',
  'kasl.subscriptionAdmin.confirm.excluded.sameAmount': 'Already at the new amount: {count}',
  'kasl.subscriptionAdmin.confirm.mails': 'Emails to buyers',
  'kasl.subscriptionAdmin.confirm.mails.consent':
    '{count} email(s) asking for consent, sent on the day each buyer can first respond.',
  'kasl.subscriptionAdmin.confirm.mails.lowered':
    '{count} email(s) about the lower amount, sent as soon as you announce the change.',
  'kasl.subscriptionAdmin.confirm.withoutConsent':
    'If the buyer does not agree or does not respond',
  'kasl.subscriptionAdmin.confirm.groups': 'Products, amounts and start dates',
  'kasl.subscriptionAdmin.confirm.group':
    '{name}, {count} recurring payment(s): changes from {before} to {after}, starting with the payment on {from}.',
  'kasl.subscriptionAdmin.confirm.groupRange':
    '{name}, {count} recurring payment(s): changes from {before} to {after}, starting with each buyer’s payment between {from} and {to}.',
  'kasl.subscriptionAdmin.confirm.postponed':
    'For {count} of these, the buyer would have less than {min} days to respond, so the increase starts with a later payment than the one on the date you set.',

  'kasl.subscriptionAdmin.settings.title': 'Refund when a recurring payment is ended immediately',
  'kasl.subscriptionAdmin.settings.body':
    'Both must be selected before recurring payment orders can be accepted in the production environment. The selection applies from the next cancellation.',
  'kasl.subscriptionAdmin.settings.required': 'Select one.',
  'kasl.subscriptionAdmin.settings.saved': 'The way to calculate the refund was saved at {time}.',
  'kasl.subscriptionAdmin.settings.example': 'Example refunds for each selection',
  'kasl.subscriptionAdmin.settings.example.lead':
    'KRW 9,900 was paid for the period from January 1 to January 31, and it was cancelled on January 11.',
  'kasl.subscriptionAdmin.settings.example.day': 'The day of cancellation',
  'kasl.subscriptionAdmin.settings.example.days': 'Days used',
  'kasl.subscriptionAdmin.settings.example.daysValue': '{count} of 31 days',
  'kasl.subscriptionAdmin.settings.example.rounding': 'Fractions of KRW 1',
  'kasl.subscriptionAdmin.settings.example.refund': 'Refund to the buyer',
  'kasl.subscriptionAdmin.settings.example.USED': 'Counted as a day used',
  'kasl.subscriptionAdmin.settings.example.UNUSED': 'Not counted as a day used',
  'kasl.subscriptionAdmin.settings.example.UP': 'Rounded up',
  'kasl.subscriptionAdmin.settings.example.DOWN': 'Rounded down',
  'kasl.subscriptionAdmin.settings.example.chosen':
    'Current selection: the refund to the buyer is {amount}.',
  'kasl.subscriptionAdmin.settings.example.undecided':
    'When both are selected, the refund in this case is shown here.',

  'kasl.subscriptionAdmin.hold.title': 'Hold on automatic payments',
  'kasl.subscriptionAdmin.hold.releasedTitle': 'Recurring payments to check after the restore',
  'kasl.subscriptionAdmin.hold.loadFailed.title':
    'It could not be confirmed whether automatic payments are on hold',
  'kasl.subscriptionAdmin.hold.loadFailed.body':
    'While they are on hold, recurring payments are not charged even after the payment date.',
  'kasl.subscriptionAdmin.hold.loadFailed.retry': 'Check the hold again',
  'kasl.subscriptionAdmin.hold.notice.title': 'Automatic charges of recurring payments are on hold',
  'kasl.subscriptionAdmin.hold.source.REPLAY':
    'The server operator restored this site from a backup.',
  'kasl.subscriptionAdmin.hold.source.MARK':
    'It appears that this site was restored from a backup or moved to another server.',
  'kasl.subscriptionAdmin.hold.source.PROVIDER':
    'It appears that this site was restored from a backup or moved to another server. The payment service provider has a recurring payment that is not in the record of this site.',
  'kasl.subscriptionAdmin.hold.why':
    'Cancellations that buyers made after the backup may be missing from this site, so payments are on hold to avoid charging buyers who canceled.',
  'kasl.subscriptionAdmin.hold.operator':
    'Tell the server operator before you release the hold. Work that must be run on the server after a restore may have been missed.',
  'kasl.subscriptionAdmin.hold.count': '{count}',
  'kasl.subscriptionAdmin.hold.detectedAt': 'Hold started at',
  'kasl.subscriptionAdmin.hold.releasedAt': 'Hold released at',
  'kasl.subscriptionAdmin.hold.logUntil':
    'Cancellations and payment method changes applied again after the restore',
  'kasl.subscriptionAdmin.hold.logUntil.value': 'Records up to {time} were applied again',
  'kasl.subscriptionAdmin.hold.logUntil.none': 'No records were applied again',
  'kasl.subscriptionAdmin.hold.adopted': 'Cycles confirmed as already paid and recorded',
  'kasl.subscriptionAdmin.hold.waiting':
    'Recurring payments past the payment date, waiting for the release',
  'kasl.subscriptionAdmin.hold.reviews': 'Recurring payments with a provider payment to check',
  'kasl.subscriptionAdmin.hold.refundChecks': 'Recurring payments with a refund to check',
  'kasl.subscriptionAdmin.hold.show.RESTORE_REVIEW':
    'Show only the {count} with a payment to check',
  'kasl.subscriptionAdmin.hold.show.REFUND_CHECK': 'Show only the {count} with a refund to check',
  'kasl.subscriptionAdmin.hold.matchedRefunds': 'Refunds confirmed as made before the restore',
  'kasl.subscriptionAdmin.hold.matchedRefunds.value':
    '{count}. They were not requested again from the payment service provider and are marked in the refund list.',
  'kasl.subscriptionAdmin.hold.unapplied': 'Direct refunds not applied to an order',
  'kasl.subscriptionAdmin.hold.unapplied.value':
    '{count}. Tell the person who handles withdrawals and refunds.',
  'kasl.subscriptionAdmin.hold.unapplied.show':
    '{count}. Check them on the withdrawals and refunds screen',
  'kasl.subscriptionAdmin.hold.scope': 'What happens during the hold',
  'kasl.subscriptionAdmin.hold.scope.stopped': 'Stopped',
  'kasl.subscriptionAdmin.hold.scope.stopped.value':
    'Charging the next cycle, retrying failed payments, and ending automatically because a payment failed or the buyer did not agree to a new amount',
  'kasl.subscriptionAdmin.hold.scope.continued': 'Continued',
  'kasl.subscriptionAdmin.hold.scope.continued.value':
    'New sign-ups and first payments of buyers, cancellations and refunds, ending recurring payments scheduled to be canceled, and confirming cycles that were already paid',
  'kasl.subscriptionAdmin.hold.steps': 'What to check before the release',
  'kasl.subscriptionAdmin.hold.step.operator':
    'Ask the server operator whether the site was restored from a backup or only moved and, if it was restored, when the backup was made.',
  'kasl.subscriptionAdmin.hold.step.cancels':
    'Check whether buyers asked to cancel between {from} and {to}. You can use the sending history of your email service and the inquiries of buyers.',
  'kasl.subscriptionAdmin.hold.step.cancelsSinceBackup':
    'Check whether buyers asked to cancel between the time of the backup and {to}. You can use the sending history of your email service and the inquiries of buyers.',
  'kasl.subscriptionAdmin.hold.step.end':
    'If a recurring payment that a buyer asked to cancel is shown as "Active" or "Payment failed", cancel it on its detail page before you release the hold. Otherwise the buyer who asked to cancel will be charged.',
  'kasl.subscriptionAdmin.hold.step.refunds':
    'Refunds made to buyers in the same period may also be missing from this site. Follow the guidance on the withdrawals and refunds screen so that an amount that was already refunded is not refunded again.',
  'kasl.subscriptionAdmin.hold.step.moved':
    'If the site was only moved without using a backup, confirm that every cancellation received during the move is shown as "Cancellation scheduled" or "Ended", and then release the hold.',
  'kasl.subscriptionAdmin.hold.after': 'Payments after the release',
  'kasl.subscriptionAdmin.hold.after.waiting':
    'Charging the {count} recurring payments past the payment date starts within an hour. The others are charged on their payment dates.',
  'kasl.subscriptionAdmin.hold.after.none':
    'No recurring payments are past the payment date. Each is charged on its payment date.',
  'kasl.subscriptionAdmin.hold.after.review':
    'Recurring payments with a provider payment to check are not charged until the check is done, even after the release.',
  'kasl.subscriptionAdmin.hold.confirm':
    'I checked every cancellation that buyers requested in the period above',
  'kasl.subscriptionAdmin.hold.confirm.help':
    'We ask because releasing the hold without checking may charge buyers who canceled. Who released it and when are recorded in the audit log.',
  'kasl.subscriptionAdmin.hold.confirm.required':
    'Check the cancellations requested by buyers, and then select this.',
  'kasl.subscriptionAdmin.hold.release': 'Release the hold on automatic payments',
  'kasl.subscriptionAdmin.hold.release.done':
    'The hold on automatic payments was released. Charging recurring payments past the payment date starts within an hour.',
  'kasl.subscriptionAdmin.hold.noPermission':
    'You do not have permission to release the hold. Tell the person who handles recurring payments.',

  'kasl.subscriptionAdmin.review.needed': 'Payment check needed',
  'kasl.subscriptionAdmin.review.title': 'Check of payments found at the payment service provider',
  'kasl.subscriptionAdmin.review.reason.AMOUNT_MISMATCH':
    'The amount paid at the payment service provider differs from the record of this site',
  'kasl.subscriptionAdmin.review.reason.REFUNDED':
    'The payment service provider has a refund of the payment for this cycle',
  'kasl.subscriptionAdmin.review.reason.MULTIPLE':
    'The payment service provider has two or more payments for this cycle',
  'kasl.subscriptionAdmin.review.reason.ATTEMPTS_EXHAUSTED':
    'No more payments can be requested for this cycle',
  'kasl.subscriptionAdmin.review.body':
    'After the site was restored from a backup, a payment for cycle {count} that is not in the record of this site was found at the payment service provider. To avoid charging the buyer twice, this recurring payment is not charged until an administrator checks it.',
  'kasl.subscriptionAdmin.review.bodyExhausted':
    'Every attempt allowed for requesting the payment of cycle {count} has been used. This recurring payment is not charged any more.',
  'kasl.subscriptionAdmin.review.expected': 'Amount according to this site',
  'kasl.subscriptionAdmin.review.expected.none':
    'Cannot be calculated (no record of the buyer agreeing to the new amount)',
  'kasl.subscriptionAdmin.review.payments': 'Payments found at the payment service provider',
  'kasl.subscriptionAdmin.review.attemptRef': 'Order number shown by the provider',
  'kasl.subscriptionAdmin.review.providerPaymentId': 'Payment number of the provider',
  'kasl.subscriptionAdmin.review.paid': 'Paid amount',
  'kasl.subscriptionAdmin.review.refunded': 'Refunded amount',
  'kasl.subscriptionAdmin.review.how': 'What to do',
  'kasl.subscriptionAdmin.review.how.charge':
    'To let the buyer continue, refund all of the payments above in the management screen of the payment service provider, and then select [Charge again]. Nothing is charged while a payment remains.',
  'kasl.subscriptionAdmin.review.how.scheduled':
    'The buyer scheduled a cancellation. Refund all of the payments above in the management screen of the payment service provider, and then select [Confirm the refund]. Nothing is charged again.',
  'kasl.subscriptionAdmin.review.how.cancel':
    'To stop the recurring payment, select [Cancel the recurring payment] below. The payments above are not refunded automatically, so refund them in the management screen of the payment service provider.',
  'kasl.subscriptionAdmin.review.how.cancelOnly':
    'Select [Cancel the recurring payment] below, and ask the buyer to sign up again.',
  'kasl.subscriptionAdmin.review.how.ended':
    'This recurring payment has ended and is not charged any more. In the management screen of the payment service provider, check whether any of the payments above must be refunded to the buyer, complete the refunds, and then select [Checked]. If a payment remains at the provider, you are asked to check the refund next. This site does not refund the payments above automatically.',
  'kasl.subscriptionAdmin.review.clear.charge': 'Charge again',
  'kasl.subscriptionAdmin.review.clear.charge.body':
    'The payment service provider is asked whether every payment found has been refunded. If so, this cycle is charged again within an hour to the payment method registered by the buyer. If automatic payments are on hold, it is charged after the hold is released.',
  'kasl.subscriptionAdmin.review.clear.charge.done':
    'The refund was confirmed. This cycle is charged again within an hour. If automatic payments are on hold, it is charged after the hold is released.',
  'kasl.subscriptionAdmin.review.clear.scheduled': 'Confirm the refund',
  'kasl.subscriptionAdmin.review.clear.scheduled.body':
    'The payment service provider is asked whether every payment found has been refunded. The buyer scheduled a cancellation, so nothing is charged again.',
  'kasl.subscriptionAdmin.review.clear.scheduled.done':
    'The refund was confirmed. This recurring payment ends as scheduled.',
  'kasl.subscriptionAdmin.review.clear.ended': 'Checked',
  'kasl.subscriptionAdmin.review.clear.ended.body':
    'The payment service provider is asked whether the payments found still remain. If all were refunded, the check is complete. If any remain, this page asks you to check the refund. This site does not refund the buyer.',
  'kasl.subscriptionAdmin.review.clear.ended.done':
    'The check of the payments found at the payment service provider is complete.',
  'kasl.subscriptionAdmin.review.clear.ended.refundCheck':
    'A payment remains at the payment service provider. Check whether the buyer was refunded.',

  'kasl.subscriptionAdmin.refundCheck.needed': 'Refund check needed',
  'kasl.subscriptionAdmin.refundCheck.title': 'Check of the refund to the buyer',
  'kasl.subscriptionAdmin.refundCheck.notice.title': 'Check whether the seller refunded the buyer',
  'kasl.subscriptionAdmin.refundCheck.notice.body':
    'This recurring payment ended after the backup, so it was ended again during the restore. The amount for the unused period may already have been refunded to the buyer, so no refund was requested automatically.',
  'kasl.subscriptionAdmin.refundCheck.notice.found':
    'This recurring payment has ended, but the payment service provider still has payments that have no order on this site. They may have to be refunded to the buyer. This site did not request a refund automatically.',
  'kasl.subscriptionAdmin.refundCheck.since': 'Refund check needed since',
  'kasl.subscriptionAdmin.refundCheck.order': 'Order of the cycle to refund',
  'kasl.subscriptionAdmin.refundCheck.amount': 'Amount for the unused period',
  'kasl.subscriptionAdmin.refundCheck.how':
    'Check the refunds of the order above in the management screen of the payment service provider. If it was not refunded, request the refund. If it was, record that you confirmed it. The amount may differ from the actual one if a cycle was paid after the backup.',
  'kasl.subscriptionAdmin.refundCheck.howNothing':
    'According to this site, there is nothing to refund to the buyer. Check in the management screen of the payment service provider whether a cycle was paid after the backup, and then select [Checked].',
  'kasl.subscriptionAdmin.refundCheck.howFound':
    'The orders recorded on this site have nothing to refund to the buyer. Check the payments found, and then select [Checked].',
  'kasl.subscriptionAdmin.refundCheck.found.refund':
    'If any of the payments found at the payment service provider must be refunded to the buyer, first refund them in the management screen of the provider. They have no order on this site, so they cannot be refunded here.',
  'kasl.subscriptionAdmin.refundCheck.found.first':
    'This does not include the payments found at the payment service provider. First confirm that the necessary refunds were completed in the management screen of the provider.',
  'kasl.subscriptionAdmin.refundCheck.request': 'Request a refund to the buyer',
  'kasl.subscriptionAdmin.refundCheck.request.body':
    'The payment service provider is asked to refund {amount} to the payment method of the buyer. If the provider already has a refund of the same amount, it is not refunded again. A requested refund cannot be canceled.',
  'kasl.subscriptionAdmin.refundCheck.request.done':
    'The refund was requested. The result is shown in the details of the order of that cycle.',
  'kasl.subscriptionAdmin.refundCheck.confirm': 'Confirm that it was already refunded',
  'kasl.subscriptionAdmin.refundCheck.confirm.body':
    'This records that the seller already refunded the buyer. This site does not request the refund of {amount}, and it cannot be requested on this page afterwards.',
  'kasl.subscriptionAdmin.refundCheck.confirmNothing': 'Checked',
  'kasl.subscriptionAdmin.refundCheck.confirmNothing.body':
    'This records that there is nothing to refund to the buyer.',
  'kasl.subscriptionAdmin.refundCheck.confirm.done': 'The refund check was recorded.',
  'kasl.subscriptionAdmin.refundCheck.decision': 'Result of the check',
  'kasl.subscriptionAdmin.refundCheck.decision.REQUESTED': 'A refund to the buyer was requested',
  'kasl.subscriptionAdmin.refundCheck.decision.CONFIRMED': 'Already refunded, or nothing to refund',
  'kasl.subscriptionAdmin.refundCheck.checkedAt': 'Checked at',
};
