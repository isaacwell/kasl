import type { PolicyKind, PolicyMissingItems, PolicyMissingQuestion } from '../../api/types.ts';
import { Button, TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { type KaslAdminMessageKey, useKaslAdminT } from '../messages/index.ts';
import { POLICY_KIND_LABEL } from './PolicyDocumentsPage.tsx';
import { PROVISION_RECIPIENTS_PATH } from '../privacy/provisions-api.ts';
import {
  ACCESS_NOTICE_PATH,
  BUSINESS_INFO_PATH,
  POLICY_CONTACTS_PATH,
  policyQuestionsPath,
  SITE_NAME_PATH,
} from './site-api.ts';

export type MissingSetting = PolicyMissingItems['settings'][number];
type Setting = MissingSetting;

/** 설정을 입력하는 화면. 화면 이름은 그 화면의 제목과 같다 */
const SETTINGS_SCREEN = 'kasl.settings.title';
const RECIPIENTS_SCREEN = 'kasl.provisionRecipients.title';
const BUSINESS_SCREEN = 'kasl.businessInfo.title';

const SETTING_PLACE = {
  PROCESSOR_NAME: { screen: SETTINGS_SCREEN, to: POLICY_CONTACTS_PATH },
  SITE_NAME: { screen: SETTINGS_SCREEN, to: SITE_NAME_PATH },
  BUSINESS_INFO: { screen: BUSINESS_SCREEN, to: BUSINESS_INFO_PATH },
  OFFICER: { screen: SETTINGS_SCREEN, to: POLICY_CONTACTS_PATH },
  OFFICER_CONTACT: { screen: SETTINGS_SCREEN, to: POLICY_CONTACTS_PATH },
  OFFICER_NAME: { screen: SETTINGS_SCREEN, to: POLICY_CONTACTS_PATH },
  ACCESS_NOTICE: { screen: SETTINGS_SCREEN, to: ACCESS_NOTICE_PATH },
  RECIPIENT_RETENTION: { screen: RECIPIENTS_SCREEN, to: PROVISION_RECIPIENTS_PATH },
  RECIPIENT_FACTORS: { screen: RECIPIENTS_SCREEN, to: PROVISION_RECIPIENTS_PATH },
  PAYMENT_RECIPIENT: { screen: RECIPIENTS_SCREEN, to: PROVISION_RECIPIENTS_PATH },
} as const satisfies Record<Setting, { screen: KaslAdminMessageKey; to: string }>;

/** 빈 설정을 입력하는 자리의 주소 */
export const missingSettingPath = (item: MissingSetting): string => SETTING_PLACE[item].to;

const SCREENS = [SETTINGS_SCREEN, BUSINESS_SCREEN, RECIPIENTS_SCREEN] as const;

const ROW = 'flex flex-wrap items-center justify-between gap-x-4 gap-y-1';

/** 화면마다 묶은 빈 설정. 빈 화면은 뺀다 */
function settingsByScreen(settings: readonly Setting[]) {
  return SCREENS.map((screen) => ({
    screen,
    items: settings.filter((item) => SETTING_PLACE[item].screen === screen),
  })).filter(({ items }) => items.length > 0);
}

/** 빠진 항목의 수를 말하는 글. 목록이 나왔을 때 한 번 읽는다 */
export function useMissingSummary(): (missing: PolicyMissingItems) => string {
  const t = useKaslAdminT();
  return (missing) =>
    [
      t('kasl.policy.questions.missing.title'),
      ...(missing.questions.length === 0
        ? []
        : [t('kasl.policy.questions.missing.questions', { count: missing.questions.length })]),
      ...settingsByScreen(missing.settings).map(({ screen, items }) =>
        t('kasl.policy.questions.missing.settings', { screen: t(screen), count: items.length }),
      ),
    ].join('\n');
}

/** 화면마다 묶은 빈 설정과 그 화면으로 가는 링크 */
function SettingGroups({ settings }: { settings: readonly Setting[] }) {
  const t = useKaslAdminT();
  return settingsByScreen(settings).map(({ screen, items }) => (
    <div key={screen} className="flex flex-col gap-2">
      <p>
        {t('kasl.policy.questions.missing.settings', { screen: t(screen), count: items.length })}
      </p>
      <ul className="flex flex-col gap-2">
        {items.map((item) => {
          const label = t(`kasl.policy.questions.missing.setting.${item}`);
          return (
            <li key={item} className={ROW}>
              <span className="min-w-0 wrap-anywhere">{label}</span>
              <TextLink
                to={SETTING_PLACE[item].to}
                aria-label={t('kasl.policy.questions.missing.settingOf', { label })}
              >
                {t('kasl.policy.questions.missing.setting')}
              </TextLink>
            </li>
          );
        })}
      </ul>
    </div>
  ));
}

/**
 * 답하기 전에 알리는 빈 설정. 질문에 모두 답한 뒤에야 알면 설정 화면에 다녀와야 하므로 도우미의 첫 단계 위에 둔다.
 * 답하지 않은 질문은 이제 답할 것이라 적지 않는다. 채우지 않으면 초안을 만들 수 없으므로 경고 상자에 담는다.
 */
export function PolicyMissingSettings({ settings }: { settings: readonly Setting[] }) {
  const t = useKaslAdminT();
  return (
    <div className="mb-8" data-kasl-policy-missing-settings="">
      <Notice tone="warning" title={t('kasl.policy.questions.missingFirst.title')}>
        <div className="flex flex-col gap-3">
          <p>{t('kasl.policy.questions.missingFirst.help')}</p>
          <SettingGroups settings={settings} />
        </div>
      </Notice>
    </div>
  );
}

export interface PolicyMissingListProps {
  /** 이 화면의 문서. 다른 문서의 도우미에 있는 질문(아동용 안내가 쓰는 처리방침의 국외 이전 질문)은 그 화면으로 보낸다 */
  kind: PolicyKind;
  missing: PolicyMissingItems;
  /** 질문의 이름. 단계로 나눈 문서면 단계 번호를 붙인다 */
  labelOf: (question: PolicyMissingQuestion) => string;
  /** 그 질문의 단계를 열고 첫 빈 칸으로 초점을 옮긴다 */
  onAnswer: (question: PolicyMissingQuestion) => void;
}

/**
 * 답으로 초안을 만들기 전에 채워야 하는 항목. 누른 버튼의 상태 줄 바로 아래에 둔다(화면 위로 스크롤하지 않는다).
 * 질문은 그 칸으로 가는 버튼, 설정은 그 화면으로 가는 링크이고, 이름에 항목을 붙여 따로 읽혀도 구별된다.
 */
export function PolicyMissingList({ kind, missing, labelOf, onAnswer }: PolicyMissingListProps) {
  const t = useKaslAdminT();
  return (
    <div data-kasl-policy-missing-items="">
      <Notice tone="warning" title={t('kasl.policy.questions.missing.title')}>
        <div className="flex flex-col gap-3">
          {missing.questions.length > 0 && (
            <div className="flex flex-col gap-2">
              <p>
                {t('kasl.policy.questions.missing.questions', { count: missing.questions.length })}
              </p>
              <ul className="flex flex-col gap-2">
                {missing.questions.map((question) => {
                  const label = labelOf(question);
                  return (
                    <li key={question.id} className={ROW}>
                      <span className="min-w-0 wrap-anywhere">{label}</span>
                      {question.kind === kind ? (
                        <Button
                          size="sm"
                          aria-label={t('kasl.policy.questions.missing.answerOf', { label })}
                          onClick={() => {
                            onAnswer(question);
                          }}
                        >
                          {t('kasl.policy.questions.missing.answer')}
                        </Button>
                      ) : (
                        <TextLink
                          to={policyQuestionsPath(question.kind, undefined, question.id)}
                          aria-label={t('kasl.policy.questions.missing.otherOf', {
                            label,
                            document: t(POLICY_KIND_LABEL[question.kind]),
                          })}
                        >
                          {t('kasl.policy.questions.missing.other', {
                            document: t(POLICY_KIND_LABEL[question.kind]),
                          })}
                        </TextLink>
                      )}
                    </li>
                  );
                })}
              </ul>
            </div>
          )}
          <SettingGroups settings={missing.settings} />
        </div>
      </Notice>
    </div>
  );
}
