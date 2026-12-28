import { type SyntheticEvent, useState } from 'react';
import { Button, Form, TextAreaField, TextField } from '../../src/ui/index.ts';

/**
 * 글자 수: `maxLength`를 준 한 줄·여러 줄 입력 칸. 칸 아래에 "37/200"을 보이고, 넘친 글을 자르지 않고
 * 오류로 알리며 제출을 막는다. 메모는 한도 가까이 채워 두어 넘치는 모양을 바로 볼 수 있다
 */
export function CharacterCountDemo() {
  const [title, setTitle] = useState('');
  const [memo, setMemo] = useState('행사 신청을 받은 뒤 참석 여부를 전화로 다시 확인합니다.');
  const [saved, setSaved] = useState('');
  return (
    <Form
      className="max-w-xl"
      aria-label="글자 수 예시"
      onSubmit={(event: SyntheticEvent) => {
        event.preventDefault();
        setSaved('저장했습니다.');
      }}
    >
      <TextField
        label="제목"
        autoComplete="off"
        maxLength={20}
        value={title}
        onChange={(value) => {
          setTitle(value);
          setSaved('');
        }}
      />
      <TextAreaField
        label="메모"
        help="다른 관리자에게만 보입니다."
        rows={3}
        maxLength={40}
        value={memo}
        onChange={(value) => {
          setMemo(value);
          setSaved('');
        }}
      />
      <div>
        <Button type="submit" variant="primary">
          저장
        </Button>
      </div>
      <p role="status">{saved}</p>
    </Form>
  );
}
