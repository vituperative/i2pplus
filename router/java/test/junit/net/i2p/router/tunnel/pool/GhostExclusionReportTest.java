package net.i2p.router.tunnel.pool;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import net.i2p.data.Hash;
import net.i2p.router.RouterContext;
import net.i2p.router.peermanager.ProfileOrganizer;
import net.i2p.stat.StatManager;
import net.i2p.util.Clock;
import net.i2p.util.LogManager;

/**
 * <p>Whether a ghost strike reports the exclusion it caused, so the event behind
 * it is recorded once rather than once per timeout.
 *
 * <p>A peer that stays unreachable keeps timing out, and each timeout re-extends
 * the same exclusion. The transport that found the peer writes a ban-log record of
 * marking it unreachable, and it used to write one per timeout: 2,315 of those
 * records in 2h22m on a live router, 262 of them one peer that was already marked.
 * The exclusion is one state change, so the strike reports whether it caused one.
 *
 * @since 0.9.72+
 */
public class GhostExclusionReportTest {

    /**
     * <p>Runs the cases, each over its own manager and clock.
     */
    public GhostExclusionReportTest() {
    }

    /** <p>Fixed clock value every case starts from, in ms. */
    private static final long NOW = 1_000_000_000L;

    /** <p>The shipped exclusion cooldown, in ms, as the property mock supplies it. */
    private static final int COOLDOWN_MS = 90_000;

    /** <p>The mocked router context the manager under test reads its properties from. */
    private RouterContext _ctx;
    /** <p>The controllable clock that drives cooldown expiry. */
    private Clock _clock;
    /** <p>Scratch config dir handed to the mocked context. */
    private File _tmpDir;

    /**
     * <p>Builds the mocked context with the shipped cooldown and a one-strike
     * threshold; the cases that need another threshold rebuild the manager.
     */
    @Before
    public void setUp() {
        _tmpDir = new File(System.getProperty("java.io.tmpdir"), "i2p-ghost-report-" + System.nanoTime());
        assertTrue(_tmpDir.mkdirs());
        _ctx = mock(RouterContext.class);
        when(_ctx.getConfigDir()).thenReturn(_tmpDir);
        when(_ctx.getProperty(anyString(), anyString())).thenReturn(new File(_tmpDir, "logger.config").getAbsolutePath());
        when(_ctx.getProperty(anyString(), anyInt())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            if ("i2p.tunnel.ghostPeer.cooldownMs".equals(key)) {return COOLDOWN_MS;}
            return 1; // i2p.tunnel.ghostPeer.timeoutThreshold
        });
        LogManager lm = new LogManager(_ctx);
        when(_ctx.logManager()).thenReturn(lm);
        when(_ctx.statManager()).thenReturn(mock(StatManager.class));
        _clock = mock(Clock.class);
        when(_clock.now()).thenReturn(NOW);
        when(_ctx.clock()).thenReturn(_clock);
        ProfileOrganizer organizer = mock(ProfileOrganizer.class);
        when(_ctx.profileOrganizer()).thenReturn(organizer);
        when(organizer.getTunnelBuildSuccess()).thenReturn(0.9);
    }

    /** <p>Removes the scratch config dir. */
    @After
    public void tearDown() {
        File[] children = _tmpDir.listFiles();
        if (children != null) {
            for (File c : children) {c.delete();}
        }
        _tmpDir.delete();
    }

    /**
     * <p>A hash the netdb does not hold, padded to length so no context is needed.
     *
     * @param b the byte to vary per caller
     * @return a hash whose first two bytes are b and 5-b
     */
    private static Hash hash(int b) {
        byte[] data = new byte[Hash.HASH_LENGTH];
        data[0] = (byte) b;
        data[1] = (byte) (5 - b);
        return Hash.create(data);
    }

    /**
     * <p>The strike that puts the peer into exclusion reports itself, which is the
     * one event worth a record.
     */
    @Test
    public void theExcludingStrikeReportsItself() {
        GhostPeerManager mgr = new GhostPeerManager(_ctx);
        assertTrue("the strike that excludes the peer should report the exclusion",
                   mgr.recordTimeout(hash(1)));
    }

    /**
     * <p>A timeout while the exclusion is already in force re-extends the same
     * exclusion and reports nothing: the peer was marked unreachable once, and a
     * second record of the same state tells the reader nothing.
     */
    @Test
    public void aRepeatWhileExcludedReportsNothing() {
        GhostPeerManager mgr = new GhostPeerManager(_ctx);
        Hash peer = hash(2);
        mgr.recordTimeout(peer);
        when(_clock.now()).thenReturn(NOW + 1000L);
        assertFalse("a timeout inside an exclusion already in force should report nothing",
                    mgr.recordTimeout(peer));
    }

    /**
     * <p>Strikes below the threshold exclude nobody and report nothing; only the
     * one that crosses reports the exclusion.
     */
    @Test
    public void strikesBelowTheThresholdReportNothing() {
        when(_ctx.getProperty(anyString(), anyInt())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            if ("i2p.tunnel.ghostPeer.cooldownMs".equals(key)) {return COOLDOWN_MS;}
            return 3; // i2p.tunnel.ghostPeer.timeoutThreshold
        });
        GhostPeerManager mgr = new GhostPeerManager(_ctx);
        Hash peer = hash(3);
        assertFalse("strike 1 of 3 excludes nobody", mgr.recordTimeout(peer));
        assertFalse("strike 2 of 3 excludes nobody", mgr.recordTimeout(peer));
        assertTrue("strike 3 of 3 excludes the peer", mgr.recordTimeout(peer));
    }

    /**
     * <p>Once the exclusion has run its cooldown, a fresh timeout excludes the peer
     * again and reports itself - the latest exclusion is the one on the record, and
     * a peer that came back and fell over again is a new event.
     */
    @Test
    public void aFreshExclusionAfterTheCooldownReportsItself() {
        GhostPeerManager mgr = new GhostPeerManager(_ctx);
        Hash peer = hash(4);
        mgr.recordTimeout(peer);
        when(_clock.now()).thenReturn(NOW + COOLDOWN_MS + 1000L);
        assertTrue("a timeout after the exclusion expired should report the new exclusion",
                   mgr.recordTimeout(peer));
    }

    /**
     * <p>Our own hash is never tracked, so it never reports an exclusion either -
     * a record of ourselves being marked unreachable would name a peer the reader
     * cannot look up.
     */
    @Test
    public void ourOwnHashReportsNothing() {
        Hash us = hash(5);
        when(_ctx.routerHash()).thenReturn(us);
        GhostPeerManager mgr = new GhostPeerManager(_ctx);
        assertFalse("our own hash is not tracked and should not report an exclusion",
                    mgr.recordTimeout(us));
    }
}
