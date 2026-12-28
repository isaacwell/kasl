import { useKaslAdminT } from '../messages/index.ts';
import { type ReactNode, type Ref, useId, useLayoutEffect, useRef, useState } from 'react';
import { CheckboxField, NumberField, SelectField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { FieldError, helpClass, labelClass, RequiredMark } from '../../ui/form.tsx';

type T = ReturnType<typeof useKaslAdminT>;

/** 기간 칸의 단위: 년·개월·일 (ISO 8601 기간의 Y·M·D) */
export type PeriodUnit = 'Y' | 'M' | 'D';
const PERIOD_UNITS: readonly PeriodUnit[] = ['Y', 'M', 'D'];

/** 기간 칸이 다루는 값 */
export type PeriodParts = { unset: true } | { unset: false; amount: string; unit: PeriodUnit };

/**
 * ISO 8601 기간 글(`P1Y`, `P6M`, `P30D`, `P2W`)을 [숫자][단위]로 나눈다. `P0D`는 "아직 고르지 않음"이다.
 * 단위가 둘 이상인 값(`P1Y6M`)처럼 [숫자][단위]로 나타낼 수 없으면 null이다(그때 화면은 글 칸으로 그린다).
 * 숫자를 지우는 중의 글(`PY`)과 잘못 입력한 글(`P1.5Y`)도 나눈다. 입력한 글이 칸에 남아 있어야 오류를 보고 고칠 수 있다.
 */
export function parsePeriod(text: string): PeriodParts | null {
  const trimmed = text.trim().toUpperCase();
  if (/^P0[YMWD]$/.test(trimmed)) return { unset: true };
  const match = /^P([\d.-]*)([YMWD])$/.exec(trimmed);
  if (match === null) return parseCompoundPeriod(trimmed);
  const amount = match[1] ?? '';
  const unit = match[2] ?? 'Y';
  if (unit === 'W') {
    return { unset: false, amount: amount === '' ? '' : String(Number(amount) * 7), unit: 'D' };
  }
  return { unset: false, amount, unit: unit as PeriodUnit };
}

/**
 * 단위가 둘 이상인 기간(P1Y6M 등, 설정 파일에서 온 값)을 한 단위로 바꾼다: 년·개월은 개월로, 주·일은 일로.
 * 년·개월과 일이 섞였으면 한 단위로 나타낼 수 없어 null이다(칸이 비고 다시 고르게 된다)
 */
function parseCompoundPeriod(text: string): PeriodParts | null {
  const match = /^P(?=\d)(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)W)?(?:(\d+)D)?$/.exec(text);
  if (match === null) return null;
  const [years, months, weeks, days] = [match[1], match[2], match[3], match[4]].map((part) =>
    Number(part ?? 0),
  ) as [number, number, number, number];
  const yearMonths = years * 12 + months;
  const allDays = weeks * 7 + days;
  if (yearMonths === 0 && allDays === 0) return { unset: true };
  if (allDays === 0) {
    return months === 0
      ? { unset: false, amount: String(years), unit: 'Y' }
      : { unset: false, amount: String(yearMonths), unit: 'M' };
  }
  return yearMonths === 0 ? { unset: false, amount: String(allDays), unit: 'D' } : null;
}

/** [숫자][단위]를 ISO 8601 기간 글로 */
export function formatPeriodText(parts: PeriodParts): string {
  return parts.unset ? 'P0D' : `P${parts.amount}${parts.unit}`;
}

/** 저장할 수 있는 기간인지: "아직 고르지 않음"(`allowUnset`일 때만)이거나 1 이상의 숫자와 단위 */
export function isCompletePeriod(text: string, allowUnset: boolean): boolean {
  const parts = parsePeriod(text);
  if (parts === null) return false;
  if (parts.unset) return allowUnset;
  return /^[1-9]\d{0,3}$/.test(parts.amount);
}

/** 시간 칸의 단위: 분·시간·일 */
export type DurationUnit = 'M' | 'H' | 'D';
const DURATION_UNITS: readonly DurationUnit[] = ['M', 'H', 'D'];

/** 시간 칸이 다루는 값: [숫자][단위] */
export interface DurationParts {
  amount: string;
  unit: DurationUnit;
}

const MINUTES: Record<DurationUnit, number> = { M: 1, H: 60, D: 24 * 60 };

/**
 * 시간 글(서버의 `Duration`, `PT15M`·`PT8H`·`P1D`)을 [숫자][분·시간·일]로 나눈다. 숫자를 지우는 중의 글(`PTM`, `PD`)과 잘못
 * 입력한 글(`PT1.5H`)도 나눈다.
 * 단위가 섞인 값(`PT1H30M`, 서버가 돌려주는 `PT48H`가 아닌 형식)은 나머지 없이 나눠지는 가장 큰 단위로 바꾼다.
 * 초가 남거나 모양이 다르면 null이다(그때 칸이 비고 다시 고르게 된다)
 */
export function parseDuration(text: string): DurationParts | null {
  const trimmed = text.trim().toUpperCase();
  const single = /^PT([\d.-]*)([HM])$/.exec(trimmed) ?? /^P([\d.-]*)(D)$/.exec(trimmed);
  if (single !== null) return { amount: single[1] ?? '', unit: (single[2] ?? 'M') as DurationUnit };
  const match = /^P(?:(\d+)D)?(?:T(?=\d)(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$/.exec(trimmed);
  if (match === null || trimmed === 'P') return null;
  const [days, hours, minutes, seconds] = [match[1], match[2], match[3], match[4]].map((part) =>
    Number(part ?? 0),
  ) as [number, number, number, number];
  if (seconds % 60 !== 0) return null;
  const total = days * MINUTES.D + hours * MINUTES.H + minutes + seconds / 60;
  const unit: DurationUnit =
    total > 0 && total % MINUTES.D === 0 ? 'D' : total % MINUTES.H === 0 && total > 0 ? 'H' : 'M';
  return { amount: String(total / MINUTES[unit]), unit };
}

/** [숫자][단위]를 시간 글로. 일은 `P1D`다(저장할 때 `settingFromText`가 서버의 형식 `PT24H`로 바꾼다) */
export function formatDurationText(parts: DurationParts): string {
  return parts.unit === 'D' ? `P${parts.amount}D` : `PT${parts.amount}${parts.unit}`;
}

/** 저장할 수 있는 시간인지: 0 이상의 숫자(다섯 자리까지)와 단위. 범위는 서버가 본다 */
export function isCompleteDuration(text: string): boolean {
  const parts = parseDuration(text);
  return parts !== null && /^\d{1,5}$/.test(parts.amount);
}

/** 시간을 사람이 읽는 글로("15분", "8시간", "1일"). 나눌 수 없는 값은 그대로 */
export function describeDuration(text: string, t: T): string {
  const parts = parseDuration(text);
  if (parts === null || parts.amount === '') return text;
  return t(`kasl.settings.duration.value.${parts.unit}`, { count: parts.amount });
}

/** 기간을 사람이 읽는 글로("1년", "6개월", "아직 고르지 않음"). 나눌 수 없는 값은 그대로 */
export function describePeriod(text: string, t: T): string {
  const parts = parsePeriod(text);
  if (parts === null) return text;
  if (parts.unset) return t('kasl.settings.period.unset');
  return t(`kasl.settings.period.value.${parts.unit}`, { count: parts.amount });
}

const MONTH_DAY = /^(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;
/** 달마다 고를 수 있는 마지막 날. 2월 29일은 해마다 있지 않아 쓸 수 없다(서버도 거부한다) */
const LAST_DAY = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];

/** 월-일(`MM-dd`) 목록의 글(한 줄에 하나)을 나눈다. 모양이 맞지 않는 줄이 있으면 null(그때 화면은 글 상자로 그린다) */
export function parseMonthDays(text: string): string[] | null {
  const lines = text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== '');
  return lines.every((line) => MONTH_DAY.test(line)) ? lines : null;
}

/** 월-일을 사람이 읽는 글로("3월 1일") */
export function describeMonthDay(value: string, t: T): string {
  const match = MONTH_DAY.exec(value);
  if (match === null) return value;
  return t('kasl.settings.dates.value', { month: Number(match[1]), day: Number(match[2]) });
}

const pad = (value: number) => String(value).padStart(2, '0');

interface GroupShellProps {
  label: string;
  required?: boolean;
  help?: ReactNode;
  error?: string | undefined;
  children: ReactNode;
}

/**
 * 칸 여럿을 하나의 값으로 묶는 틀: `role="group"`에 레이블과 도움말을 잇는다. 배치는 `FieldShell`과 같다.
 * 오류는 묶음 끝에 한 번 보이고 묶음의 설명에 잇는다.
 */
function GroupShell({ label, required, help, error, children }: GroupShellProps) {
  const baseId = useId();
  const hasError = error !== undefined && error !== '';
  const describedBy = [
    hasError ? `${baseId}-error` : null,
    help === undefined ? null : `${baseId}-help`,
  ]
    .filter((id) => id !== null)
    .join(' ');
  return (
    <div
      role="group"
      aria-labelledby={`${baseId}-label`}
      aria-describedby={describedBy === '' ? undefined : describedBy}
      className="flex flex-col gap-1.5"
      data-kasl-field=""
    >
      <div id={`${baseId}-label`} className={labelClass}>
        {label}
        {required === true && <RequiredMark />}
      </div>
      {children}
      {help !== undefined && (
        <p id={`${baseId}-help`} className={helpClass}>
          {help}
        </p>
      )}
      {hasError && <FieldError id={`${baseId}-error`}>{error}</FieldError>}
    </div>
  );
}

interface AmountUnitRowProps<U extends string> {
  amount: string;
  unit: U;
  units: readonly { value: U; label: string }[];
  maxDigits: number;
  error?: string | undefined;
  inputRef?: Ref<HTMLElement> | undefined;
  onChange: (amount: string, unit: U) => void;
}

/** [숫자][단위] 한 줄. 기간 칸과 시간 칸이 함께 쓴다 */
function AmountUnitRow<U extends string>({
  amount,
  unit,
  units,
  maxDigits,
  error,
  inputRef,
  onChange,
}: AmountUnitRowProps<U>) {
  const t = useKaslAdminT();
  return (
    <div className="flex flex-wrap items-start gap-3">
      <div className="w-32">
        <NumberField
          label={t('kasl.settings.period.amount')}
          maxDigits={maxDigits}
          value={amount}
          error={error}
          {...(inputRef === undefined ? {} : { inputRef: inputRef as Ref<HTMLInputElement> })}
          onChange={(next) => {
            onChange(next, unit);
          }}
        />
      </div>
      <div className="w-40">
        <SelectField
          label={t('kasl.settings.period.unit')}
          value={unit}
          options={units}
          onChange={(next) => {
            onChange(amount, next as U);
          }}
        />
      </div>
    </div>
  );
}

export interface DurationInputProps {
  label: string;
  help?: ReactNode;
  error?: string | undefined;
  /** 시간 글(`PT15M`). `parseDuration`으로 나눌 수 없으면 칸이 빈다 */
  value: string;
  onChange: (value: string) => void;
  /** 숫자 칸. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLElement>;
}

/**
 * 시간 칸: [숫자][분·시간·일]. 서버의 시간 글(`PT15M`)을 관리자가 적지 않게 한다. 기간 칸과 같은 줄을 쓴다.
 */
export function DurationInput({
  label,
  help,
  error,
  value,
  onChange,
  inputRef,
}: DurationInputProps) {
  const t = useKaslAdminT();
  const parsed = parseDuration(value) ?? { amount: '', unit: 'M' as const };
  return (
    <GroupShell label={label} help={help}>
      <AmountUnitRow
        amount={parsed.amount}
        unit={parsed.unit}
        units={DURATION_UNITS.map((unit) => ({
          value: unit,
          label: t(`kasl.settings.duration.unit.${unit}`),
        }))}
        maxDigits={5}
        error={error}
        inputRef={inputRef}
        onChange={(amount, unit) => {
          onChange(formatDurationText({ amount, unit }));
        }}
      />
    </GroupShell>
  );
}

export interface PeriodInputProps {
  label: string;
  help?: ReactNode;
  error?: string | undefined;
  /** ISO 8601 기간 글. `parsePeriod`로 나눌 수 있어야 한다 */
  value: string;
  onChange: (value: string) => void;
  /** `P0D`를 "아직 고르지 않음"으로 고를 수 있는지(기본값이 `P0D`인 키) */
  allowUnset: boolean;
  /** 숫자 칸. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLElement>;
}

/**
 * 기간 칸: [숫자][년·개월·일]. ISO 8601 글(`P1Y`)을 관리자가 적지 않게 한다.
 * 기본값이 "아직 고르지 않음"(`P0D`)인 키는 그 선택지를 체크박스로 두고, 고르면 숫자·단위 칸을 감춘다.
 */
export function PeriodInput({
  label,
  help,
  error,
  value,
  onChange,
  allowUnset,
  inputRef,
}: PeriodInputProps) {
  const t = useKaslAdminT();
  const parsed = parsePeriod(value) ?? { unset: false, amount: '', unit: 'Y' };
  // "아직 고르지 않음"을 풀 때 앞서 적던 숫자와 단위로 돌아간다
  const [last, setLast] = useState<{ amount: string; unit: PeriodUnit }>(
    parsed.unset ? { amount: '1', unit: 'Y' } : { amount: parsed.amount, unit: parsed.unit },
  );
  const change = (parts: PeriodParts) => {
    if (!parts.unset) setLast({ amount: parts.amount, unit: parts.unit });
    onChange(formatPeriodText(parts));
  };
  const unset = parsed.unset && allowUnset;
  return (
    <GroupShell label={label} help={help} error={unset ? error : undefined}>
      {allowUnset && (
        <CheckboxField
          label={t('kasl.settings.period.unset')}
          value={unset}
          {...(unset && inputRef !== undefined
            ? { inputRef: inputRef as Ref<HTMLInputElement> }
            : {})}
          onChange={(checked) => {
            change(checked ? { unset: true } : { unset: false, ...last });
          }}
        />
      )}
      {!unset && (
        <AmountUnitRow
          amount={parsed.unset ? last.amount : parsed.amount}
          unit={parsed.unset ? last.unit : parsed.unit}
          units={PERIOD_UNITS.map((unit) => ({
            value: unit,
            label: t(`kasl.settings.period.unit.${unit}`),
          }))}
          maxDigits={4}
          error={error}
          inputRef={inputRef}
          onChange={(amount, unit) => {
            change({ unset: false, amount, unit });
          }}
        />
      )}
    </GroupShell>
  );
}

export interface MonthDayListInputProps {
  label: string;
  help?: ReactNode;
  error?: string | undefined;
  /** 월-일(`MM-dd`) 목록, 한 줄에 하나 */
  value: string;
  onChange: (value: string) => void;
  /** 둘 수 있는 날짜 수 */
  max: number;
  /** 첫 날짜의 월 칸(없으면 [날짜 추가]). 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: (element: HTMLElement | null) => void;
}

/**
 * 월-일 목록 칸: 날짜마다 [월][일] 선택 칸과 [제거], 끝에 [날짜 추가]. `MM-dd`를 관리자가 적지 않게 한다.
 * 2월은 28일까지 고른다(2월 29일은 쓸 수 없다). 날짜를 더하면 새 날짜의 월 칸으로, 지우면 [날짜 추가]로 초점을 옮긴다.
 */
export function MonthDayListInput({
  label,
  help,
  error,
  value,
  onChange,
  max,
  inputRef,
}: MonthDayListInputProps) {
  const t = useKaslAdminT();
  const dates = parseMonthDays(value) ?? [];
  const full = dates.length >= max;
  const listId = useId();
  const addRef = useRef<HTMLButtonElement>(null);
  const lastMonthRef = useRef<HTMLElement | null>(null);
  const [focusRequest, setFocusRequest] = useState<{ kind: 'added' | 'removed'; seq: number }>();
  useLayoutEffect(() => {
    if (focusRequest === undefined) return;
    const target = focusRequest.kind === 'added' ? lastMonthRef.current : addRef.current;
    target?.focus();
  }, [focusRequest]);

  const write = (next: readonly string[]) => {
    onChange(next.join('\n'));
  };
  const setAt = (index: number, month: number, day: number) => {
    const clamped = Math.min(day, LAST_DAY[month - 1] ?? 31);
    write(dates.map((date, at) => (at === index ? `${pad(month)}-${pad(clamped)}` : date)));
  };
  const monthOptions = LAST_DAY.map((_, index) => ({
    value: String(index + 1),
    label: t('kasl.settings.dates.monthOption', { month: index + 1 }),
  }));

  return (
    <GroupShell label={label} help={help} error={error}>
      {dates.length === 0 ? (
        <p className="text-text-muted">{t('kasl.settings.dates.empty')}</p>
      ) : (
        <ol className="flex flex-col gap-3">
          {dates.map((date, index) => {
            const month = Number(date.slice(0, 2));
            const day = Number(date.slice(3, 5));
            const number = index + 1;
            const isFirst = index === 0;
            const isLast = index === dates.length - 1;
            return (
              // 자리로 잇는다: 날짜를 바꿔도 그 줄을 새로 그리지 않아 고른 칸의 초점이 남는다
              <li key={index}>
                <div
                  role="group"
                  aria-label={t('kasl.settings.dates.item', { number })}
                  className="flex flex-wrap items-end gap-3"
                >
                  <div className="w-32">
                    <SelectField
                      label={t('kasl.settings.dates.month')}
                      value={String(month)}
                      options={monthOptions}
                      inputRef={(element) => {
                        if (isFirst) inputRef?.(element);
                        if (isLast) lastMonthRef.current = element;
                      }}
                      onChange={(next) => {
                        setAt(index, Number(next), day);
                      }}
                    />
                  </div>
                  <div className="w-32">
                    <SelectField
                      label={t('kasl.settings.dates.day')}
                      value={String(day)}
                      options={Array.from({ length: LAST_DAY[month - 1] ?? 31 }, (_, at) => ({
                        value: String(at + 1),
                        label: t('kasl.settings.dates.dayOption', { day: at + 1 }),
                      }))}
                      onChange={(next) => {
                        setAt(index, month, Number(next));
                      }}
                    />
                  </div>
                  <Button
                    aria-label={t('kasl.settings.dates.remove', { number })}
                    onClick={() => {
                      write(dates.filter((_, at) => at !== index));
                      setFocusRequest((current) => ({
                        kind: 'removed',
                        seq: (current?.seq ?? 0) + 1,
                      }));
                    }}
                  >
                    {t('kasl.settings.dates.removeShort')}
                  </Button>
                </div>
              </li>
            );
          })}
        </ol>
      )}
      <div>
        <Button
          ref={(element) => {
            addRef.current = element;
            if (dates.length === 0) inputRef?.(element);
          }}
          aria-disabled={full ? true : undefined}
          aria-describedby={full ? `${listId}-max` : undefined}
          onClick={() => {
            if (full) return;
            write([...dates, '01-01']);
            setFocusRequest((current) => ({ kind: 'added', seq: (current?.seq ?? 0) + 1 }));
          }}
        >
          {t('kasl.settings.dates.add')}
        </Button>
        {full && (
          <p id={`${listId}-max`} className="text-text-muted mt-1">
            {t('kasl.settings.dates.max', { max })}
          </p>
        )}
      </div>
    </GroupShell>
  );
}

export interface YearMonthFieldsProps {
  /** 연도 칸의 레이블 */
  yearLabel: string;
  /** 월 칸의 레이블 */
  monthLabel: string;
  /** 연도 칸의 도움말 */
  help?: string;
  /** 고른 달(`YYYY-MM`) */
  value: string;
  onChange: (value: string) => void;
  /** 고를 수 있는 가장 이른 해 */
  fromYear: number;
  /** 고를 수 있는 마지막 달(`YYYY-MM`, 보통 이번 달). 그 해에서는 이 달까지만 고른다 */
  max: string;
}

/**
 * 연·월 칸: [연도][월] 두 선택 칸. `YYYY-MM`을 관리자가 적지 않게 한다(`type="month"`는 Firefox·Safari에서 글 칸이 된다).
 * 감싸는 상자 없이 두 칸을 그대로 내놓아 필터 줄(`FilterBar`)의 줄 맞춤을 따른다.
 * 마지막 해로 옮겨 고른 월이 `max`보다 뒤면 `max`의 월로 맞춘다.
 */
export function YearMonthFields({
  yearLabel,
  monthLabel,
  help,
  value,
  onChange,
  fromYear,
  max,
}: YearMonthFieldsProps) {
  const t = useKaslAdminT();
  const maxYear = Number(max.slice(0, 4));
  const maxMonth = Number(max.slice(5, 7));
  const year = Number(value.slice(0, 4));
  const month = Number(value.slice(5, 7));
  const lastYear = Math.max(maxYear, year);
  const firstYear = Math.min(fromYear, year);
  const lastMonth = year >= maxYear ? Math.max(maxMonth, month) : 12;
  const write = (nextYear: number, nextMonth: number) => {
    const clamped = nextYear >= maxYear ? Math.min(nextMonth, maxMonth) : nextMonth;
    onChange(`${String(nextYear)}-${pad(clamped)}`);
  };
  return (
    <>
      <SelectField
        label={yearLabel}
        {...(help === undefined ? {} : { help })}
        value={String(year)}
        options={Array.from({ length: lastYear - firstYear + 1 }, (_, at) => ({
          value: String(lastYear - at),
          label: t('kasl.settings.yearMonth.yearOption', { year: String(lastYear - at) }),
        }))}
        onChange={(next) => {
          write(Number(next), month);
        }}
      />
      <SelectField
        label={monthLabel}
        value={String(month)}
        options={Array.from({ length: lastMonth }, (_, at) => ({
          value: String(at + 1),
          label: t('kasl.settings.dates.monthOption', { month: at + 1 }),
        }))}
        onChange={(next) => {
          write(year, Number(next));
        }}
      />
    </>
  );
}
