import type { RefObject } from 'react';
import { RadioGroupField, TextField } from '../AdminForm.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import {
  REPRESENTATIVE_PROOF_NOTE_MAX,
  type PrivacyRequestRelation,
  type RepresentativeProof,
  proofsFor,
} from './requests-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';

/*
 * 대리인의 대리권을 확인한 서류 (시행령 제45조 ②).
 *
 * - 요구한 사람이 본인이 아니면 나타난다. 결정 전에는 꼭 있어야 하고 결정한 뒤 비울 수 없다(서버·DB도 같은 규칙).
 *   결과가 "거둬들임"이면 비워 둘 수 있다(서류를 내기 전에 그만둔 사람에게 받을 수 없다).
 * - 비워도 되는 때에는 빈 값(null로 보낸다)을 뜻하는 선택지를 맨 앞에 둔다. 라디오는 한 번 고르면 풀 수 없어, 잘못 고른 사람이 되돌릴 길이 필요하다.
 * - 위임받은 대리인은 위임장(고시 별지 제11호서식)으로 정해져 고를 것이 없다. 값은 기록에 남는다.
 * - 법정대리인은 제45조 ②를 글자대로 읽으면 위임장이지만 법에 따라 대리권을 가져 위임자 서명을 받기 어려울 수 있고,
 *   판례·해석이 없는 빈틈이라 사례마다 고른다. 기본값은 없다.
 * - 서류의 원문이나 번호는 받지 않는다(표준 개인정보 보호지침 제11조 ⑤). 어떤 서류로 확인했는지만 남긴다.
 */

/** 요구한 사람이 법정대리인인지(확인 서류를 고른다) */
export const isLegalRepresentative = (relation: PrivacyRequestRelation | '') =>
  relation === 'LEGAL_REPRESENTATIVE' || relation === 'OTHER_LEGAL_REPRESENTATIVE';

/** 보낼 확인 서류. 본인이면 비우고, 위임받은 대리인은 위임장, 법정대리인은 고른 것("그 밖"이면 방법도) */
export function proofPayload(
  relation: PrivacyRequestRelation | '',
  proof: RepresentativeProof | '',
  note: string,
): { representativeProof: RepresentativeProof | null; representativeProofNote: string | null } {
  if (relation === 'DELEGATE') {
    return { representativeProof: 'POWER_OF_ATTORNEY', representativeProofNote: null };
  }
  if (!isLegalRepresentative(relation) || proof === '') {
    return { representativeProof: null, representativeProofNote: null };
  }
  const trimmed = note.trim();
  return {
    representativeProof: proof,
    representativeProofNote: proof === 'OTHER' && trimmed !== '' ? trimmed : null,
  };
}

/**
 * 고른 값의 오류. `required`면(결정 전, 또는 결과를 정한 뒤 고칠 때) 법정대리인의 서류가 꼭 있다.
 * `decided`면 결과를 정한 요구라 비울 수 없다는 이유로 알린다. "그 밖의 방법"이면 방법이 꼭 있다
 */
export function proofErrors(
  t: ReturnType<typeof useKaslAdminT>,
  relation: PrivacyRequestRelation | '',
  proof: RepresentativeProof | '',
  note: string,
  required: boolean,
  decided = false,
): { representativeProof?: string; representativeProofNote?: string } {
  if (!isLegalRepresentative(relation)) return {};
  if (proof === '') {
    if (!required) return {};
    return {
      representativeProof: t(
        decided
          ? 'kasl.privacyRequests.error.representativeProof.decided'
          : 'kasl.privacyRequests.error.representativeProof',
      ),
    };
  }
  if (proof === 'OTHER' && note.trim() === '') {
    return { representativeProofNote: t('kasl.privacyRequests.error.representativeProofNote') };
  }
  return {};
}

/** 상세에 보이는 확인 서류("그 밖"이면 적은 방법까지) */
export function proofText(
  t: ReturnType<typeof useKaslAdminT>,
  proof: RepresentativeProof | null,
  note: string | null,
): string | null {
  if (proof === null) return null;
  const label = t(`kasl.privacyRequests.proof.${proof}`);
  return proof === 'OTHER' && note !== null ? `${label}: ${note}` : label;
}

/** 확인 서류의 칸. 본인이면 그리지 않는다 */
export function RepresentativeProofFields({
  relation,
  proof,
  note,
  required,
  context,
  errors,
  proofRef,
  noteRef,
  onProofChange,
  onNoteChange,
}: {
  relation: PrivacyRequestRelation | '';
  proof: RepresentativeProof | '';
  note: string;
  /** 결정 전이면 참(법정대리인의 서류가 꼭 있다). 접수 때는 비워도 된다 */
  required: boolean;
  /**
   * 도움말을 고르는 때: `decided`는 결과를 정한 뒤 접수를 고칠 때(비울 수 없는 이유),
   * `withdrawn`은 결과가 "거둬들임"이라 비워 둘 수 있을 때
   */
  context?: 'decided' | 'withdrawn' | undefined;
  errors: {
    representativeProof?: string | undefined;
    representativeProofNote?: string | undefined;
  };
  proofRef: RefObject<HTMLInputElement | null>;
  noteRef: RefObject<HTMLInputElement | null>;
  onProofChange: (value: RepresentativeProof | '') => void;
  onNoteChange: (value: string) => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  if (relation === 'DELEGATE') {
    // 고를 것이 없어 입력 칸 대신 글로 보인다
    return (
      <div className="flex flex-col gap-1" data-kasl-privacy-request-proof="">
        <p className="text-text font-medium">
          {t('kasl.privacyRequests.field.representativeProof')}
        </p>
        <p>{t('kasl.privacyRequests.proof.POWER_OF_ATTORNEY')}</p>
        <HelpParagraph
          className="text-text-muted"
          subject={t('kasl.privacyRequests.field.representativeProof')}
          basis={lawBasis(
            'pipaDecree',
            t('kasl.privacyRequests.field.representativeProof.help.basis.article'),
            t('kasl.privacyRequests.field.representativeProof.help.basis.summary'),
          )}
        >
          {t('kasl.privacyRequests.proof.delegateHelp')}
        </HelpParagraph>
      </div>
    );
  }
  if (!isLegalRepresentative(relation)) return null;
  // 위임장 제출(시행령 제45조 ②)은 접수·결정 단계 모두의 근거다
  const proofBasis = lawBasis(
    'pipaDecree',
    t('kasl.privacyRequests.field.representativeProof.help.basis.article'),
    t('kasl.privacyRequests.field.representativeProof.help.basis.summary'),
  );
  return (
    <fieldset
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-privacy-request-proof=""
    >
      <legend className="px-1 font-bold">{t('kasl.privacyRequests.proof.legend')}</legend>
      <Notice tone="info" title={t('kasl.privacyRequests.proof.gap.title')}>
        {t('kasl.privacyRequests.proof.gap.body')}
      </Notice>
      <RadioGroupField
        label={t('kasl.privacyRequests.field.representativeProof')}
        {...(context === 'decided'
          ? {
              help: t('kasl.privacyRequests.field.representativeProof.decidedHelp'),
              moreHelp: t('kasl.privacyRequests.field.representativeProof.decidedHelp.more'),
              basis: proofBasis,
            }
          : context === 'withdrawn'
            ? {
                help: t('kasl.privacyRequests.field.representativeProof.withdrawnHelp'),
                moreHelp: t('kasl.privacyRequests.field.representativeProof.withdrawnHelp.more'),
              }
            : required
              ? {
                  help: t('kasl.privacyRequests.field.representativeProof.help'),
                  moreHelp: t('kasl.privacyRequests.field.representativeProof.help.more'),
                  basis: proofBasis,
                }
              : {
                  help: t('kasl.privacyRequests.field.representativeProof.intakeHelp'),
                  moreHelp: t('kasl.privacyRequests.field.representativeProof.intakeHelp.more'),
                  basis: proofBasis,
                })}
        required={required}
        name="kasl-privacy-request-proof"
        value={proof}
        error={errors.representativeProof}
        inputRef={proofRef}
        onChange={(value) => {
          onProofChange(value as RepresentativeProof | '');
        }}
        options={[
          ...(required
            ? []
            : [
                {
                  value: '',
                  label: t(
                    context === 'withdrawn'
                      ? 'kasl.privacyRequests.proof.none.withdrawn'
                      : 'kasl.privacyRequests.proof.none',
                  ),
                },
              ]),
          ...proofsFor(relation).map((value) => ({
            value,
            label: t(`kasl.privacyRequests.proof.${value}`),
          })),
        ]}
      />
      {proof === 'OTHER' && (
        <TextField
          label={t('kasl.privacyRequests.field.representativeProofNote')}
          help={t('kasl.privacyRequests.field.representativeProofNote.help')}
          required
          maxLength={REPRESENTATIVE_PROOF_NOTE_MAX}
          autoComplete="off"
          value={note}
          error={errors.representativeProofNote}
          inputRef={noteRef}
          onChange={onNoteChange}
        />
      )}
    </fieldset>
  );
}
