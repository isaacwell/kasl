import { useActionStatus } from '../ActionStatus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { PopupZoneItemView, PopupZonePlacementValue } from '../../api/types.ts';
import { useForm } from '../../headless/form.ts';
import {
  AdminForm,
  CheckboxField,
  FieldRow,
  FormSection,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import { koreanToday } from '../../i18n/format.ts';
import { useCan } from '../auth/AuthProvider.tsx';
import {
  ConflictNotice,
  SaveBar,
  useLeaveGuard,
  useReloadLatest,
  useSaveFailure,
} from '../content/edit.tsx';
import {
  ImageSlotField,
  imageFieldProblem,
  loadImageFieldValue,
  toImageRequest,
} from '../content/fields.tsx';
import { useFileApi } from '../content/hooks.ts';
import { instantToKst, kstToEpochMs } from '../content/kst.ts';
import { DateTimePair } from '../DateTimeField.tsx';
import { useNotify } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { EMPTY_IMAGE_FIELD, type ImageFieldValue } from '../../editor/upload/types.ts';
import {
  POPUP_ZONE_MENU,
  POPUP_ZONE_PATH,
  POPUP_ZONE_PLACEMENTS_URL,
  popupZoneItemUrl,
  usePopupZoneApi,
} from './popup-zone-api.ts';
import { PLACEMENT_LABEL } from './PopupZoneListPage.tsx';

/** 공지 이미지를 올릴 이미지 슬롯. 팝업존 카드는 화면 폭에 맞춰 크게 보인다 */
const IMAGE_SLOT = 'hero';

/**
 * 편집 화면이 공지를 읽는 방식: 열 때마다 새로 받고, 편집하는 동안에는 뒤에서 다시 받지 않는다.
 * 뒤에서 다시 받으면 화면이 읽은 `version`이 사용자 모르게 바뀌어 다른 사람의 수정을 덮어쓰게 된다.
 */
const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
const editKey = (id: number) => [...apiKey(popupZoneItemUrl(id)), 'edit'] as const;

export interface PopupZoneEditPageProps {
  /** 사이트의 언어(BCP 47). 둘 이상이면 새 공지의 언어를 고르는 칸이 보인다. 첫 번째가 기본 언어다 */
  locales: readonly string[];
}

/** 다 입력한 날짜인지. 입력하는 중의 값으로 종료 날짜를 맞추지 않는다 */
function isDate(value: string): boolean {
  return kstToEpochMs(value, '00:00') !== null;
}

/** 종료 날짜를 정하기 전에 채워 두는 날짜: 시작 날짜와 같은 날. 시작이 지난 날이면 저장하자마자 종료되지 않게 오늘로 한다 */
function suggestedEndDate(startDate: string): string {
  const today = koreanToday();
  return startDate < today ? today : startDate;
}

/** 팝업존 공지 만들기(`/popup-zone/new`)와 편집(`/popup-zone/:id`). 공지와 그 이미지의 미리보기를 함께 불러온 뒤 폼을 그린다 */
export function PopupZoneEditPage({ locales }: PopupZoneEditPageProps) {
  const reloadLatest = useReloadLatest();
  const api = usePopupZoneApi();
  const files = useFileApi();
  const params = useParams();
  const id = params['id'] === undefined ? null : Number(params['id']);
  const [reloads, setReloads] = useState(0);
  const loaded = useQuery({
    queryKey: editKey(id ?? 0),
    queryFn: async ({ signal }) => {
      const item = await api.get(id ?? 0, { signal });
      return { item, image: await loadImageFieldValue(files, item.image, 480, signal) };
    },
    enabled: id !== null,
    ...EDIT_QUERY,
  });

  // 이 사이트의 화면에 있는 자리. 편집하는 동안 바뀌지 않는다(서버 설정)
  const placements = useQuery({
    queryKey: apiKey(POPUP_ZONE_PLACEMENTS_URL),
    queryFn: ({ signal }) => api.placements({ signal }),
    staleTime: Infinity,
  });

  // 이미지 칸은 이미지 자리의 규칙을 따로 묻는다. 늦게 오면 한 줄이던 칸이 올리기 칸으로 커져 아래의 칸과 [저장]을 민다: 첫
  // 응답이 모두 온 뒤 한 번에 보인다. 자리 목록과 (편집이면) 공지가 주 조회다. 다시 불러와 폼을 새로
  // 만들어도(`key`) 다시 감추지 않게 여기(폼 밖)에서 센다
  const settled = useFirstLoadsSettled(
    !placements.isPending && (id === null || !loaded.isPending),
    id ?? 'new',
  );

  if (placements.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(placements)) return <ErrorState onRetry={() => void placements.refetch()} />;
  if (id === null) {
    return (
      <WhenSettled settled={settled}>
        <PopupZoneForm
          key="new"
          item={null}
          image={EMPTY_IMAGE_FIELD}
          locales={locales}
          placements={placements.data}
        />
      </WhenSettled>
    );
  }
  if (loaded.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(loaded)) {
    return (
      <ErrorState
        error={loaded.error}
        onRetry={() => void loaded.refetch()}
        backTo={POPUP_ZONE_PATH}
      />
    );
  }
  return (
    <WhenSettled settled={settled}>
      <PopupZoneForm
        key={`${id}:${reloads}`}
        item={loaded.data.item}
        image={loaded.data.image}
        locales={locales}
        placements={placements.data}
        onReload={() => {
          reloadLatest(loaded, () => {
            setReloads((count) => count + 1);
          });
        }}
      />
    </WhenSettled>
  );
}

/** 폼의 값. 키는 요청의 필드 이름과 같게 둔다: 서버가 돌려준 칸 오류(`errors[].field`)가 그 칸에 붙는다 */
interface Values {
  title: string;
  text: string;
  image: ImageFieldValue;
  /** 카드를 누르면 갈 곳이 있는지(`link`) 없는지(`none`) */
  linkMode: string;
  href: string;
  newWindow: boolean;
  placement: string;
  locale: string;
  /** 게시 시작: 한국 시간의 날짜와 시각 */
  startsAt: string;
  startsAtTime: string;
  /** 게시 끝: 내릴 때까지(`none`) 또는 정한 때(`date`) */
  endsMode: string;
  endsAt: string;
  endsAtTime: string;
}

interface PopupZoneFormProps extends PopupZoneEditPageProps {
  /** 편집할 공지. 새 공지면 null */
  item: PopupZoneItemView | null;
  image: ImageFieldValue;
  /** 이 사이트의 화면에 있는 자리 */
  placements: readonly PopupZonePlacementValue[];
  onReload?: () => void;
}

function PopupZoneForm({
  item,
  image: loadedImage,
  locales,
  placements,
  onReload,
}: PopupZoneFormProps) {
  const t = useKaslAdminT();
  const api = usePopupZoneApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const canSave = useCan(`${POPUP_ZONE_MENU}:${item === null ? 'CREATE' : 'UPDATE'}`);
  /** 저장하지 않은 변경이 있는지 */
  const [dirty, setDirty] = useState(false);
  /** 저장 버튼 아래 상태 줄. 저장하면 목록으로 돌아가므로 여기에는 저장하지 못한 이유만 보인다 */
  const status = useActionStatus();
  const failure = useSaveFailure<Values>({
    status,
    fields: ['title', 'text', 'image', 'href', 'placement', 'locale', 'startsAt', 'endsAt'],
  });
  const leave = useLeaveGuard(dirty);
  /** 종료 날짜를 직접 정했는지. 이미 저장된 종료 날짜도 정한 것이다. 정하기 전에는 시작 날짜를 따라간다 */
  const [endDateChosen, setEndDateChosen] = useState(item !== null && item.endsAt !== null);
  // 새 공지는 오늘 0시부터 게시하도록 채워 둔다
  const starts =
    item === null ? { date: koreanToday(), time: '00:00' } : instantToKst(item.startsAt);
  const ends =
    item === null || item.endsAt === null ? { date: '', time: '' } : instantToKst(item.endsAt);

  // 화면에서 없어진 자리의 공지는 다시 선택하게 비워 둔다. 새 공지는 본문 안이 있으면 거기, 없으면 첫 자리다
  const firstPlacement = placements.includes('CONTENT') ? 'CONTENT' : (placements[0] ?? '');
  const initialPlacement =
    item === null ? firstPlacement : placements.includes(item.placement) ? item.placement : '';
  // 자리가 하나뿐이고 공지가 이미 거기 있으면 물을 것이 없다
  const askPlacement = placements.length !== 1 || initialPlacement === '';

  const form = useForm<Values>({
    initialValues: {
      title: item?.title ?? '',
      text: item?.text ?? '',
      image: loadedImage,
      linkMode: item === null || item.href === null ? 'none' : 'link',
      href: item?.href ?? '',
      newWindow: item?.newWindow ?? false,
      placement: initialPlacement,
      locale: item?.locale ?? locales[0] ?? 'ko',
      startsAt: starts.date,
      startsAtTime: starts.time,
      endsMode: item === null || item.endsAt === null ? 'none' : 'date',
      endsAt: ends.date,
      endsAtTime: ends.time,
    },
    validate: (values) => {
      const found: Partial<Record<keyof Values, string>> = {};
      if (values.title.trim() === '') found.title = t('kasl.popupZone.field.title.required');
      if (values.placement === '') found.placement = t('kasl.popupZone.field.placement.required');
      // 이미지가 있으면 설명 상태를 정하고, 글자나 도표가 있으면 그 내용을 글로 적어야 한다
      const imageProblem = imageFieldProblem(values.image);
      if (imageProblem !== undefined) found.image = t(imageProblem);
      const href = values.href.trim();
      if (values.linkMode === 'link' && !/^(?:\/(?!\/)|https:\/\/)\S+$/.test(href)) {
        found.href = t('kasl.popupZone.field.href.invalid');
      }
      const from =
        values.startsAt === '' || values.startsAtTime === ''
          ? null
          : kstToEpochMs(values.startsAt, values.startsAtTime);
      if (values.startsAt === '') found.startsAt = t('kasl.popupZone.field.startsAt.required');
      else if (values.startsAtTime === '') {
        found.startsAtTime = t('kasl.popupZone.field.startsAtTime.required');
      } else if (from === null) found.startsAt = t('kasl.popupZone.field.date.invalid');
      // 끝나는 때를 정하기로 했으면 날짜와 시각을 모두 받는다
      if (values.endsMode === 'date') {
        const to =
          values.endsAt === '' || values.endsAtTime === ''
            ? null
            : kstToEpochMs(values.endsAt, values.endsAtTime);
        if (values.endsAt === '') found.endsAt = t('kasl.popupZone.field.endsAt.dateRequired');
        else if (values.endsAtTime === '') {
          found.endsAtTime = t('kasl.popupZone.field.endsAt.timeRequired');
        } else if (to === null) found.endsAt = t('kasl.popupZone.field.date.invalid');
        else if (from !== null && to <= from) {
          found.endsAt = t('kasl.popupZone.field.endsAt.order');
        }
      }
      return found;
    },
    onSubmit: (values) =>
      failure.run(async () => {
        const from = kstToEpochMs(values.startsAt, values.startsAtTime) ?? 0;
        const to =
          values.endsMode === 'date' ? kstToEpochMs(values.endsAt, values.endsAtTime) : null;
        const content = {
          title: values.title.trim(),
          text: values.text.trim() === '' ? null : values.text.trim(),
          image: toImageRequest(values.image),
          href: values.linkMode === 'link' ? values.href.trim() : null,
          newWindow: values.linkMode === 'link' && values.newWindow,
          placement: values.placement as PopupZonePlacementValue,
          startsAt: new Date(from).toISOString(),
          endsAt: to === null ? null : new Date(to).toISOString(),
        };
        if (item === null) await api.create({ ...content, locale: values.locale });
        else await api.update(item.id, { ...content, version: item.version });
        // 공개 상태가 없는 기능이다: 게시 기간 안이면 저장하자마자 방문자에게 보인다
        leave.allowNext();
        notify(t('kasl.popupZone.saved', { title: content.title }), { keepOnNavigate: true });
        void navigate(POPUP_ZONE_PATH);
      }),
  });
  /** 칸을 고치면 "저장하지 않은 변경 있음"으로 둔다 */
  const edited =
    <Value,>(onChange: (value: Value) => void) =>
    (value: Value) => {
      onChange(value);
      setDirty(true);
    };
  const title = form.field('title');
  const text = form.field('text');
  const image = form.field('image');
  const linkMode = form.field('linkMode');
  const href = form.field('href');
  const newWindow = form.field('newWindow');
  const placement = form.field('placement');
  const locale = form.field('locale');
  const startsAt = form.field('startsAt');
  const startsAtTime = form.field('startsAtTime');
  const endsMode = form.field('endsMode');
  const endsAt = form.field('endsAt');
  const endsAtTime = form.field('endsAtTime');
  const languageName = (tag: string) =>
    new Intl.DisplayNames(['ko'], { type: 'language' }).of(tag) ?? tag;

  return (
    <>
      <PageHeader
        title={item === null ? t('kasl.popupZone.new') : t('kasl.popupZone.edit')}
        description={t('kasl.popupZone.edit.description')}
      />
      <div className="flex flex-col gap-6">
        {failure.conflict && <ConflictNotice reason={failure.conflictReason} onReload={onReload} />}
        <AdminForm onSubmit={form.handleSubmit}>
          <TextField
            label={t('kasl.popupZone.field.title')}
            help={t('kasl.popupZone.field.title.help')}
            autoComplete="off"
            required
            maxLength={200}
            value={title.value}
            onChange={edited(title.onChange)}
            error={title.error}
            inputRef={title.inputRef}
          />
          <TextAreaField
            label={t('kasl.popupZone.field.text')}
            help={t('kasl.popupZone.field.text.help')}
            maxLength={4000}
            value={text.value}
            onChange={edited(text.onChange)}
            error={text.error}
            inputRef={text.inputRef}
          />
          <ImageSlotField
            label={t('kasl.popupZone.field.image')}
            slot={IMAGE_SLOT}
            // 공지는 게시 기간이 되면 바로 보인다: 서버가 설명을 요청해 둔 이미지를 받지 않으므로 고르지 못하게 한다
            descriptionStates={['DESCRIBED', 'DECORATIVE']}
            value={image.value}
            onChange={edited(image.onChange)}
            error={image.error}
            inputRef={image.inputRef}
          />
          <RadioGroupField
            label={t('kasl.popupZone.field.linkMode')}
            name="kasl-popup-zone-link"
            value={linkMode.value}
            onChange={edited(linkMode.onChange)}
            options={[
              { value: 'none', label: t('kasl.popupZone.field.linkMode.none') },
              { value: 'link', label: t('kasl.popupZone.field.linkMode.link') },
            ]}
          />
          {linkMode.value === 'link' && (
            <>
              <TextField
                label={t('kasl.popupZone.field.href')}
                help={t('kasl.popupZone.field.href.help')}
                moreHelp={t('kasl.popupZone.field.href.help.more')}
                autoComplete="off"
                width="lg"
                required
                maxLength={500}
                value={href.value}
                onChange={edited(href.onChange)}
                error={href.error}
                inputRef={href.inputRef}
              />
              <CheckboxField
                label={t('kasl.popupZone.field.newWindow')}
                help={t('kasl.popupZone.field.newWindow.help')}
                value={newWindow.value}
                onChange={edited(newWindow.onChange)}
              />
            </>
          )}
          <FormSection
            title={t(
              askPlacement
                ? 'kasl.popupZone.section.display'
                : locales.length > 1
                  ? 'kasl.popupZone.section.localePeriod'
                  : 'kasl.popupZone.field.period',
            )}
          >
            <FieldRow>
              {askPlacement && (
                <SelectField
                  label={t('kasl.popupZone.field.placement')}
                  width="md"
                  help={t('kasl.popupZone.field.placement.help')}
                  required
                  value={placement.value}
                  onChange={edited(placement.onChange)}
                  error={placement.error}
                  inputRef={placement.inputRef}
                  options={placements.map((value) => ({ value, label: t(PLACEMENT_LABEL[value]) }))}
                />
              )}
              {item === null && locales.length > 1 && (
                <SelectField
                  label={t('kasl.popupZone.field.locale')}
                  help={t('kasl.popupZone.field.locale.help')}
                  width="md"
                  required
                  value={locale.value}
                  onChange={edited(locale.onChange)}
                  error={locale.error}
                  inputRef={locale.inputRef}
                  options={locales.map((tag) => ({ value: tag, label: languageName(tag) }))}
                />
              )}
              {item !== null && locales.length > 1 && (
                <p className="text-text-muted">
                  {t('kasl.popupZone.field.locale.fixed', { language: languageName(item.locale) })}
                </p>
              )}
            </FieldRow>
            {/* 게시 기간: 날짜와 시각은 브라우저의 시간대와 관계없이 한국 시간으로 읽는다 */}
            <fieldset className="flex flex-col gap-3">
              {/* 구역 제목이 "게시 기간"이면 같은 말을 두 번 보이지 않는다. 묶음의 이름으로는 읽힌다 */}
              <legend
                className={
                  askPlacement || locales.length > 1 ? 'text-text mb-2 font-bold' : 'sr-only'
                }
              >
                {t('kasl.popupZone.field.period')}
              </legend>
              <p className="text-text-muted">{t('kasl.popupZone.field.period.help')}</p>
              <DateTimePair
                required
                date={{
                  label: t('kasl.popupZone.field.startsAt'),
                  value: startsAt.value,
                  error: startsAt.error,
                  inputRef: startsAt.inputRef,
                  onChange: edited((next: string) => {
                    startsAt.onChange(next);
                    if (endsMode.value === 'date' && !endDateChosen && isDate(next)) {
                      endsAt.onChange(suggestedEndDate(next));
                    }
                  }),
                }}
                time={{
                  label: t('kasl.popupZone.field.startsAtTime'),
                  value: startsAtTime.value,
                  error: startsAtTime.error,
                  inputRef: startsAtTime.inputRef,
                  onChange: edited(startsAtTime.onChange),
                }}
              />
              <RadioGroupField
                label={t('kasl.popupZone.field.endsMode')}
                name="kasl-popup-zone-ends"
                value={endsMode.value}
                onChange={edited((next: string) => {
                  endsMode.onChange(next);
                  if (next !== 'date') return;
                  // 끝나는 때를 정하면 시작과 같은 날의 끝(23:59)으로 채워 둔다
                  if (endsAtTime.value === '') endsAtTime.onChange('23:59');
                  if ((!endDateChosen || endsAt.value === '') && isDate(startsAt.value)) {
                    endsAt.onChange(suggestedEndDate(startsAt.value));
                    setEndDateChosen(false);
                  }
                })}
                options={[
                  { value: 'none', label: t('kasl.popupZone.field.endsMode.none') },
                  { value: 'date', label: t('kasl.popupZone.field.endsMode.date') },
                ]}
              />
              {endsMode.value === 'date' && (
                <DateTimePair
                  required
                  date={{
                    label: t('kasl.popupZone.field.endsAt'),
                    value: endsAt.value,
                    error: endsAt.error,
                    inputRef: endsAt.inputRef,
                    onChange: edited((next: string) => {
                      endsAt.onChange(next);
                      setEndDateChosen(true);
                    }),
                  }}
                  time={{
                    label: t('kasl.popupZone.field.endsAtTime'),
                    value: endsAtTime.value,
                    error: endsAtTime.error,
                    inputRef: endsAtTime.inputRef,
                    onChange: edited(endsAtTime.onChange),
                  }}
                />
              )}
            </fieldset>
          </FormSection>
          <SaveBar
            saving={form.submitting}
            cancelTo={POPUP_ZONE_PATH}
            canSave={canSave}
            status={status.state}
          />
        </AdminForm>
      </div>
      {leave.dialog}
    </>
  );
}
