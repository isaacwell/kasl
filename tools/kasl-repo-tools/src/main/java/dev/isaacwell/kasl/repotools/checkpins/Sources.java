package dev.isaacwell.kasl.repotools.checkpins;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import dev.isaacwell.kasl.repotools.checkpins.Judge.Release;
import dev.isaacwell.kasl.repotools.checkpins.PinList.Pin;

/**
 * 실제 출처에서 버전을 조회한다. 조회하는 곳과 배포일로 쓰는 값:
 *
 * <ul>
 * <li>docker.io 이미지: Docker Hub API의 태그 목록(최근에 올린 순서)과 태그의 {@code tag_last_pushed}·{@code digest}.
 * <li>그 밖의 레지스트리(ghcr.io, mcr.microsoft.com): 레지스트리 API의 태그 목록, 태그의 다이제스트, {@code linux/amd64} 이미지 설정의 {@code created}.
 * 익명 토큰을 받는다.
 * <li>PyPI: {@code /pypi/<패키지>/json}의 파일 올린 시각(가장 이른 것).
 * <li>GitHub 릴리스: {@code /repos/<소유자>/<저장소>/releases}의 {@code published_at}(초안·프리릴리스는 뺀다). 환경 변수 {@code GITHUB_TOKEN}이
 * 있으면 함께 보낸다(익명 한도가 시간당 60번이다).
 * <li>Node.js: {@code nodejs.org/dist/index.json}의 {@code date}.
 * <li>Gradle: {@code services.gradle.org/versions/all}의 {@code buildTime}(정식 버전만).
 * </ul>
 */
public final class Sources implements Lookup {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();

    /** 레지스트리 매니페스트로 받을 형식(목록과 단일 이미지 모두). */
    private static final String MANIFEST_TYPES = String.join(", ", "application/vnd.oci.image.index.v1+json",
            "application/vnd.docker.distribution.manifest.list.v2+json", "application/vnd.oci.image.manifest.v1+json",
            "application/vnd.docker.distribution.manifest.v2+json");

    private static final Pattern CHALLENGE_FIELD = Pattern.compile("(\\w+)=\"([^\"]*)\"");

    private static final Pattern NEXT_LINK = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"");

    /** Docker Hub의 태그 목록을 읽는 최대 쪽 수(쪽마다 100개, 최근에 올린 순서). */
    static final int HUB_PAGES = 10;

    /** 레지스트리 태그 목록을 읽는 최대 쪽 수(쪽마다 1000개). */
    static final int REGISTRY_PAGES = 20;

    private final Http http;

    private final @Nullable String githubToken;

    private final Map<String, String> tokens = new HashMap<>();

    private final Map<String, JsonNode> cache = new HashMap<>();

    /**
     * HTTP 요청 방법과 GitHub 토큰을 받는다.
     *
     * @param http
     *            HTTP 요청을 보내는 구현
     * @param githubToken
     *            GitHub API 토큰. 없으면 익명
     */
    public Sources(Http http, @Nullable String githubToken) {
        this.http = http;
        this.githubToken = githubToken == null || githubToken.isBlank() ? null : githubToken;
    }

    @Override
    public List<Release> releases(Pin pin) {
        return switch (pin.row()
                .kind()) {
            case IMAGE -> imageReleases(pin);
            case PYPI -> pypi(pin.source());
            case GITHUB_RELEASE -> github(pin.source());
            case NODE -> node();
            case GRADLE -> gradle();
        };
    }

    @Override
    public @Nullable Build build(Pin pin) {
        if (pin.row()
                .kind() != PinList.Kind.IMAGE) {
            return null;
        }
        String repository = pin.source();
        if (isHub(repository)) {
            JsonNode tag = json("https://hub.docker.com/v2/namespaces/" + hubPath(repository) + "/tags/" + pin
                    .version(), Map.of());
            return new Build(tag.path("digest")
                    .asString(""),
                    instant(tag.path("tag_last_pushed")
                            .asString("")));
        }
        String digest = registryDigest(repository, pin.version());
        return new Build(digest, created(repository, digest));
    }

    // ---- 이미지 ----

    private List<Release> imageReleases(Pin pin) {
        String repository = pin.source();
        if (isHub(repository)) {
            List<Release> releases = new ArrayList<>();
            String url = "https://hub.docker.com/v2/namespaces/" + hubPath(repository)
                    + "/tags?page_size=100&ordering=last_updated";
            for (int page = 0; page < HUB_PAGES && url != null; page++) {
                JsonNode body = json(url, Map.of());
                for (JsonNode tag : body.path("results")) {
                    String name = tag.path("name")
                            .asString("");
                    if (pin.allowed()
                            .matcher(name)
                            .matches()) {
                        releases.add(new Release(name, instant(tag.path("tag_last_pushed")
                                .asString(""))));
                    }
                }
                String next = body.path("next")
                        .asString("");
                url = next.isEmpty() ? null : next;
            }
            return releases;
        }
        // 다른 레지스트리는 태그 목록에 날짜가 없어 태그마다 따로 물어야 한다. 높은 태그부터 묻고, 대기가 끝난 것을 만나면 멈춘다
        List<String> newer = new ArrayList<>();
        for (String tag : registryTags(repository)) {
            if (pin.allowed()
                    .matcher(tag)
                    .matches() && Judge.compare(tag, pin.version()) > 0) {
                newer.add(tag);
            }
        }
        newer.sort(Comparator.<String, String>comparing(tag -> tag, Judge::compare)
                .reversed());
        List<Release> releases = new ArrayList<>();
        Instant now = Instant.now();
        for (String tag : newer) {
            Instant created = created(repository, registryDigest(repository, tag));
            releases.add(new Release(tag, created));
            if (Judge.waited(created, now)) {
                break;
            }
        }
        return releases;
    }

    static boolean isHub(String repository) {
        return repository.startsWith("docker.io/");
    }

    /** Docker Hub API의 저장소 경로({@code library/repositories/postgres}). 소유자가 없는 공식 이미지는 {@code library} 아래에 있다. */
    static String hubPath(String repository) {
        String path = repository.substring("docker.io/".length());
        int slash = path.indexOf('/');
        String namespace = slash < 0 ? "library" : path.substring(0, slash);
        String name = slash < 0 ? path : path.substring(slash + 1);
        return namespace + "/repositories/" + name;
    }

    private List<String> registryTags(String repository) {
        List<String> tags = new ArrayList<>();
        String url = registryUrl(repository, "tags/list?n=1000");
        for (int page = 0; page < REGISTRY_PAGES && url != null; page++) {
            Http.Response response = registryGet(repository, url, Map.of());
            JsonNode body = parse(url, response.body());
            for (JsonNode tag : body.path("tags")) {
                tags.add(tag.asString(""));
            }
            String link = response.header("link");
            Matcher next = link == null ? null : NEXT_LINK.matcher(link);
            url = next != null && next.find() ? registryBase(repository) + next.group(1) : null;
        }
        return tags;
    }

    private String registryDigest(String repository, String reference) {
        String url = registryUrl(repository, "manifests/" + reference);
        Http.Response response = registryGet(repository, url, Map.of("Accept", MANIFEST_TYPES));
        String digest = response.header("docker-content-digest");
        if (digest == null || digest.isBlank()) {
            throw new Http.Unreachable(url + ": 다이제스트 머리가 없습니다");
        }
        return digest;
    }

    /** 이미지 설정에 적힌 만든 시각(여러 아키텍처면 linux/amd64). 없거나 1980년 전이면 null: 재현 빌드는 만든 시각을 0으로 적는다. */
    private @Nullable Instant created(String repository, String digest) {
        String url = registryUrl(repository, "manifests/" + digest);
        JsonNode manifest = parse(url, registryGet(repository, url, Map.of("Accept", MANIFEST_TYPES)).body());
        if (manifest.has("manifests")) {
            String chosen = null;
            for (JsonNode entry : manifest.path("manifests")) {
                JsonNode platform = entry.path("platform");
                if (platform.path("os")
                        .asString("")
                        .equals("linux")
                        && platform.path("architecture")
                                .asString("")
                                .equals("amd64")) {
                    chosen = entry.path("digest")
                            .asString("");
                    break;
                }
            }
            if (chosen == null) {
                return null;
            }
            String imageUrl = registryUrl(repository, "manifests/" + chosen);
            manifest = parse(imageUrl, registryGet(repository, imageUrl, Map.of("Accept", MANIFEST_TYPES)).body());
        }
        String config = manifest.path("config")
                .path("digest")
                .asString("");
        if (config.isEmpty()) {
            return null;
        }
        String blobUrl = registryUrl(repository, "blobs/" + config);
        Instant created = instant(parse(blobUrl, registryGet(repository, blobUrl, Map.of()).body()).path("created")
                .asString(""));
        return created == null || created.isBefore(Instant.parse("1980-01-01T00:00:00Z")) ? null : created;
    }

    private static String registryBase(String repository) {
        String registry = repository.substring(0, repository.indexOf('/'));
        return "https://" + (registry.equals("docker.io") ? "registry-1.docker.io" : registry);
    }

    private static String registryUrl(String repository, String rest) {
        return registryBase(repository) + "/v2/" + repository.substring(repository.indexOf('/') + 1) + "/" + rest;
    }

    /** 레지스트리에 묻는다. 401이면 익명 토큰을 받아 한 번 더 묻는다. */
    private Http.Response registryGet(String repository, String url, Map<String, String> headers) {
        Map<String, String> sent = new LinkedHashMap<>(headers);
        String token = tokens.get(repository);
        if (token != null) {
            sent.put("Authorization", "Bearer " + token);
        }
        Http.Response response = http.get(url, sent);
        if (response.status() == 401 && token == null) {
            String challenge = response.header("www-authenticate");
            token = anonymousToken(repository, challenge);
            tokens.put(repository, token);
            sent.put("Authorization", "Bearer " + token);
            response = http.get(url, sent);
        }
        if (response.status() != 200) {
            throw new Http.Unreachable(url + ": 응답 " + response.status());
        }
        return response;
    }

    private String anonymousToken(String repository, @Nullable String challenge) {
        if (challenge == null || !challenge.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new Http.Unreachable(repository + ": 레지스트리가 토큰 받는 곳을 알려 주지 않았습니다");
        }
        Map<String, String> fields = new HashMap<>();
        Matcher matcher = CHALLENGE_FIELD.matcher(challenge);
        while (matcher.find()) {
            fields.put(matcher.group(1), matcher.group(2));
        }
        String realm = fields.get("realm");
        if (realm == null) {
            throw new Http.Unreachable(repository + ": 레지스트리가 토큰 받는 곳을 알려 주지 않았습니다");
        }
        String scope = fields.getOrDefault("scope", "repository:" + repository.substring(repository.indexOf('/') + 1)
                + ":pull");
        StringBuilder url = new StringBuilder(realm).append("?scope=")
                .append(URLEncoder.encode(scope, StandardCharsets.UTF_8));
        if (fields.containsKey("service")) {
            url.append("&service=")
                    .append(URLEncoder.encode(fields.get("service"), StandardCharsets.UTF_8));
        }
        JsonNode body = json(url.toString(), Map.of());
        String token = body.path("token")
                .asString(body.path("access_token")
                        .asString(""));
        if (token.isEmpty()) {
            throw new Http.Unreachable(repository + ": 익명 토큰을 받지 못했습니다");
        }
        return token;
    }

    // ---- 그 밖의 출처 ----

    private List<Release> pypi(String project) {
        JsonNode body = json("https://pypi.org/pypi/" + project + "/json", Map.of());
        List<Release> releases = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : body.path("releases")
                .properties()) {
            Instant first = null;
            boolean usable = false;
            for (JsonNode file : entry.getValue()) {
                if (file.path("yanked")
                        .asBoolean(false)) {
                    continue;
                }
                usable = true;
                Instant uploaded = instant(file.path("upload_time_iso_8601")
                        .asString(""));
                if (uploaded != null && (first == null || uploaded.isBefore(first))) {
                    first = uploaded;
                }
            }
            if (usable) {
                releases.add(new Release(entry.getKey(), first));
            }
        }
        return releases;
    }

    private List<Release> github(String repository) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        if (githubToken != null) {
            headers.put("Authorization", "Bearer " + githubToken);
        }
        JsonNode body = json("https://api.github.com/repos/" + repository + "/releases?per_page=100", headers);
        List<Release> releases = new ArrayList<>();
        for (JsonNode release : body) {
            if (release.path("draft")
                    .asBoolean(false)
                    || release.path("prerelease")
                            .asBoolean(false)) {
                continue;
            }
            releases.add(new Release(release.path("tag_name")
                    .asString(""),
                    instant(release.path("published_at")
                            .asString(""))));
        }
        return releases;
    }

    private List<Release> node() {
        JsonNode body = json("https://nodejs.org/dist/index.json", Map.of());
        List<Release> releases = new ArrayList<>();
        for (JsonNode release : body) {
            String version = release.path("version")
                    .asString("");
            Instant date = null;
            try {
                date = LocalDate.parse(release.path("date")
                        .asString(""))
                        .atStartOfDay(ZoneOffset.UTC)
                        .toInstant();
            } catch (DateTimeParseException e) {
                // 날짜를 모르는 줄은 기다릴 것으로 둔다
            }
            releases.add(new Release(version.startsWith("v") ? version.substring(1) : version, date));
        }
        return releases;
    }

    private static final DateTimeFormatter GRADLE_BUILD_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssZ");

    private List<Release> gradle() {
        JsonNode body = json("https://services.gradle.org/versions/all", Map.of());
        List<Release> releases = new ArrayList<>();
        for (JsonNode release : body) {
            if (release.path("snapshot")
                    .asBoolean(false)
                    || release.path("nightly")
                            .asBoolean(false)
                    || release.path("releaseNightly")
                            .asBoolean(false)
                    || release.path("broken")
                            .asBoolean(false)
                    || !release.path("rcFor")
                            .asString("")
                            .isEmpty()
                    || !release.path("milestoneFor")
                            .asString("")
                            .isEmpty()) {
                continue;
            }
            Instant built = null;
            try {
                built = OffsetDateTime.parse(release.path("buildTime")
                        .asString(""), GRADLE_BUILD_TIME)
                        .toInstant();
            } catch (DateTimeParseException e) {
                // 날짜를 모르는 줄은 기다릴 것으로 둔다
            }
            releases.add(new Release(release.path("version")
                    .asString(""), built));
        }
        return releases;
    }

    // ---- 공통 ----

    private JsonNode json(String url, Map<String, String> headers) {
        JsonNode cached = cache.get(url);
        if (cached != null) {
            return cached;
        }
        Http.Response response = http.get(url, headers);
        if (response.status() != 200) {
            throw new Http.Unreachable(url + ": 응답 " + response.status());
        }
        JsonNode body = parse(url, response.body());
        cache.put(url, body);
        return body;
    }

    private static JsonNode parse(String url, String body) {
        try {
            return JSON.readTree(body);
        } catch (JacksonException e) {
            throw new Http.Unreachable(url + ": JSON이 아닙니다");
        }
    }

    static @Nullable Instant instant(String text) {
        if (text.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text)
                    .toInstant();
        } catch (DateTimeParseException e) {
            try {
                return Instant.parse(text);
            } catch (DateTimeParseException again) {
                return null;
            }
        }
    }
}
