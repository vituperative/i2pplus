package net.i2p.i2ptunnel.irc;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.i2ptunnel.I2PTunnel;
import net.i2p.i2ptunnel.I2PTunnelRunner;
import net.i2p.i2ptunnel.I2PTunnelServer;
import net.i2p.i2ptunnel.Logging;
import net.i2p.util.EventDispatcher;

/**
 * <p>A standard server that only answers for registered ports,
 * and each port can only be used once. This is the receiving end of a DCC
 * transfer: the IRC commands arrive through the IRC server, but the file
 * itself arrives here and is carried to the responding client by an
 * {@link I2PTunnelDCCClient} over an I2P tunnel, never through the IRC server.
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
 * <rect class="dgm-focal" x="216" y="66" width="176" height="60" rx="6"/>
 * <text class="dgm-name" x="304" y="90" text-anchor="middle">I2PTunnelDCCServer</text>
 * <text class="dgm-sub" x="304" y="108" text-anchor="middle">this class</text>
 * <rect class="dgm-node" x="548" y="66" width="176" height="60" rx="6"/>
 * <text class="dgm-name" x="636" y="90" text-anchor="middle">I2PTunnelDCCClient</text>
 * <text class="dgm-sub" x="636" y="108" text-anchor="middle">dials the responder's port</text>
 * <rect class="dgm-node" x="24" y="60" width="136" height="202" rx="6"/>
 * <text class="dgm-name" x="92" y="150" text-anchor="middle">Originating</text>
 * <text class="dgm-name" x="92" y="170" text-anchor="middle">chat client</text>
 * <rect class="dgm-node" x="820" y="60" width="96" height="202" rx="6"/>
 * <text class="dgm-name" x="868" y="150" text-anchor="middle">Responding</text>
 * <text class="dgm-name" x="868" y="170" text-anchor="middle">chat client</text>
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
public class I2PTunnelDCCServer extends I2PTunnelServer {

    /** <p>Key is the server's local I2P port. */
    private final ConcurrentHashMap<Integer, LocalAddress> _outgoing;
    /** <p>Key is the server's local I2P port. */
    private final ConcurrentHashMap<Integer, LocalAddress> _active;
    /** <p>Key is the server's local I2P port. */
    private final ConcurrentHashMap<Integer, LocalAddress> _resume;
    /** <p>The open DCC sockets. */
    private final List<I2PSocket> _sockList;

    /** <p>Just to keep super() happy. */
    private static final InetAddress DUMMY;
    static {
        InetAddress dummy = null;
        try {
            dummy = InetAddress.getByAddress(new byte[4]);
        } catch (UnknownHostException uhe) { /* ignored */ }
        DUMMY = dummy;
    }

    /** <p>Smallest DCC port accepted. */
    private static final int MIN_I2P_PORT = 1;
    /** <p>Largest DCC port accepted. */
    private static final int MAX_I2P_PORT = 65535;
    /** <p>Outgoing DCC connections allowed pending. */
    private static final int MAX_OUTGOING_PENDING = 20;
    /** <p>Outgoing DCC connections allowed open. */
    private static final int MAX_OUTGOING_ACTIVE = 20;
    /** <p>Time before an unused local address expires. */
    private static final long OUTBOUND_EXPIRE = 30*(long) 60*1000;
    /** <p>Default idle time before a DCC socket is dropped. */
    private static final long DEFAULT_DCC_READ_TIMEOUT = -1;

    /**
     * <p>There's no support for unsolicited incoming I2P connections,
     * so there's no server host or port parameters.
     *
     * @param sktMgr an existing socket manager
     * @param l the logging system the base class reports through
     * @param notifyThis the dispatcher notified of connection and transfer events
     * @param tunnel the owning I2PTunnel supplying the router context and configuration
     * @throws IllegalArgumentException if the I2PTunnel does not contain
     *                                  valid config to contact the router
     */
    public I2PTunnelDCCServer(I2PSocketManager sktMgr, Logging l,
                              EventDispatcher notifyThis, I2PTunnel tunnel) {
        super(DUMMY, 0, sktMgr, l, notifyThis, tunnel);
        _outgoing = new ConcurrentHashMap<>(8);
        _active = new ConcurrentHashMap<>(8);
        _resume = new ConcurrentHashMap<>(8);
        _sockList = new CopyOnWriteArrayList<>();
        readTimeout = DEFAULT_DCC_READ_TIMEOUT;
    }

    /**
     * <p>An incoming DCC connection, only accept for a known port.
     * Passed through without filtering.
     *
     * @param socket the incoming I2P socket connection
     * @since 0.8.9
     */
    @Override
    protected void blockingHandle(I2PSocket socket) {
        if (_log.shouldInfo())
            _log.info("Incoming connection to " + toString() +
                       "\n* From: [" + socket.getPeerDestination().calculateHash().toShortBase32() + "]");

        try {
            expireOutbound();
            int myPort = socket.getLocalPort();
            // Port is a one-time-use only
            LocalAddress local = _outgoing.remove(Integer.valueOf(myPort));
            if (local == null) {
                if (_log.shouldWarn())
                    _log.warn("Rejecting incoming DCC connection for unknown port " + myPort);
                try {
                    socket.close();
                } catch (IOException ioe) { /* ignored */ }
                return;
            }
            if (_log.shouldWarn())
                _log.warn("Incoming DCC connection for I2P port " + myPort +
                          " sending to " + local.ia + ':' + local.port);
            try {
                Socket s = new Socket(local.ia, local.port);
                _sockList.add(socket);
                I2PTunnelRunner runner = new I2PTunnelRunner(s, socket, slock, null, null, _sockList,
                                               (I2PTunnelRunner.FailCallback) null);
                // run in the unlimited client pool
                //t.start();
                runner.setExecutor(_clientExecutor);
                _clientExecutor.execute(runner);
                local.socket = socket;
                local.expire = getTunnel().getContext().clock().now() + OUTBOUND_EXPIRE;
                _active.put(Integer.valueOf(myPort), local);
            } catch (SocketException ex) {
                try {
                    socket.reset();
                } catch (IOException ioe) { /* ignored */ }
                _log.error("Error relaying incoming DCC connection to IRC client at " + local.ia + ':' + local.port, ex);
            }
        } catch (IOException ex) {
            // Non-SocketException failures (e.g. InterruptedIOException while the
            // IRC client is shutting down) must not leave the peer's accepted
            // I2P socket open with no relay and no close.
            try {
                socket.close();
            } catch (IOException ioe) { /* ignored */ }
            _log.error("Error while waiting for I2PConnections", ex);
        }
    }

    /**
     * <p>Closes all connections and clears all pending/outgoing/active maps.
     *
     * @param forced unused, for interface compatibility
     * @return true if closed successfully
     * @since 0.8.9
     */
    @Override
    public boolean close(boolean forced) {
        _outgoing.clear();
        _active.clear();
        _resume.clear();
        for (I2PSocket s : _sockList) {
            try {
                s.close();
            } catch (IOException ioe) { /* ignored */ }
        }
        _sockList.clear();
        return super.close(forced);
    }

    /**
     * <p>An outgoing DCC request.
     *
     * @param ip local irc client IP
     * @param port local irc client port
     * @param type ignored; the overload always lets the router pick the I2P port
     * @return i2p port or -1 on error
     */
    public int newOutgoing(byte[] ip, int port, String type) {
        return newOutgoing(ip, port, 0);
    }

    /**
     * <p>Register an outgoing DCC session, returning its id.
     *
     * @param ip local irc client IP
     * @param port local dcc server I2P port or 0 to pick one at random
     * @param i2pPort the I2P port to reserve, or 0 to pick an unused one at random
     * @return the reserved I2P port, or -1 on error
     */
    private int newOutgoing(byte[] ip, int port, int i2pPort) {
        expireOutbound();
        if (_outgoing.size() >= MAX_OUTGOING_PENDING ||
            _active.size() >= MAX_OUTGOING_ACTIVE) {
            _log.error("Too many outgoing DCC, max is " + MAX_OUTGOING_PENDING +
                       '/' + MAX_OUTGOING_ACTIVE + " pending/active");
            return -1;
        }
        InetAddress ia;
        try {
            ia = InetAddress.getByAddress(ip);
        } catch (UnknownHostException uhe) {
            return -1;
        }
        int limit = i2pPort > 0 ? 10 : 1;
        expireOutbound();
        LocalAddress client = new LocalAddress(ia, port, getTunnel().getContext().clock().now() + OUTBOUND_EXPIRE);
        for (int i = 0; i < limit; i++) {
            int iport;
            if (i2pPort > 0)
                iport = i2pPort;
            else
                iport = MIN_I2P_PORT + getTunnel().getContext().random().nextInt(1 + MAX_I2P_PORT - MIN_I2P_PORT);
            if (_active.containsKey(Integer.valueOf(iport)))
                continue;
            LocalAddress old = _outgoing.putIfAbsent(Integer.valueOf(iport), client);
            if (old != null)
                continue;
            return iport;
        }
        // couldn't find an unused i2p port
        return -1;
    }

    /**
     * <p>An incoming RESUME request.
     *
     * @param port local dcc server I2P port
     * @return local IRC client DCC port or -1 on error
     */
    public int resumeIncoming(int port) {
        Integer iport = Integer.valueOf(port);
        LocalAddress local = _active.remove(iport);
        if (local != null) {
            local.expire = getTunnel().getContext().clock().now() + OUTBOUND_EXPIRE;
            _resume.put(Integer.valueOf(local.port), local);
            return local.port;
        }
        local = _outgoing.get(iport);
        if (local != null) {
            // shouldn't happen
            local.expire = getTunnel().getContext().clock().now() + OUTBOUND_EXPIRE;
            return local.port;
        }
        return -1;
    }

    /**
     * <p>An outgoing ACCEPT response.
     *
     * @param port local irc client DCC port
     * @return local DCC server i2p port or -1 on error
     */
    public int acceptOutgoing(int port) {
        // do a reverse lookup
        for (Iterator<Map.Entry<Integer, LocalAddress>> iter = _resume.entrySet().iterator(); iter.hasNext(); ) {
            Map.Entry<Integer, LocalAddress> e = iter.next();
            LocalAddress local = e.getValue();
            if (local.port == port) {
                iter.remove();
                return newOutgoing(local.ia.getAddress(), port, e.getKey().intValue());
            }
        }
        return -1;
    }

    /** <p>Drops the expired outgoing DCC connections, including unanswered RESUME reservations. */
    private void expireOutbound() {
        for (Iterator<LocalAddress> iter = _outgoing.values().iterator(); iter.hasNext(); ) {
            LocalAddress a = iter.next();
            if (a.expire < getTunnel().getContext().clock().now())
                iter.remove();
        }
        // A RESUME whose peer never sends ACCEPT would otherwise sit in _resume
        // for the tunnel's lifetime — unbounded growth outside the MAX_OUTGOING caps.
        for (Iterator<LocalAddress> iter = _resume.values().iterator(); iter.hasNext(); ) {
            LocalAddress a = iter.next();
            if (a.expire < getTunnel().getContext().clock().now())
                iter.remove();
        }
        for (Iterator<LocalAddress> iter = _active.values().iterator(); iter.hasNext(); ) {
            LocalAddress a = iter.next();
            I2PSocket s = a.socket;
            if (s != null && s.isClosed())
                iter.remove();
        }
    }

    /** <p>One local address handed out for a DCC connection. */
    private static class LocalAddress {
        /** <p>The fake address sent to the peer. */
        public final InetAddress ia;
        /** <p>The fake port sent to the peer. */
        public final int port;
        /** <p>When the address expires if unused. */
        public long expire;
        /** <p>The socket connected to the address, once opened. */
        public I2PSocket socket;

        /**
         * <p>Records one local address.
         *
         * @param a the fake address sent to the peer
         * @param p the fake port sent to the peer
         * @param exp when the address expires if unused
         */
        public LocalAddress(InetAddress a, int p, long exp) {
            ia = a;
            port = p;
            expire = exp;
        }
    }
}
