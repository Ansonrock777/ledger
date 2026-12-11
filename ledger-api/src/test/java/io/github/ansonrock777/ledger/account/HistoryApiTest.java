package io.github.ansonrock777.ledger.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.ansonrock777.ledger.account.AsOfBalance.Point;
import io.github.ansonrock777.ledger.support.IntegrationTest;
import io.github.ansonrock777.ledger.support.LedgerFixtures;
import io.github.ansonrock777.ledger.support.PropertyCheck;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** M4.4: account history (keyset paging) and the balance at a point in time. */
@IntegrationTest
class HistoryApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    LedgerFixtures fixtures;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    JsonMapper json;

    @Test
    void pagesWalkTheWholeHistoryWithNoGapsOrRepeats() throws Exception {
        long asha = fixtures.newUserAccount();
        for (int i = 1; i <= 7; i++) {
            fixtures.deposit(asha, i * 100L);
        }

        List<Long> seen = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        Long after = 0L;
        while (after != null) {
            JsonNode page = read(entries(asha, "afterSeq=" + after + "&limit=3").andExpect(status().isOk()));
            page.get("entries").forEach(e -> seen.add(e.get("seq").asLong()));
            pageSizes.add(page.get("entries").size());
            after = page.get("nextAfterSeq").isNull()
                    ? null
                    : page.get("nextAfterSeq").asLong();
        }

        assertThat(seen).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L);
        assertThat(pageSizes).containsExactly(3, 3, 1);
        entries(asha, "limit=3")
                .andExpect(jsonPath("$.entries[0].kind").value("DEPOSIT"))
                .andExpect(jsonPath("$.entries[0].amountPaise").value(100))
                .andExpect(jsonPath("$.entries[2].balanceAfterPaise").value(600))
                .andExpect(jsonPath("$.nextAfterSeq").value(3));
    }

    @Test
    void pageSizeIsCappedAt100() throws Exception {
        long asha = fixtures.newUserAccount();
        for (int i = 0; i < 101; i++) {
            fixtures.deposit(asha, 1);
        }

        entries(asha, "limit=100000")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries.length()").value(100))
                .andExpect(jsonPath("$.nextAfterSeq").value(100));
        entries(asha, "afterSeq=100")
                .andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.nextAfterSeq").isEmpty());
    }

    @Test
    void badParametersAre400() throws Exception {
        long asha = fixtures.newUserAccount();
        entries(asha, "limit=0").andExpect(status().isBadRequest());
        entries(asha, "afterSeq=-1").andExpect(status().isBadRequest());
        entries(asha, "limit=abc").andExpect(status().isBadRequest());
        balance(asha, "yesterday").andExpect(status().isBadRequest());
        balance(asha, "2026-13-01").andExpect(status().isBadRequest());
        balance(asha, "+300000-01-01T00:00:00Z").andExpect(status().isBadRequest());
        balance(asha, "-10000-01-01T00:00:00Z").andExpect(status().isBadRequest());
        mvc.perform(get("/accounts/%d/balance".formatted(asha)).with(fixtures.asOwnerOf(asha)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void otherPeoplesHistoryAndBalanceAre403() throws Exception {
        long asha = fixtures.newUserAccount();
        long ravi = fixtures.newUserAccount();
        mvc.perform(get("/accounts/%d/entries".formatted(asha)).with(fixtures.asOwnerOf(ravi)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/%d/balance?at=2026-12-11".formatted(asha)).with(fixtures.asOwnerOf(ravi)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/accounts/%d/entries".formatted(asha)).with(fixtures.asStaff()))
                .andExpect(status().isOk());
        mvc.perform(get("/accounts/%d/entries".formatted(Long.MAX_VALUE)).with(fixtures.asStaff()))
                .andExpect(status().isNotFound());
    }

    @Test
    void asOfBalanceIncludingEntriesAtTheSameInstant() throws Exception {
        long source = fixtures.newUserAccount();
        long asha = fixtures.newUserAccount();
        fixtures.deposit(source, 10_000);
        // Future instants, so they come after the source's real deposit (monotonic created_at per seq).
        Instant t1 = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        Instant t2 = t1.plusSeconds(60);
        fixtures.transferAt(source, asha, 100, t1);
        fixtures.transferAt(source, asha, 50, t2);
        fixtures.transferAt(source, asha, 25, t2); // same instant: the higher seq wins

        balance(asha, t1.minusNanos(1_000).toString())
                .andExpect(jsonPath("$.balancePaise").value(0));
        balance(asha, t1.toString()).andExpect(jsonPath("$.balancePaise").value(100));
        balance(asha, t2.minusNanos(1_000).toString())
                .andExpect(jsonPath("$.balancePaise").value(100));
        balance(asha, t2.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(asha))
                .andExpect(jsonPath("$.balancePaise").value(175));
        balance(asha, "2999-01-01T00:00:00Z")
                .andExpect(jsonPath("$.balancePaise").value(175));
        // An offset is fine too: 05:30 ahead of UTC is the same instant as t2.
        balance(
                        asha,
                        OffsetDateTime.ofInstant(t2, AccountController.BUSINESS_ZONE)
                                .toString())
                .andExpect(jsonPath("$.balancePaise").value(175));
    }

    @Test
    void aDateMeansTheEndOfThatDayInKolkata() throws Exception {
        long source = fixtures.newUserAccount();
        long asha = fixtures.newUserAccount();
        fixtures.deposit(source, 10_000);
        LocalDate day = LocalDate.now(AccountController.BUSINESS_ZONE).plusDays(30);
        // Midnight in Kolkata is 18:30 UTC the day before.
        Instant midnightAfter =
                day.plusDays(1).atStartOfDay(AccountController.BUSINESS_ZONE).toInstant();
        fixtures.transferAt(source, asha, 100, midnightAfter.minus(1, ChronoUnit.MICROS)); // last moment of `day`
        fixtures.transferAt(source, asha, 50, midnightAfter); // first moment of the next day

        balance(asha, day.toString())
                .andExpect(jsonPath("$.balancePaise").value(100))
                .andExpect(jsonPath("$.at")
                        .value(midnightAfter.minus(1, ChronoUnit.MICROS).toString()));
        balance(asha, day.plusDays(1).toString())
                .andExpect(jsonPath("$.balancePaise").value(150));
        balance(asha, day.minusDays(1).toString())
                .andExpect(jsonPath("$.balancePaise").value(0));
    }

    record Query(int index, long offsetMicros) {}

    @Test
    void sqlAsOfEqualsBinarySearchOverTheSameEntries() {
        long source = fixtures.newUserAccount();
        long asha = fixtures.newUserAccount();
        fixtures.deposit(source, 1_000_000);
        Instant t = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS);
        for (int i = 0; i < 25; i++) {
            fixtures.transferAt(source, asha, 100 + i, t);
            t = t.plus(i % 3 == 0 ? 0 : 7, ChronoUnit.MICROS); // ties and 7-microsecond gaps
        }
        List<Point> points = jdbc.sql(
                        "SELECT seq, created_at, balance_after FROM entries WHERE account_id = :a ORDER BY seq")
                .param("a", asha)
                .query((rs, n) -> new Point(
                        rs.getLong("seq"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("balance_after")))
                .list();

        PropertyCheck.forAll(
                "as-of balance: SQL = binary search",
                Long.getLong("prop.seed", 4_404L),
                60,
                random -> new Query(random.nextInt(points.size()), random.nextLong(-8, 9)),
                q -> {
                    Instant at = points.get(q.index()).at().plus(q.offsetMicros(), ChronoUnit.MICROS);
                    assertThat(accounts.balanceAt(asha, at)).isEqualTo(AsOfBalance.binarySearch(points, at));
                });
    }

    private ResultActions entries(long account, String query) throws Exception {
        return mvc.perform(
                get("/accounts/%d/entries?%s".formatted(account, query)).with(fixtures.asOwnerOf(account)));
    }

    private ResultActions balance(long account, String at) throws Exception {
        return mvc.perform(
                get("/accounts/%d/balance".formatted(account)).param("at", at).with(fixtures.asOwnerOf(account)));
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
