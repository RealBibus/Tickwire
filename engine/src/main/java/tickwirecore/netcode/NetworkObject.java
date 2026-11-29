package tickwirecore.netcode;

import tickwirecore.codec.BitReader;
import tickwirecore.codec.BitWriter;
import tickwirecore.net.Connection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A replicated object. It owns its observers (the connections that may see its sync vars
 * and observer RPCs) and one or more {@link NetworkBehaviour}s.
 */
public final class NetworkObject {

    public static final MsgType SYNC = MsgType.declare("nc:sync");
    public static final MsgType SNAPSHOT = MsgType.declare("nc:snap");
    public static final MsgType SNAPSHOT_ACK = MsgType.declare("nc:snap_ack");

    private final int id;
    private volatile Connection owner;
    private final Set<Connection> observers = ConcurrentHashMap.newKeySet();
    private final List<NetworkBehaviour> behaviours = new CopyOnWriteArrayList<>();
    private volatile boolean spawned;
    private volatile int snapshotSeq;
    private volatile byte[] lastFullSnapshot;

    public NetworkObject(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    public boolean spawned() {
        return spawned;
    }

    public Connection owner() {
        return owner;
    }

    public void setOwner(Connection owner) {
        this.owner = owner;
        if (owner != null) observers.add(owner);
    }

    public void addBehaviour(NetworkBehaviour behaviour) {
        behaviours.add(behaviour);
    }

    public List<NetworkBehaviour> behaviours() {
        return Collections.unmodifiableList(behaviours);
    }

    public NetworkBehaviour behaviour(String name) {
        for (NetworkBehaviour b : behaviours) {
            if (b.name().equals(name)) return b;
        }
        return null;
    }

    public void addObserver(Connection connection) {
        if (connection != null) observers.add(connection);
    }

    public void removeObserver(Connection connection) {
        if (connection != null) observers.remove(connection);
    }

    public void setObservers(Collection<Connection> next) {
        observers.clear();
        for (Connection c : next) if (c != null) observers.add(c);
    }

    public Set<Connection> observers() {
        return Collections.unmodifiableSet(observers);
    }

    public int observerCount() {
        return observers.size();
    }

    public void spawn(Connection owner) {
        this.owner = owner;
        if (owner != null) observers.add(owner);
        spawned = true;
        for (NetworkBehaviour b : behaviours) b.onStartServer();
    }

    public void despawn() {
        spawned = false;
        for (NetworkBehaviour b : behaviours) b.onStopServer();
        observers.clear();
        owner = null;
    }

    public void markAllDirty() {
        for (NetworkBehaviour b : behaviours) {
            for (SyncVar<?> var : b.syncVars()) var.markDirty();
        }
    }

    private List<SyncVar<?>> allVars() {
        List<SyncVar<?>> out = new ArrayList<>();
        for (NetworkBehaviour b : behaviours) out.addAll(b.syncVars());
        return out;
    }

    /** Binary full snapshot: [type u8=1][objId varu][seq varu][baseline 0][count varu] ([idx varu][bytes]). */
    public synchronized byte[] buildFullSnapshot() {
        List<SyncVar<?>> vars = allVars();
        snapshotSeq++;
        BitWriter w = new BitWriter(128);
        w.writeU8(1); // full
        w.writeVarUInt(id);
        w.writeVarUInt(snapshotSeq);
        w.writeVarUInt(0);
        w.writeVarUInt(vars.size());
        for (int i = 0; i < vars.size(); i++) {
            SyncVar<?> v = vars.get(i);
            String enc = v.encode(); // clears dirty
            w.writeVarUInt(i);
            w.writeString(enc);
        }
        lastFullSnapshot = w.toByteArray();
        return lastFullSnapshot;
    }

    /** Binary delta snapshot against baseline field values. Returns null if nothing changed. */
    public synchronized byte[] buildDeltaSnapshot(int baselineSeq, String[] baselineValues) {
        List<SyncVar<?>> vars = allVars();
        if (baselineValues == null || baselineValues.length != vars.size()) return buildFullSnapshot();
        BitWriter w = new BitWriter(128);
        w.writeU8(2); // delta
        w.writeVarUInt(id);
        int nextSeq = snapshotSeq + 1;
        w.writeVarUInt(nextSeq);
        w.writeVarUInt(Math.max(0, baselineSeq));
        int countPos = w.position();
        w.writeVarUInt(0); // placeholder
        int changed = 0;
        for (int i = 0; i < vars.size(); i++) {
            SyncVar<?> v = vars.get(i);
            String enc = v.peekEncoded();
            if (enc.equals(baselineValues[i])) continue;
            v.resetDirty();
            w.writeVarUInt(i);
            w.writeString(enc);
            baselineValues[i] = enc;
            changed++;
        }
        if (changed == 0) return null;
        snapshotSeq = nextSeq;
        byte[] out = w.toByteArray();
        // patch count (varuint placeholder was 1 byte for 0)
        byte[] countBytes = encodeVarUInt(changed);
        if (countBytes.length == 1) {
            out[countPos] = countBytes[0];
        } else {
            byte[] patched = new byte[out.length + countBytes.length - 1];
            System.arraycopy(out, 0, patched, 0, countPos);
            System.arraycopy(countBytes, 0, patched, countPos, countBytes.length);
            System.arraycopy(out, countPos + 1, patched, countPos + countBytes.length, out.length - countPos - 1);
            out = patched;
        }
        lastFullSnapshot = null;
        return out;
    }

    private static byte[] encodeVarUInt(int v) {
        BitWriter w = new BitWriter(5);
        w.writeVarUInt(v);
        return w.toByteArray();
    }

    public synchronized int snapshotSeq() { return snapshotSeq; }

    public synchronized String[] captureValues() {
        List<SyncVar<?>> vars = allVars();
        String[] out = new String[vars.size()];
        for (int i = 0; i < vars.size(); i++) out[i] = vars.get(i).peekEncoded();
        return out;
    }

    public synchronized void applySnapshot(byte[] payload) {
        if (payload == null || payload.length < 2) return;
        BitReader r = new BitReader(payload);
        int type = r.readU8();
        if (type != 1 && type != 2) return;
        int objId = r.readVarUInt();
        if (id != 0 && objId != id) return;
        r.readVarUInt(); // seq
        r.readVarUInt(); // baseline
        int count = r.readVarUInt();
        List<SyncVar<?>> vars = allVars();
        for (int i = 0; i < count; i++) {
            int idx = r.readVarUInt();
            String raw = r.readString();
            if (idx >= 0 && idx < vars.size()) vars.get(idx).applyRaw(raw);
        }
    }

    /**
     * Returns one delta message, or {@code null} when nothing changed. The message contains
     * one field per dirty sync var keyed by its declared path.
     */
    public Msg drainSync() {
        Msg msg = Msg.of(SYNC);
        int count = 0;
        msg.put("o", id);
        for (NetworkBehaviour b : behaviours) {
            for (SyncVar<?> var : b.syncVars()) {
                if (!var.isDirty()) continue;
                msg.put(var.path(), var.encode());
                count++;
            }
        }
        return count == 0 ? null : msg;
    }

    public void applySync(Msg message) {
        if (message == null || !message.is(SYNC)) return;
        for (Map.Entry<String, String> e : message.rawFields().entrySet()) {
            if ("o".equals(e.getKey())) continue;
            for (NetworkBehaviour b : behaviours) {
                SyncVar<?> var = b.syncVarByPath(e.getKey());
                if (var != null) {
                    var.applyRaw(e.getValue());
                    break;
                }
            }
        }
    }

    public List<Msg> syncMessages() {
        Msg delta = drainSync();
        if (delta == null) return List.of();
        List<Msg> out = new ArrayList<>(1);
        out.add(delta);
        return out;
    }
}
