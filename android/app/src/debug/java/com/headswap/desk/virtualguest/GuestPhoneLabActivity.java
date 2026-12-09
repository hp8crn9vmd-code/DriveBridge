package com.headswap.desk.virtualguest;

import android.app.Activity;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;

/** Parked, foreground-only experimental phone VM preview. No car transport. */
public final class GuestPhoneLabActivity extends Activity {
    private static final String DESCRIPTOR="com.drivebridge.lab.IGuestProcess.v1";
    private static final AtomicBoolean SESSION=new AtomicBoolean();
    private final AtomicBoolean stop=new AtomicBoolean();
    private TextView status;
    private ImageView image;
    private Button start,halt;
    private boolean running;
    private final AtomicReference<Tap> pendingTap=new AtomicReference<>();
    private final AtomicBoolean inputReady=new AtomicBoolean();
    private int displayedGeneration, downGeneration;
    private float downX,downY;
    private static final class Tap {
        final int generation,x,y;
        final long time;
        Tap(int generation,int x,int y){this.generation=generation;this.x=x;this.y=y;time=SystemClock.elapsedRealtime();}
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        status=new TextView(this);
        status.setText("Parked LAB only. Native phone boot is experimental; no car connection or background execution.");
        root.addView(status);
        image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setOnTouchListener((v,event)->handleTap(event));
        root.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        start=new Button(this);
        start.setText("Start / reopen Android 17 LAB");
        root.addView(start);
        halt=new Button(this);
        halt.setText("Stop VM engine");
        halt.setEnabled(false);
        root.addView(halt);
        setContentView(root);
        start.setEnabled(allowed());
        start.setOnClickListener(v->new android.app.AlertDialog.Builder(this)
            .setTitle("Experimental VM")
            .setMessage("Start only while parked. Leaving this screen stops the VM engine. Native cleanup is not an orderly Android shutdown; interrupted storage may require recovery.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Start", (d,w)->launch()).show());
        halt.setOnClickListener(v->requestStop());
    }
    private boolean allowed() {
        try {
            return Build.VERSION.SDK_INT==37 && android.os.Process.is64Bit() &&
                Build.SUPPORTED_ABIS.length>0 && "arm64-v8a".equals(Build.SUPPORTED_ABIS[0]) &&
                (getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0 &&
                java.util.Arrays.asList(getAssets().list("")).contains("allow-phone-arm64-lab");
        } catch(Exception e){return false;}
    }
    /** A deliberate single-finger tap, not a gesture recognizer or automated setup action. */
    private boolean handleTap(android.view.MotionEvent event) {
        if(!inputReady.get()||stop.get()||displayedGeneration==0)return false;
        int action=event.getActionMasked();
        if(action==android.view.MotionEvent.ACTION_DOWN){
            downGeneration=displayedGeneration;downX=event.getX();downY=event.getY();
            return true;
        }
        if(action==android.view.MotionEvent.ACTION_CANCEL||
                action==android.view.MotionEvent.ACTION_POINTER_DOWN){
            downGeneration=0;return true;
        }
        if(action==android.view.MotionEvent.ACTION_UP){
            int g=downGeneration;downGeneration=0;
            float slop=android.view.ViewConfiguration.get(this).getScaledTouchSlop();
            if(g==0||g!=displayedGeneration||Math.abs(event.getX()-downX)>slop||
                    Math.abs(event.getY()-downY)>slop)return true;
            android.graphics.drawable.Drawable drawable=image.getDrawable();
            if(drawable==null)return true;
            android.graphics.Matrix inverse=new android.graphics.Matrix();
            if(!image.getImageMatrix().invert(inverse))return true;
            float[] point={event.getX()-image.getPaddingLeft(),event.getY()-image.getPaddingTop()};
            inverse.mapPoints(point);
            android.graphics.Rect bounds=drawable.getBounds();
            if(bounds.width()<2||bounds.height()<2||point[0]<bounds.left||point[0]>=bounds.right||
                    point[1]<bounds.top||point[1]>=bounds.bottom)return true;
            int x=Math.min(32767,Math.round((point[0]-bounds.left)*32767f/(bounds.width()-1)));
            int y=Math.min(32767,Math.round((point[1]-bounds.top)*32767f/(bounds.height()-1)));
            pendingTap.compareAndSet(null,new Tap(g,x,y));
            return true;
        }
        return true;
    }
    private void requestStop() {
        stop.set(true);
        inputReady.set(false);
        pendingTap.set(null);
        downGeneration=0;
        if(running){halt.setEnabled(false);status.setText("Stopping native VM; preserving checkpoint if cleanup succeeds…");}
    }
    @Override protected void onStop(){requestStop();super.onStop();}
    @Override protected void onDestroy(){requestStop();super.onDestroy();}
    private void say(String text){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())status.setText(text);});}
    private void show(Bitmap frame,int generation){
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing()||stop.get())frame.recycle();
            else { image.setImageBitmap(frame);displayedGeneration=generation; }
        });
    }
    private void launch() {
        if(!allowed()||running||!SESSION.compareAndSet(false,true))return;
        stop.set(false);running=true;
        pendingTap.set(null);inputReady.set(false);displayedGeneration=0;downGeneration=0;
        start.setEnabled(false);halt.setEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final Context app=getApplicationContext();
        new Thread(()->{
            String result;
            try{result=observe(app);}
            catch(Throwable error){result="LAB stopped: "+error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage());}
            finally{inputReady.set(false);pendingTap.set(null);SESSION.set(false);}
            final String message=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                running=false;start.setEnabled(allowed());halt.setEnabled(false);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                status.setText(message);
            });
        },"db-phone-arm64-lab").start();
    }
    private static void require(boolean ok,String reason)throws IOException{if(!ok)throw new IOException(reason);}
    private interface Decoder<T>{T read(Parcel reply)throws Exception;}
    private static <T>T call(IBinder binder,int offset,Decoder<T> reader)throws Exception{
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        try{
            data.writeInterfaceToken(DESCRIPTOR);
            require(binder.transact(IBinder.FIRST_CALL_TRANSACTION+offset,data,reply,0),"Worker command rejected");
            reply.readException();
            T value=reader.read(reply);
            reply.enforceNoDataAvail();
            return value;
        }finally{data.recycle();reply.recycle();}
    }
    private static final class Qmp implements Closeable {
        private final LocalSocket socket;
        private final BufferedReader input;
        private final BufferedWriter output;
        private int id;
        private boolean guestShutdownEvent;
        Qmp(LocalSocket s)throws Exception{
            socket=s;
            s.setSoTimeout(15000);
            input=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.UTF_8));
            output=new BufferedWriter(new OutputStreamWriter(s.getOutputStream(),StandardCharsets.UTF_8));
            require(receive().has("QMP"),"Missing QMP greeting");
        }
        private JSONObject receive()throws Exception{
            String line=input.readLine();
            require(line!=null && line.length()<=65536,"Invalid QMP response");
            JSONObject message=new JSONObject(line);
            if("SHUTDOWN".equals(message.optString("event"))){
                JSONObject data=message.optJSONObject("data");
                if(data!=null && data.optBoolean("guest") &&
                    "guest-shutdown".equals(data.optString("reason"))) guestShutdownEvent=true;
            }
            return message;
        }
        Object command(String name)throws Exception{return command(name,null);}
        Object command(String name,JSONObject arguments)throws Exception{
            int request=++id;
            JSONObject packet=new JSONObject().put("execute",name).put("id",request);
            if(arguments!=null)packet.put("arguments",arguments);
            output.write(packet.toString()+"\r\n");
            output.flush();
            for(int i=0;i<100;i++){
                JSONObject message=receive();
                if(message.optInt("id",-1)==request){
                    require(!message.has("error"),"QMP "+name+": "+message.optString("error"));
                    return message.get("return");
                }
            }
            throw new IOException("QMP reply missing: "+name);
        }
        JSONObject object(String name)throws Exception{return (JSONObject)command(name);}
        private void verifyAbsolutePointer()throws Exception{
            JSONArray mice=(JSONArray)command("query-mice");
            JSONObject tablet=null;
            int absolute=0,current=0;
            for(int i=0;i<mice.length();i++){
                JSONObject item=mice.getJSONObject(i);
                if(item.optBoolean("absolute")){absolute++;tablet=item;}
                if(item.optBoolean("current"))current++;
            }
            require(absolute==1 && tablet!=null,"No unique absolute guest pointer");
            if(!tablet.optBoolean("current")){
                int index=tablet.getInt("index");
                require(index>=0,"Invalid tablet index");
                command("human-monitor-command",new JSONObject().put("command-line","mouse_set "+index));
                JSONArray after=(JSONArray)command("query-mice");
                int active=0;boolean selected=false;
                for(int i=0;i<after.length();i++){
                    JSONObject item=after.getJSONObject(i);
                    if(item.optBoolean("current")){
                        active++;
                        selected=item.optBoolean("absolute")&&item.optInt("index",-1)==index;
                    }
                }
                require(active==1&&selected,"Absolute guest pointer selection unverified");
            }else require(current==1,"Ambiguous active guest pointer");
        }
        void tap(Tap tap)throws Exception{
            verifyAbsolutePointer();
            require(tap.x>=0&&tap.x<=32767&&tap.y>=0&&tap.y<=32767,"Invalid guest pointer");
            JSONArray axes=new JSONArray();
            axes.put(new JSONObject().put("type","abs").put("data",new JSONObject().put("axis","x").put("value",tap.x)));
            axes.put(new JSONObject().put("type","abs").put("data",new JSONObject().put("axis","y").put("value",tap.y)));
            command("input-send-event",new JSONObject().put("events",axes));
            SystemClock.sleep(150);
            // Attempt release even if the down response is lost.
            try{
                button(true);SystemClock.sleep(150);
            }finally{button(false);}
        }
        private void button(boolean down)throws Exception{
            JSONObject data=new JSONObject().put("button","left").put("down",down);
            command("input-send-event",new JSONObject().put("events",
                    new JSONArray().put(new JSONObject().put("type","btn").put("data",data))));
        }
        /**
         * Prefer a guest power request. The guest may ignore it; in that case
         * a bounded fallback only stops QEMU, and must not be reported as an
         * orderly Android shutdown. All commands stay on the session thread.
         */
        String finish(IBinder worker,boolean guestStarted)throws Exception{
            if(!worker.isBinderAlive())return guestShutdownEvent?"GUEST_SHUTDOWN_EVENT":"WORKER_EXIT_WITHOUT_GUEST_SHUTDOWN_EVENT";
            if(guestStarted){
                try{
                    command("system_powerdown");
                    long until=SystemClock.elapsedRealtime()+30000L;
                    while(!guestShutdownEvent && worker.isBinderAlive() &&
                            SystemClock.elapsedRealtime()<until){
                        JSONObject state=object("query-status");
                        if("shutdown".equals(state.optString("status")))break;
                        SystemClock.sleep(1000);
                    }
                }catch(Exception ignored){
                    // An exiting QEMU may close its socket before the final
                    // command reply. Native return is checked independently.
                }
            }
            if(guestShutdownEvent)return "GUEST_SHUTDOWN_EVENT";
            if(!worker.isBinderAlive())return "WORKER_EXIT_WITHOUT_GUEST_SHUTDOWN_EVENT";
            try{
                command("quit");
                return guestStarted?"POWERDOWN_NOT_CONFIRMED_NATIVE_QUIT":"PRELAUNCH_NATIVE_QUIT";
            }catch(Exception failure){
                // Do not claim the fallback succeeded if the reply was lost.
                return guestShutdownEvent?"GUEST_SHUTDOWN_EVENT":"NATIVE_STOP_ACK_NOT_OBSERVED";
            }
        }
        @Override public void close()throws IOException{socket.close();}
    }
    private String observe(Context app)throws Exception{
        File files=new File(app.getFilesDir(),"arm64-first-boot").getCanonicalFile();
        require(files.isDirectory(),"Import a verified Android image first");
        File journal=new File(files,"vm-lifecycle.txt");
        boolean resume=java.nio.file.Files.exists(journal.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS);
        if(resume){
            require(java.nio.file.Files.isRegularFile(journal.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && journal.length()<=1024,"Invalid storage lifecycle");
            require(java.nio.file.Files.readString(journal.toPath()).startsWith("DRIVEBRIDGE_ARM64_STORAGE_V1\nNATIVE_RETURN\n"),
                "Storage interrupted or diagnostic; recovery required. No automatic reset.");
        }
        CountDownLatch ready=new CountDownLatch(1),died=new CountDownLatch(1);
        AtomicReference<IBinder> worker=new AtomicReference<>();
        ServiceConnection connection=new ServiceConnection(){
            @Override public void onServiceConnected(ComponentName n,IBinder b){worker.set(b);ready.countDown();}
            @Override public void onServiceDisconnected(ComponentName n){died.countDown();}
            @Override public void onBindingDied(ComponentName n){died.countDown();ready.countDown();}
            @Override public void onNullBinding(ComponentName n){ready.countDown();}
        };
        boolean bound=app.bindService(new Intent(app,GuestProcessLabService.class),connection,Context.BIND_AUTO_CREATE);
        require(bound,"Cannot bind private VM worker");
        try{
            require(ready.await(15,TimeUnit.SECONDS),"Worker bind timeout");
            IBinder binder=worker.get();
            require(binder!=null && binder.isBinderAlive(),"Worker unavailable");
            int pid=call(binder,0,r->{
                int p=r.readInt(),uid=r.readInt();String name=r.readString();
                require(p!=android.os.Process.myPid() && uid==android.os.Process.myUid() &&
                    (app.getPackageName()+":guest_vm_lab").equals(name),"Unexpected worker identity");
                return p;
            });
            binder.linkToDeath(died::countDown,0);
            if(stop.get())return "Cancelled before VM start";
            String socketPath=call(binder,resume?9:8,Parcel::readString);
            require(socketPath!=null,"No private control endpoint");
            File endpoint=new File(socketPath);
            File runtime=endpoint.getCanonicalFile().getParentFile();
            require(runtime!=null && app.getCacheDir().getCanonicalFile().equals(runtime.getParentFile()) &&
                runtime.getName().matches("arm64-(phone|resume)-[0-9a-f-]{12}") &&
                endpoint.getCanonicalPath().equals(new File(runtime,"qmp.sock").getPath()),"Unexpected runtime path");
            say("Starting native ARM64 worker "+pid+"; verifying QMP…");
            LocalSocket connected=null;
            long deadline=SystemClock.elapsedRealtime()+180000L;
            while(SystemClock.elapsedRealtime()<deadline && binder.isBinderAlive()){
                LocalSocket candidate=new LocalSocket();
                try{
                    candidate.connect(new LocalSocketAddress(socketPath,LocalSocketAddress.Namespace.FILESYSTEM));
                    connected=candidate;break;
                }catch(IOException e){candidate.close();SystemClock.sleep(300);}
            }
            require(connected!=null,"Native control endpoint did not become ready");
            String stopMode="STOP_NOT_REQUESTED";
            try(LocalSocket closeSocket=connected; Qmp qmp=new Qmp(closeSocket)){
                qmp.command("qmp_capabilities");
                boolean guestStarted=false;
                try{
                    JSONObject v=qmp.object("query-version").getJSONObject("qemu");
                    require(v.getInt("major")==11 && v.getInt("minor")==1 && v.getInt("micro")==3,"Unexpected QEMU version");
                    JSONObject state=qmp.object("query-status");
                    require(!state.getBoolean("running") && "prelaunch".equals(state.getString("status")),"Guest not paused before verification");
                    require(qmp.object("query-memory-size-summary").getLong("base-memory")==2147483648L &&
                        ((JSONArray)qmp.command("query-cpus-fast")).length()==2,"Guest resource readback mismatch");
                    if(!stop.get()){
                        qmp.command("cont");
                        guestStarted=true;
                        require(qmp.object("query-status").getBoolean("running"),"Guest did not enter running state");
                        say("Native VM running (2 GiB / 2 vCPUs). Preview only; Android boot not verified.");
                        int generation=0;
                        // Keep the phone observation bounded, but don't stop a
                        // late-booting guest just as its framework becomes ready.
                        // First boot writes UART in the private disk directory;
                        // resumed boots write a fresh UART in their runtime.
                        File uart=new File(resume?runtime:files,"guest-uart.log");
                        long started=SystemClock.elapsedRealtime();
                        long until=started+1200000L;
                        long offset=0L;
                        String trailing="";
                        boolean bootActionSeen=false;
                        java.util.regex.Pattern bootAction=java.util.regex.Pattern.compile(
                            "^\\[\\s*\\d+(?:\\.\\d+)?\\].*init: processing action \\(sys\\.boot_completed=1\\) from ");

                        while(!stop.get() && SystemClock.elapsedRealtime()<until && binder.isBinderAlive()){
                            require(qmp.object("query-status").getBoolean("running"),"Guest no longer running");
                            if(!bootActionSeen && uart.isFile()){
                                try(RandomAccessFile log=new RandomAccessFile(uart,"r")){
                                    require(log.length()>=offset,"Guest UART unexpectedly truncated");
                                    log.seek(offset);
                                    int count=(int)Math.min(1024L*1024,log.length()-offset);
                                    if(count>0){
                                        byte[] chunk=new byte[count];log.readFully(chunk);offset+=count;
                                        String[] lines=(trailing+new String(chunk,StandardCharsets.UTF_8)).split("\\n",-1);
                                        trailing=lines[lines.length-1];
                                        if(trailing.length()>4096)trailing=trailing.substring(trailing.length()-4096);
                                        for(int line=0;line<lines.length-1;line++){
                                            if(bootAction.matcher(lines[line]).find()){
                                                bootActionSeen=true;
                                                until=Math.min(started+2100000L,Math.max(until,SystemClock.elapsedRealtime()+600000L));
                                                say("Android boot action observed. Continuing bounded preview; usable Home not verified.");
                                                break;
                                            }
                                        }
                                    }
                                }
                            }
                            Tap tap=pendingTap.getAndSet(null);
                            if(tap!=null && tap.generation==generation &&
                                    SystemClock.elapsedRealtime()-tap.time<=2000 && !stop.get()){
                                qmp.tap(tap);
                                say("Tap accepted by native QMP; Android delivery is not independently verified.");
                            }
                            int[] frame=call(binder,5,r->{
                                int g=r.readInt();
                                return g==0?new int[]{0,0,0}:new int[]{g,r.readInt(),r.readInt()};
                            });
                            if(frame[0]!=0 && frame[0]!=generation){
                                File png=new File(runtime,"guest-frame.png");
                                require(frame[1]>0 && frame[1]<=2048 && frame[2]>0 && frame[2]<=2048 &&
                                    png.length()>0 && png.length()<=20L*1024*1024,"Invalid native frame");
                                Bitmap bitmap=BitmapFactory.decodeFile(png.getPath());
                                require(bitmap!=null,"Native frame decode failed");
                                if(bitmap.getWidth()!=frame[1] || bitmap.getHeight()!=frame[2]){
                                    bitmap.recycle();throw new IOException("Native frame dimensions mismatch");
                                }
                                generation=frame[0];show(bitmap,generation);inputReady.set(true);
                            }
                            SystemClock.sleep(1000);
                        }
                    }
                }finally{
                    inputReady.set(false);
                    pendingTap.set(null);
                    say("Requesting guest shutdown before native cleanup…");
                    stopMode=qmp.finish(binder,guestStarted);
                    try{
                        java.nio.file.Files.writeString(new File(runtime,"phone-stop-evidence.json").toPath(),
                            new JSONObject().put("stopMode",stopMode)
                                .put("guestShutdownEventObserved","GUEST_SHUTDOWN_EVENT".equals(stopMode))
                                .put("androidAppDataPersistenceVerified",false).toString()+"\n",
                            java.nio.file.StandardOpenOption.CREATE_NEW);
                    }catch(Exception evidenceFailure){
                        android.util.Log.w("GuestPhoneLab","Cannot record shutdown evidence",evidenceFailure);
                    }
                }
            }
            require(died.await(180,TimeUnit.SECONDS),"Native checkpoint timeout");
            require(java.nio.file.Files.readString(new File(runtime,"native-clean-return.txt").toPath()).equals("VM shutdown\n") &&
                java.nio.file.Files.readString(journal.toPath()).startsWith("DRIVEBRIDGE_ARM64_STORAGE_V1\nNATIVE_RETURN\n"),
                "Native return/checkpoint not established");
            return "Native checkpoint recorded. "+stopMode+". Android app data persistence is not verified.";
        }finally{app.unbindService(connection);}
    }
}
