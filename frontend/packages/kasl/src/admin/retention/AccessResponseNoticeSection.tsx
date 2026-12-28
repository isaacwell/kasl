import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useLayoutEffect, useRef, useState } from 'react';
import { useLocation } from 'react-router';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import type { AccessResponseNoticeChoice, AccessResponseNoticeView } from '../../api/types.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode, useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { ActionStatus, type ActionStatusControl, useActionStatus } from '../ActionStatus.tsx';
import { CloseGuardConfirm, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, RadioGroupField, TextAreaField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useUnsavedInput } from '../LeaveGuardScope.tsx';
import { sameValues } from '../../headless/unsaved.tsx';
import { ErrorState, useBodyShown } from '../parts.tsx';
import { ACCESS_NOTICE_SECTION_ID } from '../site/site-api.ts';
import { RETENTION_ACCESS_RESPONSE_URL, useRetentionApi } from './retention-api.ts';

/** 고를 수 있는 것. 정하지 않음(UNDECIDED)은 처음 상태일 뿐 고를 수 없다 */
const CHOICES = ['INCLUDE', 'OMIT'] as const satisfies readonly AccessResponseNoticeChoice[];

/**
 * 개인정보 열람 요구에 답변할 때와 처리방침에 넣는 안내 문구. 사이트 설정 "개인정보 처리방침" 탭의 구역이다.
 * 읽는 것은 재인증 없이, 저장은 재인증(API 클라이언트가 확인 창을 띄운다)으로 한다.
 * 법이 정하지 않은 자리라 KASL은 정하지 않는다:
 * 선택지마다 장점과 단점을 보이고 기본값 없이 고르게 한다. 사이트 전체의 방침이고 장단점이 화면에 있어 사유는 묻지 않으며,
 * 누가 언제 무엇으로 바꿨는지는 설정 변경의 감사 기록에 남는다.
 */
export function AccessResponseNoticeSection() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useRetentionApi();
  // 고른 것이 바뀌면 폼이 다시 그려진다. 새로 생긴 상태 줄의 글은 읽히지 않으므로 여기서 쥔다
  const status = useActionStatus();
  const notice = useQuery({
    queryKey: apiKey(RETENTION_ACCESS_RESPONSE_URL),
    queryFn: ({ signal }) => api.accessResponseNotice(signal),
  });
  const headingRef = useRef<HTMLHeadingElement>(null);
  const formRef = useRemountFocus<HTMLDivElement>(notice.data?.choice, ACCESS_NOTICE_SECTION_ID);
  const { hash } = useLocation();
  const shown = useBodyShown();
  // 초안 작성 도우미의 링크로 왔으면 이 구역의 제목으로 초점을 옮긴다. 화면이 첫 응답을 기다리며 감춰 둔 동안에는 옮길 수 없다
  useLayoutEffect(() => {
    if (!shown || hash !== `#${ACCESS_NOTICE_SECTION_ID}` || headingRef.current === null) return;
    headingRef.current.scrollIntoView({ block: 'start' });
    focusByCode(headingRef.current);
  }, [shown, hash]);
  return (
    <section
      aria-labelledby={ACCESS_NOTICE_SECTION_ID}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-access-response-notice=""
    >
      <h2
        id={ACCESS_NOTICE_SECTION_ID}
        ref={headingRef}
        tabIndex={-1}
        className="text-lg font-bold"
      >
        {t('kasl.retention.accessResponse.title')}
      </h2>
      <HelpParagraph className="text-text-muted" subject={t('kasl.retention.accessResponse.title')}>
        {t('kasl.retention.accessResponse.help.right')}
      </HelpParagraph>
      <HelpParagraph className="text-text-muted" subject={t('kasl.retention.accessResponse.title')}>
        {t('kasl.retention.accessResponse.help.secrecy')}
      </HelpParagraph>
      <HelpParagraph
        className="text-text-muted"
        subject={t('kasl.retention.accessResponse.title')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.retention.accessResponse.help.basis.article'),
          t('kasl.retention.accessResponse.help.basis.summary'),
        )}
      >
        {t('kasl.retention.accessResponse.help')}
      </HelpParagraph>
      {notice.isError && <ErrorState onRetry={() => void notice.refetch()} />}
      {notice.data !== undefined && (
        <div ref={formRef} className="contents">
          <NoticeForm key={notice.data.choice} current={notice.data} status={status} />
        </div>
      )}
      <ActionStatus state={status.state} />
    </section>
  );
}

function NoticeForm({
  current,
  status,
}: {
  current: AccessResponseNoticeView;
  status: ActionStatusControl;
}) {
  const t = useKaslAdminT();
  const api = useRetentionApi();
  const queryClient = useQueryClient();
  const savedChoice = current.choice === 'UNDECIDED' ? '' : current.choice;
  const [choice, setChoice] = useState(savedChoice);
  const [text, setText] = useState(current.text);
  useUnsavedInput(!sameValues([choice, text], [savedChoice, current.text]));
  const [errors, setErrors] = useState<{ choice?: string; text?: string }>({});
  const [busy, setBusy] = useState(false);
  const choiceRef = useRef<HTMLInputElement>(null);
  const textRef = useRef<HTMLTextAreaElement>(null);
  /** 고치는 칸을 열었는지. 위에 같은 문구가 보이고 그대로 저장할 수 있으므로 고칠 때만 연다 */
  const [editing, setEditing] = useState(false);
  const editRef = useRef<HTMLButtonElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const guard = useCloseGuard(busy, () => {
    setText(current.text);
    setErrors({});
    setEditing(false);
    focusAfterRender(editRef);
  });

  const show = (found: { choice?: string; text?: string }) => {
    setErrors(found);
    if (found.choice !== undefined) {
      if (choiceRef.current !== null) focusByCode(choiceRef.current);
      return;
    }
    setEditing(true);
    focusAfterRender(textRef);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const chosen = CHOICES.find((each) => each === choice);
    if (chosen === undefined) {
      show({ choice: t('kasl.retention.field.choice.required') });
      return;
    }
    if (chosen === 'INCLUDE' && text.trim() === '') {
      show({ text: t('kasl.retention.accessResponse.text.required') });
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .saveAccessResponseNotice(chosen, text.trim())
      .then(
        (saved) => {
          status.succeed((time) => t('kasl.retention.accessResponse.saved', { time }));
          queryClient.setQueryData(apiKey(RETENTION_ACCESS_RESPONSE_URL), saved);
          setText(saved.text);
          guard.reset();
          setEditing(false);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<{ choice: string; text: string }>(error);
          if (fields !== undefined && (fields.choice ?? fields.text) !== undefined) {
            show(fields);
            status.failAtField();
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  // 고치는 대로 위의 문구도 바뀐다. 고칠 칸이 없는데 비어 있으면 서버가 쓰는 기본 문구를 보인다
  const shownText = choice !== 'INCLUDE' && text.trim() === '' ? current.defaultText : text;

  return (
    <AdminForm onSubmit={submit}>
      {current.choice === 'UNDECIDED' && (
        <Notice tone="warning">{t('kasl.retention.accessResponse.undecided')}</Notice>
      )}
      <figure className="flex flex-col gap-1.5">
        <figcaption className="font-semibold">
          {t('kasl.retention.accessResponse.notice')}
        </figcaption>
        <blockquote className="border-line border-s-4 ps-4 wrap-anywhere whitespace-pre-line">
          {shownText}
        </blockquote>
      </figure>
      <RadioGroupField
        label={t('kasl.retention.accessResponse.choice')}
        required
        name="kasl-retention-access-response"
        value={choice}
        error={errors.choice}
        inputRef={choiceRef}
        onChange={setChoice}
        options={CHOICES.map((each) => ({
          value: each,
          label: t(`kasl.retention.accessResponse.${each}`),
          help: t(`kasl.retention.accessResponse.${each}.help`),
        }))}
      />
      {choice === 'INCLUDE' && (
        <>
          <ul className="list-disc ps-6">
            <li>{t('kasl.retention.accessResponse.places.auto')}</li>
            <li>{t('kasl.retention.accessResponse.places.manual')}</li>
          </ul>
          {editing ? (
            <>
              {/* 지금 문구를 채워 두고, 고친 뒤에도 버튼 하나로 기본 문구로 되돌린다 */}
              <TextAreaField
                label={t('kasl.retention.accessResponse.notice')}
                help={t('kasl.retention.accessResponse.text.help')}
                required
                rows={4}
                maxLength={500}
                value={text}
                error={errors.text}
                inputRef={textRef}
                onChange={(next) => {
                  guard.edited();
                  setText(next);
                }}
              />
              <div className="flex flex-wrap gap-2">
                {text !== current.defaultText && (
                  <Button
                    onClick={() => {
                      setText(current.defaultText);
                      if (textRef.current !== null) focusByCode(textRef.current);
                    }}
                  >
                    {t('kasl.retention.accessResponse.text.reset')}
                  </Button>
                )}
                <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
                  {t('kasl.retention.accessResponse.text.cancel')}
                </Button>
              </div>
              <CloseGuardConfirm guard={guard} />
            </>
          ) : (
            <div>
              <Button
                ref={editRef}
                onClick={() => {
                  setEditing(true);
                  focusAfterRender(textRef);
                }}
              >
                {t('kasl.retention.accessResponse.text.edit')}
              </Button>
            </div>
          )}
        </>
      )}
      <div>
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t('kasl.retention.accessResponse.save')}
        </Button>
      </div>
    </AdminForm>
  );
}
