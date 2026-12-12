package net.i2p.router.crypto.ratchet;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

import net.i2p.stat.StatManager;

/**
 * <p>Pins the three ECIES/AEAD decrypt counters on the stats page. The pair of
 * success counters was dropped from the engine's constructor once and nothing
 * failed: {@code updateFrequency()} drops the update for a name nobody created,
 * so the failure count went on reporting while the two counters that give it
 * meaning disappeared. 242,385 failed PQ new-session decrypts in 6h22m sat beside
 * a failure count with no success count to read against it.
 *
 * @since 0.9.72+
 */
public class ECIESDecryptStatRegistrationTest {

    /**
     * <p>Runs the cases. The registration helper is static and takes the stat
     * manager, so no router context or key material is needed.
     */
    public ECIESDecryptStatRegistrationTest() {
    }

    /**
     * <p>A new session established by decryption is counted, so a flood of failed
     * new sessions can be read against the sessions that did get established.
     */
    @Test
    public void theNewSessionCounterIsRegistered() {
        StatManager sm = mock(StatManager.class);
        ECIESAEADEngine.createDecryptStats(sm);
        verify(sm).createRequiredFrequencyStat(eq("crypto.eciesAEAD.decryptNewSession"), anyString(),
                                               eq("Encryption"), any(long[].class));
    }

    /**
     * <p>A decrypt against an established session's tag is counted, the other half
     * of the ratio that says whether decrypt failures are junk or churn.
     */
    @Test
    public void theExistingSessionCounterIsRegistered() {
        StatManager sm = mock(StatManager.class);
        ECIESAEADEngine.createDecryptStats(sm);
        verify(sm).createRequiredFrequencyStat(eq("crypto.eciesAEAD.decryptExistingSession"), anyString(),
                                               eq("Encryption"), any(long[].class));
    }

    /**
     * <p>The failure counter keeps the name the graphs and the stats page already
     * use - renaming it silently loses its history.
     */
    @Test
    public void theFailureCounterKeepsItsName() {
        StatManager sm = mock(StatManager.class);
        ECIESAEADEngine.createDecryptStats(sm);
        verify(sm).createRequiredFrequencyStat(eq("crypto.eciesAEAD.decryptFailed"), anyString(),
                                               eq("Encryption"), any(long[].class));
    }

    /**
     * <p>All three counters carry a description an operator can read, not an empty
     * string: a stat registered with no text is a row that answers nothing.
     */
    @Test
    public void everyCounterCarriesADescription() {
        StatManager sm = mock(StatManager.class);
        ECIESAEADEngine.createDecryptStats(sm);
        ArgumentCaptor<String> names = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> descriptions = ArgumentCaptor.forClass(String.class);
        verify(sm, times(3)).createRequiredFrequencyStat(names.capture(),
                                                         descriptions.capture(),
                                                         eq("Encryption"), any(long[].class));
        for (int i = 0; i < 3; i++) {
            assertTrue(names.getAllValues().get(i), descriptions.getAllValues().get(i).length() > 20);
        }
    }
}
