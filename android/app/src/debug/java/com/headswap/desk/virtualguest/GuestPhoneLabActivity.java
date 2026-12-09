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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        status=new TextView(this);
        status.setText("Parked LAB only. Native phone boot is experimental; no car connection or background execution.");
        root.addView(status);
        image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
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
    private void requestStop() {
        stop.set(true);
        if(running){halt.setEnabled(false);status.setText("Stopping native VM; preserving checkpoint if cleanup succeeds…");}
    }
    @Override protected void onStop(){requestStop();super.onStop();}
    @Override protected void onDestroy(){requestStop();super.onDestroy();}
    private void say(String text){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())status.setText(text);});}
    private void show(Bitmap frame){
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing()||stop.get())frame.recycle();
            else image.setImageBitmap(frame);
        });
    }
    private void launch() {
        if(!allowed()||running||!SESSION.compareAndSet(false,true))return;
        stop.set(false);running=true;
        start.setEnabled(false);halt.setEnabled(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final Context app=getApplicationContext();
        new Thread(()->{
            String result;
            try{result=observe(app);}
            catch(Throwable error){result="LAB stopped: "+error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage());}
            finally{SESSION.set(false);}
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
            return new JSONObject(line);
        }
        Object command(String name)throws Exception{
            int request=++id;
            output.write(new JSONObject().put("execute",name).put("id",request).toString()+"\r\n");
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
            try(LocalSocket closeSocket=connected; Qmp qmp=new Qmp(closeSocket)){
                qmp.command("qmp_capabilities");
                try{
                    JSONObject v=qmp.object("query-version").getJSONObject("qemu");
                    require(v.getInt("major")==11 && v.getInt("minor")==1 && v.getInt("micro")==3,"Unexpected QEMU version");
                    JSONObject state=qmp.object("query-status");
                    require(!state.getBoolean("running") && "prelaunch".equals(state.getString("status")),"Guest not paused before verification");
                    require(qmp.object("query-memory-size-summary").getLong("base-memory")==2147483648L &&
                        ((JSONArray)qmp.command("query-cpus-fast")).length()==2,"Guest resource readback mismatch");
                    if(!stop.get()){
                        qmp.command("cont");
                        require(qmp.object("query-status").getBoolean("running"),"Guest did not enter running state");
                        say("Native VM running (2 GiB / 2 vCPUs). Preview only; Android boot not verified.");
                        int generation=0;
                        // Bound one foreground session to 20 minutes. Do not infer Android
                        // readiness from an animation or an active QMP connection.
                        long until=SystemClock.elapsedRealtime()+1200000L;
                        while(!stop.get() && SystemClock.elapsedRealtime()<until && binder.isBinderAlive()){
                            require(qmp.object("query-status").getBoolean("running"),"Guest no longer running");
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
                                generation=frame[0];show(bitmap);
                            }
                            SystemClock.sleep(1000);
                        }
                    }
                }finally{
                    if(binder.isBinderAlive())qmp.command("quit");
                }
            }
            require(died.await(180,TimeUnit.SECONDS),"Native checkpoint timeout");
            require(java.nio.file.Files.readString(new File(runtime,"native-clean-return.txt").toPath()).equals("VM shutdown\n") &&
                java.nio.file.Files.readString(journal.toPath()).startsWith("DRIVEBRIDGE_ARM64_STORAGE_V1\nNATIVE_RETURN\n"),
                "Native return/checkpoint not established");
            return "Native engine stopped; storage checkpoint recorded. Android shutdown and app data persistence are not verified.";
        }finally{app.unbindService(connection);}
    }
}
