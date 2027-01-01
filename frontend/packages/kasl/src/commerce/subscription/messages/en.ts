import type { Dictionary } from '../../../i18n/dictionary.ts';
import { enSubscriptionShell } from './en.shell.ts';
import type { koSubscription } from './ko.ts';

export const enSubscription: Dictionary<typeof koSubscription> = {
  ...enSubscriptionShell,
  'kasl.subscription.notFound.title': 'Recurring payment not found',
  'kasl.subscription.notFound.body':
    'The address is wrong or the recurring payment belongs to another member. Check your list of recurring payments.',
  'kasl.subscription.toList': 'Go to recurring payments',
  'kasl.subscription.toDetail': 'View recurring payment details',
  'kasl.subscription.toDetailOf': 'View details of the recurring payment {name}',
  'kasl.subscription.toCancel': 'Cancel the recurring payment',
  'kasl.subscription.toCancelOf': 'Cancel the recurring payment {name}',
  'kasl.subscription.toCancelNow': 'Cancel now and get a refund',
  'kasl.subscription.fromOrders': 'View or cancel recurring payments',

  'kasl.subscription.status.ACTIVE': 'Active',
  'kasl.subscription.status.PAYMENT_FAILED': 'Payment failed',
  'kasl.subscription.status.CANCEL_SCHEDULED': 'Cancellation scheduled',
  'kasl.subscription.status.ENDED': 'Ended',
  'kasl.subscription.field.name': 'Item',
  'kasl.subscription.field.amount': 'Amount',
  'kasl.subscription.field.cycle': 'Payment interval',
  'kasl.subscription.field.period': 'Current period',
  'kasl.subscription.field.lastPeriod': 'Last period',
  'kasl.subscription.field.periodValue': '{from} – {to}',
  'kasl.subscription.field.nextCharge': 'Next payment date',
  'kasl.subscription.field.nextChargeValue': '{date}, KRW {amount}',
  'kasl.subscription.field.awaitingConsent': 'Charged after you agree to the change of the amount',
  'kasl.subscription.field.notScheduled': 'No payment is scheduled at the moment',
  'kasl.subscription.field.noCharge': 'No more payments',
  'kasl.subscription.field.retry': 'Next attempt',
  'kasl.subscription.field.endsOn': 'Ends on',
  'kasl.subscription.field.endedAt': 'Ended at',
  'kasl.subscription.field.method': 'Payment method',
  'kasl.subscription.method.unnamed': 'The payment method the buyer registered',
  'kasl.subscription.endReason.BUYER_PERIOD_END':
    'It ended at the end of the period, as the buyer scheduled.',
  'kasl.subscription.endReason.BUYER_REFUND': 'The buyer cancelled it immediately.',
  'kasl.subscription.endReason.SELLER': 'The seller cancelled the recurring payment.',
  'kasl.subscription.endReason.PAYMENT_FAILED':
    'It ended because the payment failed several times. The seller does not charge for the unpaid cycle.',
  'kasl.subscription.endReason.NO_CONSENT':
    'It ended because the buyer did not agree to the change of the amount.',
  'kasl.subscription.endReason.MEMBER_LEFT': 'It ended because the buyer closed the account.',
  'kasl.subscription.endReason.WITHDRAWAL':
    'It ended because the seller accepted the withdrawal of the buyer. The refund is shown in the order details.',

  'kasl.subscription.terms.first': 'Amount paid this time',
  'kasl.subscription.terms.regular': 'Amount paid from the next cycle',
  'kasl.subscription.terms.afterIntro': 'Amount paid after the first {count} cycle(s)',
  'kasl.subscription.terms.nextCharge': 'Next payment if you start today',
  'kasl.subscription.terms.nextChargeValue': '{date}, KRW {amount}',
  'kasl.subscription.terms.free': 'Free period',
  'kasl.subscription.terms.freeValue': 'Nothing to pay for the first {count} cycle(s)',
  'kasl.subscription.terms.firstCharge': 'First payment date if you start today',
  'kasl.subscription.terms.regularCharge': 'First payment date of the regular amount',
  'kasl.subscription.terms.auto':
    'From the next payment date, the payment method the buyer registers is charged automatically in every cycle.',
  'kasl.subscription.terms.intro.KEEP_PRICE':
    'Before the first {count} cycle(s) end, the seller asks the buyer to agree to the regular amount. If the buyer does not agree, the previous amount continues to apply.',
  'kasl.subscription.terms.intro.END':
    'Before the first {count} cycle(s) end, the seller asks the buyer to agree to the regular amount. If the buyer does not agree, there are no more payments and the recurring payment ends.',
  'kasl.subscription.terms.cancel.both':
    'The buyer can cancel at any time under “Recurring payments” in “Order history”. The buyer chooses either to end it when the paid period ends, or to end it immediately and be refunded for the unused period. After cancelling, nothing more is charged.',
  'kasl.subscription.terms.cancel.refund':
    'The buyer can cancel at any time under “Recurring payments” in “Order history”. It ends immediately and the seller refunds the amount for the unused period. After cancelling, nothing more is charged.',
  'kasl.subscription.confirm.lead':
    'Check that your order is correct. You are not charged before you register a payment method.',
  'kasl.subscription.confirm.pay': 'Register a payment method and pay KRW {amount}',
  'kasl.subscription.confirm.payFree': 'Register a payment method and start',
  'kasl.subscription.confirm.payHelp':
    'This takes you to the window of the payment service provider for registering a payment method. After you register it, this amount is charged and you return to this site.',
  'kasl.subscription.confirm.payFreeHelp':
    'This takes you to the window of the payment service provider for registering a payment method. After you register it, you return to this site. Nothing is charged this time.',
  'kasl.subscription.leaving': 'Going to the window for registering a payment method.',

  'kasl.subscription.result.title': 'The payment method was not registered',
  'kasl.subscription.result.REJECTED':
    'The card company did not approve the registration of the payment method.',
  'kasl.subscription.result.BUYER_CANCELLED':
    'The buyer cancelled the registration in the registration window.',
  'kasl.subscription.result.WINDOW_EXPIRED':
    'The time to register in the registration window ran out.',
  'kasl.subscription.result.PROVIDER_ERROR':
    'The payment method was not registered because of an error at the payment service provider.',
  'kasl.subscription.result.OTHER': 'The registration of the payment method was not completed.',
  // Shown after the buyer closed the registration window
  'kasl.subscription.closed':
    'You cancelled the registration of the payment method. Nothing was charged.',
  'kasl.subscription.closed.again':
    'To register again, check the details below and press [{button}].',
  'kasl.subscription.closed.change':
    'You cancelled the registration of the payment method. Nothing was charged this time.',
  'kasl.subscription.closed.changeAgain': 'To register again, press [{button}] below.',
  'kasl.subscription.closed.consent':
    'To agree to the price change, open the request below and continue from there.',
  'kasl.subscription.result.unchanged':
    'The payment method you registered before continues to be used.',

  'kasl.subscription.list.empty': 'You have no active or ended recurring payments.',
  'kasl.subscription.list.name': '“{name}”',
  'kasl.subscription.list.sameName': '“{name}” (period from {from})',
  'kasl.subscription.list.sameNameAndStart': '“{name}” (period from {from}, no. {id})',
  'kasl.subscription.list.consent': 'The seller asked you to agree to a change of the amount',

  'kasl.subscription.detail.actions': 'Change the recurring payment',
  'kasl.subscription.failed.title': 'The payment for this cycle failed',
  'kasl.subscription.failed.body':
    'If the buyer changes the payment method, the payment is attempted again immediately. Otherwise it is attempted again on {date}. If it keeps failing, the recurring payment ends.',
  'kasl.subscription.failed.noRetry':
    'If the buyer changes the payment method, the payment is attempted again immediately. If it keeps failing, the recurring payment ends.',
  'kasl.subscription.scheduled.title': 'The cancellation is scheduled for {date}',
  'kasl.subscription.scheduled.body':
    'You can use it until that date and nothing more is charged. You can undo the scheduled cancellation until that date.',
  'kasl.subscription.undo': 'Undo the scheduled cancellation',
  'kasl.subscription.undo.help':
    'If you select “Undo the scheduled cancellation”, the recurring payment continues and is charged automatically again when the next period starts.',
  'kasl.subscription.undo.done':
    'The scheduled cancellation was undone. You are charged automatically again from the next payment date.',
  'kasl.subscription.method.change': 'Change the payment method',
  'kasl.subscription.method.help':
    '“Change the payment method” takes you to the window of the payment service provider for registering a payment method. After you register it, the new method is used from the next payment and the seller discards the previous one.',
  'kasl.subscription.consent.title':
    'The seller asked the buyer to agree to a change of the amount',
  'kasl.subscription.consent.waiting.title': 'Nothing was charged because your consent is pending',
  'kasl.subscription.consent.waiting.body':
    'The discounted or free period ended and the date to charge the regular amount of KRW {next} ({date}) has passed. If you agree, it is charged on the day you agree.',
  'kasl.subscription.consent.body':
    'The amount would change from KRW {current} to KRW {next} from the cycle charged on {date}.',
  'kasl.subscription.consent.link': 'Review the change and respond',
  'kasl.subscription.consent.linkOf': 'Review the change for {name} and respond',
  'kasl.subscription.consent.view': 'View the change of the amount',
  'kasl.subscription.consent.consented':
    'The buyer agreed to the change of the amount. KRW {next} is charged from the cycle on {date}.',
  'kasl.subscription.consent.declined':
    'The buyer answered that they do not agree to the change of the amount.',
  'kasl.subscription.cycles.title': 'Payments by cycle',
  'kasl.subscription.cycles.row': 'Cycle {count}, order {number}',
  'kasl.subscription.cycles.paid': 'KRW {amount}, paid on {date}',
  'kasl.subscription.cycles.free': 'Nothing to pay',
  'kasl.subscription.cycles.unpaid': 'KRW {amount}, not paid',

  'kasl.subscription.cancel.lead':
    'Select one of the ways to cancel. It is processed immediately. You are not asked for a reason.',
  'kasl.subscription.cancel.leadOne':
    'Select the button below to cancel immediately. You are not asked for a reason.',
  'kasl.subscription.cancel.options': 'Ways to cancel',
  'kasl.subscription.cancel.PERIOD_END.title': 'End when the period ends',
  'kasl.subscription.cancel.PERIOD_END.body':
    'You can keep using it until the end date and nothing more is charged. The amount for this period is not refunded.',
  'kasl.subscription.cancel.PERIOD_END.submit': 'Cancel at period end',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.title': 'End now',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.body':
    'It ends today, you can no longer use it, and nothing more is charged. The seller refunds the amount for the unused period to the payment method you used within 3 business days from today.',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.noRefund':
    'It ends today, you can no longer use it, and nothing more is charged. There is nothing to refund.',
  'kasl.subscription.cancel.IMMEDIATE_REFUND.submit': 'Cancel now',
  'kasl.subscription.cancel.endsOn': 'End date',
  'kasl.subscription.cancel.refund': 'Refund',
  'kasl.subscription.cancel.calculation': 'How the refund for ending now is calculated',
  'kasl.subscription.cancel.calculation.body':
    'The amount for the days used and any amount already refunded are deducted from the amount paid. This is the refund if you cancel today. It depends on the day you cancel.',
  'kasl.subscription.cancel.calculation.unpaid':
    'Nothing was paid for this period, so there is nothing to refund.',
  'kasl.subscription.cancel.calculation.paid': 'Amount paid for this period',
  'kasl.subscription.cancel.calculation.days': 'Days used',
  'kasl.subscription.cancel.calculation.daysValue': '{used} of {period} days',
  'kasl.subscription.cancel.calculation.day': 'The day of cancellation',
  'kasl.subscription.cancel.calculation.day.used': 'Counted as a day used',
  'kasl.subscription.cancel.calculation.day.unused': 'Not counted as a day used',
  'kasl.subscription.cancel.calculation.refunded': 'Already refunded',
  'kasl.subscription.cancel.calculation.rounding': 'Fractions of KRW 1',
  'kasl.subscription.cancel.calculation.rounding.up': 'Rounded up',
  'kasl.subscription.cancel.calculation.rounding.down': 'Rounded down',
  'kasl.subscription.cancel.undecided':
    'The seller has not chosen how to calculate the refund yet. It is calculated in the way that refunds more to the buyer.',
  'kasl.subscription.cancel.back': 'Go to the details without cancelling',
  'kasl.subscription.cancel.changed.title': 'The refund has changed, so nothing was cancelled',
  'kasl.subscription.cancel.changed.days':
    'The date has changed, so the days used increased from {from} to {to}.',
  'kasl.subscription.cancel.changed.other':
    'Since you opened this page, the date has changed or the seller made another refund to you.',
  'kasl.subscription.cancel.changed.body':
    'The refund for ending immediately is now KRW {amount}. The end date, refund and calculation below have been updated. Check them and select “{button}” again.',
  'kasl.subscription.cancel.working': 'Cancelling.',
  'kasl.subscription.cancel.done.PERIOD_END': 'The cancellation is scheduled',
  'kasl.subscription.cancel.done.PERIOD_END.body':
    'You can use it until {date} and nothing more is charged. Until then you can undo the scheduled cancellation in the recurring payment details.',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND': 'The recurring payment was cancelled',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND.body':
    'The seller refunds KRW {amount} to the payment method you used within 3 business days from today. Nothing more is charged.',
  'kasl.subscription.cancel.done.IMMEDIATE_REFUND.noRefund':
    'Nothing more is charged. There is nothing to refund.',
  'kasl.subscription.cancel.done.mail':
    'The details of the cancellation are also sent to the email address of the buyer.',
  'kasl.subscription.cancel.ended.title': 'This recurring payment has already ended',

  'kasl.subscription.price.none.title': 'There is no change of the amount to respond to',
  'kasl.subscription.price.none.body':
    'It has already been applied, or the recurring payment has ended. The current amount is shown in the recurring payment details.',
  'kasl.subscription.price.current': 'Current amount',
  'kasl.subscription.price.next': 'New amount',
  'kasl.subscription.price.appliesOn': 'First payment of the new amount',
  'kasl.subscription.price.respondBy': 'Respond by',
  'kasl.subscription.price.text': 'What the buyer agrees to',
  'kasl.subscription.price.answer': 'Response of the buyer',
  'kasl.subscription.price.consent': 'Agree to the change',
  'kasl.subscription.price.decline': 'Do not agree',
  'kasl.subscription.price.methodRequired':
    '“Agree to the change” takes you to the window of the payment service provider for registering a payment method. You need to register it again to complete your agreement.',
  'kasl.subscription.price.optional':
    'If you close this page without answering, you can still answer until {date}.',
  'kasl.subscription.price.answerFrom': 'You can respond on this page from {date}.',
  'kasl.subscription.price.changed':
    'The change was updated after you opened this page. Read the updated text and respond again. Your response was not recorded.',
  'kasl.subscription.price.done.CONSENTED': 'You agreed to the change of the amount',
  'kasl.subscription.price.done.CONSENTED.body':
    'KRW {next} is charged from the cycle on {date}. You can cancel the recurring payment at any time.',
  'kasl.subscription.price.done.DECLINED': 'You answered that you do not agree to the change',
  'kasl.subscription.price.done.DECLINED.until': 'Until {date}, you can still agree on this page.',
  'kasl.subscription.price.done.DECLINED.KEEP_PRICE':
    'You continue to pay the current amount of KRW {current}.',
  'kasl.subscription.price.done.DECLINED.END':
    'Nothing more is charged from {date}, and the recurring payment ends when the current period ends.',
};
