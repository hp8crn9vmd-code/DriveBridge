package com.headswap.desk.virtualguest;

/**
 * Synchronous, single-owner worker contract for an experimental VM frame producer.
 * S is the real encoder Surface in Android; JVM tests use a plain token.
 * The native producer must acknowledge detachment only after it can no longer write.
 * Producer methods must be bounded, execute on the owner worker, and must not wait for callbacks on other threads.
 * Exact synchronous death callbacks are supported; a reentrant stop revokes authority but may need retry.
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
    // Reject reentrant producer operations while allowing exact death callbacks.
    private boolean invokingProducer;

    public GuestSurfaceCoordinator(Producer<S> producer) {
        this.producer = java.util.Objects.requireNonNull(producer);
    }

    public synchronized boolean attach(long generation, S surface) throws Exception {
        java.util.Objects.requireNonNull(surface);
        if (invokingProducer) throw new IllegalStateException("Producer callback still unwinding");
        var lease = gate.begin(generation);
        active = lease;
        invokingProducer = true;
        try {
            if (producer.attach(lease, surface) && active == lease && gate.attached(lease)) return true;
        } catch (Exception failure) {
            gate.retire(lease);
            throw failure;
        } finally {
            invokingProducer = false;
        }
        gate.retire(lease);
        return false; // Attachment outcome unknown: retain ownership until detach/death ACK.
    }

    public synchronized boolean projection(long generation, boolean allowed) {
        return matches(generation) && gate.setProjectionAllowed(active, allowed);
    }
    public synchronized boolean input(long generation, int action, int x, int y) throws Exception {
        if (invokingProducer || !matches(generation) || !gate.mayDeliver(active)) return false;
        var lease = active;
        invokingProducer = true;
        try {
            producer.input(lease, action, x, y);
            return active == lease && gate.mayDeliver(lease);
        } finally {
            invokingProducer = false;
        }
    }

    public synchronized boolean close(long generation) throws Exception {
        if (!matches(generation)) return false;
        var lease = active;
        gate.retire(lease); // revoke authority even for reentrant close requests
        if (invokingProducer) return false; // caller must retry after the native call unwinds
        invokingProducer = true;
        try {
            boolean closed = producer.detach(lease);
            // The exact death callback can run synchronously inside detach.
            if (active != lease) return active == null;
            if (!closed) return false;
            if (!gate.closed(lease)) throw new IllegalStateException("Unexpected closure state");
            active = null;
            return true;
        } catch (Exception failure) {
            if (active == null) return true; // exact confirmed death, not timeout
            throw failure;
        } finally {
            invokingProducer = false;
        }
    }

    public synchronized boolean confirmedDeath(GuestSurfaceLeaseGate.Lease lease) {
        if (active != lease || lease == null || !gate.producerDied(lease)) return false;
        active = null;
        return true;
    }

    public synchronized boolean stop() throws Exception {
        var lease = gate.stop();
        if (lease == null) return !invokingProducer;
        return close(lease.generation);
    }

    private boolean matches(long generation) {
        return active != null && active.generation == generation;
    }

    public synchronized GuestSurfaceLeaseGate.State state() { return gate.state(); }
}
