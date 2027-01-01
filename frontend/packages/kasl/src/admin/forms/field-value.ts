import type { PublicFormFieldType } from '../../api/types.ts';
import { isDateText } from '../../headless/date.ts';
import { formatDate, formatNumber } from '../../i18n/format.ts';
import type { useKaslAdminT } from '../messages/index.ts';

/**
 * 접수의 항목 값을 읽는 글로 바꾼다. 목록과 상세가 함께 쓴다: 예/아니요는 예·아니요, 날짜는 화면의 날짜 표기, 수는 천 단위 쉼표를 넣는다.
 * 선택 항목은 서버가 이미 선택지의 글로 준다. 폼의 항목이 글에서 날짜·수로 바뀌기 전에 받은 접수처럼 값이 그 모양이 아니면 그대로 보인다
 */
export function fieldValueText(
  type: PublicFormFieldType | null,
  value: string,
  t: ReturnType<typeof useKaslAdminT>,
  locale: string,
): string {
  if (type === 'CHECKBOX') {
    return t(value === 'true' ? 'kasl.forms.value.yes' : 'kasl.forms.value.no');
  }
  if (type === 'DATE' && isDateText(value)) return formatDate(value, locale);
  if (type === 'NUMBER' && /^-?\d{1,15}$/.test(value)) {
    return formatNumber(Number(value), locale);
  }
  return value;
}
