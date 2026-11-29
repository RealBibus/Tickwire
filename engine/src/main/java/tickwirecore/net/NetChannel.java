package tickwirecore.net;

/** Logical transport channels. Snapshots should use STATE, inputs COMMAND, critical events RELIABLE_EVENT. */
public enum NetChannel {
    RELIABLE_EVENT(0, true, true),
    STATE(1, false, false),
    COMMAND(2, false, false),
    VOICE(3, false, false);

    public final int id;
    public final boolean reliable;
    public final boolean ordered;

    NetChannel(int id, boolean reliable, boolean ordered) {
        this.id = id;
        this.reliable = reliable;
        this.ordered = ordered;
    }

    public static NetChannel byId(int id) {
        for (NetChannel c : values()) if (c.id == id) return c;
        return RELIABLE_EVENT;
    }
}
