package net.i2p.i2ptunnel.irc;

import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.data.Base32;
import net.i2p.i2ptunnel.HttpHeaderFormatter;
import net.i2p.i2ptunnel.I2PTunnel;
import net.i2p.i2ptunnel.Logging;
import net.i2p.util.EventDispatcher;
import net.i2p.util.Log;

/**
 * <p>Start, track, and expire the I2PTunnelDCCClients. The IRC commands go
 * through the IRC server; the file a <code>DCC SEND</code> proposes does not —
 * it goes from a DCC server on this router to a DCC client on the other one,
 * over an I2P tunnel. <code>CHAT</code>, <code>SEND</code> and
 * <code>ACCEPT</code> run from the originating client to the responding one,
 * and <code>RESUME</code> comes back the other way.
 * <figure class="diagram">
 * <svg class="dgm" viewBox="0 0 940 320" role="img" aria-labelledby="dccflow-title dccflow-desc" xmlns="http://www.w3.org/2000/svg" style="min-width:940px">
 * <title id="dccflow-title">Two chat clients, two paths</title>
 * <desc id="dccflow-desc">The IRC commands travel through the IRC server over the IRC tunnel. The file a DCC SEND proposes travels through the DCC server and the DCC client over an I2P tunnel, and never reaches the IRC server. CHAT, SEND and ACCEPT go from the originating client to the responding one; RESUME returns.</desc>
 * <defs>
 * <marker id="dccflow-head" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse"><path class="dgm-head" d="M 0 0 L 10 5 L 0 10 z"/></marker>
 * </defs>
 * <text class="dgm-heading" x="216" y="44">DCC - the file itself, over an I2P tunnel</text>
 * <rect class="dgm-boundary" x="416" y="52" width="108" height="88" rx="6"/>
 * <text class="dgm-heading" x="424" y="70">I2P</text>
 * <g class="dgm-arrow">
 * <line x1="160" y1="96" x2="216" y2="96" marker-start="url(#dccflow-head)" marker-end="url(#dccflow-head)"/>
 * <line x1="392" y1="96" x2="548" y2="96" marker-start="url(#dccflow-head)" marker-end="url(#dccflow-head)"/>
 * <line x1="724" y1="96" x2="820" y2="96" marker-start="url(#dccflow-head)" marker-end="url(#dccflow-head)"/>
 * </g>
 * <text class="dgm-label" x="188" y="100" text-anchor="middle">TCP</text>
 * <text class="dgm-label" x="470" y="100" text-anchor="middle">TUNNEL</text>
 * <text class="dgm-label" x="772" y="100" text-anchor="middle">TCP</text>
 * <rect class="dgm-node" x="24" y="60" width="136" height="202" rx="6"/>
 * <text class="dgm-name" x="92" y="150" text-anchor="middle">Originating</text>
 * <text class="dgm-name" x="92" y="170" text-anchor="middle">chat client</text>
 * <rect class="dgm-node" x="820" y="60" width="96" height="202" rx="6"/>
 * <text class="dgm-name" x="868" y="150" text-anchor="middle">Responding</text>
 * <text class="dgm-name" x="868" y="170" text-anchor="middle">chat client</text>
 * <rect class="dgm-node" x="216" y="66" width="176" height="60" rx="6"/>
 * <text class="dgm-name" x="304" y="90" text-anchor="middle">I2PTunnelDCCServer</text>
 * <text class="dgm-sub" x="304" y="108" text-anchor="middle">listens for inbound DCC</text>
 * <rect class="dgm-node" x="548" y="66" width="176" height="60" rx="6"/>
 * <text class="dgm-name" x="636" y="90" text-anchor="middle">I2PTunnelDCCClient</text>
 * <text class="dgm-sub" x="636" y="108" text-anchor="middle">dials the responder's port</text>
 * <text class="dgm-heading" x="216" y="186">CHAT, SEND AND ACCEPT</text>
 * <g class="dgm-arrow">
 * <line x1="160" y1="232" x2="216" y2="232" marker-end="url(#dccflow-head)"/>
 * <line x1="392" y1="232" x2="462" y2="232" marker-end="url(#dccflow-head)"/>
 * <line x1="558" y1="232" x2="616" y2="232" marker-end="url(#dccflow-head)"/>
 * <line x1="776" y1="232" x2="820" y2="232" marker-end="url(#dccflow-head)"/>
 * </g>
 * <text class="dgm-label" x="188" y="236" text-anchor="middle">TCP</text>
 * <text class="dgm-label" x="427" y="236" text-anchor="middle">IRC</text>
 * <text class="dgm-label" x="587" y="236" text-anchor="middle">IRC</text>
 * <text class="dgm-label" x="798" y="236" text-anchor="middle">TCP</text>
 * <rect class="dgm-node" x="216" y="202" width="176" height="60" rx="6"/>
 * <text class="dgm-name" x="304" y="226" text-anchor="middle">I2PTunnelIRCClient</text>
 * <text class="dgm-sub" x="304" y="244" text-anchor="middle">rewrites the DCC line</text>
 * <rect class="dgm-store" x="462" y="202" width="96" height="60" rx="6"/>
 * <text class="dgm-name" x="510" y="230" text-anchor="middle">IRC server</text>
 * <rect class="dgm-node" x="616" y="202" width="160" height="60" rx="6"/>
 * <text class="dgm-name" x="696" y="226" text-anchor="middle">I2PTunnelIRCClient</text>
 * <text class="dgm-sub" x="696" y="244" text-anchor="middle">rewrites it back</text>
 * <g class="dgm-arrow">
 * <path d="M 868 262 L 868 292 L 92 292 L 92 262" marker-end="url(#dccflow-head)"/>
 * </g>
 * <text class="dgm-label" x="480" y="296" text-anchor="middle">RESUME</text>
 * </svg>
 * </figure>
 *
 * @since 0.8.9
 */
public class DCCClientManager extends EventReceiver {
    /** <p>Opens the DCC tunnels. */
    private final I2PSocketManager sockMgr;
    /** <p>Dispatches the events the DCC clients raise. */
    private final EventDispatcher _dispatch;
    /** <p>Sends status lines to the IRC client. */
    private final Logging l;
    /** <p>The IRC tunnel being served. */
    private final I2PTunnel _tunnel;
    /** <p>Logger for this class. */
    private final Log _log;

    /** <p>Key is the DCC client's local port. */
    private final ConcurrentHashMap<Integer, I2PTunnelDCCClient> _incoming;
    /** <p>Key is the DCC client's local port. */
    private final ConcurrentHashMap<Integer, I2PTunnelDCCClient> _active;
    /** <p>Key is the DCC client's local port. */
    private final ConcurrentHashMap<Integer, I2PTunnelDCCClient> _complete;

    /** <p>Counter for generating unique DCC session ids. Atomic: managers for several IRC tunnels share it. */
    private static final AtomicLong _nextId = new AtomicLong();

    /** <p>Most inbound DCC tunnels waiting to be accepted. */
    private static final int MAX_INCOMING_PENDING = 10;
    /** <p>Most inbound DCC tunnels running at once. */
    private static final int MAX_INCOMING_ACTIVE = 10;
    /**
     * <p>Create a new manager for DCC client tunnels.
     *
     * @param sktMgr the socket manager for creating connections
     * @param logging the logging facility
     * @param dispatch the event dispatcher for tunnel events
     * @param tunnel the parent I2PTunnel instance
     * @since 0.8.9
     */
    public DCCClientManager(I2PSocketManager sktMgr, Logging logging,
                            EventDispatcher dispatch, I2PTunnel tunnel) {
        sockMgr = sktMgr;
        l = logging;
        _dispatch = dispatch;
        _tunnel = tunnel;
        _log = tunnel.getContext().logManager().getLog(DCCClientManager.class);
        _incoming = new ConcurrentHashMap<>(8);
        _active = new ConcurrentHashMap<>(8);
        _complete = new ConcurrentHashMap<>(8);
    }

    /**
     * <p>Close all DCC client tunnels managed by this manager.
     * Stops all incoming, active, and complete client tunnels and clears the internal maps.
     *
     * @param forced unused parameter, retained for compatibility
     * @return true always, indicating all tunnels were closed
     * @since 0.8.9
     */
    public boolean close(boolean forced) {
        for (I2PTunnelDCCClient c : _incoming.values()) {
            c.stop();
        }
        _incoming.clear();
        for (I2PTunnelDCCClient c : _active.values()) {
            c.stop();
        }
        _active.clear();
        _complete.clear();
        return true;
    }

    /**
     * <p>Handle an incoming DCC request from a remote peer.
     * Validates the base32 address and creates a new DCC client tunnel.
     *
     * @param b32 the remote DCC server's base32 destination (60 chars, ending in .b32.i2p)
     * @param port the remote DCC server's I2P port
     * @param type the DCC type (currently ignored)
     * @return the local DCC client tunnel port, or -1 on error (invalid address or too many connections)
     * @since 0.8.9
     */
    public int newIncoming(String b32, int port, String type) {
        return newIncoming(b32, port, 0);
    }

    /**
     * <p>Register an incoming DCC session, returning its id.
     *
     * @param b32 the base32 destination address of the peer offering the session
     * @param port the remote DCC port
     * @param localPort bind to port or 0; if nonzero it will be the rv
     * @return the new session id, or -1 if the address is invalid
     */
    private int newIncoming(String b32, int port, int localPort) {
        b32 = b32.toLowerCase(Locale.US);
        // do some basic verification before starting the client
        if (b32.length() != 60 || !b32.endsWith(".b32.i2p"))
            return -1;
        byte[] dec = Base32.decode(b32.substring(0, 52));
        if (dec == null || dec.length != 32)
            return -1;
        expireInbound();
        if (_incoming.size() >= MAX_INCOMING_PENDING ||
            _active.size() >= MAX_INCOMING_ACTIVE) {
            // The current counts, not just the limits: the old line printed two
            // constants and never said how many sessions we actually hold.
            _log.error("[DCC] Too many incoming sessions -> Refusing the offer" +
                       "\n* Pending tunnels: " + _incoming.size() + " of " + MAX_INCOMING_PENDING +
                       " * Active tunnels: " + _active.size() + " of " + MAX_INCOMING_ACTIVE);
            return -1;
        }
        try {
            // Transparent tunnel used for all types...
            // Do we need to do any filtering for chat?
            I2PTunnelDCCClient cTunnel = new I2PTunnelDCCClient(b32, localPort, port, l, sockMgr,
                                                                _dispatch, _tunnel, _nextId.incrementAndGet());
            cTunnel.attachEventDispatcher(this);
            cTunnel.startRunning();
            int lport = cTunnel.getLocalPort();
            if (_log.shouldWarn())
                _log.warn("[DCC] Opened a client tunnel -> Local port: " + lport +
                          " * Client: " + HttpHeaderFormatter.shortB32(b32) +
                          " * Remote port: " + port);
            _incoming.put(Integer.valueOf(lport), cTunnel);
            return lport;
        } catch (IllegalArgumentException iae) {
            // What the constructor rejects is the tunnel's own settings for
            // reaching the router - the old text blamed the listen host.
            l.log("Could not start the client tunnel -> The tunnel has no valid router settings");
            _log.error("[DCC] Starting the client tunnel failed -> " +
                       "The tunnel has no valid router settings * Host: " + _tunnel.host, iae);
            return -1;
        }
    }

    /**
     * <p>Handle an outgoing DCC RESUME request.
     * Stops the existing client tunnel for the given local port.
     *
     * @param port the local DCC client tunnel port to resume
     * @return the local port of the stopped tunnel, or -1 if no matching tunnel was found
     * @since 0.8.9
     */
    public int resumeOutgoing(int port) {
        Integer lport = Integer.valueOf(port);
        I2PTunnelDCCClient tun = _complete.get(lport);
        if (tun == null) {
            tun = _active.get(lport);
            if (tun == null)
                // shouldn't happen
                tun = _incoming.get(lport);
        }
        if (tun != null) {
            tun.stop();
            return tun.getLocalPort();
        }
        return -1;
    }

    /**
     * <p>Handle an incoming DCC ACCEPT response from the remote peer.
     * Searches for a matching tunnel in complete, active, or incoming states
     * and creates a new incoming connection with the original parameters.
     *
     * @param port the remote DCC server's I2P port from the ACCEPT message
     * @return the local DCC client tunnel port for the new connection, or -1 if no match found
     * @since 0.8.9
     */
    public int acceptIncoming(int port) {
        // do a reverse lookup
        for (I2PTunnelDCCClient tun : _complete.values()) {
            if (tun.getRemotePort() == port)
                return newIncoming(tun.getDest(), port, tun.getLocalPort());
        }
        for (I2PTunnelDCCClient tun : _active.values()) {
            if (tun.getRemotePort() == port)
                return newIncoming(tun.getDest(), port, tun.getLocalPort());
        }
        for (I2PTunnelDCCClient tun : _incoming.values()) {
            if (tun.getRemotePort() == port) {
                // shouldn't happen
                tun.stop();
                return newIncoming(tun.getDest(), port, tun.getLocalPort());
            }
        }
        return -1;
    }

    /**
     * <p>EventReceiver callback for DCC client connection events.
     * Handles connection start and stop events to update tunnel state.
     *
     * @param eventName the event name (CONNECT_START_EVENT or CONNECT_STOP_EVENT)
     * @param args the event arguments (I2PTunnelDCCClient for start, Integer port for stop)
     * @since 0.8.9
     */
    public void notifyEvent(String eventName, Object args) {
        if (eventName.equals(I2PTunnelDCCClient.CONNECT_START_EVENT)) {
            try {
                I2PTunnelDCCClient client = (I2PTunnelDCCClient) args;
                connStarted(client);
            } catch (ClassCastException cce) { /* ignored */ }
        } else if (eventName.equals(I2PTunnelDCCClient.CONNECT_STOP_EVENT)) {
            try {
                Integer port = (Integer) args;
                connStopped(port);
            } catch (ClassCastException cce) { /* ignored */ }
        }
    }

    /**
     * <p>Called when a DCC client connection has started successfully.
     * Moves the tunnel from incoming to active state.
     *
     * @param client the DCC client tunnel that has started
     * @since 0.8.9
     */
    private void connStarted(I2PTunnelDCCClient client) {
        Integer lport = Integer.valueOf(client.getLocalPort());
        I2PTunnelDCCClient c = _incoming.remove(lport);
        if (c != null) {
            _active.put(lport, client);
            if (_log.shouldWarn())
                _log.warn("Added client tunnel for port " + lport
                          + " -> Pending tunnels: " + _incoming.size()
                          + "\n* Active tunnels: " + _active.size()
                          + " * Complete tunnels: " + _complete.size());
        }
    }

    /**
     * <p>Called when a DCC client connection has stopped.
     * Moves the tunnel from incoming or active to complete state.
     *
     * @param lport the local port of the tunnel that stopped
     * @since 0.8.9
     */
    private void connStopped(Integer lport) {
        I2PTunnelDCCClient tun = _incoming.remove(lport);
        if (tun != null)
            _complete.put(lport, tun);
        tun = _active.remove(lport);
        if (tun != null)
            _complete.put(lport, tun);
        if (_log.shouldWarn())
            _log.warn("Removed client tunnel for port " + lport
                      + " -> Pending tunnels: " + _incoming.size()
                      + "\n* Active tunnels: " + _active.size()
                      + " * Complete tunnels: " + _complete.size());
    }

    /**
     * <p>Expires timed-out inbound and complete DCC client tunnels.
     * Removes and stops any tunnels whose expiration time has passed.
     *
     * @since 0.8.9
     */
    private void expireInbound() {
        for (Iterator<I2PTunnelDCCClient> iter = _incoming.values().iterator(); iter.hasNext(); ) {
            I2PTunnelDCCClient c = iter.next();
            if (c.getExpires() < _tunnel.getContext().clock().now()) {
                iter.remove();
                c.stop();
            }
        }
        // expire active tunnels in case a stop event was missed, else _active
        // fills up and blocks all new incoming DCC (see MAX_INCOMING checks above)
        for (Iterator<I2PTunnelDCCClient> iter = _active.values().iterator(); iter.hasNext(); ) {
            I2PTunnelDCCClient c = iter.next();
            if (c.getExpires() < _tunnel.getContext().clock().now()) {
                iter.remove();
                c.stop();
            }
        }
        for (Iterator<I2PTunnelDCCClient> iter = _complete.values().iterator(); iter.hasNext(); ) {
            I2PTunnelDCCClient c = iter.next();
            if (c.getExpires() < _tunnel.getContext().clock().now()) {
                iter.remove();
                c.stop();
            }
        }
    }
}
