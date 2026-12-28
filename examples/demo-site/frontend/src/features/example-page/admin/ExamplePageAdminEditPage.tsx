import {
  ADMIN_MAIN_ID,
  AdminForm,
  AdminTabs,
  BodyField,
  type BodyFieldHandle,
  ConfirmDialog,
  ConflictNotice,
  ErrorState,
  LoadingState,
  Notice,
  PageHeader,
  SaveBar,
  TextField,
  focusByCode,
  useCan,
  type FormErrors,
  useForm,
  useActionStatus,
  useLeaveGuard,
  useReloadLatest,
  useSaveFailure,
} from '@isaacwell/kasl/admin';
import { apiKey, isLoadFailed } from '@isaacwell/kasl/api';
import { formatDateTime, useLocale, useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { siteConfig } from '../../../generated/build-settings.ts';
import { i18n } from '../../../i18n.ts';
import type { ExamplePage } from '../types.ts';
import { examplePageUrl, useExamplePageApi } from './api.ts';

/**
 * 편집 화면이 페이지를 읽는 방식: 열 때마다 새로 받고(`gcTime: 0`), 편집하는 동안에는 뒤에서 다시 받지 않는다(`staleTime`).
 * 뒤에서 다시 받으면 화면이 읽은 `version`이 사용자 모르게 최신으로 바뀌어, 다른 사람의 수정을 덮어쓰게 된다.
 * 그래서 쿼리 키도 편집 화면만의 것을 쓴다.
 */
const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
const editKey = (locale: string) => [...apiKey(examplePageUrl(locale)), 'edit'] as const;

/** 언어 태그(`en`)를 화면의 언어로 적은 이름("영어")으로 바꾼다 */
function languageName(tag: string, displayLocale: string): string {
  return new Intl.DisplayNames([displayLocale], { type: 'language' }).of(tag) ?? tag;
}

/**
 * 견본 페이지 편집 (단일 페이지형, `/example-page`). 언어마다 언어판이 하나씩 있고 탭으로 고른다(주소의 `?locale=`).
 * 공개 상태가 없어 저장하면 바로 공개된다. 저장하지 않은 변경이 있는데 다른 언어판으로 가려 하면 먼저 묻는다.
 */
export function ExamplePageAdminEditPage() {
  const t = useT(i18n);
  const reloadLatest = useReloadLatest();
  const displayLocale = useLocale();
  const api = useExamplePageApi();
  const { locales, defaultLocale } = siteConfig.i18n;
  const [params, setParams] = useSearchParams();
  const requested = params.get('locale') ?? defaultLocale;
  const locale = locales.includes(requested) ? requested : defaultLocale;
  /** 저장하지 않은 변경이 있는지 */
  const [dirty, setDirty] = useState(false);
  /** 변경을 버리고 옮겨 갈지 묻고 있는 언어판 */
  const [switchTo, setSwitchTo] = useState<string | null>(null);
  const [reloads, setReloads] = useState(0);
  const page = useQuery({
    queryKey: editKey(locale),
    queryFn: ({ signal }) => api.get(locale, { signal }),
    ...EDIT_QUERY,
  });

  // 다시 불러오면 누른 버튼(안내 상자)이 사라진다. 초점을 본문으로 옮긴다
  useEffect(() => {
    const main = document.getElementById(ADMIN_MAIN_ID);
    if (reloads > 0 && main !== null) focusByCode(main);
  }, [reloads]);

  const open = (next: string) => {
    setDirty(false);
    setSwitchTo(null);
    setParams(next === defaultLocale ? {} : { locale: next });
  };

  const panel = page.isPending ? (
    <LoadingState />
  ) : isLoadFailed(page) ? (
    <ErrorState error={page.error} onRetry={() => void page.refetch()} />
  ) : (
    <ExamplePageForm
      key={`${locale}:${reloads}`}
      page={page.data}
      dirty={dirty}
      onDirtyChange={setDirty}
      onReload={() => {
        reloadLatest(page, () => {
          setDirty(false);
          setReloads((count) => count + 1);
        });
      }}
    />
  );

  return (
    <>
      <PageHeader
        title={t('site.example-page.title')}
        description={t('site.example-page.description')}
      />
      <AdminTabs
        label={t('site.example-page.locales')}
        value={locale}
        // 탭을 고르면 그 언어판을 서버에서 불러온다. 화살표로 지나가는 것만으로는 열지 않는다
        activation="manual"
        onChange={(next) => {
          if (next === locale) return;
          if (dirty) setSwitchTo(next);
          else open(next);
        }}
        items={locales.map((tag) => ({
          id: tag,
          label: languageName(tag, displayLocale),
          panel: tag === locale ? panel : null,
        }))}
      />
      <ConfirmDialog
        open={switchTo !== null}
        title={t('site.example-page.switch.title')}
        description={t('site.example-page.switch.body', {
          language: languageName(locale, displayLocale),
        })}
        confirmLabel={t('site.example-page.switch.confirm')}
        cancelLabel={t('site.example-page.switch.cancel')}
        danger
        onConfirm={() => {
          if (switchTo !== null) open(switchTo);
        }}
        onCancel={() => {
          setSwitchTo(null);
        }}
      />
    </>
  );
}

interface Values {
  title: string;
}

interface ExamplePageFormProps {
  /** 편집할 언어판 */
  page: ExamplePage;
  dirty: boolean;
  onDirtyChange: (dirty: boolean) => void;
  onReload: () => void;
}

function ExamplePageForm({ page, dirty, onDirtyChange, onReload }: ExamplePageFormProps) {
  const t = useT(i18n);
  const displayLocale = useLocale();
  const api = useExamplePageApi();
  const queryClient = useQueryClient();
  const canSave = useCan('example-page:UPDATE');
  const body = useRef<BodyFieldHandle>(null);
  /** 저장하면 이 화면에 머문다: 결과와 저장하지 못한 이유는 저장 버튼 아래 상태 줄이 알린다 */
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({ status, body, fields: ['title'] });
  const leave = useLeaveGuard(dirty);
  const language = languageName(page.locale, displayLocale);
  const edited = () => {
    onDirtyChange(true);
    status.markDirty();
  };

  const form = useForm<Values>({
    initialValues: { title: page.title },
    validate: (values): FormErrors<Values> =>
      values.title.trim() === '' ? { title: t('site.example-page.field.title.required') } : {},
    // 제목이 빠지면 본문의 이유도 함께 보인다(빠진 칸을 한 번에). 본문만 막히면 저장할 때 본문 칸이 알린다
    checkBody: () => body.current?.check() ?? true,
    onSubmit: async (values) => {
      return failure.run(async () => {
        const request = body.current?.read();
        // 본문을 저장할 수 없으면 본문 칸이 이유를 보이고 초점을 옮겼다
        if (request === null || request === undefined) {
          status.failAtField();
          return;
        }
        const next = await api.save({
          title: values.title.trim(),
          body: request,
          locale: page.locale,
          // 그 언어판을 처음 저장할 때는 버전이 없다
          version:
            page.version === null
              ? null
              : (body.current?.baseVersion(page.version) ?? page.version),
        });
        queryClient.setQueryData(editKey(page.locale), next);
        onDirtyChange(false);
        status.succeed((time) => t('site.example-page.saved', { language, time }));
      });
    },
  });
  const title = form.field('title');

  return (
    <div className="flex flex-col gap-6">
      {page.version === null ? (
        <Notice tone="info" title={t('site.example-page.unsaved.title', { language })}>
          {t('site.example-page.unsaved.body')}
        </Notice>
      ) : (
        <p className="text-text-muted">
          {t('site.example-page.updatedAt', {
            at: page.updatedAt === null ? '' : formatDateTime(page.updatedAt, displayLocale),
          })}
        </p>
      )}
      {failure.conflict && <ConflictNotice reason={failure.conflictReason} onReload={onReload} />}
      <AdminForm onSubmit={form.handleSubmit}>
        <TextField
          label={t('site.example-page.field.title')}
          width="wide"
          autoComplete="off"
          required
          maxLength={200}
          lang={page.locale}
          value={title.value}
          onChange={(value) => {
            title.onChange(value);
            edited();
          }}
          error={title.error}
          inputRef={title.inputRef}
        />
        <BodyField
          label={t('site.example-page.field.body')}
          required
          initialValue={page.body}
          version={page.version}
          // 저장하면 바로 공개라, 설명을 요청해 둔 이미지를 서버가 받지 않는다. 고르지 못하게 한다
          imageDescriptionStates={['DESCRIBED', 'DECORATIVE']}
          handleRef={body}
          error={failure.bodyError}
          draftTitle={title.value}
          onRestoreTitle={title.onChange}
          onChange={edited}
        />
        <p>{t('site.example-page.publishNote')}</p>
        <SaveBar
          saving={form.submitting}
          cancelTo="/"
          back="dashboard"
          canSave={canSave}
          status={status.state}
        />
      </AdminForm>
      {leave.dialog}
    </div>
  );
}
