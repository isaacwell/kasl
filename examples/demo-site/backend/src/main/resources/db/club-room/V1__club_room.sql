-- 동호회 모임방의 출입 번호. 번호는 암호화해 저장하고(code_sealed), 사용 기간이 끝나고 설정한 날 수가 지나면 예약 작업이 삭제한다.
-- id는 앱이 만든다: 암호화할 때 행의 id를 함께 넣어, 다른 행에 옮겨 붙인 값이 복호화되지 않게 한다.
CREATE TABLE site.club_room_code (
    id uuid PRIMARY KEY,
    starts_on date NOT NULL,
    ends_on date NOT NULL,
    code_sealed text NOT NULL,
    CONSTRAINT club_room_code_period_ck CHECK (ends_on >= starts_on)
);
