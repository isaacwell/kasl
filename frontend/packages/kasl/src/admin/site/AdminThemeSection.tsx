import { useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type RefObject, type SyntheticEvent, useRef, useState } from 'react';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { AdminThemeColors, AdminThemePalette, AdminThemeState } from '../../api/types.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { useField } from '../../headless/form.ts';
import {
  FieldError,
  FieldMark,
  controlClass,
  helpClass,
  labelClass,
  useMoreHelp,
} from '../../ui/form.tsx';
import { contrastRatio, parseColor } from '../../theme/contrast.ts';
import {
  ADMIN_THEME_CHECK_URL,
  ADMIN_THEME_URL,
  applyAdminTheme,
  servedAdminBase,
  useAdminThemeApi,
} from '../admin-theme.ts';
import {
  ActionStatus,
  type ActionStatusControl,
  type FailOptions,
  useActionStatus,
} from '../ActionStatus.tsx';
import { AdminForm } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { CheckIcon } from '../icons.tsx';
import {
  ImageSlotField,
  imageFieldProblem,
  loadImageFieldValue,
  toImageRequest,
} from '../content/fields.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useFileApi } from '../content/hooks.ts';
import { useHeldForms } from '../held-forms.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import type { ImageFieldValue } from '../../editor/upload/types.ts';

/** 로고를 올리는 이미지 슬롯(로고와 그림, PNG 투명도 유지). 서버 `AdminThemes.LOGO_SLOT` */
const LOGO_SLOT = 'logo';

/**
 * 미리 보기의 바탕·글자. `admin-tokens.css`의 surface·text와 같다(서버 `AdminTheme`의 값과 `AdminThemeTokensTest`가 비교한다).
 * 미리 보기는 지금 화면의 테마와 관계없이 두 테마를 나란히 보여야 해서 값을 직접 쓴다.
 */
/* eslint-disable kasl/no-raw-color -- 지금 테마와 관계없이 두 테마의 바탕을 나란히 칠하는 기준값이다 */
const PREVIEW = {
  light: { surface: '#ffffff', text: '#1a1c20', track: '#dde0e5' },
  dark: { surface: '#1b1c1f', text: '#e6e7e9', track: '#34363c' },
} as const;
/* eslint-enable kasl/no-raw-color */

const HEX = /^#[0-9a-f]{6}$/;

/** 사람이 적은 값을 서버가 받는 모양(`#rrggbb` 소문자)으로. `#`을 빠뜨렸으면 붙인다 */
function normalizeHex(value: string): string {
  const trimmed = value.trim().toLowerCase();
  return trimmed.startsWith('#') ? trimmed : `#${trimmed}`;
}

/** 대비를 소수 첫째 자리까지(내림: 기준을 넘는 것처럼 보이지 않게)와 기준을 넘는지 */
function ratio(foreground: string, background: string, required: number) {
  const value = contrastRatio(parseColor(foreground), parseColor(background));
  return { text: (Math.floor(value * 10) / 10).toFixed(1), pass: value >= required, required };
}

type ThemeData = AdminThemeState & { image: ImageFieldValue };

/** 관리자 화면 모양(대표 색)과 로고 구역이 함께 읽는 지금 값. 같은 쿼리 키라 한 번만 부른다 */
function useAdminThemeData() {
  const api = useAdminThemeApi();
  const files = useFileApi();
  return useQuery({
    queryKey: apiKey(ADMIN_THEME_URL),
    queryFn: async ({ signal }): Promise<ThemeData> => {
      const state = await api.state(signal);
      const image = await loadImageFieldValue(
        files,
        state.editable ? state.logo : null,
        240,
        signal,
      );
      return { ...state, image };
    },
  });
}

/** 최고관리자가 아니면 읽기 전용임을 알린다 */
function ReadOnlyNote() {
  const t = useKaslAdminT();
  return (
    <p className="flex flex-wrap items-center gap-2">
      <StatusBadge>{t('kasl.adminTheme.readOnly')}</StatusBadge>
      <span>{t('kasl.adminTheme.readOnly.body')}</span>
    </p>
  );
}

/**
 * 사이트 설정 "기본 정보" 탭의 "관리자 화면 모양" 구역. 탭의 맨 뒤에 둔다.
 *
 * - 대표 색: 적거나 고르면 서버가 두 테마의 색을 계산해(`POST /api/admin/admin-theme/check`) 미리 보기와 대비를 보인다.
 *   밝은 바탕과 3:1에 못 미치면 저장 전에 이유와 같은 색상의 더 진한 제안 색을 보이고 저장 단추를 막는다.
 * - 어두운 테마 대표 색·초점 색: 고르지 않아도 된다(비우면 대표 색에서 계산). 칸마다 왜 묻는지를 안내로 보인다.
 *   초점 색은 대표 색과 같은 방식으로 확인하고, 대표 색과 거의 같으면 따로 고를 까닭이 없다고 알린다.
 * - 저장하면 테마 스타일을 새로 고침 없이 바꾼다.
 * - 최고관리자만 바꾼다. 다른 관리자에게는 같은 구역이 읽기 전용으로 보인다(서버도 403으로 막는다).
 */
export function AdminThemeSection() {
  const t = useKaslAdminT();
  // 저장하면 폼이 새 값으로 다시 그려진다. 새로 생긴 상태 줄의 글은 읽히지 않으므로 상태 줄은 여기서 쥔다
  const colorStatus = useActionStatus();
  const theme = useAdminThemeData();
  const colorKey = theme.data === undefined ? undefined : colorVersion(theme.data);
  const colorRef = useRemountFocus<HTMLDivElement>(colorKey, 'kasl-admin-theme');
  if (theme.data === undefined) return null;
  const data = theme.data;
  return (
    <section
      aria-labelledby="kasl-admin-theme"
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-admin-theme=""
    >
      <h2 id="kasl-admin-theme" className="text-lg font-bold">
        {t('kasl.adminTheme.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.adminTheme.description')}</p>
      {!data.editable && <ReadOnlyNote />}
      {/* 처음 설정한 뒤로는 거의 바꾸지 않는 값이라 접어 둔다(펼쳐 두면 기본 정보 탭의 아래 절반을 차지한다) */}
      <details data-kasl-admin-theme-edit="">
        <summary className="cursor-pointer underline">
          {t('kasl.adminTheme.edit.summary', { color: data.primaryColor })}
        </summary>
        <div ref={colorRef} className="mt-3">
          <ColorEditor data={data} query={theme} status={colorStatus} />
        </div>
      </details>
      {data.editable && <ActionStatus state={colorStatus.state} />}
    </section>
  );
}

/**
 * 사이트 설정 "기본 정보" 탭의 "사이트 로고" 구역. 사이트 이름 뒤, 관리자 화면 모양 앞이다.
 *
 * - 다른 이미지와 같은 업로드 검사를 거치고 대체 텍스트를 꼭 적는다.
 * - 저장하면 머리글·로그인 화면의 로고를 새로 고침 없이 바꾼다.
 * - 최고관리자만 바꾼다. 다른 관리자에게는 지금 로고가 읽기 전용으로 보인다.
 */
export function AdminLogoSection() {
  const t = useKaslAdminT();
  // 저장하면 폼이 새 값으로 다시 그려진다. 상태 줄은 여기서 쥔다
  const logoStatus = useActionStatus();
  const theme = useAdminThemeData();
  const logoRef = useRemountFocus<HTMLDivElement>(theme.data?.logoVersion, 'kasl-admin-theme-logo');
  if (theme.data === undefined) return null;
  const data = theme.data;
  return (
    <section
      aria-labelledby="kasl-admin-theme-logo"
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-admin-theme-logo=""
    >
      <h2 id="kasl-admin-theme-logo" className="text-lg font-bold">
        {t('kasl.adminTheme.logo.title')}
      </h2>
      <p className="text-text-muted">{t('kasl.adminTheme.logo.help')}</p>
      {!data.editable && <ReadOnlyNote />}
      <div ref={logoRef} className="contents">
        <LogoEditor data={data} query={theme} status={logoStatus} />
      </div>
      {data.editable && <ActionStatus state={logoStatus.state} />}
    </section>
  );
}

/** 색 셋의 버전을 한 글로 모은다 */
const colorVersion = (data: ThemeData) =>
  [
    data.primaryColor,
    data.version ?? 'none',
    data.darkVersion ?? 'none',
    data.focusVersion ?? 'none',
  ].join(':');

interface EditorProps {
  data: ThemeData;
  query: UseQueryResult<ThemeData>;
  status: ActionStatusControl;
}

interface PartProps {
  data: ThemeData;
  status: ActionStatusControl;
  onEdit: () => void;
  /** 저장했거나 되돌렸다. 새 내용이 오면 그 값으로 다시 채운다 */
  onSaved: () => void;
  /** 409: 최신 내용을 불러온다. 쓰던 칸은 그대로 둔다 */
  onConflict: () => Promise<unknown>;
}

/** 고치는 동안 폼의 바탕을 붙들어 둔다(`useHeldForms`): 다른 관리자가 먼저 바꿔도 쓰던 칸을 지우지 않는다 */
function useEditor({ data, query, status }: EditorProps, versionOf: (data: ThemeData) => string) {
  const forms = useHeldForms(data, versionOf);
  const reloadLatest = useReloadLatest();
  const form = forms.form('edit');
  const props: PartProps = {
    data: form.data,
    status,
    onEdit: form.edit,
    onSaved: () => {
      form.edit(false);
    },
    onConflict: () => forms.conflict(() => query.refetch()),
  };
  return {
    key: form.key,
    props,
    notice: forms.stale && (
      <ConflictNotice
        onReload={() => {
          reloadLatest(query, () => {
            forms.discard();
            status.reset();
          });
        }}
      />
    ),
  };
}

function ColorEditor(editor: EditorProps) {
  const { key, props, notice } = useEditor(editor, colorVersion);
  return (
    <>
      {notice}
      <ColorPart key={key} {...props} />
    </>
  );
}

function LogoEditor(editor: EditorProps) {
  const { key, props, notice } = useEditor(editor, (data) => String(data.logoVersion));
  return (
    <>
      {notice}
      <LogoPart key={key} {...props} />
    </>
  );
}

/** 저장 결과를 화면 전체에 알린다: 질의 값, 머리글 로고, 테마 스타일 */
function useApply() {
  const queryClient = useQueryClient();
  const files = useFileApi();
  return async (next: AdminThemeState) => {
    applyAdminTheme(next, servedAdminBase());
    const image = await loadImageFieldValue(files, next.editable ? next.logo : null, 240);
    queryClient.setQueryData<ThemeData>(apiKey(ADMIN_THEME_URL), { ...next, image });
  };
}

function Swatches({
  label,
  colors,
  mode,
}: {
  label: string;
  colors: AdminThemeColors;
  mode: 'light' | 'dark';
}) {
  const t = useKaslAdminT();
  const base = PREVIEW[mode];
  const ratios = [
    ['button', ratio(colors.onFill, colors.fill, 4.5)],
    ['background', ratio(colors.primary, base.surface, 3)],
    ['link', ratio(colors.link, base.surface, 4.5)],
    ['focus', ratio(colors.focus, base.surface, 3)],
  ] as const;
  const failed = ratios.filter(([, value]) => !value.pass).length;
  return (
    <figure className="border-line rounded-control flex min-w-56 flex-1 flex-col gap-2 border p-3">
      <figcaption className="font-medium">{label}</figcaption>
      {/* 두 테마를 나란히 보이려고 값을 직접 칠한다(인라인 style 속성은 CSP가 허용한다) */}
      <div
        className="rounded-control flex flex-col gap-3 p-3"
        style={{ backgroundColor: base.surface, color: base.text }}
        aria-hidden="true"
      >
        {/* 주 버튼: 채움 색과 그 위의 글자 */}
        <span
          className="rounded-control inline-flex min-h-10 w-fit items-center px-4 font-bold"
          style={{ backgroundColor: colors.fill, color: colors.onFill }}
        >
          {t('kasl.adminTheme.preview.button')}
        </span>
        {/* 선택 표시: 옅은 바탕(보조) + 굵은 글자 + 끝의 체크(표시 색) */}
        <span
          className="rounded-control flex items-center gap-2 px-3 py-2 font-bold"
          style={{ backgroundColor: colors.selected }}
        >
          {t('kasl.adminTheme.preview.selected')}
          <span className="ms-auto inline-flex" style={{ color: colors.primary }}>
            <CheckIcon className="size-5 shrink-0" />
          </span>
        </span>
        {/* 진행 막대: 빈 부분(track)과 채운 부분(표시 색) */}
        <span
          className="flex h-2 w-28 overflow-hidden rounded-full"
          style={{ backgroundColor: base.track }}
        >
          <span className="w-2/3 rounded-full" style={{ backgroundColor: colors.primary }} />
        </span>
        {/* 링크: 색과 밑줄 */}
        <span className="underline underline-offset-2" style={{ color: colors.link }}>
          {t('kasl.adminTheme.preview.link')}
        </span>
        {/* 초점 표시: 2px 틈 + 2px 선 */}
        <span
          className="rounded-control w-fit px-3 py-1 outline-2 outline-offset-2 outline-solid"
          style={{ outlineColor: colors.focus }}
        >
          {t('kasl.adminTheme.preview.focus')}
        </span>
      </div>
      <p className="text-text-muted text-sm">
        {t('kasl.adminTheme.preview.values', {
          fill: colors.fill,
          primary: colors.primary,
          link: colors.link,
          focus: colors.focus,
        })}
      </p>
      {/* 대비는 결과를 글로 한 줄 보이고(색만으로 통과를 알리지 않는다), 항목마다의 값·기준은 펼쳐 본다 */}
      <p className="text-sm" data-kasl-admin-theme-ratio-result="">
        {failed === 0
          ? t('kasl.adminTheme.ratio.allPass')
          : t('kasl.adminTheme.ratio.someFail', { count: failed })}
      </p>
      <details className="text-sm">
        <summary className="cursor-pointer underline">{t('kasl.adminTheme.ratio.details')}</summary>
        <ul className="text-text-muted mt-1 flex flex-col gap-0.5" data-kasl-admin-theme-ratios="">
          {ratios.map(([name, value]) => (
            <li key={name}>
              {t('kasl.adminTheme.ratio.item', {
                name: t(`kasl.adminTheme.ratio.${name}`),
                ratio: value.text,
                required: value.required,
                result: t(value.pass ? 'kasl.adminTheme.ratio.pass' : 'kasl.adminTheme.ratio.fail'),
              })}
            </li>
          ))}
        </ul>
      </details>
    </figure>
  );
}

/**
 * 색 하나를 적거나 팔레트에서 고르는 칸. 레이블은 위, 도움말은 아래다. 한 줄에 [색 견본 + #rrggbb 칸] [팔레트] [비우고 대표 색에서 계산]을
 * 놓고, 좁은 화면(320px)에서는 칸이 한 줄에 남고 단추가 다음 줄로 간다. 고르지 않아도 되는 칸을 비우면 견본은 빗금이고
 * "대표 색에서 계산: #xxxxxx"가 보인다(빈칸에 뜻을 싣지 않는다).
 */
function ColorInput({
  label,
  required = false,
  pickerLabel,
  help,
  moreHelp,
  value,
  fallback,
  computed,
  error,
  inputRef,
  clearLabel,
  optional = false,
  onChange,
}: {
  label: string;
  required?: boolean;
  pickerLabel: string;
  help: string;
  /** 접어 두는 보조 도움말((?) 버튼) */
  moreHelp?: string;
  value: string;
  /** 칸이 비었거나 틀렸을 때 팔레트에 보일 색 */
  fallback: string;
  /** 고르지 않아도 되는 칸이 비었을 때 대신 쓰는 계산한 색 */
  computed?: string;
  error: string | undefined;
  inputRef: RefObject<HTMLInputElement | null>;
  /** 있으면 비우기 단추를 보인다 */
  clearLabel?: string;
  /** 레이블 끝에 " (선택)"을 붙인다: 대표 색만 필수이고 나머지 둘은 선택이다 */
  optional?: boolean;
  onChange: (value: string) => void;
}) {
  const t = useKaslAdminT();
  const field = useField({ error, hasHelp: true, required });
  // 비우면 비우기 버튼이 사라진다
  const focusAfterRender = useFocusAfterRender();
  const more = useMoreHelp(label, moreHelp);
  const normalized = normalizeHex(value);
  const empty = value.trim() === '';
  const shown = HEX.test(normalized)
    ? normalized
    : empty && computed !== undefined
      ? computed
      : null;
  return (
    <div className="flex flex-col gap-1.5" data-kasl-color-field="">
      <div className="flex min-h-6 flex-wrap items-center gap-x-1">
        <label {...field.labelProps} className={labelClass}>
          {label}
          <FieldMark required={required} optional={optional} />
        </label>
        {more.button}
      </div>
      {more.panel}
      <div className="flex flex-wrap items-center gap-2">
        <div className="flex items-center gap-2">
          {/* 견본: 비운 선택 칸은 빗금(계산한 색은 아래 글로 적는다) */}
          <span
            aria-hidden="true"
            className={`border-line-strong rounded-control size-10 shrink-0 border ${
              empty && computed !== undefined ? 'kasl-hatch' : ''
            }`}
            style={empty || shown === null ? undefined : { backgroundColor: shown }}
          />
          <input
            {...field.controlProps}
            ref={inputRef}
            className={`${controlClass} w-40`}
            autoComplete="off"
            spellCheck={false}
            maxLength={7}
            value={value}
            onChange={(event) => {
              onChange(event.currentTarget.value);
            }}
          />
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <input
            type="color"
            aria-label={pickerLabel}
            value={shown ?? fallback}
            className="border-line-strong rounded-control h-10 w-14 cursor-pointer border"
            onChange={(event) => {
              onChange(event.currentTarget.value);
            }}
          />
          {clearLabel !== undefined && !empty && (
            <Button
              onClick={() => {
                onChange('');
                focusAfterRender(inputRef);
              }}
            >
              {clearLabel}
            </Button>
          )}
        </div>
      </div>
      {empty && computed !== undefined && (
        <p data-kasl-color-computed="">{t('kasl.adminTheme.computed', { color: computed })}</p>
      )}
      <p {...field.helpProps} className={helpClass}>
        {help}
      </p>
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </div>
  );
}

/** 고르지 않아도 되는 색 칸의 값: 비었으면 빈 문자열(대표 색에서 계산) */
function optionalHex(value: string): string {
  return value.trim() === '' ? '' : normalizeHex(value);
}

type ColorField = 'primaryColor' | 'darkPrimaryColor' | 'focusColor';

const COLOR_FIELDS: readonly ColorField[] = ['primaryColor', 'darkPrimaryColor', 'focusColor'];

function ColorPart({ data, status, onEdit, onSaved, onConflict }: PartProps) {
  const t = useKaslAdminT();
  const api = useAdminThemeApi();
  const notify = useNotify();
  const apply = useApply();
  const primaryRef = useRef<HTMLInputElement>(null);
  const darkRef = useRef<HTMLInputElement>(null);
  const focusRef = useRef<HTMLInputElement>(null);
  const refs: Record<ColorField, RefObject<HTMLInputElement | null>> = {
    primaryColor: primaryRef,
    darkPrimaryColor: darkRef,
    focusColor: focusRef,
  };
  const [text, setText] = useState<Record<ColorField, string>>({
    primaryColor: data.primaryColor,
    darkPrimaryColor: data.darkPrimaryColor ?? '',
    focusColor: data.focusColor ?? '',
  });
  const [errors, setErrors] = useState<Partial<Record<ColorField, string>>>({});
  const focusAfterRender = useFocusAfterRender();
  const [busy, setBusy] = useState(false);
  const color = normalizeHex(text.primaryColor);
  const dark = optionalHex(text.darkPrimaryColor);
  const focus = optionalHex(text.focusColor);
  const invalid: ColorField[] = [];
  if (!HEX.test(color)) invalid.push('primaryColor');
  if (dark !== '' && !HEX.test(dark)) invalid.push('darkPrimaryColor');
  if (focus !== '' && !HEX.test(focus)) invalid.push('focusColor');
  const valid = invalid.length === 0;
  const changed =
    color !== data.primaryColor ||
    dark !== (data.darkPrimaryColor ?? '') ||
    focus !== (data.focusColor ?? '');
  useUnsavedInput(changed);
  const checked = useQuery({
    queryKey: [ADMIN_THEME_CHECK_URL, color, dark, focus],
    queryFn: ({ signal }) =>
      api.check({ primaryColor: color, darkPrimaryColor: dark, focusColor: focus }, signal),
    enabled: data.editable && valid && changed,
    staleTime: Infinity,
    retry: false,
  });
  const palette: AdminThemePalette | undefined = !changed
    ? data.palette
    : valid
      ? checked.data
      : undefined;
  const usable = palette !== undefined && palette.problems.length === 0;
  const customized =
    data.primaryColor !== data.defaultPrimaryColor ||
    data.darkPrimaryColor !== null ||
    data.focusColor !== null;

  const change = (field: ColorField) => (value: string) => {
    setText((current) => ({ ...current, [field]: value }));
    setErrors((current) => ({ ...current, [field]: undefined }));
    status.markDirty();
    onEdit();
  };

  /** 틀린 색을 모두 표시하고 첫 칸으로 간다 */
  const showErrors = (found: Partial<Record<ColorField, string>>) => {
    setErrors(found);
    const first = COLOR_FIELDS.find((field) => found[field] !== undefined);
    if (first === undefined) return;
    announce(found[first] ?? '', 'assertive');
    refs[first].current?.focus();
  };

  const fail = async (error: unknown, as: FailOptions['as'] = 'save') => {
    if (isConflict(error)) {
      // 현재 값을 다 불러온 뒤에 서버의 이유와 함께 알린다
      const kept = (await onConflict().catch(() => undefined)) === 'kept';
      status.fail(error, { as, reloaded: true, kept });
      return;
    }
    if (isApiError(error, 'validation')) {
      const found: Partial<Record<ColorField, string>> = {};
      for (const item of error.fieldErrors) {
        const field = COLOR_FIELDS.find((each) => each === item.field);
        if (field !== undefined) found[field] ??= item.message;
      }
      if (Object.keys(found).length > 0) {
        showErrors(found);
        status.failAtField({ as });
        return;
      }
    }
    status.fail(error, { as });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (invalid.length > 0) {
      const message = t('kasl.adminTheme.color.invalid');
      showErrors(Object.fromEntries(invalid.map((field) => [field, message])));
      return;
    }
    if (!usable) return;
    setBusy(true);
    status.start();
    api
      .changeColor({
        primaryColor: color,
        version: data.version,
        darkPrimaryColor: dark,
        darkVersion: data.darkVersion,
        focusColor: focus,
        focusVersion: data.focusVersion,
      })
      .then(async (next) => {
        // 같은 화면에 머물므로 결과는 상태 줄만 알린다
        status.succeed((time) => t('kasl.adminTheme.color.saved', { time }));
        onSaved();
        await apply(next);
      }, fail)
      .finally(() => {
        setBusy(false);
      });
  };

  const reset = () => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.content.working'));
    api
      .resetColor({
        version: data.version,
        darkVersion: data.darkVersion,
        focusVersion: data.focusVersion,
      })
      .then(
        async (next) => {
          // 되돌리면 [기본값으로 되돌리기] 버튼이 사라진다(화면 구성이 바뀐다): 알림 영역이 알린다
          status.reset();
          onSaved();
          await apply(next);
          notify(t('kasl.adminTheme.color.resetDone'));
        },
        (error: unknown) => fail(error, 'action'),
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const previews =
    palette === undefined ? null : (
      <div className="flex flex-wrap gap-3">
        <Swatches label={t('kasl.adminTheme.preview.light')} colors={palette.light} mode="light" />
        <Swatches label={t('kasl.adminTheme.preview.dark')} colors={palette.dark} mode="dark" />
      </div>
    );

  const suggestion = palette?.suggestion ?? null;
  const focusSuggestion = palette?.focusSuggestion ?? null;

  return (
    <section
      aria-labelledby="kasl-admin-theme-color"
      className="flex flex-col gap-3"
      data-kasl-admin-theme-color=""
    >
      <h3 id="kasl-admin-theme-color" className="font-bold">
        {t('kasl.adminTheme.color.title')}
      </h3>
      {data.editable ? (
        <AdminForm onSubmit={save}>
          <p className="text-text-muted">{t('kasl.adminTheme.color.help')}</p>
          <ColorInput
            label={t('kasl.adminTheme.color.field')}
            required
            pickerLabel={t('kasl.adminTheme.color.picker')}
            help={t('kasl.adminTheme.color.why')}
            moreHelp={t('kasl.adminTheme.color.why.more')}
            value={text.primaryColor}
            fallback={data.primaryColor}
            error={errors.primaryColor}
            inputRef={primaryRef}
            onChange={change('primaryColor')}
          />
          <ColorInput
            label={t('kasl.adminTheme.dark.field')}
            pickerLabel={t('kasl.adminTheme.dark.picker')}
            help={t('kasl.adminTheme.dark.why')}
            moreHelp={t('kasl.adminTheme.dark.why.more')}
            value={text.darkPrimaryColor}
            fallback={palette?.dark.primary ?? data.palette.dark.primary}
            computed={palette?.dark.primary ?? data.palette.dark.primary}
            error={errors.darkPrimaryColor}
            inputRef={darkRef}
            clearLabel={t('kasl.adminTheme.dark.clear')}
            optional
            onChange={change('darkPrimaryColor')}
          />
          <ColorInput
            label={t('kasl.adminTheme.focus.field')}
            pickerLabel={t('kasl.adminTheme.focus.picker')}
            help={t('kasl.adminTheme.focus.why')}
            moreHelp={`${t('kasl.adminTheme.focus.why.more')} ${t('kasl.adminTheme.focus.forcedColors')}`}
            value={text.focusColor}
            fallback={palette?.light.focus ?? data.palette.light.focus}
            computed={palette?.light.focus ?? data.palette.light.focus}
            error={errors.focusColor}
            inputRef={focusRef}
            clearLabel={t('kasl.adminTheme.focus.clear')}
            optional
            onChange={change('focusColor')}
          />
          {changed && valid && checked.isFetching && (
            <p role="status">{t('kasl.adminTheme.color.checking')}</p>
          )}
          {palette !== undefined && palette.problems.length > 0 && (
            <Notice
              tone="warning"
              title={t('kasl.adminTheme.color.problem.title')}
              actions={
                suggestion === null && focusSuggestion === null ? undefined : (
                  <>
                    {suggestion !== null && (
                      <Button
                        size="sm"
                        onClick={() => {
                          change('primaryColor')(suggestion);
                          focusAfterRender(refs.primaryColor);
                        }}
                      >
                        {t('kasl.adminTheme.color.useSuggestion')}
                      </Button>
                    )}
                    {focusSuggestion !== null && (
                      <Button
                        size="sm"
                        onClick={() => {
                          change('focusColor')(focusSuggestion);
                          focusAfterRender(refs.focusColor);
                        }}
                      >
                        {t('kasl.adminTheme.focus.useSuggestion')}
                      </Button>
                    )}
                  </>
                )
              }
            >
              {palette.problems.map((problem) => (
                <span key={problem.code} className="block">
                  {t(
                    problem.code === 'focus-background'
                      ? 'kasl.adminTheme.focus.problem.background'
                      : 'kasl.adminTheme.color.problem.lightBackground',
                    { ratio: problem.ratio.toFixed(2), required: problem.required },
                  )}
                </span>
              ))}
              {suggestion !== null && (
                <span className="block">
                  {t('kasl.adminTheme.color.suggestion', { color: suggestion })}
                </span>
              )}
              {focusSuggestion !== null && (
                <span className="block">
                  {t('kasl.adminTheme.focus.suggestion', { color: focusSuggestion })}
                </span>
              )}
            </Notice>
          )}
          {palette?.notes.includes('focus-like-primary') === true && (
            <Notice tone="info" title={t('kasl.adminTheme.focus.likePrimary.title')}>
              {t('kasl.adminTheme.focus.likePrimary')}
            </Notice>
          )}
          {previews !== null && (
            <div className="flex flex-col gap-2">
              <h4 className={labelClass}>{t('kasl.adminTheme.preview.title')}</h4>
              {previews}
            </div>
          )}
          <div className="flex flex-wrap gap-2">
            <Button
              type="submit"
              variant="primary"
              aria-disabled={busy || !changed || (valid && !usable) ? true : undefined}
            >
              {t('kasl.adminTheme.color.save')}
            </Button>
            {customized && (
              <Button aria-disabled={busy ? true : undefined} onClick={reset}>
                {t('kasl.adminTheme.color.reset')}
              </Button>
            )}
          </div>
        </AdminForm>
      ) : (
        previews
      )}
    </section>
  );
}

function LogoPart({ data, status, onEdit, onSaved, onConflict }: PartProps) {
  const t = useKaslAdminT();
  const api = useAdminThemeApi();
  const notify = useNotify();
  const apply = useApply();
  const fieldRef = useRef<HTMLDivElement>(null);
  const [value, setValue] = useState<ImageFieldValue>(data.image);
  useUnsavedInput(!sameValues(value, data.image));
  const [error, setError] = useState<string | undefined>();
  const [busy, setBusy] = useState(false);

  const fail = (message: string) => {
    setError(message);
    announce(message, 'assertive');
    // 이미지가 있으면 고칠 곳은 대체 텍스트 칸이다
    fieldRef.current
      ?.querySelector<HTMLElement>(value.image === null ? '[data-kasl-pick]' : 'input[type="text"]')
      ?.focus();
  };

  const onError = async (cause: unknown, as: FailOptions['as'] = 'save') => {
    if (isConflict(cause)) {
      // 다른 관리자가 먼저 바꿨다. 지금 로고를 다 불러온 뒤에 서버의 이유와 함께 알린다
      const kept = (await onConflict().catch(() => undefined)) === 'kept';
      status.fail(cause, { as, reloaded: true, kept });
      return;
    }
    if (isApiError(cause, 'validation')) {
      const message = cause.fieldErrors[0]?.message;
      if (message !== undefined) {
        fail(message);
        status.failAtField({ as });
        return;
      }
    }
    status.fail(cause, { as });
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (value.image === null) {
      fail(t('kasl.adminTheme.logo.required'));
      return;
    }
    if (value.description.altState !== 'DESCRIBED' || value.description.alt.trim() === '') {
      fail(t('kasl.adminTheme.logo.altRequired'));
      return;
    }
    const problem = imageFieldProblem(value);
    if (problem !== undefined) {
      fail(t(problem));
      return;
    }
    const logo = toImageRequest(value);
    if (logo === null) return;
    setError(undefined);
    setBusy(true);
    status.start();
    api
      .saveLogo({ logo, version: data.logoVersion })
      .then(async (next) => {
        status.succeed((time) => t('kasl.adminTheme.logo.saved', { time }));
        onSaved();
        await apply(next);
      }, onError)
      .finally(() => {
        setBusy(false);
      });
  };

  const remove = () => {
    if (busy) return;
    setBusy(true);
    status.start(t('kasl.content.working'));
    api
      .removeLogo({ version: data.logoVersion })
      .then(
        async (next) => {
          // 지우면 [로고 삭제] 버튼이 사라진다: 알림 영역이 알린다
          status.reset();
          onSaved();
          await apply(next);
          notify(t('kasl.adminTheme.logo.removed'));
        },
        (cause: unknown) => onError(cause, 'action'),
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const current =
    data.logoImage === null ? (
      <p>{t('kasl.adminTheme.logo.none')}</p>
    ) : (
      <p className="kasl-logo-plate bg-surface-raised rounded-control w-fit p-3">
        <img
          src={data.logoImage.url}
          alt={data.logoImage.alt}
          className="h-10 w-auto max-w-60 object-contain"
        />
      </p>
    );

  return data.editable ? (
    <AdminForm onSubmit={save}>
      <div ref={fieldRef} className="flex flex-col gap-2">
        <ImageSlotField
          label={t('kasl.adminTheme.logo.field')}
          slot={LOGO_SLOT}
          // 로고는 머리글과 로그인 화면에서 사이트를 알리는 그림이라 서버가 대체 텍스트만 받는다
          descriptionStates={['DESCRIBED']}
          value={value}
          error={error}
          onChange={(next) => {
            setValue(next);
            setError(undefined);
            status.markDirty();
            onEdit();
          }}
        />
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t('kasl.adminTheme.logo.save')}
        </Button>
        {data.logo !== null && (
          <Button aria-disabled={busy ? true : undefined} onClick={remove}>
            {t('kasl.adminTheme.logo.remove')}
          </Button>
        )}
      </div>
    </AdminForm>
  ) : (
    current
  );
}
