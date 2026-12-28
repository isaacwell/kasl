-- 어느 앱도 적용하지 않는 견본. SchemaInspectorTest가 외래 키가 든 파일을 찾아 알리는지 볼 때 쓴다.
CREATE TABLE site.fk_sample (
    id bigint PRIMARY KEY,
    admin_id bigint REFERENCES kasl.admin_user (id)
);
