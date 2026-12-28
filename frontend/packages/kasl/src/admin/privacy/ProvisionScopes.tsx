import { useRemovedItemFocus } from '../../headless/a11y/focus.tsx';
import { type ReactNode, useId, useState } from 'react';
import { formatDate, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { FieldError, HelpParagraph, labelClass, RequiredMark } from '../../ui/form.tsx';
import {
  CheckboxField,
  RadioGroupField,
  SelectField,
  TextAreaField,
  NumberField,
  TextField,
} from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import {
  DataSubjectGroupFields,
  type DataSubjectGroupValue,
  EMPTY_DATA_SUBJECT_GROUP,
} from './DataSubjectGroupFields.tsx';
import { DataSubjectNames, DataSubjectPicker, useDataSubjectKinds } from './DataSubjectPicker.tsx';
import type { DataSubjectGroupPreview, DataSubjectKind } from './data-subjects-api.ts';
import type {
  ProvisionScope,
  ProvisionScopeMethod,
  ProvisionScopeRequest,
} from './provisions-api.ts';

/*
 * 제공 대장의 대상 구역. 한 행에 구역을 여럿 둔다: 고른 사람(`PICKED`, 찾기 부품), 묶음(`GROUP`, 조건과 명단
 * 기준일, 미리 본 인원을 확인받는다), 사이트 기록 밖의 사람(`UNLISTED`, 누구인지와 원본 명단이 있는 곳만. 이름·연락처는 받지 않는다).
 * 방법은 기본값 없이 고른다. 이미 저장한 묶음은 여기서 고치지 않는다(상세의 [명단 다시 만들기]).
 * 제공 대장의 적기·고치기와 자동 삭제 보류의 "넘긴 자료"가 함께 쓴다.
 */

type T = ReturnType<typeof useKaslAdminT>;

const METHODS: readonly ProvisionScopeMethod[] = ['PICKED', 'GROUP', 'UNLISTED'];
/** 기록 밖의 사람의 대략의 인원: 0 이상의 정수 */
const COUNT = /^[0-9]{1,9}$/;

/** 화면이 들고 있는 구역 하나 */
export interface ScopeDraft {
  /** 화면 안에서만 쓰는 이름(목록의 key) */
  key: string;
  /** 이미 저장한 구역의 번호 */
  id: number | null;
  method: ProvisionScopeMethod | '';
  subjectType: string;
  subjectRefs: string[];
  group: DataSubjectGroupValue;
  /** 미리 본 인원과 요약(조건을 바꾸면 지운다) */
  preview: DataSubjectGroupPreview | null;
  /** "이 N명의 정보를 제공했습니다"를 확인했는지 */
  confirmed: boolean;
  description: string;
  sourceLocation: string;
  approxCount: string;
  /** 이미 저장한 구역(묶음은 고칠 수 없어 그대로 보인다) */
  saved: ProvisionScope | null;
}

const SCOPE_FIELDS = [
  'id',
  'method',
  'subjectType',
  'subjectRefs',
  'condition',
  'asOf',
  'confirmedCount',
  'description',
  'sourceLocation',
  'approxCount',
] as const;
type ScopeField = (typeof SCOPE_FIELDS)[number];
export type ScopeErrors = Partial<Record<ScopeField, string>>;

/**
 * 제공받는 자 목록의 회차가 대상 구역에 거는 규칙. 대상 종류는 그 항목의 종류뿐이고(기록 밖의 사람이 대상인 항목은 기록 밖
 * 구역만), 동의를 이 사이트에서 받는 항목이면 기록 밖 구역을 고를 수 없고 묶음은 동의한 사람만 센다(서버가 거른다).
 */
export interface ScopeRecipientRule {
  /** 목록 항목의 번호(묶음 미리 보기에 넘긴다) */
  id: number;
  /** 항목의 대상 종류. null이면 사이트 기록 밖의 사람 */
  subjectType: string | null;
  /** 동의를 이 사이트에서 받는 항목인지 */
  consent: boolean;
}

/** 구역 전체의 오류: 목록 자체(`list`)와 구역마다 */
export interface ScopeListErrors {
  list?: string;
  items: ScopeErrors[];
}

export const NO_SCOPE_ERRORS: ScopeListErrors = { items: [] };

let nextKey = 0;
const newKey = () => {
  nextKey += 1;
  return `scope-${String(nextKey)}`;
};

export function emptyScope(): ScopeDraft {
  return {
    key: newKey(),
    id: null,
    method: '',
    subjectType: '',
    subjectRefs: [],
    group: EMPTY_DATA_SUBJECT_GROUP,
    preview: null,
    confirmed: false,
    description: '',
    sourceLocation: '',
    approxCount: '',
    saved: null,
  };
}

/** 저장한 구역을 고칠 칸으로 */
export function scopeDraftOf(scope: ProvisionScope): ScopeDraft {
  return {
    ...emptyScope(),
    id: scope.id,
    method: scope.method,
    subjectType: scope.subjectType ?? '',
    subjectRefs: [...scope.subjectRefs],
    group: { condition: { ...scope.condition }, asOf: scope.asOf ?? '' },
    description: scope.description ?? '',
    sourceLocation: scope.sourceLocation ?? '',
    approxCount:
      scope.method === 'UNLISTED' && scope.countAtRecord !== null
        ? String(scope.countAtRecord)
        : '',
    saved: scope,
  };
}

/** "다음 회차 기록"의 구역(서버가 복사해 준 것, 새 구역이다) */
export function scopeDraftOfRequest(scope: ProvisionScopeRequest): ScopeDraft {
  return {
    ...emptyScope(),
    method: scope.method ?? '',
    subjectType: scope.subjectType ?? '',
    subjectRefs: [...(scope.subjectRefs ?? [])],
    group: { condition: { ...(scope.condition ?? {}) }, asOf: scope.asOf ?? '' },
    description: scope.description ?? '',
    sourceLocation: scope.sourceLocation ?? '',
    approxCount:
      scope.approxCount === null || scope.approxCount === undefined
        ? ''
        : String(scope.approxCount),
  };
}

const trimmed = (value: string): string | null => (value.trim() === '' ? null : value.trim());

/** 서버에 보낼 구역 */
export function scopeRequestOf(draft: ScopeDraft): ProvisionScopeRequest {
  if (draft.saved !== null && draft.saved.method === 'GROUP') {
    // 묶음은 고치지 않는다(명단 다시 만들기로만): 남긴다는 것만 알린다
    return { id: draft.saved.id, method: 'GROUP' };
  }
  const method = draft.method === '' ? null : draft.method;
  const id = draft.id === null ? {} : { id: draft.id };
  switch (method) {
    case 'PICKED':
      return {
        ...id,
        method,
        subjectType: trimmed(draft.subjectType),
        subjectRefs: draft.subjectRefs,
      };
    case 'GROUP':
      return {
        ...id,
        method,
        subjectType: trimmed(draft.subjectType),
        condition: draft.group.condition,
        asOf: trimmed(draft.group.asOf),
        confirmedCount: draft.confirmed && draft.preview !== null ? draft.preview.count : null,
      };
    case 'UNLISTED':
      return {
        ...id,
        method,
        description: trimmed(draft.description),
        sourceLocation: trimmed(draft.sourceLocation),
        approxCount: COUNT.test(draft.approxCount.trim()) ? Number(draft.approxCount.trim()) : null,
      };
    case null:
      return { ...id, method: null };
  }
}

/** 화면에서 먼저 보는 검사. 서버도 같은 규칙으로 본다 */
export function validateScopes(drafts: readonly ScopeDraft[], max: number, t: T): ScopeListErrors {
  const result: ScopeListErrors = { items: drafts.map(() => ({})) };
  if (drafts.length === 0) result.list = t('kasl.privacyProvisions.scope.required');
  if (drafts.length > max) {
    result.list = t('kasl.privacyProvisions.scope.limit', { max });
  }
  drafts.forEach((draft, index) => {
    const found: ScopeErrors = {};
    if (draft.saved?.method === 'GROUP') {
      result.items[index] = found;
      return;
    }
    switch (draft.method) {
      case '':
        found.method = t('kasl.privacyProvisions.choice.required');
        break;
      case 'PICKED':
        if (draft.subjectType === '')
          found.subjectType = t('kasl.privacyProvisions.scope.kind.required');
        else if (draft.subjectRefs.length === 0) {
          found.subjectRefs = t('kasl.privacyProvisions.scope.picked.required');
        }
        break;
      case 'GROUP':
        if (draft.subjectType === '')
          found.subjectType = t('kasl.privacyProvisions.scope.kind.required');
        else if (draft.group.asOf === '') found.asOf = t('kasl.dataSubjects.group.asOf.required');
        else if (draft.preview === null || !draft.confirmed) {
          found.confirmedCount = t('kasl.privacyProvisions.scope.confirm.required');
        }
        break;
      case 'UNLISTED':
        if (draft.description.trim() === '') {
          found.description = t('kasl.privacyProvisions.scope.description.required');
        }
        if (draft.sourceLocation.trim() === '') {
          found.sourceLocation = t('kasl.privacyProvisions.scope.sourceLocation.required');
        }
        if (draft.approxCount.trim() !== '' && !COUNT.test(draft.approxCount.trim())) {
          found.approxCount = t('kasl.privacyProvisions.scope.approxCount.invalid');
        }
        break;
    }
    result.items[index] = found;
  });
  return result;
}

/** 대상 구역을 고친 뒤의 오류: 고치지 않은 구역의 오류만 남긴다. 구역 수가 바뀌면 전체의 오류도 지운다 */
export function scopeErrorsAfter(
  errors: ScopeListErrors,
  before: readonly ScopeDraft[],
  after: readonly ScopeDraft[],
): ScopeListErrors {
  const items = after.map((scope) => {
    const index = before.indexOf(scope);
    return index < 0 ? {} : (errors.items[index] ?? {});
  });
  return errors.list === undefined || before.length !== after.length
    ? { items }
    : { list: errors.list, items };
}

export function hasScopeErrors(errors: ScopeListErrors): boolean {
  return errors.list !== undefined || errors.items.some((item) => Object.keys(item).length > 0);
}

/**
 * 서버의 칸 오류에서 구역의 것(`scopes`, `scopes[0].subjectRefs`)을 꺼낸다. 남은 것은 `rest`로 돌려준다
 */
export function splitScopeErrors(
  fields: Record<string, string>,
  count: number,
): { scopes: ScopeListErrors; rest: Record<string, string> } {
  const scopes: ScopeListErrors = { items: Array.from({ length: count }, () => ({})) };
  const rest: Record<string, string> = {};
  for (const [name, message] of Object.entries(fields)) {
    if (name === 'scopes') {
      scopes.list = message;
      continue;
    }
    const match = /^scopes\[(\d+)\]\.(\w+)$/.exec(name);
    const field = SCOPE_FIELDS.find((each) => each === match?.[2]);
    const index = Number(match?.[1]);
    if (match === null || field === undefined || index >= count) {
      rest[name] = message;
      continue;
    }
    const item = scopes.items[index] ?? {};
    // 조건의 오류는 기준일 칸 아래에 보인다(조건 칸은 종류가 그린다)
    item[field === 'condition' ? 'asOf' : field] ??= message;
    scopes.items[index] = item;
  }
  return { scopes, rest };
}

/**
 * 영역 안에서 초점을 받을 첫 오류 칸. 라디오 묶음이면 첫 라디오, 묶음 구역의 인원을 아직 미리 보지 않았으면
 * 그 구역의 [인원 미리 보기](미리 봤으면 확인 체크박스가 오류 칸이다), 없으면 [대상 구역 추가].
 * 대상 구역과 정보주체 요구의 원본 명단 확인이 쓴다. 오류 표시(`aria-invalid`)는 오류 상태를 그린 렌더에 붙으므로
 * `useFocusAfterRender`의 대상 함수 안에서 부른다
 */
export function scopeErrorTarget(container: HTMLElement | null): HTMLElement | null {
  if (container === null) return null;
  // 선택자 목록은 문서 순서로 첫 것을 준다: 앞 구역의 오류가 먼저다
  const invalid = container.querySelector<HTMLElement>(
    '[aria-invalid="true"], [data-field-error], [data-kasl-preview-needed]',
  );
  const control =
    invalid === null
      ? null
      : invalid.matches('input, textarea, select, button')
        ? invalid
        : invalid.querySelector<HTMLElement>('input, textarea, select, button');
  return control ?? container.querySelector<HTMLElement>('[data-kasl-scope-add]');
}

/** 종류의 이름표(`useDataSubjectKinds().kindName`). 종류가 없는 구역은 빈 글 */
function kindLabel(kindName: (type: string) => string, type: string | null): string {
  return type === null ? '' : kindName(type);
}

/** "등록 때 N명 · 지금 M명(파기 K명)", 기록 밖의 사람은 "대략 N명" */
export function scopeCountText(t: T, scope: ProvisionScope, locale: string): string {
  if (scope.method === 'UNLISTED') {
    return scope.countAtRecord === null
      ? t('kasl.privacyProvisions.scope.count.unknown')
      : t('kasl.privacyProvisions.scope.count.approx', {
          count: formatNumber(scope.countAtRecord, locale),
        });
  }
  const atRecord = scope.countAtRecord ?? scope.countNow;
  const gone = Math.max(0, atRecord - scope.countNow);
  const text = t('kasl.privacyProvisions.scope.count', {
    atRecord: formatNumber(atRecord, locale),
    now: formatNumber(scope.countNow, locale),
  });
  return gone === 0
    ? text
    : `${text}${t('kasl.privacyProvisions.scope.count.gone', { gone: formatNumber(gone, locale) })}`;
}

/** 목록·요약에 보이는 구역 한 줄: "회원 고른 사람 2명", "회원 전체, 2026-12-01 기준 120명", "사이트 기록 밖의 사람" */
export function scopeLine(
  t: T,
  scope: ProvisionScope,
  kindName: (type: string) => string,
  locale: string,
) {
  switch (scope.method) {
    case 'PICKED':
      return t('kasl.privacyProvisions.scope.line.PICKED', {
        kind: kindLabel(kindName, scope.subjectType),
        count: formatNumber(scope.countNow, locale),
      });
    case 'GROUP':
      return t('kasl.privacyProvisions.scope.line.GROUP', {
        summary: scope.conditionSummary ?? kindLabel(kindName, scope.subjectType),
        count: formatNumber(scope.countNow, locale),
      });
    case 'UNLISTED':
      return t('kasl.privacyProvisions.scope.line.UNLISTED');
  }
}

/** 저장한 구역 하나를 보인다(상세 화면, 자동 삭제 보류의 넘긴 자료) */
export function ProvisionScopeView({
  scope,
  index,
  actions,
}: {
  scope: ProvisionScope;
  index: number;
  /** 구역 아래의 버튼(명단 다시 만들기) */
  actions?: ReactNode;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { kindName } = useDataSubjectKinds('provisions', undefined);
  const headingId = useId();
  const none = t('kasl.privacyProvisions.none');
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card flex flex-col gap-2 border p-4"
      data-kasl-provision-scope={scope.method}
    >
      <h3 id={headingId} className="font-bold">
        {t('kasl.privacyProvisions.scope.heading', {
          n: index + 1,
          method: t(`kasl.privacyProvisions.scope.method.${scope.method}`),
        })}
      </h3>
      <dl className="flex flex-col gap-1">
        {scope.subjectType !== null && (
          <ViewRow label={t('kasl.privacyProvisions.scope.kind')}>
            {kindLabel(kindName, scope.subjectType)}
          </ViewRow>
        )}
        {scope.method === 'GROUP' && (
          <>
            <ViewRow label={t('kasl.privacyProvisions.scope.condition')}>
              {scope.conditionSummary ?? none}
            </ViewRow>
            <ViewRow label={t('kasl.dataSubjects.group.asOf')}>
              {scope.asOf === null ? none : formatDate(`${scope.asOf}T00:00:00+09:00`, locale)}
            </ViewRow>
          </>
        )}
        {scope.method === 'PICKED' && (
          <ViewRow label={t('kasl.privacyProvisions.scope.picked')}>
            <DataSubjectNames context="provisions" refs={scope.subjectRefs} empty={none} />
          </ViewRow>
        )}
        {scope.method === 'UNLISTED' && (
          <>
            <ViewRow label={t('kasl.privacyProvisions.scope.description')}>
              {scope.description ?? none}
            </ViewRow>
            <ViewRow label={t('kasl.privacyProvisions.scope.sourceLocation')}>
              {scope.sourceLocation ?? none}
            </ViewRow>
          </>
        )}
        <ViewRow label={t('kasl.privacyProvisions.scope.people')}>
          <span data-kasl-provision-scope-count="">{scopeCountText(t, scope, locale)}</span>
        </ViewRow>
      </dl>
      {actions}
    </section>
  );
}

function ViewRow({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5 sm:flex-row sm:gap-3">
      <dt className="text-text-muted shrink-0 sm:w-40">{label}</dt>
      <dd className="min-w-0 break-words">{children}</dd>
    </div>
  );
}

/**
 * 대상 구역 입력. 구역을 더하고 빼며, 구역마다 방법을 기본값 없이 고른다.
 */
export function ProvisionScopesEditor({
  value,
  onChange,
  errors,
  today,
  max,
  containerRef,
  note,
  recipient,
}: {
  value: readonly ScopeDraft[];
  onChange: (next: ScopeDraft[]) => void;
  errors: ScopeListErrors;
  /** 명단 기준일의 마지막 날 */
  today: string;
  /** 둘 수 있는 구역 수 */
  max: number;
  /** 오류가 났을 때 초점을 옮길 영역 */
  containerRef?: (element: HTMLElement | null) => void;
  /** 구역 위에 덧붙일 안내(자동 삭제 보류: 보류 대상이 저절로 들어간다) */
  note?: ReactNode;
  /** 제공받는 자 목록의 회차이면 그 항목의 규칙 */
  recipient?: ScopeRecipientRule;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const headingId = useId();
  const { kinds: allKinds, kindName } = useDataSubjectKinds('provisions', undefined);
  const kinds =
    recipient === undefined
      ? allKinds
      : allKinds.filter((kind) => kind.type === recipient.subjectType);
  const methods = METHODS.filter((method) =>
    recipient === undefined
      ? true
      : recipient.subjectType === null
        ? method === 'UNLISTED'
        : !(recipient.consent && method === 'UNLISTED'),
  );
  const full = value.length >= max;
  const [limitShown, setLimitShown] = useState(false);
  const { listRef, fallbackRef, focusNext } = useRemovedItemFocus(
    '[data-kasl-provision-scope-editor]',
  );

  const update = (index: number, patch: Partial<ScopeDraft>) => {
    onChange(value.map((each, at) => (at === index ? { ...each, ...patch } : each)));
  };
  const remove = (index: number) => {
    setLimitShown(false);
    onChange(value.filter((_, at) => at !== index));
    focusNext(index);
  };
  const add = () => {
    if (full) {
      setLimitShown(true);
      return;
    }
    onChange([...value, emptyScope()]);
  };
  const label = t('kasl.privacyProvisions.scope.title');
  return (
    <div
      ref={(element) => {
        listRef.current = element;
        containerRef?.(element);
      }}
      role="group"
      aria-labelledby={headingId}
      className="flex flex-col gap-4"
      data-kasl-provision-scopes=""
    >
      <div id={headingId} className={labelClass}>
        {label}
        <RequiredMark />
      </div>
      <HelpParagraph
        className="text-text-muted"
        subject={label}
        moreHelp={t('kasl.privacyProvisions.scope.help.more')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.privacyProvisions.duty.basis.article'),
          t('kasl.privacyProvisions.duty.basis.summary'),
        )}
      >
        {t('kasl.privacyProvisions.scope.help')}
      </HelpParagraph>
      {note}
      {recipient !== undefined && (
        <p className="text-text-muted" data-kasl-provision-scope-rule="">
          {recipient.subjectType === null
            ? t('kasl.privacyProvisions.scope.rule.unlisted')
            : recipient.consent
              ? t('kasl.privacyProvisions.scope.rule.consent', {
                  kind: kindName(recipient.subjectType),
                })
              : t('kasl.privacyProvisions.scope.rule.kind', {
                  kind: kindName(recipient.subjectType),
                })}
        </p>
      )}
      {errors.list !== undefined && <FieldError>{errors.list}</FieldError>}
      {value.map((draft, index) => (
        <ScopeEditor
          key={draft.key}
          draft={draft}
          index={index}
          kinds={kinds}
          kindName={kindName}
          methods={methods}
          recipientId={recipient?.id ?? null}
          today={today}
          errors={errors.items[index] ?? {}}
          onChange={(patch) => {
            update(index, patch);
          }}
          onRemove={() => {
            remove(index);
          }}
        />
      ))}
      <div className="flex flex-col items-start gap-2">
        <Button
          ref={fallbackRef}
          data-kasl-scope-add=""
          aria-disabled={full ? true : undefined}
          onClick={add}
        >
          {t('kasl.privacyProvisions.scope.add')}
        </Button>
        {limitShown && full && (
          <FieldError role="alert">{t('kasl.privacyProvisions.scope.limit', { max })}</FieldError>
        )}
      </div>
    </div>
  );
}

function ScopeEditor({
  draft,
  index,
  kinds,
  kindName,
  methods,
  recipientId,
  today,
  errors,
  onChange,
  onRemove,
}: {
  draft: ScopeDraft;
  index: number;
  kinds: readonly DataSubjectKind[];
  /** 종류 키의 이름표 */
  kindName: (type: string) => string;
  /** 고를 수 있는 방법 */
  methods: readonly ProvisionScopeMethod[];
  /** 제공받는 자 목록의 회차이면 그 항목(묶음 미리 보기가 동의한 사람만 센다) */
  recipientId: number | null;
  today: string;
  errors: ScopeErrors;
  onChange: (patch: Partial<ScopeDraft>) => void;
  onRemove: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const name = useId();
  const legendId = `${name}-legend`;
  const previewNeededId = `${name}-preview-needed`;
  const n = index + 1;
  const savedGroup = draft.saved?.method === 'GROUP' ? draft.saved : null;
  const fixedMethod = draft.saved?.method ?? null;
  const groupKinds = kinds.filter((kind) => kind.canGroup);
  const methodKinds = draft.method === 'GROUP' ? groupKinds : kinds;
  // 종류가 하나뿐이면 고를 것이 없다: 그 종류로 정한다
  const onlyKind = methodKinds.length === 1 ? (methodKinds[0]?.type ?? '') : '';
  const type = draft.subjectType !== '' ? draft.subjectType : onlyKind;
  const kind = kinds.find((each) => each.type === type);
  const choose = (method: string) => {
    const chosen = methods.find((each) => each === method);
    if (chosen === undefined) return;
    const usable = chosen === 'GROUP' ? groupKinds : kinds;
    onChange({
      method: chosen,
      subjectType: usable.some((each) => each.type === draft.subjectType)
        ? draft.subjectType
        : usable.length === 1
          ? (usable[0]?.type ?? '')
          : '',
      preview: null,
      confirmed: false,
    });
  };

  return (
    <div
      role="group"
      aria-labelledby={legendId}
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-provision-scope-editor={String(n)}
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p id={legendId} className="font-bold">
          {fixedMethod === null
            ? t('kasl.privacyProvisions.scope.name', { n })
            : t('kasl.privacyProvisions.scope.heading', {
                n,
                method: t(`kasl.privacyProvisions.scope.method.${fixedMethod}`),
              })}
        </p>
        <Button size="sm" onClick={onRemove}>
          {t('kasl.privacyProvisions.scope.remove', { n })}
        </Button>
      </div>
      {fixedMethod === null && (
        <RadioGroupField
          label={t('kasl.privacyProvisions.scope.method')}
          required
          name={`${name}-method`}
          value={draft.method}
          error={errors.method}
          onChange={choose}
          options={methods
            .filter((each) => each !== 'GROUP' || groupKinds.length > 0)
            .map((each) => ({
              value: each,
              label: t(`kasl.privacyProvisions.scope.method.${each}`),
              help: t(`kasl.privacyProvisions.scope.method.${each}.help`),
            }))}
        />
      )}
      {savedGroup !== null && (
        <div className="flex flex-col gap-1" data-kasl-provision-scope-fixed="">
          <p>
            {savedGroup.conditionSummary ?? kindLabel(kindName, savedGroup.subjectType)}
            {' · '}
            {scopeCountText(t, savedGroup, locale)}
          </p>
          <p className="text-text-muted">{t('kasl.privacyProvisions.scope.group.fixed')}</p>
        </div>
      )}
      {savedGroup === null &&
        (draft.method === 'PICKED' || draft.method === 'GROUP') &&
        (fixedMethod !== null ? null : methodKinds.length > 1 ? (
          <SelectField
            label={t('kasl.privacyProvisions.scope.kind')}
            help={t('kasl.privacyProvisions.scope.kind.help')}
            required
            width="md"
            value={draft.subjectType}
            error={errors.subjectType}
            onChange={(next) => {
              onChange({ subjectType: next, subjectRefs: [], preview: null, confirmed: false });
            }}
            options={[
              { value: '', label: t('kasl.privacyProvisions.scope.kind.choose') },
              ...methodKinds.map((each) => ({ value: each.type, label: each.label })),
            ]}
          />
        ) : (
          errors.subjectType !== undefined && <FieldError>{errors.subjectType}</FieldError>
        ))}
      {draft.method === 'PICKED' && type !== '' && (
        <DataSubjectPicker
          key={type}
          context="provisions"
          label={t('kasl.privacyProvisions.scope.picked')}
          help={t('kasl.privacyProvisions.scope.picked.help', { kind: kindLabel(kindName, type) })}
          required
          types={[type]}
          value={draft.subjectRefs}
          error={errors.subjectRefs}
          onChange={(refs) => {
            onChange({ subjectType: type, subjectRefs: refs });
          }}
        />
      )}
      {draft.method === 'GROUP' && savedGroup === null && kind !== undefined && (
        <>
          <DataSubjectGroupFields
            key={type}
            context="provisions"
            kind={kind}
            value={draft.group}
            today={today}
            recipientId={recipientId}
            asOfError={errors.asOf}
            previewNeededBy={
              draft.preview === null && errors.confirmedCount !== undefined
                ? previewNeededId
                : undefined
            }
            onChange={(group) => {
              onChange({ subjectType: type, group });
            }}
            onPreviewed={(preview) => {
              onChange({ subjectType: type, preview, confirmed: false });
            }}
          />
          {draft.preview === null ? (
            errors.confirmedCount !== undefined && (
              <FieldError id={previewNeededId}>{errors.confirmedCount}</FieldError>
            )
          ) : (
            <CheckboxField
              label={t('kasl.privacyProvisions.scope.confirm', {
                count: formatNumber(draft.preview.count, locale),
              })}
              help={t('kasl.privacyProvisions.scope.confirm.help', {
                summary: draft.preview.summary,
              })}
              required
              value={draft.confirmed}
              error={errors.confirmedCount}
              onChange={(confirmed) => {
                onChange({ confirmed });
              }}
            />
          )}
        </>
      )}
      {draft.method === 'UNLISTED' && (
        <>
          <TextAreaField
            label={t('kasl.privacyProvisions.scope.description')}
            help={t('kasl.privacyProvisions.scope.description.help')}
            required
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={draft.description}
            error={errors.description}
            onChange={(description) => {
              onChange({ description });
            }}
          />
          <TextField
            label={t('kasl.privacyProvisions.scope.sourceLocation')}
            help={t('kasl.privacyProvisions.scope.sourceLocation.help')}
            required
            autoComplete="off"
            maxLength={500}
            value={draft.sourceLocation}
            error={errors.sourceLocation}
            onChange={(sourceLocation) => {
              onChange({ sourceLocation });
            }}
          />
          <NumberField
            label={t('kasl.privacyProvisions.scope.approxCount')}
            unit={t('kasl.unit.people')}
            maxDigits={9}
            help={t('kasl.privacyProvisions.scope.approxCount.help')}
            value={draft.approxCount}
            error={errors.approxCount}
            onChange={(approxCount) => {
              onChange({ approxCount });
            }}
          />
        </>
      )}
    </div>
  );
}
