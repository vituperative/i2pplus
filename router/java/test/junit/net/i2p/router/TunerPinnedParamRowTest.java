package net.i2p.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * <p>How the pinned-parameter DEBUG row is written, as opposed to what makes a
 * parameter count as pinned.
 * <p>The row names up to a screenful of parameters, and a row that puts them all
 * on one rendered line is unreadable: measured on a live router, twelve names with
 * their reasons ran to 470 characters on a single line, past the point where the
 * log page wraps a value out of sight. One parameter per continuation line keeps
 * every rendered line inside the house limit, and the header has to say how many
 * of the pinned set the row names, or a capped list reads as the whole set.
 *
 * @since 0.9.72+
 */
public class TunerPinnedParamRowTest {

    /**
     * <p>Runs the presentation cases; every value under test is passed in, so the
     * instance holds no state.
     */
    public TunerPinnedParamRowTest() {
    }

    /** <p>The absolute ceiling on one emitted log line, as the house rules set it. */
    private static final int MAX_LINE = 100;

    /** <p>The continuation prefix each entry is written behind. */
    private static final String CONTINUATION = "\n* ";

    /**
     * <p>The header names the row and how much of the pinned set it goes on to
     * name. A capped list that does not say it is capped is a tally of twelve, not
     * a tally of fifty-two.
     */
    @Test
    public void headerSaysHowMuchItNames() {
        assertEquals("Pinned parameters by name -> 12 of 52", Tuner.pinnedParamsHeader(12, 52));
        assertEquals("Pinned parameters by name -> 7", Tuner.pinnedParamsHeader(7, 7));
    }

    /**
     * <p>A cleared set still gets a row, and says it cleared: the row is due when
     * the previous one counted something and this one counts nothing, and a row
     * that named nothing would read as a line that failed to print.
     */
    @Test
    public void clearedSetSaysNone() {
        assertEquals("Pinned parameters by name -> none", Tuner.pinnedParamsHeader(0, 0));
    }

    /**
     * <p>Every reason the Tuner has for a pin is carried on the parameter's own
     * line, after the bound it sits on, joined with commas.
     */
    @Test
    public void entryCarriesTheBoundAndEveryReason() {
        assertEquals("udp.peer.maxSendWindow at minimum, fast cycle, signal unmoved",
                     Tuner.pinnedParamEntry("udp.peer.maxSendWindow", true, true, false, false, true));
        assertEquals("i2p.router.handlerThreadPriority at maximum",
                     Tuner.pinnedParamEntry("i2p.router.handlerThreadPriority", false, false, false, false, false));
    }

    /**
     * <p>A parameter whose stat has never produced a number is explained by that
     * alone. Its default being outside the band is a second route to the same fix,
     * and printing both would spend the line on a reason the reader cannot act on
     * twice.
     */
    @Test
    public void noSignalOutranksTheDefault() {
        assertEquals("udp.peer.initRTO at minimum, no signal",
                     Tuner.pinnedParamEntry("udp.peer.initRTO", true, false, true, true, false));
    }

    /**
     * <p>No entry may contain a line break, and the longest entry the row can
     * produce - a long name at a bound with every reason at once - still fits one
     * log line behind the continuation prefix.
     */
    @Test
    public void everyEntryFitsOneLogLine() {
        String longest = "ntcp.sendFinisher.queueCapacity";
        String entry = Tuner.pinnedParamEntry(longest, true, true, false, true, true);
        assertFalse(entry, entry.contains("\n"));
        assertTrue(entry, (CONTINUATION + entry).length() <= MAX_LINE);
        for (String name : new String[] {"i2p.router.handlerThreadPriority", "udp.peer.concurrentMaxMessages",
                                         "ntcp.sendFinisher.queueCapacity", "udp.peer.initConcurrentMsgs"}) {
            String line = CONTINUATION + Tuner.pinnedParamEntry(name, true, true, false, true, true);
            assertTrue(line, line.length() <= MAX_LINE);
        }
    }
}
