import { useState } from 'react';
import {
  CheckboxField,
  FieldRow,
  Form,
  RadioGroupField,
  SelectField,
  Slider,
  Spinbutton,
  SwitchField,
  TextAreaField,
  TextField,
} from '../../src/ui/index.ts';
import { HelpParagraph, type LegalBasisInfo } from '../../src/ui/form.tsx';

const BASIS: LegalBasisInfo = {
  law: '개인정보 보호법',
  article: '제21조 ①',
  summary: '보유 기간이 지나거나 처리 목적을 이루면 지체 없이 파기해야 합니다.',
  href: 'https://www.law.go.kr/법령/개인정보보호법',
};

/**
 * 칸의 보조 도움말((?))과 관련 법령: 펼친 글은 누른 버튼 바로 아래에 나온다. (?)를 받는 폼 칸의 종류마다 하나씩과, 한 줄에
 * 놓은 두 칸, 칸이 아닌 도움말 문단을 둔다
 */
export function FieldHelpDemo() {
  const [title, setTitle] = useState('');
  const [memo, setMemo] = useState('');
  const [color, setColor] = useState('red');
  const [keep, setKeep] = useState('1y');
  const [agree, setAgree] = useState(false);
  const [mail, setMail] = useState(false);
  const [person, setPerson] = useState('');
  const [team, setTeam] = useState('');
  return (
    <Form aria-label="칸의 도움말 예시" data-kasl-field-help-demo="">
      <div className="flex flex-col gap-1.5">
        <HelpParagraph
          subject="신청 접수"
          basis={BASIS}
          moreHelp="접수를 마감하면 방문자에게는 마감했다는 안내만 보입니다."
        >
          접수가 끝난 신청서는 보관 기간이 지나면 삭제됩니다.
        </HelpParagraph>
      </div>
      <TextField
        label="행사 이름"
        required
        autoComplete="off"
        maxLength={50}
        help="포스터에 적힌 이름 그대로 입력합니다."
        moreHelp="방문자는 이 이름으로 행사를 검색합니다. 줄임말만 적으면 찾지 못할 수 있습니다."
        basis={BASIS}
        value={title}
        onChange={setTitle}
      />
      <TextAreaField
        label="행사 메모"
        rows={2}
        moreHelp="준비물이나 담당자처럼 신청서에 적지 않는 내용을 적습니다."
        value={memo}
        onChange={setMemo}
      />
      <SelectField
        label="표시 색"
        width="md"
        help="달력에서 이 색으로 보입니다."
        moreHelp="색만으로 구분하지 않도록 행사 이름도 함께 보입니다."
        options={[
          { value: 'red', label: '빨강' },
          { value: 'blue', label: '파랑' },
        ]}
        value={color}
        onChange={setColor}
      />
      <RadioGroupField
        label="신청서 보관 기간"
        name="field-help-keep"
        required
        help="기간이 지나면 자동으로 삭제됩니다."
        moreHelp="문의가 끝난 뒤에도 다시 확인할 일이 있는지 생각해 정합니다. 짧게 정해도 나중에 늘릴 수 있습니다."
        basis={BASIS}
        options={[
          { value: '1y', label: '1년', help: '해마다 여는 행사에 알맞습니다.' },
          { value: '3y', label: '3년', help: '지난 신청을 여러 해 비교할 때 고릅니다.' },
        ]}
        value={keep}
        onChange={setKeep}
      />
      <CheckboxField
        label="신청자에게 확인 메일 보내기"
        help="접수한 뒤 바로 보냅니다."
        moreHelp="메일 주소를 적지 않은 신청자에게는 보내지 않습니다."
        value={agree}
        onChange={setAgree}
      />
      <SwitchField
        label="담당자 알림"
        moreHelp="새 신청이 들어올 때마다 담당자에게 알립니다."
        value={mail}
        onChange={setMail}
      />
      <Slider
        label="대기 비율"
        min={0}
        max={100}
        defaultValue={20}
        valueText={(value) => `${String(value)}%`}
        moreHelp="정원에 더해 대기로 받을 신청의 비율입니다."
      />
      <Spinbutton
        label="신청 정원"
        min={1}
        max={99}
        defaultValue={30}
        moreHelp="정원이 차면 새 신청은 대기로 받습니다."
      />
      <FieldRow>
        <TextField
          label="담당자"
          width="md"
          autoComplete="off"
          moreHelp="신청자에게 보내는 메일에 이 이름이 보입니다."
          value={person}
          onChange={setPerson}
        />
        <TextField
          label="담당 부서"
          width="md"
          autoComplete="off"
          value={team}
          onChange={setTeam}
        />
      </FieldRow>
    </Form>
  );
}
