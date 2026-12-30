import { formatDate, formatNumber } from '../../i18n/format.ts';
import type { MemberExtensionField } from '../types.ts';
import type { useMemberAdminT } from './messages/index.ts';

/** 부가 정보의 값을 관리자에게 보일 글로 바꾼다. 형식은 회원이 입력하는 화면과 같은 정의(`type`)를 따른다 */
export function extensionText(
  field: MemberExtensionField,
  value: unknown,
  locale: string,
  t: ReturnType<typeof useMemberAdminT>,
): string {
  if (value === null || value === undefined || value === '') return t('kasl.members.none');
  if (typeof value === 'boolean') {
    return t(value ? 'kasl.members.extension.yes' : 'kasl.members.extension.no');
  }
  if (typeof value === 'number') return formatNumber(value, locale);
  if (typeof value !== 'string') return JSON.stringify(value);
  if (field.type === 'SELECT') {
    return field.options.find((option) => option.value === value)?.label ?? value;
  }
  // 네 자리 연도가 아닌 날짜는 화면의 날짜 형식으로 바꿀 수 없다: 저장된 글 그대로 보인다
  return field.type === 'DATE' && /^\d{4}-/.test(value) ? formatDate(value, locale) : value;
}
