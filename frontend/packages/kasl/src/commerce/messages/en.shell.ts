import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koCommerceShell } from './ko.shell.ts';

export const enCommerceShell: Dictionary<typeof koCommerceShell> = {
  'kasl.commerce.list.title': 'Order history',
  'kasl.commerce.detail.title': 'Order details',
  'kasl.commerce.confirm.title': 'Review your order',
  'kasl.commerce.result.title': 'Payment result',
  'kasl.commerce.contract.title': 'Contract document',
  'kasl.commerce.withdrawal.title': 'Withdraw from the contract',
  'kasl.commerce.member.body':
    'Check payment and delivery, open the contract document and withdraw from a contract.',
  'kasl.commerce.member.link': 'View order history',
};
