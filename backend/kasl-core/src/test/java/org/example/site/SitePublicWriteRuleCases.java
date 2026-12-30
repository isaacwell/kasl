package org.example.site;

import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * {@link PublicWrite}의 규칙을 지킨 처리기와, 처리기마다 하나씩 어긴 처리기.
 */
public final class SitePublicWriteRuleCases {

    private static final String BASE = "/api/public/site/";

    private SitePublicWriteRuleCases() {
    }

    public enum Choice {
        A, B
    }

    public record Item(@Size(max = 10) String label, double amount) {
    }

    /** 저장하지 않는 처리가 받는 여러 형식. */
    public record Free(@Size(max = 100) String text, @Nullable Choice choice, int count, LocalDateTime at,
            @Valid Item item, List<@Valid Item> items, @Valid List<Item> more, List<@Size(max = 10) String> tags,
            Map<@Size(max = 10) String, Integer> counts) {
    }

    /** 개인정보가 아닌 값만. */
    public record Codes(Choice choice, int count, @Nullable Boolean agree, UUID id, LocalDate day,
            @Pattern(regexp = "[a-z0-9-]+") @Size(max = 64) String hotel, @Valid Inner inner) {
    }

    public record Inner(long value) {
    }

    @RestController
    public static class Good {

        @PublicWrite(kind = "good-free", limit = 60, windowMinutes = 1, dailyLimit = 5000, data = PublicWriteData.NOT_STORED, maxBodyKb = 256)
        @PostMapping(BASE + "good/{id}")
        String free(@PathVariable long id, @RequestParam Choice choice, @Valid @RequestBody Free body, Locale locale) {
            return "";
        }

        @PublicWrite(kind = "good-codes", limit = 1, windowMinutes = 60, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "codes")
        ResponseEntity<String> codes(@Valid @RequestBody Codes body) {
            return ResponseEntity.ok("");
        }
    }

    /** 선언을 빠뜨린 처리기. */
    @RestController
    public static class Undeclared {

        @PostMapping("/api/public/estimates")
        String write() {
            return "";
        }
    }

    public record Ok(int value) {
    }

    public record NoSize(String text) {
    }

    public record NoSizeInList(@Size(max = 3) List<String> texts) {
    }

    public record NoSizeInMapKey(Map<String, Integer> counts) {
    }

    public record GroupedSize(@Size(max = 10, groups = Ok.class) String text) {
    }

    public record NoValidNested(Item item) {
    }

    public record AnyObject(Object value) {
    }

    public record Generic<T>(T value) {
    }

    public record Plain(@Size(max = 10) String memo) {
    }

    public record LongCode(@Pattern(regexp = "[a-z]+") @Size(max = 65) String code) {
    }

    public record AnyPattern(@Pattern(regexp = ".*") @Size(max = 10) String code) {
    }

    public record EmailCode(@Email @Pattern(regexp = "[a-z]+") @Size(max = 10) String code) {
    }

    public record NamedPhone(long phoneNumber) {
    }

    public record NestedName(@Valid NamedPhone inner) {
    }

    public static class Bean {
        public String text = "";
    }

    @RestController
    public static class Bad {

        @PublicWrite(kind = "wrong-place", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping("/api/public/wrong-place")
        String wrongPlace(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "outside-api", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping("/outside")
        String outsideApi(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "any-method", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @RequestMapping(BASE + "any-method")
        String anyMethod(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "two-paths", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping({BASE + "two-a", BASE + "two-b"})
        String twoPaths(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "wildcard", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "wildcard/**")
        String wildcard(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "Wrong Kind", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "wrong-kind")
        String wrongKind(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "same", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "same-a")
        String sameKind(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "same", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "same-b")
        String sameKind(@Valid @RequestBody Ok body, Locale locale) {
            return "";
        }

        @PublicWrite(kind = "zero-limit", limit = 0, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "zero-limit")
        String zeroLimit(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "high-limit", limit = 121, windowMinutes = 2, dailyLimit = 5000, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "high-limit")
        String highLimit(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "long-window", limit = 1, windowMinutes = 61, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "long-window")
        String longWindow(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "high-daily", limit = 1, windowMinutes = 1, dailyLimit = 5001, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "high-daily")
        String highDaily(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "low-daily", limit = 5, windowMinutes = 1, dailyLimit = 4, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "low-daily")
        String lowDaily(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "large-body", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED, maxBodyKb = 257)
        @PostMapping(BASE + "large-body")
        String largeBody(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "no-body", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-body")
        String noBody() {
            return "";
        }

        @PublicWrite(kind = "no-valid", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-valid")
        String noValid(@Validated @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "bean-body", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "bean-body")
        String beanBody(@Valid @RequestBody Bean body) {
            return "";
        }

        @PublicWrite(kind = "generic-body", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "generic-body")
        String genericBody(@Valid @RequestBody Generic<String> body) {
            return "";
        }

        @PublicWrite(kind = "no-size", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-size")
        String noSize(@Valid @RequestBody NoSize body) {
            return "";
        }

        @PublicWrite(kind = "no-size-in-list", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-size-in-list")
        String noSizeInList(@Valid @RequestBody NoSizeInList body) {
            return "";
        }

        @PublicWrite(kind = "no-size-in-map-key", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-size-in-map-key")
        String noSizeInMapKey(@Valid @RequestBody NoSizeInMapKey body) {
            return "";
        }

        @PublicWrite(kind = "grouped-size", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "grouped-size")
        String groupedSize(@Valid @RequestBody GroupedSize body) {
            return "";
        }

        @PublicWrite(kind = "no-valid-nested", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "no-valid-nested")
        String noValidNested(@Valid @RequestBody NoValidNested body) {
            return "";
        }

        @PublicWrite(kind = "any-object", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "any-object")
        String anyObject(@Valid @RequestBody AnyObject body) {
            return "";
        }

        @PublicWrite(kind = "servlet-request", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "servlet-request")
        String servletRequest(@Valid @RequestBody Ok body, HttpServletRequest request) {
            return "";
        }

        @PublicWrite(kind = "client-address", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "client-address")
        String clientAddress(@Valid @RequestBody Ok body, ClientAddress address) {
            return "";
        }

        @PublicWrite(kind = "principal", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "principal")
        String principal(@Valid @RequestBody Ok body, Principal principal) {
            return "";
        }

        @PublicWrite(kind = "header", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "header")
        String header(@Valid @RequestBody Ok body, @RequestHeader("User-Agent") String agent) {
            return "";
        }

        @PublicWrite(kind = "cookie", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "cookie")
        String cookie(@Valid @RequestBody Ok body, @CookieValue("id") String id) {
            return "";
        }

        @PublicWrite(kind = "file", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "file")
        String file(@Valid @RequestBody Ok body, MultipartFile file) {
            return "";
        }

        @PublicWrite(kind = "entity", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "entity")
        String entity(HttpEntity<Ok> body) {
            return "";
        }

        @PublicWrite(kind = "text-in-url", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "text-in-url")
        String textInUrl(@Valid @RequestBody Ok body, @RequestParam @Size(max = 10) String memo) {
            return "";
        }

        @PublicWrite(kind = "streaming", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "streaming")
        ResponseEntity<StreamingResponseBody> streaming(@Valid @RequestBody Ok body) {
            return ResponseEntity.ok(output -> {
            });
        }

        @PublicWrite(kind = "callable", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "callable")
        Callable<String> callable(@Valid @RequestBody Ok body) {
            return () -> "";
        }

        @PublicWrite(kind = "private-method", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NOT_STORED)
        @PostMapping(BASE + "private-method")
        @SuppressWarnings("unused")
        private String privateMethod(@Valid @RequestBody Ok body) {
            return "";
        }

        @PublicWrite(kind = "plain-text", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "plain-text")
        String plainText(@Valid @RequestBody Plain body) {
            return "";
        }

        @PublicWrite(kind = "long-code", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "long-code")
        String longCode(@Valid @RequestBody LongCode body) {
            return "";
        }

        @PublicWrite(kind = "any-pattern", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "any-pattern")
        String anyPattern(@Valid @RequestBody AnyPattern body) {
            return "";
        }

        @PublicWrite(kind = "email-code", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "email-code")
        String emailCode(@Valid @RequestBody EmailCode body) {
            return "";
        }

        @PublicWrite(kind = "phone-name", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "phone-name")
        String phoneName(@Valid @RequestBody NestedName body) {
            return "";
        }

        @PublicWrite(kind = "list-of-codes", limit = 1, windowMinutes = 1, dailyLimit = 1, data = PublicWriteData.NO_PERSONAL_DATA)
        @PostMapping(BASE + "list-of-codes")
        String decimal(@Valid @RequestBody Item body) {
            return "";
        }
    }
}
