import {
  type KeyboardEvent,
  type ReactNode,
  type Ref,
  type SyntheticEvent,
  useId,
  useRef,
  useState,
} from 'react';
import { announce } from '../headless/a11y/live-region.tsx';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import {
  type LegalBasisInfo,
  FieldRow,
  HelpParagraph,
  TextField,
  helpClass,
  labelClass,
  labelRowClass,
} from '../ui/form.tsx';
import { Button } from './Button.tsx';
import { instantToKst, joinKstLocal, kstToInstant, splitKstLocal } from './content/kst.ts';
import { useKaslAdminT } from './messages/index.ts';

/** 날짜 칸이나 시각 칸 하나. `useForm`의 `form.field(…)`를 그대로 줄 수 있다 */
export interface DateTimePart {
  value: string;
  onChange: (value: string) => void;
  error?: string | undefined;
  inputRef?: Ref<HTMLInputElement> | undefined;
  /** 칸의 이름. 기본 "날짜"·"시각". 묶음의 이름이 화면에 보이지 않으면 "시작 날짜"처럼 준다 */
  label?: string;
}

export interface DateTimePairProps {
  /** `YYYY-MM-DD` */
  date: DateTimePart;
  /** `HH:MM` */
  time: DateTimePart;
  required?: boolean;
  onKeyDown?: (event: KeyboardEvent<HTMLInputElement>) => void;
}

/**
 * 날짜 칸과 시각 칸의 짝. 관리자 화면에서 날짜와 시각을 함께 받는 곳은 모두 이것으로 그린다. `type="datetime-local"`은 쓰지 않는다:
 * 선택 창이 오늘을 고른 것처럼 표시해 시각만 누르고 닫으면 날짜가 빈 채로 남고, 창에 닫는 버튼이 없다. 날짜만 고르는 창은
 * 날짜를 누르면 닫힌다. 시각 칸은 컴퓨터에서 창을 열지 않고 직접 입력한다(`controls.css`).
 */
export function DateTimePair({ date, time, required = false, onKeyDown }: DateTimePairProps) {
  const t = useKaslAdminT();
  const common = {
    width: 'sm' as const,
    autoComplete: 'off',
    required,
    ...(onKeyDown === undefined ? {} : { onKeyDown }),
  };
  // 일부만 입력한 칸("09:30 --"처럼 오전·오후가 빈 칸)의 값은 빈 글이다. 채운 것처럼 보이므로 "입력해 주세요" 대신 빠진 것을 알린다
  const [partial, setPartial] = useState({ date: false, time: false });
  const part = (kind: 'date' | 'time', { label, inputRef, error, ...rest }: DateTimePart) => {
    const check = (event: SyntheticEvent<HTMLInputElement>) => {
      const { badInput } = event.currentTarget.validity;
      setPartial((current) =>
        current[kind] === badInput ? current : { ...current, [kind]: badInput },
      );
    };
    const failed = error !== undefined && error !== '';
    return {
      ...rest,
      type: kind,
      label: label ?? t(`kasl.dateTime.${kind}`),
      error:
        failed && rest.value === '' && partial[kind] ? t(`kasl.dateTime.${kind}.partial`) : error,
      onKeyUp: check,
      onBlur: check,
      ...(inputRef === undefined ? {} : { inputRef }),
    };
  };
  return (
    <FieldRow>
      <TextField {...common} {...part('date', date)} />
      <TextField {...common} {...part('time', time)} />
    </FieldRow>
  );
}

export interface DateTimeFieldProps {
  /** 묶음의 이름(예: "알게 된 일시"). 화면에 보이고 두 칸을 묶는 이름으로 읽힌다 */
  label: string;
  help?: ReactNode;
  basis?: LegalBasisInfo | undefined;
  required?: boolean;
  /** 한국 시간의 `YYYY-MM-DDTHH:MM`. 한 칸만 채웠으면 나머지가 빈 채다(`T09:30`). 둘 다 비면 빈 글 */
  value: string;
  onChange: (value: string) => void;
  /** 오류. 빈 칸이 있으면 이 글 대신 그 칸에 "날짜를 입력해 주세요."를 보이고, 다 채웠으면 날짜 칸에 이 글을 보인다 */
  error?: string | undefined;
  /** 오류가 났을 때 초점을 옮길 칸(먼저 비어 있는 칸, 없으면 날짜 칸) */
  inputRef?: Ref<HTMLInputElement>;
  /** 두 칸을 지금으로 채우는 [지금] 버튼. 지난 일을 적는 칸에만 둔다. 미리 채우지는 않는다: 기한이 이 값부터 계산된다 */
  nowButton?: boolean;
}

/** 날짜와 시각을 값 하나로 받는 칸. 이름·도움말이 있는 묶음 안에 `DateTimePair`를 둔다 */
export function DateTimeField({
  label,
  help,
  basis,
  required = false,
  value,
  onChange,
  error,
  inputRef,
  nowButton = false,
}: DateTimeFieldProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const id = useId();
  const group = useRef<HTMLDivElement>(null);
  const { date, time } = splitKstLocal(value);
  const failed = error !== undefined && error !== '';
  const complete = date !== '' && time !== '';
  const timeFirst = date !== '' && time === '';

  const fillNow = () => {
    const now = instantToKst(Date.now());
    onChange(joinKstLocal(now.date, now.time));
    const instant = kstToInstant(now.date, now.time);
    if (instant !== null) {
      announce(t('kasl.dateTime.nowFilled', { label, at: formatDateTime(instant, locale) }));
    }
    // 버튼은 입력 이벤트를 내지 않는다. 폼이 입력한 것으로 알게(나가기 확인) 알린다
    group.current?.dispatchEvent(new Event('input', { bubbles: true }));
  };

  return (
    <div
      ref={group}
      role="group"
      aria-labelledby={`${id}-label`}
      aria-describedby={help === undefined ? undefined : `${id}-help`}
      className="flex flex-col gap-1.5"
      data-kasl-field=""
    >
      <div className={`${labelRowClass} gap-x-3`}>
        <span id={`${id}-label`} className={labelClass}>
          {label}
        </span>
        {nowButton && (
          <Button size="sm" aria-label={t('kasl.dateTime.nowOf', { label })} onClick={fillNow}>
            {t('kasl.dateTime.now')}
          </Button>
        )}
      </div>
      <DateTimePair
        required={required}
        date={{
          value: date,
          error: !failed
            ? undefined
            : date === ''
              ? t('kasl.dateTime.date.required')
              : complete
                ? error
                : undefined,
          onChange: (next) => {
            onChange(joinKstLocal(next, time));
          },
          ...(timeFirst ? {} : { inputRef }),
        }}
        time={{
          value: time,
          error: failed && time === '' ? t('kasl.dateTime.time.required') : undefined,
          onChange: (next) => {
            onChange(joinKstLocal(date, next));
          },
          ...(timeFirst ? { inputRef } : {}),
        }}
      />
      {help !== undefined && (
        <HelpParagraph id={`${id}-help`} subject={label} basis={basis} className={helpClass}>
          {help}
        </HelpParagraph>
      )}
    </div>
  );
}
