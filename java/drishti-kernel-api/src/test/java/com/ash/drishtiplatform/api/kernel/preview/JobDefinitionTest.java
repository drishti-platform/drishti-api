/*
 * Project Drishti · Any data. Any domain. One grammar.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
package com.ash.drishtiplatform.api.kernel.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The scheduled-job contract: defaults, refusals in words, and the schedule record's rules. */
@Tag("kernel")
class JobDefinitionTest {

    @Test
    void aJobWithOnlyItsTargetTakesTheDefaults() {
        JobDefinition d = JobDefinition.of("banking/var-prewarm", "Warm the VaR window",
                JobSchedule.at("0 30 2 * * *", ZoneId.of("America/New_York")), JobDefinition.Target.engine("market-risk", "prewarm-index"));
        assertThat(d.module()).isEqualTo("banking");
        assertThat(d.where()).isEqualTo(JobDefinition.Where.CLUSTER_ONCE);
        assertThat(d.concurrency()).isEqualTo(JobDefinition.Concurrency.SKIP_SELF);
        assertThat(d.resources()).isEqualTo(JobDefinition.Resources.LIGHT);
        assertThat(d.misfire()).isEqualTo(JobDefinition.Misfire.SKIP);
        assertThat(d.retries()).isEqualTo(JobDefinition.Retries.NONE);
        assertThat(d.timeout()).isNull();
        assertThat(d.runAs()).isEqualTo("system");
        assertThat(d.enabled()).isTrue();
        assertThat(d.onDisable()).isEqualTo(JobDefinition.OnDisable.FINISH);
        assertThat(d.when().timed()).isTrue();
    }

    @Test
    void theCopyMethodsChangeOneFieldEach() {
        JobDefinition d = JobDefinition.hostChore("host/data-feeds", null, JobSchedule.every(Duration.ofSeconds(60)), JobDefinition.Target.host("feeds"),
                        JobDefinition.Where.EVERY_NODE).concurrency(new JobDefinition.Concurrency(JobDefinition.Overlap.SKIP, "feeds", 4))
                .resources(JobDefinition.Resources.IO).alsoOn(List.of("load-ready:trades")).timeout(Duration.ofMinutes(5))
                .misfire(JobDefinition.Misfire.RUN_ONCE, Duration.ofHours(6));
        assertThat(d.title()).isEqualTo("host/data-feeds");
        assertThat(d.where()).isEqualTo(JobDefinition.Where.EVERY_NODE);
        assertThat(d.concurrency().max()).isEqualTo(4);
        assertThat(d.alsoOn()).containsExactly("load-ready:trades");
        assertThat(d.grace()).isEqualTo(Duration.ofHours(6));
        assertThat(d.resources()).isEqualTo(JobDefinition.Resources.IO);
    }

    @Test
    void mistakesAreRefusedInWords() {
        JobDefinition.Target t = JobDefinition.Target.host("purge");
        assertThatThrownBy(() -> JobDefinition.of("no-slash", null, null, t)).hasMessageContaining("<module>/<job>");
        assertThatThrownBy(() -> JobDefinition.of("Banking/X", null, null, t)).hasMessageContaining("lower case");
        assertThatThrownBy(() -> JobDefinition.of("a/b c", null, null, t)).hasMessageContaining("'_', '.' and '-'");
        assertThatThrownBy(() -> JobDefinition.of("a/b", null, null, t).where(JobDefinition.Where.EVERY_NODE).ownedBy("x").where(JobDefinition.Where.EVERY_NODE))
                .hasMessageContaining("owner key goes with cluster-once");
        assertThatThrownBy(() -> JobDefinition.hostChore("host/x", null, null, t, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new JobDefinition.Target("shell", "rm", null, Map.of())).hasMessageContaining("engine, feed, host or command");
        assertThatThrownBy(() -> new JobDefinition.Target("engine", "market-risk", null, Map.of())).hasMessageContaining("names an ask");
        assertThatThrownBy(() -> new JobDefinition.Target("host", "purge", "x", Map.of())).hasMessageContaining("only an engine target");
        assertThatThrownBy(() -> new JobDefinition.Concurrency(JobDefinition.Overlap.SKIP, "g", 0)).hasMessageContaining("at least 1");
        assertThatThrownBy(() -> new JobDefinition.Retries(11, Duration.ofMinutes(1), 2)).hasMessageContaining("0 to 10");
        assertThatThrownBy(() -> JobDefinition.of("a/b", null, null, t).timeout(Duration.ZERO)).hasMessageContaining("longer than zero");
    }

    @Test
    void aScheduleIsCronOrEveryNeverBoth() {
        assertThatThrownBy(() -> new JobSchedule("hourly", null, Duration.ofMinutes(1), null, false, null, null)).hasMessageContaining("not both");
        assertThatThrownBy(() -> new JobSchedule("hourly", null, null, Duration.ofMinutes(1), false, null, null)).hasMessageContaining("go with an every");
        assertThatThrownBy(() -> new JobSchedule("hourly", null, null, null, true, null, null)).hasMessageContaining("go with an every");
        assertThat(JobSchedule.every(Duration.ofMinutes(10), Duration.ofMinutes(1), true).fixedRate()).isTrue();
        assertThatThrownBy(() -> JobSchedule.every(Duration.ZERO)).hasMessageContaining("longer than zero");
        assertThatThrownBy(() -> new JobSchedule("daily 07:00", null, null, null, false, "weekends", null)).hasMessageContaining("business or nothing");
        assertThat(JobSchedule.none().timed()).isFalse();
        assertThat(new JobSchedule("  ", null, null, null, false, " ", null)).isEqualTo(JobSchedule.none());
    }

    @Test
    void realModuleAndStoredNamesMakeIds() {
        JobDefinition.Target t = JobDefinition.Target.host("x");
        for (String id : java.util.List.of("market_data/feed-refresh", "energy_analytics_py/nightly", "reports/alice.eod-pnl", "bi/trades.daily-refresh",
                "host/memory-lake-fx.rates", "sa_cva_py/run_1")) {
            assertThat(JobDefinition.of(id, null, null, t).id()).isEqualTo(id);
        }
        assertThat(JobDefinition.idPart("eod-pnl")).isEqualTo("eod-pnl");
        assertThat(JobDefinition.idPart("EOD P&L")).matches("eod-p-l-[0-9a-f]{8}");
        assertThat(JobDefinition.idPart("eod p&l")).isNotEqualTo(JobDefinition.idPart("EOD P&L"));
        assertThat(JobDefinition.idPart("  ")).matches("x-[0-9a-f]{8}");
        assertThat(JobDefinition.idPart("a".repeat(300))).hasSize(120);
        JobDefinition r = JobDefinition.of("reports/" + JobDefinition.idPart("alice.EOD P&L"), "EOD P&L", null, t);
        assertThat(r.title()).isEqualTo("EOD P&L");
    }

    @Test
    void anOwnerKeyNamesWhoRunsAClusterOnceJob() {
        JobDefinition.Target t = JobDefinition.Target.host("x");
        JobDefinition d = JobDefinition.hostChore("host/lake-maintenance.nightly", null, null, t, JobDefinition.Where.CLUSTER_ONCE).ownedBy("lake-maintenance.schedules");
        assertThat(d.ownerKey()).isEqualTo("lake-maintenance.schedules");
        assertThat(JobDefinition.of("banking/x", null, null, t).ownerKey()).isEqualTo("banking");
        assertThat(d.misfire(JobDefinition.Misfire.RUN_ONCE, null).grace()).isNull();       // however late
        assertThat(d.changesData(true).runAs("svc").enabled(false).onDisable(JobDefinition.OnDisable.CANCEL).health(new JobDefinition.Health(null, 2)))
                .extracting(JobDefinition::changesData, JobDefinition::runAs, JobDefinition::enabled, JobDefinition::onDisable)
                .containsExactly(true, "svc", false, JobDefinition.OnDisable.CANCEL);
    }

    @Test
    void aResultIsOneOfFourStates() {
        assertThat(JobResult.ok("3 files", 120).rows()).isEqualTo(120);
        assertThat(JobResult.refused("the module is off").state()).isEqualTo("refused");
        assertThatThrownBy(() -> new JobResult("done", "", 0, null)).hasMessageContaining("ok, skipped, failed or refused");
    }
}
