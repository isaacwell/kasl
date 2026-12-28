package dev.isaacwell.kasl.repotools.linuxcheck;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.WindowsCommandLine;

/**
 * 리눅스 검사 컨테이너 안에 한 번 띄워 둔 파일 통로({@code box-fs.py}). 요청마다 {@code podman exec}를 띄우면 수백 번의 읽기가 몇 분이 되므로 한 프로세스의 표준 입출력으로
 * 주고받는다. 요청은 {@code <동작> a<base64>…} 한 줄, 답은 {@code ok <base64>}나 {@code err <base64>} 한 줄이다.
 */
final class ChannelFs implements BoxFs {

    private final Process process;
    private final OutputStream requests;
    private final BufferedReader answers;
    private final Cleanups.Registration registration;

    private ChannelFs(Process process, Cleanups.Registration registration) {
        this.process = process;
        this.requests = process.getOutputStream();
        this.answers = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.US_ASCII));
        this.registration = registration;
    }

    /** 통로를 띄우고 한 번 주고받아 본다. 표준 오류는 {@code errors}에 쓴다. */
    static ChannelFs start(List<String> command, Cleanups cleanups, Path errors) {
        WindowsCommandLine.requirePortable(command);
        ProcessBuilder builder = new ProcessBuilder(Tools.resolveCommand(command));
        builder.redirectError(ProcessBuilder.Redirect.to(errors.toFile()));
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ChannelFs channel = new ChannelFs(process, cleanups.track(process.toHandle()));
        String pong = new String(channel.call("ping"), StandardCharsets.US_ASCII);
        if (!pong.equals("pong")) {
            channel.close();
            throw new IllegalStateException("파일 통로가 답하지 않습니다");
        }
        return channel;
    }

    private synchronized byte[] call(String op, String... args) {
        StringBuilder line = new StringBuilder(op);
        for (String arg : args) {
            line.append(' ')
                    .append(LinuxBox.encode(arg));
        }
        line.append('\n');
        return send(op, line.toString(), args);
    }

    private synchronized byte[] callBytes(String op, String path, byte[] data, String... more) {
        StringBuilder line = new StringBuilder(op).append(' ')
                .append(LinuxBox.encode(path))
                .append(" a")
                .append(Base64.getEncoder()
                        .encodeToString(data));
        for (String arg : more) {
            line.append(' ')
                    .append(LinuxBox.encode(arg));
        }
        line.append('\n');
        return send(op, line.toString(), new String[]{path});
    }

    private byte[] send(String op, String line, String[] args) {
        String answer;
        try {
            requests.write(line.getBytes(StandardCharsets.US_ASCII));
            requests.flush();
            answer = answers.readLine();
        } catch (IOException e) {
            throw new UncheckedIOException("리눅스 검사 컨테이너의 파일 통로가 끊겼습니다(" + op + ")", e);
        }
        if (answer == null) {
            throw new UncheckedIOException(new IOException("리눅스 검사 컨테이너의 파일 통로가 끊겼습니다(" + op + ")"));
        }
        int space = answer.indexOf(' ');
        String status = space < 0 ? answer : answer.substring(0, space);
        byte[] body = Base64.getDecoder()
                .decode(space < 0 ? "" : answer.substring(space + 1));
        if (status.equals("ok")) {
            return body;
        }
        throw new UncheckedIOException(new IOException(op + " " + String.join(" ", args) + ": "
                + new String(body, StandardCharsets.UTF_8)));
    }

    private static List<String> lines(byte[] body) {
        String text = new String(body, StandardCharsets.UTF_8);
        if (text.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(List.of(text.split("\n", -1)));
    }

    @Override
    public byte[] readBytes(BoxPath file) {
        return call("read", file.path());
    }

    @Override
    public void writeBytes(BoxPath file, byte[] bytes, boolean append) {
        callBytes(append ? "append" : "write", file.path(), bytes);
    }

    @Override
    public void put(BoxPath file, byte[] bytes, String mode) {
        callBytes("put", file.path(), bytes, mode);
    }

    /** 한 요청에 담는 파일 내용의 대략적인 상한(바이트, base64 전). 넘는 파일 하나는 그대로 한 요청이 된다. */
    static final int PUT_BATCH_BYTES = 4 * 1024 * 1024;

    @Override
    public void putAll(List<Upload> uploads) {
        List<Upload> batch = new ArrayList<>();
        long bytes = 0;
        for (Upload upload : uploads) {
            if (!batch.isEmpty() && bytes + upload.bytes().length > PUT_BATCH_BYTES) {
                putBatch(batch);
                batch.clear();
                bytes = 0;
            }
            batch.add(upload);
            bytes += upload.bytes().length;
        }
        if (!batch.isEmpty()) {
            putBatch(batch);
        }
    }

    /** {@code putmany <경로> <내용> <권한> …}: 파일마다 {@code put}과 같은 세 인자. */
    private synchronized void putBatch(List<Upload> batch) {
        StringBuilder line = new StringBuilder("putmany");
        List<String> paths = new ArrayList<>();
        for (Upload upload : batch) {
            line.append(' ')
                    .append(LinuxBox.encode(upload.file()
                            .path()))
                    .append(" a")
                    .append(Base64.getEncoder()
                            .encodeToString(upload.bytes()))
                    .append(' ')
                    .append(LinuxBox.encode(upload.mode()));
            paths.add(upload.file()
                    .path());
        }
        line.append('\n');
        send("putmany", line.toString(), paths.toArray(String[]::new));
    }

    @Override
    public Kind kind(BoxPath path, boolean follow) {
        return switch (new String(call("kind", path.path(), follow ? "1" : "0"), StandardCharsets.US_ASCII)) {
            case "f" -> Kind.FILE;
            case "d" -> Kind.DIRECTORY;
            case "l" -> Kind.LINK;
            case "o" -> Kind.OTHER;
            default -> Kind.NONE;
        };
    }

    @Override
    public List<String> list(BoxPath directory) {
        return lines(call("list", directory.path()));
    }

    @Override
    public List<String> walk(BoxPath directory) {
        return lines(call("walk", directory.path()));
    }

    @Override
    public void mkdirs(BoxPath directory) {
        call("mkdirs", directory.path());
    }

    @Override
    public void delete(BoxPath path) {
        call("delete", path.path());
    }

    @Override
    public void touch(BoxPath file) {
        call("touch", file.path());
    }

    @Override
    public void chmod(BoxPath path, String mode) {
        call("chmod", path.path(), mode);
    }

    @Override
    public String mode(BoxPath path) {
        return new String(call("mode", path.path()), StandardCharsets.US_ASCII);
    }

    @Override
    public long size(BoxPath file) {
        return Long.parseLong(new String(call("size", file.path()), StandardCharsets.US_ASCII));
    }

    @Override
    public void copy(BoxPath from, BoxPath to, boolean attributes) {
        call("copy", from.path(), to.path(), attributes ? "1" : "0");
    }

    @Override
    public void copyTree(BoxPath from, BoxPath to) {
        call("copytree", from.path(), to.path());
    }

    @Override
    public void move(BoxPath from, BoxPath to) {
        call("move", from.path(), to.path());
    }

    @Override
    public void symlink(BoxPath link, String target) {
        call("symlink", link.path(), target);
    }

    /** 통로를 닫는다(입력을 닫으면 끝난다. 남으면 끈다). */
    void close() {
        try {
            requests.close();
        } catch (IOException e) {
            // 이미 끝난 경우
        }
        process.destroy();
        try {
            registration.close();
        } catch (Exception e) {
            // 정리 목록에서 빼지 못해도 끝난 프로세스다
        }
    }
}
