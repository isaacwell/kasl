import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, RadioGroupField } from '../AdminForm.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import {
  type IntrusionIncident,
  intrusionFromPrivacyPath,
  intrusionIncidentPath,
  openIntrusionIncidentsUrl,
  useIntrusionIncidentsApi,
} from '../intrusion/intrusion-api.ts';
import { describeManageError, useManageAction } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { type PrivacyIncident, intrusionLinkable } from './incidents-api.ts';
import { refreshLinkedIncidents } from './refresh-incidents.ts';

/** 이어진 침해사고 기록의 안내와 링크. 침해사고 신고 입력란 대신 보인다 */
export function LinkedIntrusionNotice({ intrusionIncidentId }: { intrusionIncidentId: number }) {
  const t = useKaslAdminT();
  return (
    <div data-kasl-incident-linked-intrusion={intrusionIncidentId}>
      <Notice
        tone="info"
        title={t('kasl.intrusionIncidents.link.linked.title')}
        actions={
          <TextLink to={intrusionIncidentPath(intrusionIncidentId)}>
            {t('kasl.intrusionIncidents.link.open')}
          </TextLink>
        }
      >
        {t('kasl.intrusionIncidents.link.linked.body')}
      </Notice>
    </div>
  );
}

/**
 * 유출 사고와 침해사고 기록의 연결. 연결했으면 링크를, 연결할 수 있으면 [침해사고 기록 만들기]와 [이미 있는 침해사고 기록과 연결]을 보인다.
 * 권하기만 하고 강제하지 않는다: 침해사고 신고만 이 화면에 기록해도 된다
 */
export function IncidentIntrusionLink({ incident }: { incident: PrivacyIncident }) {
  const t = useKaslAdminT();
  const [choosing, setChoosing] = useState(false);
  // 연결하면 누른 버튼이 사라지고 링크가 보인다: 초점을 그 링크로 옮긴다. 대화상자가 닫히는 렌더와 다시 받은 사고가 보이는 렌더가
  // 따로일 수 있어, 링크가 실제로 나타난 렌더 뒤에 옮긴다
  const linkedRef = useRef<HTMLDivElement>(null);
  const focusLinked = useRef(false);
  const linked = incident.intrusionIncidentId !== null;
  useLayoutEffect(() => {
    if (!linked || choosing || !focusLinked.current) return;
    focusLinked.current = false;
    const link = linkedRef.current?.querySelector<HTMLElement>('a') ?? null;
    if (link !== null) focusByCode(link);
  }, [linked, choosing]);
  if (incident.intrusionIncidentId !== null) {
    return (
      <div ref={linkedRef}>
        <LinkedIntrusionNotice intrusionIncidentId={incident.intrusionIncidentId} />
      </div>
    );
  }
  if (!intrusionLinkable(incident)) return null;
  return (
    <div className="flex flex-col gap-2" data-kasl-incident-intrusion-link="">
      <p>{t('kasl.intrusionIncidents.link.create.help')}</p>
      <div className="flex flex-wrap gap-2">
        <LinkButton to={intrusionFromPrivacyPath(incident.id)}>
          {t('kasl.intrusionIncidents.link.create')}
        </LinkButton>
        <Button
          onClick={() => {
            setChoosing(true);
          }}
        >
          {t('kasl.intrusionIncidents.link.choose')}
        </Button>
      </div>
      {choosing && (
        <LinkIntrusionDialog
          incident={incident}
          onClose={() => {
            setChoosing(false);
          }}
          onLinked={() => {
            setChoosing(false);
            focusLinked.current = true;
          }}
        />
      )}
    </div>
  );
}

/**
 * 연결하면 유출 사고의 침해사고 신고 기록이 어떻게 되는지(서버의 `IntrusionIncidents.link`와 같은 판단): 침해사고 기록의 신고가
 * "아직 안 함"이면 옮기고, 이미 있으면 그대로 두고 유출 사고의 것은 감사 로그에만 남긴다
 */
function useMovedText(incident: PrivacyIncident) {
  const t = useKaslAdminT();
  const own = incident.intrusionReportStatus;
  return (chosen: IntrusionIncident) => {
    if (own === null || own === 'PENDING') {
      return t('kasl.intrusionIncidents.link.dialog.nothing');
    }
    const status = t(`kasl.privacyIncidents.intrusionStatus.${own}`);
    return chosen.values.reportStatus === 'PENDING'
      ? t('kasl.intrusionIncidents.link.dialog.moved', { status })
      : t('kasl.intrusionIncidents.link.dialog.discarded', {
          status,
          kept: t(`kasl.privacyIncidents.intrusionStatus.${chosen.values.reportStatus}`),
        });
  };
}

function LinkIntrusionDialog({
  incident,
  onClose,
  onLinked,
}: {
  incident: PrivacyIncident;
  onClose: () => void;
  onLinked: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useIntrusionIncidentsApi();
  const queryClient = useQueryClient();
  const formId = useId();
  const cancelRef = useRef<HTMLButtonElement>(null);
  const radioRef = useRef<HTMLInputElement>(null);
  const [selected, setSelected] = useState('');
  const [error, setError] = useState<string | null>(null);
  const movedText = useMovedText(incident);
  const refresh = () => refreshLinkedIncidents(queryClient, 'active');
  const { busy, run } = useManageAction({ onConflict: refresh });
  const guard = useCloseGuard(busy, onClose);
  const candidates = useQuery({
    queryKey: apiKey(openIntrusionIncidentsUrl()),
    queryFn: ({ signal }) => api.listOpen(signal),
    ...REAUTH_QUERY,
  });
  const items = candidates.data?.items ?? [];
  const chosen = items.find((item) => String(item.id) === selected);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    if (chosen === undefined) {
      setError(t('kasl.intrusionIncidents.link.dialog.error'));
      if (radioRef.current !== null) focusByCode(radioRef.current);
      return;
    }
    run(async () => {
      await api.link(chosen.id, { id: incident.id, version: incident.version }, chosen.version);
      await refresh();
      onLinked();
      return t('kasl.intrusionIncidents.link.done');
    });
  };

  return (
    <AdminDialog
      open
      title={t('kasl.intrusionIncidents.link.choose')}
      description={t('kasl.intrusionIncidents.link.dialog.description')}
      initialFocus={cancelRef}
      pinFooter
      onClose={guard.close}
      closeGuard={guard}
      footer={
        <>
          <Button ref={cancelRef} aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          {items.length > 0 && (
            <Button
              type="submit"
              form={formId}
              variant="primary"
              aria-disabled={busy ? true : undefined}
            >
              {t('kasl.intrusionIncidents.link.dialog.action')}
            </Button>
          )}
        </>
      }
    >
      {isLoadFailed(candidates) ? (
        <Notice tone="danger">{describeManageError(candidates.error, t)?.message ?? ''}</Notice>
      ) : candidates.isPending ? (
        <p role="status">{t('kasl.content.working')}</p>
      ) : items.length === 0 ? (
        <p>{t('kasl.intrusionIncidents.link.dialog.empty')}</p>
      ) : (
        <AdminForm id={formId} onSubmit={submit}>
          <RadioGroupField
            label={t('kasl.intrusionIncidents.link.dialog.field')}
            help={t('kasl.intrusionIncidents.link.dialog.field.help')}
            name="intrusionIncident"
            required
            value={selected}
            {...(error === null ? {} : { error })}
            inputRef={radioRef}
            onChange={(value) => {
              setError(null);
              setSelected(value);
            }}
            options={items.map((item) => ({
              value: String(item.id),
              label: item.values.title,
              help: t('kasl.intrusionIncidents.link.dialog.option', {
                at: formatDateTime(item.values.knownAt, locale),
                status: t(`kasl.privacyIncidents.intrusionStatus.${item.values.reportStatus}`),
              }),
            }))}
          />
          <div role="status">
            {chosen !== undefined && (
              <span data-kasl-incident-link-moved="">{movedText(chosen)}</span>
            )}
          </div>
        </AdminForm>
      )}
    </AdminDialog>
  );
}
