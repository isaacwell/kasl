import { useCommentAdminT } from './messages/index.ts';
import { useRef, useState } from 'react';
import { TextField } from '../../admin/AdminForm.tsx';
import { ChannelNoticeForm } from '../../admin/privacy/ChannelNoticeForm.tsx';
import { useFieldErrors } from '../../admin/privacy/field-errors.ts';
import { kstDayStart } from '../../admin/review/review-api.ts';
import type { FieldError } from '../../api/errors.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { type CommentNoticeTarget, useCommentAdminApi } from './api.ts';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';

interface TargetErrors {
  from?: string;
  until?: string;
}

/**
 * 사고의 비회원 댓글 작성자 메일 통지 (`/privacy-incidents/:id/comment-notices`, 최고관리자 전용 + 재인증).
 * 코어 유출 사고 상세의 "비회원 댓글 작성자에게 메일" 링크가 오는 화면이다. 작성 기간으로 비회원 댓글을 고르고,
 * 미리 보기는 댓글 수, 보낼 주소 수(같은 주소는 한 통), 이메일을 남기지 않은 댓글 수를 보인다(주소는 보이지 않는다).
 * 이메일이 없는 댓글이 있으면 홈페이지에 30일 이상 게시하라고 안내한다(시행령 제39조 ③, 서버가 준 `postingMinimum`).
 * 통지문의 미리보기, 테스트 발송, 확인 대화상자, 보낸 뒤 사고로 돌아가는 흐름은 코어의 공용 틀(`ChannelNoticeForm`)이 맡는다
 */
export function CommentIncidentNoticePage() {
  const t = useCommentAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useCommentAdminApi();
  const [from, setFrom] = useState('');
  const [until, setUntil] = useState('');
  const [errors, setErrors] = useFieldErrors<TargetErrors>({
    from: `${from} ${until}`,
    until: `${from} ${until}`,
  });
  const fromRef = useRef<HTMLInputElement>(null);
  const untilRef = useRef<HTMLInputElement>(null);
  const number = (count: number) => formatNumber(count, locale);
  const period = (value: string) => {
    const days = /^P(\d+)D$/.exec(value);
    return days === null ? value : t('kasl.commentIncident.period.days', { count: days[1] ?? '' });
  };

  const show = (found: TargetErrors, focus: boolean) => {
    setErrors(found);
    if (!focus) return;
    const element =
      found.from !== undefined
        ? fromRef.current
        : found.until !== undefined
          ? untilRef.current
          : null;
    if (element !== null) focusByCode(element);
  };

  const readTarget = (focus: boolean): CommentNoticeTarget | null => {
    const found: TargetErrors = {};
    if (from === '') found.from = t('kasl.commentIncident.error.from');
    if (until === '') found.until = t('kasl.commentIncident.error.until');
    else if (from !== '' && from > until) found.until = t('kasl.commentIncident.error.range');
    if (Object.keys(found).length > 0) {
      show(found, focus);
      return null;
    }
    setErrors({});
    // 끝 날짜까지 넣는다: 서버는 끝을 넣지 않으므로 다음 날 0시로 보낸다
    return { from: kstDayStart(from), until: kstDayStart(until, 1) };
  };

  /** 서버의 대상 오류: `target.from`(기간), `target`(보낼 주소 없음 등) */
  const showTargetErrors = (fieldErrors: readonly FieldError[], focus: boolean) => {
    const found: TargetErrors = {};
    for (const error of fieldErrors) {
      if (error.field === 'target.until') found.until ??= error.message;
      else if (error.field.startsWith('target')) found.from ??= error.message;
    }
    if (Object.keys(found).length === 0) return false;
    show(found, focus);
    return true;
  };

  const targetFields = (
    <fieldset className="border-line rounded-card flex flex-col gap-3 border p-4">
      <legend className="px-1 font-bold">{t('kasl.commentIncident.period')}</legend>
      <p>{t('kasl.commentIncident.period.help')}</p>
      <div className="flex flex-wrap gap-4">
        <TextField
          label={t('kasl.commentIncident.from')}
          required
          type="date"
          autoComplete="off"
          value={from}
          error={errors.from}
          inputRef={fromRef}
          onChange={setFrom}
        />
        <TextField
          label={t('kasl.commentIncident.until')}
          required
          type="date"
          autoComplete="off"
          value={until}
          error={errors.until}
          inputRef={untilRef}
          onChange={setUntil}
        />
      </div>
    </fieldset>
  );

  return (
    <ChannelNoticeForm
      group="GUEST_COMMENTERS"
      heading={t('kasl.commentIncident.title')}
      description={t('kasl.commentIncident.description')}
      targetFields={targetFields}
      targetKey={JSON.stringify([from, until])}
      readTarget={readTarget}
      showTargetErrors={showTargetErrors}
      preview={api.previewCommentNotice}
      send={api.sendCommentNotice}
      mailCount={(preview) => preview.mailCount}
      renderPreview={(preview) => (
        <>
          <strong>
            {t('kasl.commentIncident.preview.count', {
              mails: number(preview.mailCount),
            })}
          </strong>
          <div data-kasl-incident-unknown={preview.unknownContactCount}>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.preview.title')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.commentIncident.preview.posting.basis.article'),
                t('kasl.commentIncident.preview.posting.basis.summary'),
              )}
            >
              {preview.unknownContactCount > 0 &&
                `${t('kasl.commentIncident.preview.unknown', {
                  count: number(preview.unknownContactCount),
                })} `}
              {t('kasl.commentIncident.preview.posting', {
                period: period(preview.postingMinimum),
              })}
            </HelpParagraph>
          </div>
        </>
      )}
      noRecipients={t('kasl.commentIncident.error.noRecipients')}
      confirmBody={(kind, people) => t('kasl.commentIncident.confirm.body', { kind, people })}
    />
  );
}
