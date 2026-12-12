package net.i2p.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * <p>The words EepGet gives an attempt that ended on the server's status line
 * rather than on an exception. A 404 or a 503 is a complete answer, so nothing is
 * thrown, and the fetch loop had no failure to name: 552 of 2,754 fetch-failure
 * rows on a live router read "Unknown reason" for a fetch that had asked once and
 * been told "not found".
 *
 * @since 0.9.72+
 */
public class EepGetStatusReasonTest {

    /**
     * <p>Runs the cases. None of them needs a context or a socket.
     */
    public EepGetStatusReasonTest() {
    }

    /** <p>The length limit EepGet cuts a reason to, plus the marker it appends. */
    private static final int REASON_LIMIT = 123;

    /**
     * <p>A status line sent without a reason phrase still gets words: the reader of
     * the log row has the status number, not the source, and "404" alone is not a
     * finding.
     */
    @Test
    public void aBareStatusCodeGetsWords() {
        assertEquals("Not found", EepGet.statusFailureReason(404, null));
        assertEquals("Server unavailable", EepGet.statusFailureReason(503, null));
        assertEquals("Gateway timeout", EepGet.statusFailureReason(504, null));
    }

    /**
     * <p>When the server did send its reason phrase, that is the standard wording
     * for the code and it carries detail no fixed table has, so it is used as sent.
     */
    @Test
    public void theServersOwnPhraseIsPreferred() {
        assertEquals("File Missing", EepGet.statusFailureReason(404, "File Missing"));
        assertEquals("Insufficient Storage", EepGet.statusFailureReason(507, "Insufficient Storage"));
    }

    /**
     * <p>A success code is a failure here only when we asked for the rest of a
     * partial file and the server sent the whole of it, so the phrase "OK" would
     * name the opposite of what happened.
     */
    @Test
    public void aSuccessCodeMeansTheResumeWasIgnored() {
        String reason = EepGet.statusFailureReason(200, "OK");
        assertEquals("Server sent the whole file, not the rest of it", reason);
        assertFalse("a success phrase must not become the reason: " + reason, reason.contains("OK"));
    }

    /**
     * <p>No status line at all - the attempt died before the server answered - is
     * not a server error, and saying so keeps it apart from a real 5xx.
     */
    @Test
    public void noStatusLineIsNotAServerError() {
        assertEquals("No response from the server", EepGet.statusFailureReason(-1, null));
        assertEquals("No response from the server", EepGet.statusFailureReason(0, "leftover"));
    }

    /**
     * <p>A refused resume is reported as the resume failing, because that is what
     * the fetch was doing; the reader needs to know the offset on disk is what the
     * server objected to.
     */
    @Test
    public void aRefusedResumeNamesTheResume() {
        assertTrue("the reason should name the resume: " + EepGet.statusFailureReason(416, null),
                   EepGet.statusFailureReason(416, null).contains("resume"));
    }

    /**
     * <p>An unlisted code gets words too - never a bare number - and the number
     * stays on the row as its own segment for grepping.
     */
    @Test
    public void anUnlistedCodeStillGetsWords() {
        assertEquals("Server returned an error", EepGet.statusFailureReason(599, null));
        assertEquals("Server returned an error", EepGet.statusFailureReason(499, ""));
    }

    /**
     * <p>A server that puts a whole page, or a long apology, in the reason phrase
     * must not turn one log row into a paragraph.
     */
    @Test
    public void aLongPhraseIsCutToTheReasonLimit() {
        StringBuilder buf = new StringBuilder(400);
        for (int i = 0; i < 40; i++)
            buf.append("the server had a great many complaints about this request ");
        String reason = EepGet.statusFailureReason(400, buf.toString());
        assertTrue("reason was " + reason.length() + " characters", reason.length() <= REASON_LIMIT);
        assertTrue("a cut reason should say so: " + reason, reason.endsWith("..."));
    }

    /**
     * <p>Every mapped code has to produce something: an empty reason would put
     * "Fetch failed for [host] ->" on the row with nothing after the arrow.
     */
    @Test
    public void everyCodeProducesWords() {
        int[] codes = {400, 401, 402, 403, 404, 405, 406, 408, 409, 410, 411, 413, 414, 415, 416, 418,
                       420, 421, 423, 424, 426, 428, 429, 431, 451, 500, 501, 502, 503, 505, 506, 507,
                       508, 510, 511, 599};
        for (int code : codes) {
            String reason = EepGet.statusFailureReason(code, null);
            assertFalse("no words for " + code, reason.isEmpty());
            assertFalse("words for " + code + " are just the number", reason.contains(String.valueOf(code)));
        }
    }
}
