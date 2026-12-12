package net.i2p.client.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import net.i2p.client.LookupResult;
import net.i2p.data.i2cp.HostReplyMessage;

/**
 * <p>What a failed hostname lookup says. The one message this class used for every
 * failure blamed the hostname - "Unknown or non-i2p host: opentracker.skank.i2p" -
 * including 191 rows in one measured run where the hostname is in the router's own
 * addressbook and the lookup never ran because the session was closing. Every one
 * of those rows landed inside a second of the router entering final shutdown.
 *
 * @since 0.9.72+
 */
public class HostLookupFailureReasonTest {

    /**
     * <p>Runs the cases. None of them needs a session or a context.
     */
    public HostLookupFailureReasonTest() {
    }

    /** <p>A hostname from the addressbook of the router the failures were read from. */
    private static final String HOST = "opentracker.skank.i2p";

    /**
     * <p>A closed session is the reason the address was not resolved, and saying so
     * is the difference between an operator checking the addressbook (where the
     * name is) and checking the shutdown log (where the fault is).
     */
    @Test
    public void aClosedSessionIsNotTheHostnamesFault() {
        String reason = I2PSocketEepGet.lookupFailureReason(HOST, I2PSocketEepGet.NO_SESSION);
        assertTrue("the reason should name the session: " + reason, reason.contains("session"));
        assertFalse("the hostname is in the addressbook, so do not blame it: " + reason,
                    reason.contains(HOST));
        assertFalse("the old wording must not come back: " + reason, reason.contains("non-i2p"));
    }

    /**
     * <p>The one failure that is about the hostname keeps the wording people grep
     * for, and keeps the hostname in the message, because the fetch row that prints
     * it may name a different host after a redirect.
     */
    @Test
    public void anUnknownHostStillNamesTheHost() {
        assertEquals("Unknown or non-i2p host: " + HOST,
                     I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_FAILURE));
        assertEquals("Unknown or non-i2p host: " + HOST,
                     I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_SUCCESS));
    }

    /**
     * <p>A router that never answered is not a hostname the router has never heard
     * of: the lookup was sent and the reply is missing, which is a tunnel problem,
     * not an addressbook problem.
     */
    @Test
    public void anUnansweredLookupSaysSo() {
        String reason = I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_DEFERRED);
        assertTrue("the reason should name the router: " + reason, reason.startsWith("Router"));
        assertTrue("the reason should say the answer is missing: " + reason, reason.contains("answer"));
    }

    /**
     * <p>An encrypted addressbook entry needs a password or a key, and the reader
     * can only act on that if the row says which.
     */
    @Test
    public void anEncryptedEntrySaysWhatItNeeds() {
        assertTrue(I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_SECRET_REQUIRED)
                   .contains("password"));
        assertTrue(I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_KEY_REQUIRED)
                   .contains("private key"));
        String both = I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_SECRET_AND_KEY_REQUIRED);
        assertTrue("both are needed: " + both, both.contains("password") && both.contains("private key"));
        assertTrue(I2PSocketEepGet.lookupFailureReason(HOST, LookupResult.RESULT_DECRYPTION_FAILURE)
                   .contains("decrypt"));
    }

    /**
     * <p>A b32 hostname is an address, not a name to look up, so its two failures
     * are a malformed address and a router that does not hold the destination -
     * never "non-i2p host", which for a b32 address is simply false.
     */
    @Test
    public void aBase32AddressGetsItsOwnTwoReasons() {
        String bad = I2PSocketEepGet.lookupFailureReason("not-valid.b32.i2p", I2PSocketEepGet.NOT_BASE32);
        assertTrue("the reason should say the address is malformed: " + bad, bad.contains("valid"));
        String missing = I2PSocketEepGet.lookupFailureReason("abcdefghijklmnopqrstuvwxyz234567abcdefghij" +
                                                             "klmnopqrstuvwxyz23.b32.i2p",
                                                             I2PSocketEepGet.NO_DESTINATION);
        assertFalse("a b32 address is an i2p host: " + missing, missing.contains("non-i2p"));
        assertTrue("the reason should say the router does not hold it: " + missing,
                   missing.contains("destination"));
    }

    /**
     * <p>Every code has to produce words: an empty reason would leave the fetch row
     * ending at the arrow, and a bare code number is not a finding a reader can act
     * on.
     */
    @Test
    public void everyCodeProducesWords() {
        int[] codes = {LookupResult.RESULT_SUCCESS, LookupResult.RESULT_FAILURE,
                       LookupResult.RESULT_SECRET_REQUIRED, LookupResult.RESULT_KEY_REQUIRED,
                       LookupResult.RESULT_SECRET_AND_KEY_REQUIRED, LookupResult.RESULT_DECRYPTION_FAILURE,
                       HostReplyMessage.RESULT_LEASESET_LOOKUP_FAILURE, HostReplyMessage.RESULT_LOOKUP_TYPE_UNSUPPORTED,
                       LookupResult.RESULT_DEFERRED, I2PSocketEepGet.NO_SESSION, I2PSocketEepGet.NOT_BASE32,
                       I2PSocketEepGet.NO_DESTINATION, I2PSocketEepGet.SESSION_ERROR, 999};
        for (int code : codes) {
            String reason = I2PSocketEepGet.lookupFailureReason(HOST, code);
            assertFalse("no words for code " + code, reason.isEmpty());
            assertFalse("words for " + code + " are just the number", reason.contains(String.valueOf(code)));
        }
    }

    /**
     * <p>A reason is a segment of a log row that already carries the URL, so it
     * stays short enough for the row to fit on one line.
     */
    @Test
    public void noReasonIsLongerThanALogSegment() {
        int[] codes = {LookupResult.RESULT_SECRET_AND_KEY_REQUIRED, LookupResult.RESULT_DECRYPTION_FAILURE,
                       HostReplyMessage.RESULT_LEASESET_LOOKUP_FAILURE, HostReplyMessage.RESULT_LOOKUP_TYPE_UNSUPPORTED,
                       LookupResult.RESULT_DEFERRED, I2PSocketEepGet.NO_SESSION, I2PSocketEepGet.SESSION_ERROR};
        for (int code : codes) {
            String reason = I2PSocketEepGet.lookupFailureReason(HOST, code);
            assertTrue("reason for " + code + " is " + reason.length() + " characters",
                       reason.length() <= 60);
        }
    }
}
