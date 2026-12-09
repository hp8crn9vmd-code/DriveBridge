package com.headswap.desk.virtualguest;

/**
 * Synchronous, single-owner worker contract for an experimental VM frame producer.
 * S is the real encoder Surface in Android; JVM tests use a plain token.
 * The native producer must acknowledge detachment only after it can no longer write.
 * No fallback to host-display capture. This is not a native QEMU implementation.
 */
public final class GuestSurfaceCoordinator<S> {
    public interface Producer<S> {
        boolean attach(GuestSurfaceLeaseGate.Lease lease, S surface) throws Exception;
        boolean detach(GuestSurfaceLeaseGate.Lease lease) throws Exception;
        void input(GuestSurfaceLeaseGate.Lease lease, int action, int x, int y) throws Exception;
    }
    private final GuestSurfaceLeaseGate gate = new GuestSurfaceLeaseGate();
    private final Producer<S> producer;
    private GuestSurfaceLeaseGate.Lease active;

    public GuestSurfaceCoordinator(Producer<S> producer) {
        this.producer = java.util.Objects.requireNonNull(producer);
    }

    public synchronized boolean attach(long generation, S surface) throws Exception {
        java.util.Objects.requireNonNull(surface);
        var lease = gate.begin(generation);
        active = lease;
        try {
            if (producer.attach(lease, surface) && gate.attached(lease)) return true;
        } catch (Exception failure) {
            gate.retire(lease);
            throw failure;
        }
        gate.retire(lease);
        return false; // Attachment outcome unknown: retain ownership until detach/death ACK.
    }

    public synchronized boolean projection(long generation, boolean allowed) {
        return matches(generation) && gate.setProjectionAllowed(active, allowed);
    }
    public synchronized boolean input(long generation, int action, int x, int y) throws Exception {
        if (!matches(generation) || !gate.mayDeliver(active)) return false;
        producer.input(active, action, x, y);
        return true;
    }

    public synchronized boolean close(long generation) throws Exception {
        if (!matches(generation)) return false;
        gate.retire(active);
        if (!producer.detach(active)) return false;
        if (!gate.closed(active)) throw new IllegalStateException("Unexpected closure state");
        active = null;
        return true;
    }

    public synchronized boolean confirmedDeath(GuestSurfaceLeaseGate.Lease lease) {
        if (active != lease || lease == null || !gate.producerDied(lease)) return false;
        active = null;
        return true;
    }

    public synchronized boolean stop() throws Exception {
        var lease = gate.stop();
        if (lease == null) return true;
        return close(lease.generation);
    }

    private boolean matches(long generation) {
        return active != null && active.generation == generation;
    }

    public synchronized GuestSurfaceLeaseGate.State state() { return gate.state(); }
}
