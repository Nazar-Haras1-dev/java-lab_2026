package com.example.library.idempotency;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IdempotencyFilterTest {

    private static final String KEY = "Idempotency-Key";

    private final InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
    private final CountingController controller = new CountingController();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .addFilters(new IdempotencyFilter(store, "/api/books"))
                .build();
        login("alice");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void login(String username) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(username, "n/a", "ROLE_USER"));
    }

    private org.springframework.test.web.servlet.ResultActions create(String key, String body) throws Exception {
        var request = post("/api/books").contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header(KEY, key);
        }
        return mockMvc.perform(request);
    }

    @Test
    void post_firstRequestWithKey_createsObjectAndStoresResponse() throws Exception {
        create("key-1", "ok")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/books/1"))
                .andExpect(content().json("{\"id\":1}"));

        assertThat(controller.created()).isEqualTo(1);
        assertThat(store.findCompleted("alice", "key-1")).hasValueSatisfying(stored -> {
            assertThat(stored.status()).isEqualTo(201);
            assertThat(stored.location()).isEqualTo("/api/books/1");
        });
    }

    @Test
    void post_sameKeyRepeated_returnsStoredResponseWithoutCreatingAgain() throws Exception {
        create("key-1", "ok").andExpect(status().isCreated());

        create("key-1", "ok")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/books/1"))
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(content().json("{\"id\":1}"));

        assertThat(controller.created()).isEqualTo(1);
    }

    @Test
    void post_sameKeyFromTwoUsers_isProcessedAsTwoRequests() throws Exception {
        create("shared-key", "ok").andExpect(header().string("Location", "/api/books/1"));
        login("bob");

        create("shared-key", "ok")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/books/2"));

        assertThat(controller.created()).isEqualTo(2);
    }

    @Test
    void post_differentKeys_areProcessedSeparately() throws Exception {
        create("key-1", "ok").andExpect(status().isCreated());
        create("key-2", "ok").andExpect(status().isCreated());

        assertThat(controller.created()).isEqualTo(2);
    }

    @Test
    void post_withoutKey_worksAsUsualAndStoresNothing() throws Exception {
        create(null, "ok").andExpect(status().isCreated());
        create(null, "ok").andExpect(status().isCreated());

        assertThat(controller.created()).isEqualTo(2);
        assertThat(store.contains("alice", "key-1")).isFalse();
    }

    @Test
    void post_blankKey_worksAsUsual() throws Exception {
        create("  ", "ok").andExpect(status().isCreated());
        create("  ", "ok").andExpect(status().isCreated());

        assertThat(controller.created()).isEqualTo(2);
    }

    @Test
    void post_serverError_isNotStoredAndRetryIsProcessedAgain() throws Exception {
        create("key-1", "boom").andExpect(status().isInternalServerError());

        assertThat(store.contains("alice", "key-1")).isFalse();

        create("key-1", "ok")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"));
        assertThat(controller.created()).isEqualTo(2);
    }

    @Test
    void post_clientError_isStoredAndReplayed() throws Exception {
        create("key-1", "dup").andExpect(status().isConflict());

        create("key-1", "dup")
                .andExpect(status().isConflict())
                .andExpect(header().string("Idempotency-Replayed", "true"));

        assertThat(controller.created()).isEqualTo(1);
    }

    @Test
    void post_handlerThrows_releasesKeyForRetry() throws Exception {
        assertThatThrownBy(() -> create("key-1", "throw")).hasRootCauseInstanceOf(IllegalStateException.class);

        assertThat(store.contains("alice", "key-1")).isFalse();
        create("key-1", "ok").andExpect(status().isCreated());
    }

    @Test
    void post_sameKeyStillInProgress_returns409WithoutProcessing() throws Exception {
        store.tryClaim("alice", "key-1");

        create("key-1", "ok").andExpect(status().isConflict());

        assertThat(controller.created()).isZero();
    }

    @Test
    void post_unauthenticatedRequest_isProcessedWithoutIdempotency() throws Exception {
        SecurityContextHolder.clearContext();

        create("key-1", "ok").andExpect(status().isCreated());
        create("key-1", "ok").andExpect(status().isCreated());

        assertThat(controller.created()).isEqualTo(2);
    }

    @Test
    void get_withKey_isNotIntercepted() throws Exception {
        mockMvc.perform(get("/api/books").header(KEY, "key-1")).andExpect(status().isOk());

        assertThat(store.contains("alice", "key-1")).isFalse();
    }

    @RestController
    @RequestMapping("/api/books")
    static class CountingController {

        private final AtomicInteger created = new AtomicInteger();

        int created() {
            return created.get();
        }

        @GetMapping
        ResponseEntity<String> list() {
            return ResponseEntity.ok("[]");
        }

        @PostMapping
        ResponseEntity<String> create(@RequestBody String body) {
            int id = created.incrementAndGet();
            if ("boom".equals(body)) {
                return ResponseEntity.status(500).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"boom\"}");
            }
            if ("dup".equals(body)) {
                return ResponseEntity.status(409).contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"dup\"}");
            }
            if ("throw".equals(body)) {
                throw new IllegalStateException("failure");
            }
            return ResponseEntity.created(URI.create("/api/books/" + id))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"id\":" + id + "}");
        }
    }
}
