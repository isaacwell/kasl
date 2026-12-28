package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 서버 명령 모드로 시작해도 사이트 설정의 게시판을 DB에 만들지 않는다. */
class BoardRuntimeModesTest {

    @TempDir
    static Path opsTempDir;

    @Test
    @DisplayName("명령 목록만 보는 서버 명령은 사이트 설정에 적은 게시판을 만들지 않는다")
    void ops_listCommands_doesNotCreateBoards() {
        // Given
        KaslTestDatabase database = KaslPostgres.shared()
                .database();
        database.truncateAll();
        List<String> args = new ArrayList<>(List.of("--kasl.ops=list-commands"));
        args.addAll(database.commandLineArgs(opsTempDir));

        // When
        int exitCode = KaslApplication.ops(BoardTestApplication.class, args.toArray(String[]::new));

        // Then
        long boards = JdbcClient.create(database.superuserDataSource())
                .sql("SELECT count(*) FROM kasl.board")
                .query(Long.class)
                .single();
        assertThat(List.of(exitCode, boards)).containsExactly(OpsExitCode.OK, 0L);
    }
}
