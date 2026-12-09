package com.headswap.desk.virtualguest;

/**
 * Experimental guest/encoder ownership gate. No native VM is started here.
 * A single worker must serialize attach, detach, render and input operations.
 * Native attach and detach ACKs must refer to the exact issued lease.
 * Never reuse a Surface across generations without confirmed producer closure.
 */
public final class GuestSurfaceLeaseGate {
    public enum State { IDLE, ATTACHING, READY, RETIRING, STOPPED }
    public static final class Lease {
        public final long generation;
        private Lease(long generation) { this.generation = generation; }
    }
    private State state = State.IDLE;
    private Lease current;
    private long lastGeneration;
    private boolean stopRequested;
    private boolean projectionAllowed;

    public synchronized Lease begin(long generation) {
        if (state != State.IDLE || stopRequested || generation <= lastGeneration || generation <= 0)
            throw new IllegalStateException("Previous producer not closed or stale encoder generation");
        current = new Lease(generation);
        lastGeneration = generation;
        projectionAllowed = false;
        state = State.ATTACHING;
        return current;
    }

    public synchronized boolean attached(Lease lease) {
        if (lease == null || current != lease || state != State.ATTACHING || stopRequested) return false;
        state = State.READY;
        return true;
    }

    /** OEM pause/transport policy must explicitly allow projection. Defaults closed. */
    public synchronized boolean setProjectionAllowed(Lease lease, boolean allowed) {
        if (lease == null || current != lease || state != State.READY || stopRequested) return false;
        projectionAllowed = allowed;
        return true;
    }

    public synchronized boolean mayDeliver(Lease lease) {
        return lease != null && current == lease && state == State.READY && projectionAllowed && !stopRequested;
    }

    /** Immediately revoke display/input authority; keep the native lease until ACK. */
    public synchronized boolean retire(Lease lease) {
        if (lease == null || current != lease || (state != State.ATTACHING && state != State.READY)) return false;
        projectionAllowed = false;
        state = State.RETIRING;
        return true;
    }

    public synchronized boolean closed(Lease lease) {
        if (lease == null || current != lease || state != State.RETIRING) return false;
        current = null;
        state = stopRequested ? State.STOPPED : State.IDLE;
        return true;
    }

    /** Death confirmation for this exact producer only. Never infer closure from timeout. */
    public synchronized boolean producerDied(Lease lease) {
        if (lease == null || current != lease) return false;
        projectionAllowed = false;
        current = null;
        state = stopRequested ? State.STOPPED : State.IDLE;
        return true;
    }

    public synchronized Lease stop() {
        stopRequested = true;
        projectionAllowed = false;
        state = current == null ? State.STOPPED : State.RETIRING;
        return current;
    }

    public synchronized State state() { return state; }
}
