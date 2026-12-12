package net.i2p.client.streaming.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import net.i2p.I2PAppContext;
import net.i2p.stat.Rate;
import net.i2p.stat.RateStat;
import net.i2p.stat.StatManager;

import org.junit.Test;

/**
 * <p>The three stats that report a connect the router could not route for want of a
 * LeaseSet must be registered, not just written.
 *
 * <p>{@link StatManager#addRateData(String, long)} looks the name up in the stat
 * table and drops the sample when the name was never created. An undeclared stat
 * therefore records nothing at all: it is absent from the stats page and from
 * every rate query, indistinguishable from a condition that never happened. The
 * control below pins that failure mode, because it is how a counter can be
 * written on every event and still answer no question.
 *
 * <p>The live case: 154 of 267 failed connects in one 62-minute window were
 * status 21 repeating, and the counters meant to show that after the fix are
 * {@code stream.con.noLeaseSetStatus} and {@code stream.con.noLeaseSetAbandoned}.
 * A later window, 2026-12-12, counted 12 of those connects a minute across 17
 * destinations and could not say what one cost - the third stat carries that.
 *
 * @since 0.9.72+
 */
public class NoLeaseSetStatRegistrationTest {

    /** <p>Refused sends. */
    private static final String STATUS = "stream.con.noLeaseSetStatus";

    /** <p>Connects ended by the router's report. */
    private static final String ABANDONED = "stream.con.noLeaseSetAbandoned";

    /** <p>How long one of those connects ran. */
    private static final String CONNECT_MS = "stream.con.noLeaseSetConnectMs";

    /**
     * <p>One instance per test method, as JUnit builds a fresh test object for each
     * one; the class carries no per-test state.
     *
     * @since 0.9.72+
     */
    public NoLeaseSetStatRegistrationTest() {}

    /**
     * <p>All three names are registered, with a rate at each period the stats page and
     * the Tuner sample. A stat registered without a period reads null at that
     * period, which looks the same as never having been written.
     */
    @Test
    public void everyNameIsRegisteredAtEveryPeriod() {
        StatManager sm = new StatManager(I2PAppContext.getGlobalContext());
        ConnectionManager.registerNoLeaseSetStats(sm);
        long[] periods = {60 * 1000L, 10 * 60 * 1000L, 60 * 60 * 1000L};
        for (String name : new String[] {STATUS, ABANDONED, CONNECT_MS}) {
            RateStat rs = sm.getRate(name);
            assertNotNull("stat must be registered: " + name, rs);
            for (long period : periods) {
                Rate rate = rs.getRate(period);
                assertNotNull(name + " must carry the " + period + "ms period", rate);
            }
        }
        assertNull("an unrelated name must not be registered by this call",
                   sm.getRate("stream.con.notAStat"));
    }

    /**
     * <p>The abandoned-connect stat describes itself by what ends the connect, not by
     * how many reports it took: the report limit is a constant in {@link Connection}
     * and a description that repeats it goes stale the day the constant moves, which
     * is exactly how this one read "twice" while the code waited for three.
     */
    @Test
    public void abandonedStatDoesNotStateTheReportLimit() {
        StatManager sm = new StatManager(I2PAppContext.getGlobalContext());
        ConnectionManager.registerNoLeaseSetStats(sm);
        String description = sm.getRate(ABANDONED).getDescription().toLowerCase();
        for (String word : new String[] {"once", "twice", "thrice"}) {
            String why = "the description must not claim a report count (" + word + ")";
            assertTrue(why, !description.contains(word));
        }
    }

    /**
     * <p>Every description fits a graph label. The stats page and the graph images
     * both render the description, and a long one comes back truncated to an
     * unreadable prefix - the tree's median description is 43 characters, so this
     * family keeps to 45.
     */
    @Test
    public void everyDescriptionFitsAGraphLabel() {
        StatManager sm = new StatManager(I2PAppContext.getGlobalContext());
        ConnectionManager.registerNoLeaseSetStats(sm);
        for (String name : new String[] {STATUS, ABANDONED, CONNECT_MS}) {
            String description = sm.getRate(name).getDescription();
            assertTrue(name + " description is " + description.length() + " chars",
                       description.length() <= 45);
        }
    }

    /**
     * <p>Why registration matters: a sample against an unregistered name is dropped,
     * so the rate stays empty, while the same sample against a registered name is
     * counted. Without this control the test above would only prove that a name
     * exists, not that the writes reach it.
     */
    @Test
    public void anUnregisteredNameDropsTheSample() {
        StatManager sm = new StatManager(I2PAppContext.getGlobalContext());
        String missing = "stream.con.noLeaseSetUnregistered";
        sm.addRateData(missing, 1);
        assertNull("an undeclared write must not create the stat", sm.getRate(missing));
        ConnectionManager.registerNoLeaseSetStats(sm);
        sm.addRateData(STATUS, 1);
        RateStat rs = sm.getRate(STATUS);
        assertNotNull(rs);
        assertEquals("the registered stat must count the sample", 1,
                     rs.getRate(60 * 1000L).getCurrentEventCount());
    }
}
