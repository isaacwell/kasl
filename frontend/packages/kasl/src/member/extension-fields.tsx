import type { FormFieldBinding } from '../headless/form.ts';
import { dateErrorText } from '../headless/date.ts';
import { numberErrorText, numberRangeText } from '../headless/number.ts';
import { useLocale } from '../i18n/react.tsx';
import { DateField } from '../ui/DateField.tsx';
import { NumberField } from '../ui/NumberField.tsx';
import { useMemberT } from './messages/index.ts';
import {
  CheckRow,
  type MemberClassNames,
  SelectRow,
  TextAreaRow,
  TextRow,
  type Translate,
} from './parts.tsx';
import type { MemberExtensionField } from './types.ts';

/*
 * 사이트 부가 정보(`MemberExtension`)의 칸. 가입 화면과 내 정보가 함께 쓴다: 서버가 알려 준 형식(`type`)대로 입력란을 그리고,
 * 폼의 값(글, 체크)과 API의 값(글, 수, 참거짓, null)을 서로 바꾼다. 형식을 틀린 값은 버리지 않고 칸의 오류로 알린다.
 */

/** 폼이 들고 있는 값. 체크 칸만 참거짓이고 나머지는 글이다 */
export type ExtensionInput = string | boolean;

/** 저장된 값(없으면 null)을 폼의 값으로 바꾼다 */
export function extensionInput(field: MemberExtensionField, stored: unknown): ExtensionInput {
  if (field.type === 'CHECKBOX') return stored === true;
  return typeof stored === 'string' || typeof stored === 'number' ? String(stored) : '';
}

/**
 * 폼의 값을 API에 보낼 값으로 바꾼다. 비웠으면 null이다. 검사(`extensionError`)를 통과한 값에 쓴다.
 *
 * @param stored 저장돼 있던 값. 답한 적이 없는 체크 칸을 그대로 두면 "아니요"가 아니라 답하지 않은 채로 남긴다
 */
export function extensionOutput(
  field: MemberExtensionField,
  input: ExtensionInput | undefined,
  stored: unknown,
): string | number | boolean | null {
  if (field.type === 'CHECKBOX') {
    return input === true ? true : typeof stored === 'boolean' ? false : null;
  }
  const text = typeof input === 'string' ? input.trim() : '';
  if (text === '') return null;
  return field.type === 'NUMBER' ? Number(text) : text;
}

/** 음수를 받는 칸인지. 범위를 정하지 않은 칸은 음수도 저장돼 있을 수 있어 받는다 */
const takesNegative = (field: MemberExtensionField) => field.min === null || field.min < 0;

const SAFE_RANGE = { min: Number.MIN_SAFE_INTEGER, max: Number.MAX_SAFE_INTEGER };

/** 보내기 전의 검사. 문제가 없으면 undefined. 길이는 입력란이 스스로 알리고 보내기를 막는다 */
export function extensionError(
  field: MemberExtensionField,
  input: ExtensionInput | undefined,
  required: boolean,
  locale: string,
  t: Translate,
): string | undefined {
  if (field.type === 'CHECKBOX') return undefined;
  const text = typeof input === 'string' ? input.trim() : '';
  if (text === '') {
    if (!required) return undefined;
    return t(
      field.type === 'SELECT'
        ? 'kasl.member.error.fieldChoiceRequired'
        : 'kasl.member.error.fieldRequired',
      { label: field.label },
    );
  }
  if (field.type === 'DATE') return dateErrorText(text, {}, locale);
  if (field.type === 'NUMBER') {
    const range = { min: field.min ?? undefined, max: field.max ?? undefined };
    const negative = takesNegative(field);
    return (
      numberErrorText(text, { ...range, negative }, locale) ??
      // 이보다 큰 수는 보내는 동안 다른 수로 바뀐다
      (Number.isSafeInteger(Number(text)) ? undefined : numberErrorText(text, SAFE_RANGE, locale))
    );
  }
  return undefined;
}

interface ExtensionRowProps {
  field: MemberExtensionField;
  required: boolean;
  binding: FormFieldBinding<ExtensionInput>;
  classNames: MemberClassNames;
}

/** 부가 정보의 칸 하나 */
export function ExtensionRow({ field, required, binding, classNames }: ExtensionRowProps) {
  const t = useMemberT();
  const locale = useLocale();
  // 민감정보인지는 색이 아니라 이름의 글자로 알린다
  const label = field.sensitive
    ? t('kasl.member.signup.extension.sensitiveField', { label: field.label })
    : field.label;
  if (field.type === 'CHECKBOX') {
    const { value, ...rest } = binding;
    return (
      <CheckRow {...rest} label={label} optional value={value === true} classNames={classNames} />
    );
  }
  const text = {
    ...binding,
    value: typeof binding.value === 'string' ? binding.value : '',
  };
  switch (field.type) {
    case 'SELECT':
      return (
        <SelectRow
          {...text}
          label={label}
          required={required}
          options={selectOptions(field, text.value, t)}
          classNames={classNames}
        />
      );
    case 'DATE':
      return <DateField {...text} label={label} required={required} optional={!required} />;
    case 'NUMBER': {
      const { min, max } = field;
      const range = { min: min ?? undefined, max: max ?? undefined };
      return (
        <NumberField
          {...text}
          label={label}
          help={numberRangeText(range, locale)}
          required={required}
          optional={!required}
          negative={takesNegative(field)}
        />
      );
    }
    default: {
      const maxLength = field.maxLength ?? undefined;
      // 한 줄 칸이어도 전에 저장된 값에 줄바꿈이 있으면 여러 줄로 보인다: 한 줄 입력란은 줄바꿈을 지우고 보여 주어 무엇을 고칠지 알 수 없다
      const Row = field.type === 'MULTILINE' || text.value.includes('\n') ? TextAreaRow : TextRow;
      return (
        <Row
          {...text}
          label={label}
          autoComplete="off"
          required={required}
          {...(maxLength === undefined ? {} : { maxLength })}
          classNames={classNames}
        />
      );
    }
  }
}

function selectOptions(field: MemberExtensionField, value: string, t: Translate) {
  const options = field.options.map((option) => ({ value: option.value, label: option.label }));
  // 화면을 연 뒤에 선택지가 바뀌었을 수 있다. 빈칸으로 보이면 회원이 모르는 사이에 값이 바뀐다
  if (value !== '' && !options.some((option) => option.value === value)) {
    options.push({ value, label: t('kasl.member.extension.unknownChoice', { value }) });
  }
  // 한 번 고른 것을 다시 비울 수 있어야 한다. 처음의 빈칸도 이 선택지로 보인다
  return [{ value: '', label: t('kasl.member.extension.noChoice') }, ...options];
}
