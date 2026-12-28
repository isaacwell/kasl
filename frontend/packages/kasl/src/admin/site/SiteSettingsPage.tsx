import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { hasProblemCode, isApiError, isConflict } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  AiCrawlerStatus,
  SettingCell,
  SettingFormItem,
  SettingItem,
} from '../../api/types.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ACCESS_RULES_PATH } from '../access/access-api.ts';
import { ADMIN_THEME_SETTING_KEYS, applyAdminSiteName } from '../admin-theme.ts';
import { ActionStatus, useActionStatus, type FailOptions } from '../ActionStatus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import {
  AdminForm,
  RadioGroupField,
  SelectField,
  TextAreaField,
  NumberField,
  TextField,
} from '../AdminForm.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { useSettingsSections } from '../extensions.tsx';
import { Button, TextLink } from '../Button.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { reloadedResultsShown } from '../manage/actions.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { AdminTabs, EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { AccessResponseNoticeSection } from '../retention/AccessResponseNoticeSection.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import { useTabParam } from '../tab-param.ts';
import { AdminLogoSection, AdminThemeSection } from './AdminThemeSection.tsx';
import {
  describeMonthDay,
  describePeriod,
  isCompletePeriod,
  describeDuration,
  DurationInput,
  isCompleteDuration,
  MonthDayListInput,
  parseMonthDays,
  parsePeriod,
  PeriodInput,
} from './setting-inputs.tsx';
import { BUSINESS_INFO_SETTING_PREFIX } from './BusinessInfoPage.tsx';
import { POLICY_CONTACT_SETTING_KEYS, PolicyContactsSection } from './PolicyContactsSection.tsx';
import { ReviewRetentionSection } from './ReviewRetentionSection.tsx';
import { SettingHelpText, settingHelpProps } from './setting-help.tsx';
import {
  integerFieldProps,
  integerHelp,
  type ReloadSettings,
  SettingFormSection,
} from './SettingFormSection.tsx';
import {
  AI_CRAWLERS_KEY,
  AI_CRAWLERS_STATUS_URL,
  MONTH_DAY_LIST_KEYS,
  SETTINGS_URL,
  SETTING_GROUPS,
  SETTING_READ_ONLY,
  useSiteApi,
} from './site-api.ts';
import { useReasonHelp } from '../reason-help.ts';

type T = ReturnType<typeof useKaslAdminT>;

/** 전용 화면에서 바꾸는 키와 그 화면. 서버가 키 정의에 화면을 적었으면(`item.screen`) 그것이 먼저다 */
const DEDICATED_SCREEN: Readonly<Record<string, string>> = {
  'kasl.access.admin-domestic-only': ACCESS_RULES_PATH,
};

/** "개인정보 처리방침" 탭의 "개인정보 열람 요구에 답변할 때 넣는 안내 문구" 구역이 다루는 키. 카드로 따로 보이지 않는다 */
const ACCESS_RESPONSE_SETTING_KEYS: ReadonlySet<string> = new Set([
  'kasl.retention.access-response-notice',
  'kasl.retention.access-response-notice-text',
]);

/**
 * 처리방침·내부 관리계획·아동용 안내의 초안 작성 도우미가 받은 답. 정하거나 바꾸는 곳은 도우미 화면뿐이라 설정에 보이지 않는다
 * (저장과 감사 기록은 설정 저장소가 그대로 맡는다)
 */
const POLICY_ANSWERS_SETTING_KEY = 'kasl.legal.policy-answers';

/** 설정 카드 말고 화면이 따로 그리는 구역. `after`면 그 탭의 카드 뒤, 아니면 앞에 둔다 */
interface ExtraSection {
  group: string;
  node: ReactNode;
  after?: boolean;
}

/** 사이트 설정 화면의 탭 하나: 설정 묶음과 그 안의 설정 */
export interface SettingTab {
  id: string;
  title: string;
  order: number;
  items: SettingItem[];
}

/**
 * 설정을 묶음(탭)별로 모은다. 탭은 묶음의 순서, 같으면 id 순서다. 묶음 안의 설정은 서버가 준 순서(등록한 순서)다.
 * 설정이 하나도 없는 묶음은 탭이 되지 않는다(묶음 없는 설정이 없으면 "기타" 탭도 없다).
 */
export function groupSettings(items: readonly SettingItem[]): SettingTab[] {
  const tabs = new Map<string, SettingTab>();
  for (const item of items) {
    const tab = tabs.get(item.group.id);
    if (tab === undefined) {
      tabs.set(item.group.id, { ...item.group, items: [item] });
    } else {
      tab.items.push(item);
    }
  }
  return [...tabs.values()].sort((a, b) =>
    a.order === b.order ? (a.id < b.id ? -1 : a.id > b.id ? 1 : 0) : a.order - b.order,
  );
}

/** 탭 안의 한 덩어리: 키 하나의 카드, 또는 같은 묶음 폼(`form`)의 키들 */
export interface SettingEntry {
  form: SettingFormItem | null;
  items: SettingItem[];
}

/** 탭의 설정을 카드와 묶음 폼으로 나눈다. 묶음 폼은 그 폼의 첫 키가 있던 자리에 하나로 놓인다 */
export function tabEntries(items: readonly SettingItem[]): SettingEntry[] {
  const entries: SettingEntry[] = [];
  const forms = new Map<string, SettingEntry>();
  for (const item of items) {
    if (item.form === null) {
      entries.push({ form: null, items: [item] });
      continue;
    }
    const entry = forms.get(item.form.id);
    if (entry === undefined) {
      const created = { form: item.form, items: [item] };
      forms.set(item.form.id, created);
      entries.push(created);
    } else {
      entry.items.push(item);
    }
  }
  return entries;
}

/** 값을 입력 칸의 글자로 바꾼다 */
export function settingToText(format: string, value: unknown): string {
  if (value === null || value === undefined) return '';
  if (format === 'list') return Array.isArray(value) ? value.map(String).join('\n') : '';
  if (format === 'json') return JSON.stringify(value, null, 2);
  if (typeof value === 'string') return value;
  return typeof value === 'number' || typeof value === 'boolean'
    ? String(value)
    : JSON.stringify(value);
}

/**
 * 입력 칸의 글자를 그 종류의 JSON 값으로 바꾼다 (`SettingType.fromJson`이 받는 모양).
 * 화면은 형식만 본다: 값의 뜻(범위, 법정 기준)은 서버가 검사해 `errors[].field = value`로 알린다.
 *
 * @returns `value`(보낼 값) 또는 `error`(칸 옆에 보일 문구의 키)
 */
export function settingFromText(
  format: string,
  text: string,
): { value: unknown } | { error: 'integer' | 'duration' | 'period' | 'json' } {
  const trimmed = text.trim();
  switch (format) {
    case 'boolean':
      return { value: trimmed === 'true' };
    case 'integer':
      return /^-?\d{1,15}$/.test(trimmed) ? { value: Number(trimmed) } : { error: 'integer' };
    case 'duration': {
      // 시간 칸은 일을 `P1D`로 적는다. 서버의 `Duration` 글은 일을 시간으로 적으므로 `PT24H`로 바꿔 보낸다
      const days = /^P(\d+)D$/i.exec(trimmed);
      if (days !== null) return { value: `PT${String(Number(days[1]) * 24)}H` };
      return /^PT(?=\d)(\d+H)?(\d+M)?(\d+S)?$/i.test(trimmed)
        ? { value: trimmed.toUpperCase() }
        : { error: 'duration' };
    }
    case 'period':
      return /^P(?=\d)(\d+Y)?(\d+M)?(\d+W)?(\d+D)?$/i.test(trimmed)
        ? { value: trimmed.toUpperCase() }
        : { error: 'period' };
    case 'list':
      return {
        value: text
          .split('\n')
          .map((line) => line.trim())
          .filter((line) => line !== ''),
      };
    case 'json':
      try {
        return { value: JSON.parse(trimmed) as unknown };
      } catch {
        return { error: 'json' };
      }
    default:
      return { value: trimmed };
  }
}

/** 값을 사람이 읽는 글로 적는다(읽기 전용 키, 기본값 안내) */
function describeValue(item: SettingItem, value: unknown, t: T): string {
  // 참·거짓의 이름은 설정마다 다르다(켜면 "사용하지 않음"인 설정도 있다). 라디오와 같은 이름을 쓴다
  if (item.format === 'boolean')
    return (
      item.optionLabels[String(value === true)] ??
      t(value === true ? 'kasl.settings.on' : 'kasl.settings.off')
    );
  if (item.format === 'enum') return optionLabel(item, String(value), t);
  if (item.format === 'period' && typeof value === 'string') return describePeriod(value, t);
  if (item.format === 'duration' && typeof value === 'string') return describeDuration(value, t);
  if (MONTH_DAY_LIST_KEYS.has(item.key) && Array.isArray(value) && value.length > 0) {
    return value.map((date) => describeMonthDay(String(date), t)).join(', ');
  }
  const text = settingToText(item.format, value).replaceAll('\n', ', ');
  return text === '' ? t('kasl.settings.emptyValue') : text;
}

/** 고를 값의 이름. 서버가 준 이름표, 없으면 값 그대로 */
function optionLabel(item: SettingItem, option: string, _t: T): string {
  return item.optionLabels[option] ?? option;
}

function languageName(tag: string, displayLocale: string): string {
  try {
    return new Intl.DisplayNames([displayLocale], { type: 'language' }).of(tag) ?? tag;
  } catch {
    return tag;
  }
}

/** 권한 점검 날짜처럼 월-일 목록인 키에 둘 수 있는 날짜 수(서버 `ReviewSettingKeys.MAX_ACCOUNT_REVIEW_DATES`) */
const MAX_MONTH_DAYS = 12;

/** 값 칸을 그리는 방식. 형식에 맞는 고르는 칸이 있으면 그것, 없으면 글 칸이다 */
type InputKind =
  'boolean' | 'enum' | 'number' | 'period' | 'duration' | 'dates' | 'lines' | 'json' | 'text';

function inputKind(item: SettingItem, cell: SettingCell): InputKind {
  switch (item.format) {
    case 'boolean':
      return 'boolean';
    case 'enum':
      return 'enum';
    case 'integer':
      return 'number';
    case 'json':
      return 'json';
    case 'duration':
      // 시간은 늘 [숫자][분·시간·일]이다. 한 단위로 나타낼 수 없는 값(초가 남는 값)은 칸이 비어 다시 고른다
      return 'duration';
    case 'period':
      // 기간은 늘 [숫자][년·개월·일]이다. 한 단위로 나타낼 수 없는 값은 칸이 비어 다시 고른다
      return 'period';
    case 'list':
      return MONTH_DAY_LIST_KEYS.has(item.key) &&
        parseMonthDays(settingToText('list', cell.value)) !== null
        ? 'dates'
        : 'lines';
    default:
      return 'text';
  }
}

/** 기본값이 "아직 고르지 않음"(`P0D`)인 기간이면 그 선택지를 둔다 */
function allowsUnsetPeriod(item: SettingItem): boolean {
  const parts = typeof item.defaultValue === 'string' ? parsePeriod(item.defaultValue) : null;
  return parts?.unset === true;
}

/** 값이 비었는지: 없음, 빈 글, 빈 목록, 아직 고르지 않은 기간(`P0D`) */
function isEmptyValue(item: SettingItem, value: unknown): boolean {
  if (value === null || value === undefined || value === '') return true;
  if (Array.isArray(value)) return value.length === 0;
  return (
    item.format === 'period' && typeof value === 'string' && parsePeriod(value)?.unset === true
  );
}

/** 언어별 값이 없는 설정의 값이거나 기본 언어(첫 값)의 값인지. 다른 언어의 칸은 비우면 기본 언어의 값을 쓴다 */
function isMainCell(item: SettingItem, cell: SettingCell): boolean {
  return cell.locale === null || item.values[0]?.locale === cell.locale;
}

/** 저장한 값을 지울 수 있는지. 꼭 채울 값인데 기본값이 비었으면 지울 수 없다(서버도 거부한다) */
function isResettable(item: SettingItem, cell: SettingCell): boolean {
  return !(item.required && isMainCell(item, cell) && isEmptyValue(item, item.defaultValue));
}

/**
 * 칸 아래 값의 상태: 바꾼 값이면 "변경한 값 · 〈언제〉", 기본값이 있으면 "기본값: 〈값〉".
 * 바꾸지 않았고 기본값이 비었으면 꼭 채울 값(`required`)만 경고 "입력하지 않음 (필수)"(경고 아이콘)이고, 나머지는 회색 "입력하지 않음"(빼기 아이콘)이다.
 * 색만으로 가르지 않게 글자와 아이콘이 함께 다르다. 언어별 값은 기본 언어(첫 값)만 필수로 본다: 다른 언어는 비우면 기본 언어의 값을 쓴다.
 * 기본값은 서버가 준 `defaultValue`다
 */
function CellState({ item, cell }: { item: SettingItem; cell: SettingCell }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const required = item.required && isMainCell(item, cell);
  if (cell.stored && !(required && isEmptyValue(item, cell.value))) {
    return (
      <p className="text-text-muted text-help" data-kasl-setting-state="stored">
        {cell.updatedAt === null
          ? t('kasl.settings.state.stored')
          : t('kasl.settings.state.storedAt', { at: formatDateTime(cell.updatedAt, locale) })}
      </p>
    );
  }
  // 다른 언어의 칸이 비었으면 화면에는 기본값이 아니라 기본 언어의 값이 보인다
  const usesMainLanguage = !isMainCell(item, cell) && item.values[0]?.stored === true;
  if (usesMainLanguage || isEmptyValue(item, item.defaultValue)) {
    // 필수 칸만 경고 배지다. 선택 칸의 빈 상태는 다른 상태("기본값: …", "변경한 값 · …")와 같은 회색 글 줄이다: 문구가 달라
    // 색만으로 구분하지 않는다
    return required ? (
      <p data-kasl-setting-state="empty-required">
        <StatusBadge tone="warning">{t('kasl.settings.state.emptyRequired')}</StatusBadge>
      </p>
    ) : (
      <p className="text-text-muted text-help" data-kasl-setting-state="empty">
        {t('kasl.settings.state.empty')}
      </p>
    );
  }
  return (
    <p className="text-text-muted text-help" data-kasl-setting-state="default">
      {t('kasl.settings.state.defaultValue', { value: describeValue(item, item.defaultValue, t) })}
    </p>
  );
}

/** 사이트 이름의 설정 키 (`SiteSettings`). 관리자 화면 머리글에 보인다 */
const SITE_NAME_KEY = 'kasl.site.name';

interface CellErrors {
  value?: string | undefined;
  reason?: string | undefined;
}

interface CellFormProps {
  item: SettingItem;
  cell: SettingCell;
  onSaved: (item: SettingItem) => void;
  /** 409: 최신 설정 목록을 다시 불러온다 */
  onConflict: ReloadSettings;
}

/** 값 하나(언어별 값이면 언어마다 하나)의 입력 칸과 [저장]·[기본값으로 되돌리기] */
function CellForm({ item, cell, onSaved, onConflict }: CellFormProps) {
  const t = useKaslAdminT();
  const reasonHelp = useReasonHelp();
  const locale = useLocale();
  const api = useSiteApi();
  const reloadLatest = useReloadLatest();
  // 값이 바뀌면(저장, 되돌리기, 다시 불러오기) 칸의 글도 따라간다. 고치던 칸은 그대로 두고 안내의 버튼을 누를 때만 다시 채운다
  const forms = useHeldForms(cell, (each) => `${each.version}|${each.stored}`);
  const form = forms.form('edit');
  const {
    values: { text, reason },
    change,
  } = useHeldDraft(form, { text: settingToText(item.format, form.data.value), reason: '' });
  useUnsavedInput(!sameValues([text, reason], [settingToText(item.format, form.data.value), '']));
  const [failed, setFailed] = useState<{ key: string; errors: CellErrors }>({
    key: form.key,
    errors: {},
  });
  const errors = failed.key === form.key ? failed.errors : {};
  const setErrors = (next: CellErrors) => {
    setFailed({ key: form.key, errors: next });
  };
  const [busy, setBusy] = useState(false);
  const [resetting, setResetting] = useState(false);
  // 기본값으로 되돌리면 [기본값으로 되돌리기]가 사라진다: 같은 칸의 [저장]으로 옮긴다. 결과는 그 아래 상태 줄이 알린다
  const [saveRef, focusSave] = useRemovedRowFocus<HTMLButtonElement>();
  const status = useActionStatus();
  const valueRef = useRef<HTMLElement | null>(null);
  const reasonRef = useRef<HTMLInputElement>(null);
  /** 최신 설정 목록에서 이 칸의 값을 꺼낸다 */
  const reloadCell = async () => {
    const { data } = await onConflict();
    return {
      data: data
        ?.find((each) => each.key === item.key)
        ?.values.find((each) => each.locale === cell.locale),
    };
  };

  const language = cell.locale === null ? null : languageName(cell.locale, locale);
  // 되돌리면 보일 것: 다른 언어의 값이면 기본 언어의 값, 기본값이 비었으면 없음, 아니면 기본값
  const mainLocale = item.values[0]?.locale ?? null;
  const resetBody =
    language !== null && mainLocale !== null && !isMainCell(item, cell)
      ? t('kasl.settings.reset.body.language', {
          label: item.label,
          language,
          mainLanguage: languageName(mainLocale, locale),
        })
      : isEmptyValue(item, item.defaultValue)
        ? t('kasl.settings.reset.body.empty', { label: item.label })
        : t('kasl.settings.reset.body', {
            label: item.label,
            value: describeValue(item, item.defaultValue, t),
          });
  const clears = !isMainCell(item, cell) || isEmptyValue(item, item.defaultValue);
  // 칸의 이름은 설정의 이름이다("값"이 아니라). 언어별 값이면 언어를 붙인다
  const valueLabel =
    language === null ? item.label : t('kasl.settings.labelOf', { label: item.label, language });
  const setValueRef = (element: HTMLElement | null) => {
    valueRef.current = element;
  };
  const input = inputKind(item, cell);

  /** 틀린 칸을 모두 표시하고 첫 칸으로 간다 */
  const fail = (found: CellErrors) => {
    setErrors(found);
    announce(found.value ?? found.reason ?? '', 'assertive');
    const target = found.value === undefined ? reasonRef.current : valueRef.current;
    if (target !== null) focusByCode(target);
  };

  /** 서버의 거부를 화면에 잇는다. 409는 최신 값을 다 불러온 뒤에 알린다(`useManageAction`과 같은 순서) */
  const rejected = async (error: unknown, as: FailOptions['as'] = 'save') => {
    if (isApiError(error, 'validation')) {
      const found: CellErrors = {};
      for (const each of error.fieldErrors) {
        if (each.field === 'value' || each.field === 'reason') found[each.field] ??= each.message;
      }
      if (found.value !== undefined || found.reason !== undefined) {
        fail(found);
        status.failAtField({ as });
        return;
      }
    }
    if (hasProblemCode(error, SETTING_READ_ONLY)) {
      status.fail(error.detail ?? t('kasl.settings.readOnly'), { as });
      return;
    }
    const reloaded = isConflict(error);
    let kept = false;
    if (reloaded) {
      kept = (await forms.conflict(reloadCell).catch(() => undefined)) === 'kept';
      await reloadedResultsShown();
    }
    status.fail(error, { as, reloaded, kept });
  };

  const missingReason = (): string | undefined =>
    item.requiresReason && reason.trim() === '' ? t('kasl.settings.reasonRequired') : undefined;

  /** 칸의 글을 서버의 값으로 바꾼다. 틀렸으면 이유 */
  const parse = (): { value: unknown } | { error: string } => {
    if (input === 'period' && !isCompletePeriod(text, allowsUnsetPeriod(item))) {
      return { error: t('kasl.settings.error.periodAmount') };
    }
    if (input === 'duration' && !isCompleteDuration(text)) {
      return { error: t('kasl.settings.error.duration') };
    }
    const parsed = settingFromText(item.format, text);
    return 'error' in parsed ? { error: t(`kasl.settings.error.${parsed.error}`) } : parsed;
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    // 값과 사유가 함께 틀렸으면 한 번에 알린다
    const parsed = parse();
    const reasonError = missingReason();
    if ('error' in parsed || reasonError !== undefined) {
      fail({
        ...('error' in parsed ? { value: parsed.error } : {}),
        ...(reasonError === undefined ? {} : { reason: reasonError }),
      });
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .updateSetting(item.key, {
        value: parsed.value,
        ...(cell.locale === null ? {} : { locale: cell.locale }),
        ...(reason.trim() === '' ? {} : { reason: reason.trim() }),
        version: form.data.version,
      })
      .then((saved) => {
        form.edit(false);
        // 같은 화면에 머물므로 결과는 이 칸의 버튼 옆 상태 줄만 알린다
        status.succeed((time) =>
          language === null
            ? t('kasl.settings.saved', { label: item.label, time })
            : t('kasl.settings.savedOf', { label: item.label, language, time }),
        );
        onSaved(saved);
      }, rejected)
      .finally(() => {
        setBusy(false);
      });
  };

  const reset = () => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.content.working'));
    api
      .resetSetting(item.key, {
        ...(cell.locale === null ? {} : { locale: cell.locale }),
        ...(reason.trim() === '' ? {} : { reason: reason.trim() }),
        version: form.data.version,
      })
      .then(
        (saved) => {
          form.edit(false);
          status.succeed((time) =>
            t(clears ? 'kasl.settings.reset.done.empty' : 'kasl.settings.reset.done', {
              label: valueLabel,
              time,
            }),
          );
          onSaved(saved);
        },
        (error: unknown) => rejected(error, 'action'),
      )
      .finally(() => {
        setBusy(false);
        setResetting(false);
        focusSave();
      });
  };

  const onChange = (next: string) => {
    change({ text: next });
    setErrors({ ...errors, value: undefined });
    status.markDirty();
  };
  // 글로 적는 목록과 숫자의 범위·단위(서버의 min·max·unit)는 늘 보이는 도움말로 덧붙인다
  const formatHelp =
    input === 'lines'
      ? t('kasl.settings.help.list')
      : input === 'number'
        ? integerHelp(item, t, locale)
        : undefined;
  const help =
    item.help === null
      ? (formatHelp ?? null)
      : formatHelp === undefined
        ? item.help
        : `${item.help} ${formatHelp}`;
  const common = {
    label: valueLabel,
    value: text,
    error: errors.value,
    onChange,
    ...settingHelpProps(item, help),
  };

  return (
    <AdminForm onSubmit={save} className="gap-4" data-kasl-setting-cell={cell.locale ?? ''}>
      {forms.stale && (
        <ConflictNotice
          onReload={() => {
            reloadLatest({ refetch: onConflict }, () => {
              forms.discard();
              status.reset();
            });
          }}
        />
      )}
      {input === 'boolean' ? (
        <RadioGroupField
          {...common}
          name={`${item.key}:${cell.locale ?? ''}`}
          inputRef={setValueRef}
          options={[
            { value: 'true', label: item.optionLabels['true'] ?? t('kasl.settings.on') },
            { value: 'false', label: item.optionLabels['false'] ?? t('kasl.settings.off') },
          ]}
        />
      ) : input === 'enum' ? (
        <SelectField
          {...common}
          inputRef={setValueRef}
          options={item.options.map((option) => ({
            value: option,
            label: optionLabel(item, option, t),
          }))}
        />
      ) : input === 'period' ? (
        <PeriodInput {...common} allowUnset={allowsUnsetPeriod(item)} inputRef={setValueRef} />
      ) : input === 'duration' ? (
        <DurationInput {...common} inputRef={setValueRef} />
      ) : input === 'dates' ? (
        <MonthDayListInput {...common} max={MAX_MONTH_DAYS} inputRef={setValueRef} />
      ) : input === 'lines' ? (
        <TextAreaField
          {...common}
          inputRef={setValueRef}
          autoComplete="off"
          spellCheck={false}
          rows={4}
        />
      ) : input === 'number' ? (
        <NumberField {...common} {...integerFieldProps(item)} inputRef={setValueRef} />
      ) : (
        <TextField
          {...common}
          inputRef={setValueRef}
          autoComplete="off"
          {...(cell.locale === null ? {} : { lang: cell.locale })}
        />
      )}
      {item.requiresReason && (
        <TextField
          label={t('kasl.reason.label')}
          help={reasonHelp(t('kasl.reason.example.setting'))}
          required
          autoComplete="off"
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={(next) => {
            change({ reason: next });
            setErrors({ ...errors, reason: undefined });
            status.markDirty();
          }}
        />
      )}
      <CellState item={item} cell={cell} />
      {/* 결과 줄은 버튼에 붙인다: 떨어져 있으면 바로 아래 다른 언어 칸의 것으로 보인다 */}
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap gap-2">
          <Button
            ref={saveRef}
            type="submit"
            variant="primary"
            aria-disabled={busy ? true : undefined}
            aria-label={
              language === null
                ? t('kasl.settings.saveOf', { label: item.label })
                : t('kasl.settings.saveOfLanguage', { label: item.label, language })
            }
          >
            {t('kasl.content.save.action')}
          </Button>
          {cell.stored && isResettable(item, cell) && (
            <Button
              aria-disabled={busy ? true : undefined}
              aria-label={
                language === null
                  ? t('kasl.settings.resetOf', { label: item.label })
                  : t('kasl.settings.resetOfLanguage', { label: item.label, language })
              }
              onClick={() => {
                if (busy) return;
                const reasonError = missingReason();
                if (reasonError !== undefined) {
                  fail({ reason: reasonError });
                  return;
                }
                setResetting(true);
              }}
            >
              {t('kasl.settings.reset')}
            </Button>
          )}
        </div>
        <ActionStatus state={status.state} />
      </div>
      <ConfirmDialog
        open={resetting}
        title={t('kasl.settings.reset')}
        description={resetBody}
        confirmLabel={t('kasl.settings.reset')}
        busy={busy}
        onConfirm={reset}
        onCancel={() => {
          if (!busy) setResetting(false);
        }}
      />
    </AdminForm>
  );
}

/**
 * AI 크롤러 설정 칸의 앞단(CDN·WAF) 안내. 앞단 맞추기(`kasl.seo.ai-crawlers-edge-sync`)를 켠 사이트만 "바꾸면 운영자에게
 * 자동으로 알립니다"라고 말한다. 이 키는 최고관리자에게만 보이므로 상태 API를 불러도 된다
 */
function AiCrawlerEdgeHelp() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const status = useQuery({
    queryKey: apiKey(AI_CRAWLERS_STATUS_URL),
    queryFn: ({ signal }) => api.aiCrawlers(signal),
  });
  if (status.data === undefined) return null;
  return (
    <p className="text-text-muted">
      {t(status.data.edgeSync ? 'kasl.settings.ai.edgeSync.on' : 'kasl.settings.ai.edgeSync.off')}
    </p>
  );
}

interface SettingCardProps {
  item: SettingItem;
  onSaved: (item: SettingItem) => void;
  onConflict: ReloadSettings;
}

function SettingCard({ item, onSaved, onConflict }: SettingCardProps) {
  const t = useKaslAdminT();
  const headingId = useId();
  const dedicated = item.screen ?? DEDICATED_SCREEN[item.key];
  // 전용 화면이 있는 키는 요약과 링크만, JSON 값은 구조가 있어 글 상자로 고치게 두지 않는다
  const viewOnly = item.readOnly || item.format === 'json' || item.screen !== null;
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-setting={item.key}
    >
      <h2 id={headingId} className="text-lg font-bold">
        {item.label}
      </h2>
      {/* 고치는 칸이 있으면 설명은 그 칸의 도움말이 된다(칸의 설명으로 읽힌다) */}
      {viewOnly && <SettingHelpText item={item} />}
      {item.key === AI_CRAWLERS_KEY && <AiCrawlerEdgeHelp />}
      {(item.requiresReauth || item.readOnly) && (
        <p className="flex flex-wrap gap-2">
          {item.readOnly && <StatusBadge>{t('kasl.settings.badge.readOnly')}</StatusBadge>}
          {item.requiresReauth && !item.readOnly && (
            <StatusBadge tone="info">{t('kasl.settings.badge.reauth')}</StatusBadge>
          )}
        </p>
      )}
      {viewOnly ? (
        // 전용 화면이 자기 검사를 거쳐 바꾸는 키다. 여기서는 값만 보인다
        <>
          {item.format === 'json' && item.values.every((cell) => cell.summary === null) ? (
            <p>{t('kasl.settings.json.dedicated')}</p>
          ) : (
            <dl className="flex flex-col gap-1">
              {item.values.map((cell) => (
                <div key={cell.locale ?? ''} className="flex flex-wrap gap-2">
                  <dt className="font-medium">{t('kasl.settings.current')}</dt>
                  <dd>{cell.summary ?? describeValue(item, cell.value, t)}</dd>
                </div>
              ))}
            </dl>
          )}
          {dedicated !== undefined && (
            <p>
              <TextLink to={dedicated}>
                {t('kasl.settings.toDedicated', { label: item.label })}
              </TextLink>
            </p>
          )}
        </>
      ) : (
        // 언어별 칸 사이는 칸과 그 결과 줄 사이보다 넓게 띄운다
        <div className="flex flex-col gap-6">
          {item.values.map((cell) => (
            <CellForm
              key={cell.locale ?? ''}
              item={item}
              cell={cell}
              onSaved={onSaved}
              onConflict={onConflict}
            />
          ))}
        </div>
      )}
    </section>
  );
}

/** AI 크롤러 설정의 상태: 지금 값, 앞단(CDN·WAF) 반영 대기와 [반영 완료]. 최고관리자에게만 보인다 */
function AiCrawlerSection({ labels }: { labels: Readonly<Record<string, string>> }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const [busy, setBusy] = useState(false);
  const status = useQuery({
    queryKey: apiKey(AI_CRAWLERS_STATUS_URL),
    queryFn: ({ signal }) => api.aiCrawlers(signal),
  });
  if (status.data === undefined) return null;
  const { policy, customized, edgeSync, edgePending, pendingPolicy, changedAt, alertRecipients } =
    status.data;
  // 값의 이름은 설정 목록의 이름표(서버 문구)를 쓴다
  const name = (value: AiCrawlerStatus['policy']) => labels[value] ?? value;

  const confirm = () => {
    if (busy) return;
    setBusy(true);
    api
      .confirmAiCrawlers()
      .then(
        (next) => {
          queryClient.setQueryData(apiKey(AI_CRAWLERS_STATUS_URL), next);
          void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
          notify(t('kasl.settings.ai.confirmed'));
          // 누른 버튼이 사라진다
          if (headingRef.current !== null) focusByCode(headingRef.current);
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <section
      aria-labelledby="kasl-ai-crawlers"
      className="border-line rounded-card flex flex-col gap-3 border p-4"
    >
      <h2 id="kasl-ai-crawlers" ref={headingRef} tabIndex={-1} className="text-lg font-bold">
        {t('kasl.settings.ai.title')}
      </h2>
      <p>
        {t(customized ? 'kasl.settings.ai.current' : 'kasl.settings.ai.currentDefault', {
          policy: name(policy),
        })}
      </p>
      {edgePending && pendingPolicy !== null && (
        <Notice
          tone="warning"
          title={t('kasl.settings.ai.pending.title')}
          actions={
            <Button size="sm" aria-disabled={busy ? true : undefined} onClick={confirm}>
              {t('kasl.settings.ai.confirm')}
            </Button>
          }
        >
          {t('kasl.settings.ai.pending.body', { policy: name(pendingPolicy) })}
          {changedAt !== null &&
            ` ${t('kasl.settings.ai.changedAt', { at: formatDateTime(changedAt, locale) })}`}
        </Notice>
      )}
      {/* 앞단 맞추기를 끈 사이트는 원래 운영자에게 알리지 않는다 */}
      {edgeSync && alertRecipients === 0 && (
        <Notice tone="warning">{t('kasl.settings.ai.noRecipients')}</Notice>
      )}
      <p className="text-text-muted">{t('kasl.settings.ai.where')}</p>
    </section>
  );
}

/**
 * 사이트 설정 (`/site-settings`).
 *
 * - 서버는 이 관리자가 바꿀 수 있는 키만 준다. 이름과 안내는 서버가 푼 글이다.
 * - 키마다 값의 종류(`format`)에 맞는 칸을 그린다. 언어별 값을 갖는 키는 켠 언어마다 칸과 [저장]이 따로 있다.
 * - 재인증이 필요한 키는 저장할 때 패스키 확인 창이 뜬다(API 클라이언트가 한다). 사유가 필요한 키는 사유 칸이 있다.
 * - 전용 화면에서만 바꾸는 키(`readOnly`)는 값만 보이고 그 화면으로 가는 링크를 둔다. 서버도 409 `setting-read-only`로 막는다.
 * - 값의 뜻(범위, 법정 기준)은 서버가 검사한다. 거부한 이유는 그 칸 옆에 서버의 글로 보인다.
 * - AI 크롤러 설정을 바꾸면 운영자가 앞단 설정을 맞출 때까지 "반영 대기"가 보인다(검색·AI 수집 탭).
 * - 기본 정보 탭은 사이트 이름 → 로고 → 관리자 화면 모양(색)이다. 처리방침에 적는 정보와 열람 요구에 답변할 때 넣는 안내 문구는
 *   둘째 탭 "개인정보 처리방침"에 모은다. 초안 작성 도우미에서 답한 내용은 보이지 않는다(그 화면에서만 보고 바꾼다).
 * - 설정은 묶음(`group`)별 탭으로 나뉜다(APG Tabs). 보고 있는 탭은 주소의 `?tab=<묶음 id>`에 남고(기록을 쌓지 않는다),
 *   없거나 틀린 값이면 첫 탭이다. 다른 화면에서 한 탭으로 바로 오려면 `settingsTabPath(id)`를 쓴다.
 */
export function SiteSettingsPage() {
  return (
    <LeaveGuardScope>
      <SiteSettings />
    </LeaveGuardScope>
  );
}

function SiteSettings() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const api = useSiteApi();
  const queryClient = useQueryClient();
  const tabParam = useTabParam();
  const settings = useQuery({
    queryKey: apiKey(SETTINGS_URL),
    queryFn: ({ signal }) => api.settings(signal),
  });
  const sections = useSettingsSections().filter(
    (section) => me.superAdmin || !section.superAdminOnly,
  );

  const header = (
    <PageHeader title={t('kasl.settings.title')} description={t('kasl.settings.description')} />
  );
  // 관리자 화면 모양·처리방침 연락처·AI 수집 차단·모듈의 구역은 따로 와서 받기 전에는 그리지 않는다. 늦게 오면 탭 위쪽에
  // 붙어 아래의 설정 카드와 [저장]을 민다: 첫 응답이 모두 온 뒤 한 번에 보인다. 감춘 탭의 구역도 함께 마운트되어 센다
  const settled = useFirstLoadsSettled(!settings.isPending);
  if (settings.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(settings)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void settings.refetch()} />
      </>
    );
  }

  const onFormSaved = (saved: readonly SettingItem[]) => {
    queryClient.setQueryData<SettingItem[]>(apiKey(SETTINGS_URL), (current) =>
      current?.map((item) => saved.find((each) => each.key === item.key) ?? item),
    );
    // 머리글과 창 제목의 사이트 이름은 화면을 열 때 서버가 HTML에 적은 값이다: 저장한 이름으로 바로 바꾼다
    const name = saved
      .find((each) => each.key === SITE_NAME_KEY)
      ?.values.find((cell) => cell.locale === locale)?.value;
    if (typeof name === 'string' && name !== '') applyAdminSiteName(name);
  };
  const onSaved = (saved: SettingItem) => {
    onFormSaved([saved]);
    if (saved.key === AI_CRAWLERS_KEY) {
      void queryClient.invalidateQueries({ queryKey: apiKey(AI_CRAWLERS_STATUS_URL) });
      void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
    }
  };

  // 관리자 화면의 대표 색·로고는 카드가 아니라 "사이트 로고"·"관리자 화면 모양" 구역이 미리 보기와 함께 다룬다.
  // 처리방침에 적는 정보도 여러 칸을 함께 검사하고 저장하므로 전용 구역이 다룬다. 열람 요구에 답변할 때 넣는 안내 문구도 전용 구역이다.
  // 초안 작성 도우미의 답은 어느 탭에도 보이지 않는다
  // 모듈의 전용 구역이 다루는 키도 카드에서 뺀다. 탭은 그 키로도 만든다(구역만 있는 탭도 보이게)
  const sectionKeys = new Set([
    ...sections.flatMap((section) => section.keys),
    ...ADMIN_THEME_SETTING_KEYS,
    ...POLICY_CONTACT_SETTING_KEYS,
    ...ACCESS_RESPONSE_SETTING_KEYS,
    POLICY_ANSWERS_SETTING_KEY,
  ]);
  const aiCrawlerLabels =
    settings.data.find((item) => item.key === AI_CRAWLERS_KEY)?.optionLabels ?? {};
  const tabs = groupSettings(settings.data).map((tab) => ({
    ...tab,
    items: tab.items.filter(
      (item) => !sectionKeys.has(item.key) && !item.key.startsWith(BUSINESS_INFO_SETTING_PREFIX),
    ),
  }));
  const selected = tabParam.selected(tabs.map((tab) => tab.id));
  // 설정 카드 말고 화면이 따로 그리는 구역은 맞는 탭에 둔다. 그 탭이 없으면(바꿀 수 있는 설정이 없으면) 탭 위에 둔다.
  // 기본 정보 탭은 사이트 이름(카드) → 사이트 로고 → 관리자 화면 모양(색)의 순서다: 꼭 채울 것이 먼저, 화면 꾸미기가 뒤다.
  // 로고와 관리자 화면 모양은 누구에게나 보인다. 최고관리자가 아니면 읽기 전용이다
  const look: ExtraSection[] = [
    { group: SETTING_GROUPS.basic, node: <AdminLogoSection key="admin-logo" />, after: true },
    { group: SETTING_GROUPS.basic, node: <AdminThemeSection key="admin-theme" />, after: true },
  ];
  const extras: ExtraSection[] = me.superAdmin
    ? [
        ...look,
        // 개인정보 처리방침 탭: 처리방침에 적는 정보 → 열람 요구에 답변할 때 넣는 안내 문구
        { group: SETTING_GROUPS.privacy, node: <PolicyContactsSection key="policy-contacts" /> },
        {
          group: SETTING_GROUPS.privacy,
          node: <AccessResponseNoticeSection key="access-response-notice" />,
        },
        {
          group: SETTING_GROUPS.search,
          node: <AiCrawlerSection key="ai-crawlers" labels={aiCrawlerLabels} />,
        },
        // 정기 점검 탭: 점검 기록의 보관 기간(설정 파일 값, 보기만). 점검 API처럼 최고관리자 전용이다.
        // 정기 점검 탭이 없는 구성(코어에는 늘 있다)에서는 탭 위로 올리지 않는다
        ...(tabs.some((tab) => tab.id === SETTING_GROUPS.review)
          ? [
              {
                group: SETTING_GROUPS.review,
                node: <ReviewRetentionSection key="review-retention" />,
                after: true,
              },
            ]
          : []),
      ]
    : look;
  // 모듈의 전용 구역은 그 탭의 맨 위에 둔다
  extras.unshift(
    ...sections.map((section, index) => ({
      group: section.group,
      node: <section.component key={`module-section-${index}`} />,
    })),
  );
  const orphans = extras.filter((extra) => !tabs.some((tab) => tab.id === extra.group));

  return (
    <WhenSettled settled={settled}>
      {header}
      {orphans.length > 0 && (
        <div className="mb-6 flex flex-col gap-4">{orphans.map((extra) => extra.node)}</div>
      )}
      {tabs.length === 0 ? (
        <EmptyState title={t('kasl.settings.empty')} description={t('kasl.settings.emptyBody')} />
      ) : (
        <AdminTabs
          label={t('kasl.settings.tabs')}
          {...(selected === undefined ? {} : { value: selected })}
          onChange={tabParam.select}
          items={tabs.map((tab) => ({
            id: tab.id,
            label: tab.title,
            panel: (
              <div className="flex flex-col gap-4" data-kasl-setting-group={tab.id}>
                {extras
                  .filter((extra) => extra.group === tab.id && extra.after !== true)
                  .map((extra) => extra.node)}
                {tabEntries(tab.items).map((entry) =>
                  entry.form === null ? (
                    <SettingCard
                      key={entry.items[0]?.key}
                      item={entry.items[0] as SettingItem}
                      onSaved={onSaved}
                      onConflict={() => settings.refetch()}
                    />
                  ) : (
                    <SettingFormSection
                      key={`form-${entry.form.id}`}
                      form={entry.form}
                      items={entry.items}
                      onSaved={onFormSaved}
                      onConflict={() => settings.refetch()}
                    />
                  ),
                )}
                {extras
                  .filter((extra) => extra.group === tab.id && extra.after === true)
                  .map((extra) => extra.node)}
              </div>
            ),
          }))}
        />
      )}
    </WhenSettled>
  );
}
