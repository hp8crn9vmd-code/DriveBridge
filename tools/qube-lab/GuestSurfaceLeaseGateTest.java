package com.headswap.desk.virtualguest;

public final class GuestSurfaceLeaseGateTest {
    private static int passed;
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    private static void refuses(Runnable r) {
        try { r.run(); } catch (IllegalStateException expected) { return; }
        throw new AssertionError("Expected refusal");
    }
    private static void pass(String name) { passed++; System.out.println("PASS " + name); }
    public static void main(String[] args) {
        GuestSurfaceLeaseGate gate = new GuestSurfaceLeaseGate();
        var a = gate.begin(1);
        check(!gate.mayDeliver(a)); pass("no delivery before producer ACK");
        check(gate.attached(a) && !gate.mayDeliver(a)); pass("projection denied by default");
        check(gate.setProjectionAllowed(a,true) && gate.mayDeliver(a)); pass("active lease can deliver");
        check(gate.setProjectionAllowed(a,false) && !gate.mayDeliver(a)); pass("OEM pause revokes delivery");
        check(gate.retire(a) && !gate.mayDeliver(a)); refuses(()->gate.begin(2));
        pass("no new encoder until native closure");
        check(!gate.attached(a) && gate.closed(a)); var b=gate.begin(2);
        check(!gate.mayDeliver(a) && !gate.closed(a) && !gate.producerDied(a));
        pass("late callbacks cannot affect successor");
        check(gate.attached(b) && gate.setProjectionAllowed(b,true));
        check(gate.stop()==b && !gate.mayDeliver(b));
        refuses(()->gate.begin(3)); pass("stop revokes input before release");
        check(gate.closed(b) && gate.state()==GuestSurfaceLeaseGate.State.STOPPED);
        refuses(()->gate.begin(3)); pass("terminal stop cannot restart");
        GuestSurfaceLeaseGate next=new GuestSurfaceLeaseGate();
        var c=next.begin(10); check(next.producerDied(c));
        refuses(()->next.begin(10)); pass("generation cannot be reused after death");
        var d=next.begin(11); check(!next.producerDied(c) && next.attached(d));
        check(next.producerDied(d) && next.state()==GuestSurfaceLeaseGate.State.IDLE);
        pass("only current producer death releases ownership");
        System.out.println("GUEST_SURFACE_LEASE_TESTS "+passed+"/10");
    }
}
