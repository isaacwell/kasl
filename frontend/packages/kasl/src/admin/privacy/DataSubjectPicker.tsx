import { useQuery } from '@tanstack/react-query';
import { Fragment, type ReactNode, type Ref, useEffect, useMemo, useRef, useState } from 'react';
import { apiKey } from '../../api/query.ts';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { type LegalBasisInfo, FieldError, helpClass } from '../../ui/form.tsx';
import { useCan } from '../auth/AuthProvider.tsx';
import { MEMBER_ADMIN_MENU } from '../auth/LoginPage.tsx';
import { TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type PickerItem, SearchPicker } from '../SearchPicker.tsx';
import {
  DATA_SUBJECT_PICK_MAX,
  DATA_SUBJECT_QUERY_MIN,
  type DataSubjectCandidate,
  type DataSubjectContext,
  dataSubjectKindsUrl,
  parseSubjectRef,
  useDataSubjectsApi,
} from './data-subjects-api.ts';
import { submissionPath } from '../forms/forms-api.ts';
import { PRIVACY_REQUEST_RETURN_PARAM } from './requests-api.ts';

/** 폼 제출의 정보주체 종류 (서버 `FormSubmissionService.TARGET`) */
const FORM_SUBMISSION_TYPE = 'form-submission';
const MEMBER_TYPE = 'member';
const COMMENT_TYPE = 'comment';

type T = ReturnType<typeof useKaslAdminT>;

/** 참조의 이름: 찾은 결과, 원천이 파기된 것(`missing`), 서버가 답하지 못한 것(`failed`) */
type Known = DataSubjectCandidate | 'missing' | 'failed';

/** 종류 목록(서버)을 부품이 쓰는 종류로 거른다. 화면도 종류의 이름표를 보일 때 쓴다 */
export function useDataSubjectKinds(
  context: DataSubjectContext,
  types: readonly string[] | undefined,
) {
  const api = useDataSubjectsApi();
  const t = useKaslAdminT();
  const query = useQuery({
    queryKey: apiKey(dataSubjectKindsUrl(context)),
    queryFn: ({ signal }) => api.kinds(context, signal),
    refetchOnWindowFocus: false,
  });
  const kinds = useMemo(
    () =>
      (query.data?.items ?? []).filter((kind) => types === undefined || types.includes(kind.type)),
    [query.data, types],
  );
  const all = query.data?.items;
  const settled = query.isFetched;
  const kindName = (type: string): string => {
    const label = all?.find((kind) => kind.type === type)?.label;
    if (label !== undefined) return label;
    if (all !== undefined) return type;
    return settled
      ? t('kasl.state.nameUnavailable', { key: type })
      : t('kasl.dataSubjects.kind.loading');
  };
  return {
    kinds,
    /**
     * 종류 키의 이름표(`types`로 거르기 전의 목록에서 찾는다). 목록을 받기 전에는 "정보주체", 받지 못했으면 이름을 불러오지 못했다는
     * 글과 키, 없어진 종류는 키 그대로
     */
    kindName,
    pending: query.isPending,
    failed: query.isError,
    /** 첫 응답(실패 포함)이 왔는지. 다시 불러와도 거짓으로 돌아가지 않는다 */
    settled,
  };
}

/** 참조의 이름: 찾은 이름표, 파기된 것은 "회원 42번", 아직 모르는 것은 "회원 42번(이름을 불러오는 중)", 받지 못한 것은 그 사실 */
function nameOf(t: T, ref: string, known: Known | undefined, kindName: (type: string) => string) {
  if (typeof known === 'object') return known.label;
  const parsed = parseSubjectRef(ref);
  if (parsed === null) return ref;
  return t(
    known === 'missing'
      ? 'kasl.dataSubjects.missing.name'
      : known === 'failed'
        ? 'kasl.dataSubjects.failed.name'
        : 'kasl.dataSubjects.loading.name',
    { kind: kindName(parsed.type), id: parsed.id },
  );
}

/**
 * 고른 참조의 이름을 서버에 묻는다(`describe`). 이미 아는 것과 물은 것은 다시 묻지 않는다.
 * 원천이 파기된 참조는 `missing`으로 남는다. 정보주체 요구의 상세는 요구의 번호를 함께 보낸다(조회 권한만 있으면 꼭 필요하다).
 */
function useDescribe(context: DataSubjectContext, refs: readonly string[], requestId?: number) {
  const api = useDataSubjectsApi();
  const [known, setKnown] = useState<ReadonlyMap<string, Known>>(new Map());
  const asked = useRef(new Set<string>());
  const key = refs.join(' ');
  useEffect(() => {
    const unknown = refs.filter(
      (ref) => (known.get(ref) ?? 'failed') === 'failed' && !asked.current.has(ref),
    );
    if (unknown.length === 0) return;
    for (const ref of unknown) asked.current.add(ref);
    const body = requestId === undefined ? { context } : { context, requestId };
    api.describe({ ...body, refs: unknown }).then(
      (result) => {
        setKnown((current) => {
          const next = new Map(current);
          for (const item of result.items) next.set(item.ref, item);
          for (const ref of result.missing) next.set(ref, 'missing');
          return next;
        });
      },
      () => {
        // 이름을 받지 못하면 그 사실을 보인다. 다음에 고른 사람이 바뀌면 다시 묻는다
        for (const ref of unknown) asked.current.delete(ref);
        setKnown((current) => {
          const next = new Map(current);
          for (const ref of unknown) if (!next.has(ref)) next.set(ref, 'failed');
          return next;
        });
      },
    );
    // 고른 사람이 바뀔 때만 묻는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [api, context, requestId, key]);
  const remember = (items: readonly DataSubjectCandidate[]) => {
    setKnown((current) => {
      if (items.every((item) => current.get(item.ref) === item)) return current;
      const next = new Map(current);
      for (const item of items) next.set(item.ref, item);
      return next;
    });
  };
  return { known, remember };
}

/**
 * 정보주체 기록의 관리 화면(정보주체 요구에서 바로 가서 처리한다): 회원 상세(`/members/:id`, 회원 모듈)와 폼 제출의 상세
 * (`/forms/:폼/:id`). 폼 제출의 주소에는 폼의 키가 들어가는데 참조(`form-submission:7`)에는 없어, 서버가 다시 보인 기록의
 * `parent`(폼의 키)로 만든다. 그 화면 위에 "이 요구로 돌아가기"가 보이게 요구의 번호를 붙인다
 */
function subjectAdminPath(
  ref: string,
  known: Known | undefined,
  privacyRequest?: number,
): string | undefined {
  const parsed = parseSubjectRef(ref);
  const back =
    privacyRequest === undefined
      ? ''
      : `?${PRIVACY_REQUEST_RETURN_PARAM}=${String(privacyRequest)}`;
  if (parsed?.type === MEMBER_TYPE) return `/members/${String(parsed.id)}${back}`;
  if (parsed?.type === FORM_SUBMISSION_TYPE && typeof known === 'object' && known.parent !== null) {
    return `${submissionPath(known.parent, parsed.id)}${back}`;
  }
  return undefined;
}

/**
 * 고른 참조의 이름을 보인다(상세 화면). 파기된 것은 "파기됨"을 붙인다. 회원은 닉네임이 같을 수 있어 회원 번호를 함께 적고, 회원 화면을 볼 수
 * 있는 관리자에게는 회원 상세로 가는 링크로 그린다
 */
export function DataSubjectNames({
  context,
  refs,
  empty,
  privacyRequest,
}: {
  context: DataSubjectContext;
  refs: readonly string[];
  /** 고른 것이 없을 때 보일 것 */
  empty: ReactNode;
  /**
   * 정보주체 요구의 번호. 주면 관리 화면이 있는 기록(회원, 폼 제출)의 이름을 그 화면 링크로 그리고, 그 화면 위에 "이 요구로 돌아가기"가
   * 보인다(`PrivacyRequestReturn`). 이름을 물을 때도 함께 보낸다
   */
  privacyRequest?: number;
}) {
  const t = useKaslAdminT();
  const { kindName } = useDataSubjectKinds(context, undefined);
  const { known } = useDescribe(context, refs, privacyRequest);
  const canOpenMember = useCan(`${MEMBER_ADMIN_MENU}:VIEW`);
  if (refs.length === 0) return <>{empty}</>;
  return (
    <>
      {refs.map((ref, index) => (
        <Fragment key={ref}>
          {index > 0 && ', '}
          <span data-kasl-data-subject-name="">
            {(() => {
              const found = known.get(ref);
              const name = nameOf(t, ref, found, kindName);
              const parsed = parseSubjectRef(ref);
              const member = parsed?.type === MEMBER_TYPE;
              const path =
                found === 'missing' || (privacyRequest === undefined && !(member && canOpenMember))
                  ? undefined
                  : subjectAdminPath(ref, found, privacyRequest);
              return (
                <>
                  {path === undefined ? name : <TextLink to={path}>{name}</TextLink>}
                  {member &&
                    typeof found === 'object' &&
                    ` (${t('kasl.dataSubjects.memberNumber', { id: parsed.id })})`}
                </>
              );
            })()}
            {known.get(ref) === 'missing' && ` (${t('kasl.dataSubjects.missing')})`}
          </span>
        </Fragment>
      ))}
    </>
  );
}

export interface DataSubjectPickerProps {
  /** 부품을 쓰는 자리. 서버가 자리마다 권한과 종류를 정한다 */
  context: DataSubjectContext;
  /** 묶음의 이름(보이는 레이블) */
  label: string;
  /** 묶음 아래에 늘 보이는 도움말 */
  help?: ReactNode;
  /** 레이블 옆 (?)로 펼치는 보조 도움말 */
  moreHelp?: ReactNode;
  /** 도움말의 법 근거 */
  basis?: LegalBasisInfo | undefined;
  required?: boolean;
  /** 묶음의 오류. 찾기 버튼 아래에 보이고 그 버튼의 설명이 된다 */
  error?: string | undefined;
  /** 고른 참조(`member:42`) */
  value: readonly string[];
  onChange: (refs: string[]) => void;
  /** 고를 수 있는 종류를 이것으로 줄인다(화면의 API가 회원 번호만 받을 때 `['member']`). 없으면 서버가 준 종류 모두 */
  types?: readonly string[];
  /** 고를 수 있는 사람 수. 1이면 하나만 고르는 표다. 기본 1,000 */
  max?: number;
  /** 종류마다 고를 수 있는 수(정보주체 요구의 회원은 하나: `{ member: 1 }`). 넘으면 더하지 않고 알린다 */
  maxPerType?: Readonly<Record<string, number>>;
  /** 오류가 났을 때 초점을 옮길 자리: 찾기 버튼 */
  inputRef?: Ref<HTMLButtonElement>;
}

/**
 * 정보주체 찾기 부품. 관리자가 내부 번호(`member:42`)를 외워 적지 않고 이름표로 찾아 고른다. 모양과 흐름은 대상 찾기
 * (`TargetPicker`)와 같다: 폼에는 고른 사람의 목록과 [회원 찾기] 버튼, 찾기는 대화상자의 표.
 *
 * - 종류는 서버가 그 자리에 등록된 것만 준다. 둘 이상이면 대화상자에서 종류를 고르고, 다른 종류로 바꿔도 고른 사람은 남는다.
 * - 결과가 없으면 탈퇴 회원은 찾을 수 없다는 것을 함께 알린다.
 * - 이미 고른 참조(저장된 값)는 `describe`로 이름을 다시 보이고, 원천이 파기된 것은 "파기됨"으로 보인다.
 * - 한도(기본 1,000명)를 넘겨 고르면 더하지 않고 묶음(전체·조건)으로 고르라고 안내한다.
 * - 결과를 보는 것은 서버가 페이지마다 개인정보 열람으로 기록한다. 검색어는 기록하지 않는다.
 */
export function DataSubjectPicker({
  context,
  types,
  max = DATA_SUBJECT_PICK_MAX,
  maxPerType,
  value,
  ...field
}: DataSubjectPickerProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useDataSubjectsApi();
  const { kinds: serverKinds, kindName, pending, failed } = useDataSubjectKinds(context, types);
  // 찾는 사람은 대개 회원이다: 회원을 앞에 두면 대화상자가 회원부터 찾는다. 나머지는 서버가 준 순서 그대로다
  const kinds = useMemo(
    () => [
      ...serverKinds.filter((kind) => kind.type === MEMBER_TYPE),
      ...serverKinds.filter((kind) => kind.type !== MEMBER_TYPE),
    ],
    [serverKinds],
  );
  const { known, remember } = useDescribe(context, value);

  /** 이렇게 고르면 넘는 한도: 모두의 한도, 종류의 한도 */
  const limitMessage = (next: readonly string[]): string | null => {
    for (const [type, typeMax] of Object.entries(maxPerType ?? {})) {
      if (next.filter((ref) => parseSubjectRef(ref)?.type === type).length > typeMax) {
        return t('kasl.dataSubjects.limit.type', {
          kind: kindName(type),
          max: formatNumber(typeMax, locale),
        });
      }
    }
    return next.length > max
      ? t('kasl.dataSubjects.limit', { max: formatNumber(max, locale) })
      : null;
  };

  const empty = (type: string): string => {
    const parts = [t('kasl.dataSubjects.status.empty')];
    if (type === MEMBER_TYPE) {
      parts.push(t('kasl.dataSubjects.status.withdrawn'));
      if (context === 'provisions') parts.push(t('kasl.dataSubjects.status.withdrawn.held'));
    }
    // 이 종류에만 없을 수 있다: 다른 종류로 바꿔 찾으라고 알린다
    if (kinds.length > 1) {
      parts.push(t('kasl.dataSubjects.status.otherKind', { kind: kindName(type) }));
    }
    return parts.join(' ');
  };

  const only = kinds.length === 1 ? kinds[0] : undefined;
  const picker = (
    <SearchPicker
      {...field}
      value={value}
      max={max}
      limitMessage={limitMessage}
      pending={kinds.length === 0}
      kinds={kinds.map((kind) => ({
        type: kind.type,
        label: kind.label,
        nameHeader: t(
          kind.type === FORM_SUBMISSION_TYPE
            ? 'kasl.dataSubjects.column.name'
            : 'kasl.dataSubjects.column.member',
        ),
        dateHeader:
          kind.type === MEMBER_TYPE
            ? t('kasl.dataSubjects.column.joined')
            : kind.type === FORM_SUBMISSION_TYPE
              ? t('kasl.dataSubjects.column.submitted')
              : t('kasl.dataSubjects.column.written'),
        // 회원과 폼 접수는 가린 이메일, 댓글은 내용의 앞부분이 온다. 다른 모듈이 더한 종류는 무엇인지 몰라 공통 제목을 쓴다
        ...(kind.type === MEMBER_TYPE || kind.type === FORM_SUBMISSION_TYPE
          ? { detailHeader: t('kasl.dataSubjects.column.email') }
          : kind.type === COMMENT_TYPE
            ? { detailHeader: t('kasl.dataSubjects.column.content') }
            : {}),
        empty: empty(kind.type),
      }))}
      minLength={DATA_SUBJECT_QUERY_MIN}
      texts={{
        open:
          only === undefined
            ? t('kasl.dataSubjects.open.any')
            : t('kasl.dataSubjects.open', { kind: only.label }),
        queryHelp: t('kasl.dataSubjects.query.help'),
        queryMoreHelp: t('kasl.dataSubjects.query.help.more'),
        queryShort: t('kasl.dataSubjects.query.short'),
        picked: t('kasl.dataSubjects.picked'),
        pickedCount: (count) => t('kasl.dataSubjects.picked.count', { count }),
        missing: t('kasl.dataSubjects.missing'),
      }}
      search={async (type, query, page, size, signal) => {
        const found = await api.search(context, type, query, page, size, signal);
        remember(found.items);
        return { ...found, items: found.items.map(toItem) };
      }}
      itemOf={(ref) => {
        const found = known.get(ref);
        return typeof found === 'object'
          ? toItem(found)
          : {
              id: ref,
              name: nameOf(t, ref, found, kindName),
              author: null,
              date: null,
              status: null,
              detail: null,
              href: null,
            };
      }}
      isMissing={(ref) => known.get(ref) === 'missing'}
    />
  );
  return (
    <div className="flex flex-col gap-3" data-kasl-data-subject-picker="">
      {picker}
      {failed ? (
        <FieldError role="alert">{t('kasl.dataSubjects.kinds.failed')}</FieldError>
      ) : (
        !pending &&
        kinds.length === 0 && <p className={helpClass}>{t('kasl.dataSubjects.kinds.none')}</p>
      )}
    </div>
  );
}

function toItem(found: DataSubjectCandidate): PickerItem {
  return {
    id: found.ref,
    name: found.label,
    author: null,
    date: found.date,
    status: found.status,
    detail: found.secondary,
    href: null,
  };
}
