package tickwirecore.netcode;

/**
 * Client-side mirror of a replicated object. Feed every received message through
 * {@link #apply(Msg)}; sync vars update their hooks immediately.
 */
public final class NetworkClient {

    private final NetworkObject local;

    public NetworkClient() {
        this.local = new NetworkObject(0);
    }

    public NetworkClient(int objectId) {
        this.local = new NetworkObject(objectId);
    }

    public NetworkObject object() {
        return local;
    }

    public void addBehaviour(NetworkBehaviour behaviour) {
        local.addBehaviour(behaviour);
    }

    public boolean apply(Msg message) {
        if (message == null) return false;
        if (message.is(NetworkObject.SYNC)) {
            local.applySync(message);
            return true;
        }
        return false;
    }

    public boolean applyPayload(byte[] payload) {
        if (Wire.isSnapshot(payload)) {
            local.applySnapshot(Wire.snapshotPayload(payload));
            return true;
        }
        for (Msg m : Wire.decode(payload)) apply(m);
        return true;
    }

    public Msg snapshotAckFromPayload(byte[] payload) {
        if (!Wire.isSnapshot(payload)) return null;
        byte[] p = Wire.snapshotPayload(payload);
        if (p.length < 2) return null;
        try {
            tickwirecore.codec.BitReader r = new tickwirecore.codec.BitReader(p);
            int type = r.readU8();
            if (type != 1 && type != 2) return null;
            int obj = r.readVarUInt();
            int seq = r.readVarUInt();
            return snapshotAck(obj, seq);
        } catch (Exception ignored) { return null; }
    }

    public Msg snapshotAck(int objectId, int seq) {
        return Msg.of(NetworkObject.SNAPSHOT_ACK).put("o", objectId).put("s", seq);
    }

    public void reset() {
        for (NetworkBehaviour b : local.behaviours()) b.onStopClient();
    }

    public void start() {
        for (NetworkBehaviour b : local.behaviours()) b.onStartClient();
    }
}
