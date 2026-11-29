package tickwirecore.netcode;

import tickwirecore.codec.BitReader;
import tickwirecore.net.Connection;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Server-side replication. The application registers objects and supplies a sender; the
 * netcode layer fans sync deltas out only to each object's observers.
 */
public final class NetworkServer {

    public interface Sender {
        default void send(Connection connection, byte[] payload, boolean reliable) {
            send(connection, payload, reliable, reliable ? tickwirecore.net.NetChannel.RELIABLE_EVENT : tickwirecore.net.NetChannel.STATE);
        }

        void send(Connection connection, byte[] payload, boolean reliable, tickwirecore.net.NetChannel channel);
    }

    private static final class ObserverState {
        int lastAckSeq;
        String[] baseline;
    }

    private final Sender sender;
    private final Map<Integer, NetworkObject> objects = new LinkedHashMap<>();
    private final List<NetworkObject> order = new CopyOnWriteArrayList<>();
    private final Map<Integer, Map<Integer, ObserverState>> observerStates = new ConcurrentHashMap<>();
    private volatile boolean binarySnapshots = true;

    public NetworkServer(Sender sender) {
        this.sender = sender;
    }

    public NetworkServer binarySnapshots(boolean enabled) {
        this.binarySnapshots = enabled;
        return this;
    }

    public boolean binarySnapshots() { return binarySnapshots; }

    public synchronized void spawn(NetworkObject object, Connection owner) {
        object.spawn(owner);
        objects.put(object.id(), object);
        if (!order.contains(object)) order.add(object);
        observerStates.putIfAbsent(object.id(), new ConcurrentHashMap<>());
    }

    public synchronized void despawn(NetworkObject object) {
        objects.remove(object.id());
        order.remove(object);
        observerStates.remove(object.id());
        object.despawn();
    }

    public void onDisconnect(Connection connection) {
        if (connection == null) return;
        for (Map<Integer, ObserverState> states : observerStates.values()) states.remove(connection.id());
    }

    public void handleSnapshotAck(Connection connection, Msg msg) {
        if (connection == null || msg == null || !msg.is(NetworkObject.SNAPSHOT_ACK)) return;
        int objId = msg.num("o", -1);
        int seq = msg.num("s", 0);
        Map<Integer, ObserverState> states = observerStates.get(objId);
        if (states == null) return;
        ObserverState st = states.get(connection.id());
        if (st != null && seq > st.lastAckSeq) st.lastAckSeq = seq;
    }

    public synchronized NetworkObject object(int id) {
        return objects.get(id);
    }

    public List<NetworkObject> objects() {
        return List.copyOf(order);
    }

    public void replicate() {
        for (NetworkObject object : order) {
            if (binarySnapshots) replicateBinary(object);
            else replicateText(object);
        }
    }

    private void replicateText(NetworkObject object) {
        Msg delta = object.drainSync();
        if (delta == null) return;
        byte[] payload = Wire.encode(delta);
        for (Connection c : object.observers()) {
            if (c.isOpen()) sender.send(c, payload, true, tickwirecore.net.NetChannel.RELIABLE_EVENT);
        }
    }

    private void replicateBinary(NetworkObject object) {
        Map<Integer, ObserverState> states = observerStates.computeIfAbsent(object.id(), k -> new ConcurrentHashMap<>());
        for (Connection c : object.observers()) {
            if (c == null || !c.isOpen()) continue;
            ObserverState st = states.computeIfAbsent(c.id(), k -> new ObserverState());
            byte[] payload;
            if (st.baseline == null) {
                payload = Wire.encodeSnapshot(object.buildFullSnapshot());
                st.baseline = object.captureValues();
                st.lastAckSeq = object.snapshotSeq();
            } else {
                byte[] delta = object.buildDeltaSnapshot(st.lastAckSeq, st.baseline);
                if (delta == null) continue;
                payload = Wire.encodeSnapshot(delta);
                st.lastAckSeq = object.snapshotSeq();
            }
            sender.send(c, payload, false, tickwirecore.net.NetChannel.STATE);
        }
    }

    public void sendFull(Connection connection, NetworkObject object) {
        if (connection == null || !connection.isOpen()) return;
        if (binarySnapshots) {
            Map<Integer, ObserverState> states = observerStates.computeIfAbsent(object.id(), k -> new ConcurrentHashMap<>());
            ObserverState st = states.computeIfAbsent(connection.id(), k -> new ObserverState());
            byte[] payload = Wire.encodeSnapshot(object.buildFullSnapshot());
            st.baseline = object.captureValues();
            st.lastAckSeq = object.snapshotSeq();
            sender.send(connection, payload, true, tickwirecore.net.NetChannel.RELIABLE_EVENT);
            return;
        }
        object.markAllDirty();
        Msg full = object.drainSync();
        if (full != null) sender.send(connection, Wire.encode(full), true, tickwirecore.net.NetChannel.RELIABLE_EVENT);
    }

    public void sendObservers(NetworkObject object, Msg message, boolean reliable) {
        sendObservers(object, message, reliable, reliable ? tickwirecore.net.NetChannel.RELIABLE_EVENT : tickwirecore.net.NetChannel.STATE);
    }

    public void sendObservers(NetworkObject object, Msg message, boolean reliable, tickwirecore.net.NetChannel channel) {
        byte[] payload = Wire.encode(message);
        for (Connection c : object.observers()) {
            if (c.isOpen()) sender.send(c, payload, reliable, channel);
        }
    }

    public void sendObservers(NetworkObject object, Msg message) {
        sendObservers(object, message, true);
    }

    public void sendTarget(NetworkObject object, Connection connection, Msg message) {
        if (connection != null && connection.isOpen()) {
            sender.send(connection, Wire.encode(message), true, tickwirecore.net.NetChannel.RELIABLE_EVENT);
        }
    }

    public void sendExcept(NetworkObject object, Connection except, Msg message, boolean reliable) {
        byte[] payload = Wire.encode(message);
        tickwirecore.net.NetChannel channel = reliable ? tickwirecore.net.NetChannel.RELIABLE_EVENT : tickwirecore.net.NetChannel.STATE;
        for (Connection c : object.observers()) {
            if (c != except && c.isOpen()) sender.send(c, payload, reliable, channel);
        }
    }

    public void addObserver(NetworkObject object, Connection connection) {
        object.addObserver(connection);
        if (connection != null && connection.isOpen()) sendFull(connection, object);
    }

    public void removeObserver(NetworkObject object, Connection connection) {
        if (connection != null) {
            Map<Integer, ObserverState> states = observerStates.get(object.id());
            if (states != null) states.remove(connection.id());
        }
        object.removeObserver(connection);
    }

    public void setObservers(NetworkObject object, Collection<Connection> connections) {
        object.setObservers(connections);
    }
}
