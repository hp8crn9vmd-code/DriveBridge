package com.headswap.desk.virtualguest;

public final class GuestSurfaceCoordinatorTest {
    static int n;
    static void check(boolean x) { if (!x) throw new AssertionError(); }
    static void pass(String x) { n++; System.out.println("PASS "+x); }
    static final class Fake implements GuestSurfaceCoordinator.Producer<String> {
        GuestSurfaceLeaseGate.Lease lease;
        boolean attach=true,detach=true,throwAttach;
        int touches;
        public boolean attach(GuestSurfaceLeaseGate.Lease l,String s) throws Exception {
            lease=l; if(throwAttach)throw new Exception("unknown attach"); return attach;
        }
        public boolean detach(GuestSurfaceLeaseGate.Lease l) { check(l==lease);return detach; }
        public void input(GuestSurfaceLeaseGate.Lease l,int a,int x,int y) { check(l==lease);touches++; }
    }
    public static void main(String[] args) throws Exception {
        Fake f=new Fake();var c=new GuestSurfaceCoordinator<>(f);
        check(c.attach(1,"surface1")&&!c.input(1,0,1,1));pass("attach is not projection permission");
        check(c.projection(1,true)&&c.input(1,0,1,1)&&f.touches==1);pass("current input delivered");
        check(c.projection(1,false)&&!c.input(1,0,1,1)&&f.touches==1);pass("paused input denied");
        f.detach=false;var old=f.lease;check(!c.close(1)&&!c.input(1,0,1,1));
        try{c.attach(2,"surface2");throw new AssertionError();}catch(IllegalStateException expected){}
        pass("unconfirmed detach prevents replacement");
        f.detach=true;check(c.close(1)&&c.attach(2,"surface2")&&!c.confirmedDeath(old));
        check(!c.input(1,0,1,1));pass("late callbacks rejected");
        check(c.stop()&&c.state()==GuestSurfaceLeaseGate.State.STOPPED);pass("terminal stop confirmed");
        Fake g=new Fake();g.throwAttach=true;var d=new GuestSurfaceCoordinator<>(g);
        try{d.attach(1,"surface");throw new AssertionError();}catch(Exception expected){}
        check(d.state()==GuestSurfaceLeaseGate.State.RETIRING&&!d.input(1,0,1,1));
        check(d.confirmedDeath(g.lease));pass("exception retains unknown producer until confirmed death");
        g.throwAttach=false;g.attach=false;check(!d.attach(2,"surface2")&&d.state()==GuestSurfaceLeaseGate.State.RETIRING);
        check(d.close(2));pass("negative attach requires explicit detach");
        System.out.println("GUEST_SURFACE_COORDINATOR_TESTS "+n+"/8");
    }
}
