package com.headswap.desk.virtualguest;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit LAB import UI; never launches the guest or changes host permissions. */
public final class GuestArm64ImportActivity extends Activity {
    private static final int PICK_IMAGE=714;
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private Button select,cancel,open;
    private TextView status;
    private ProgressBar progress;
    private boolean importing;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(24*getResources().getDisplayMetrics().density);
        root.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this);
        title.setText("DriveBridge • Android 17 LAB");
        title.setTextSize(23);
        root.addView(title);
        status=new TextView(this);
        status.setTextSize(16);
        root.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        root.addView(progress);
        select=new Button(this);
        select.setText("Select verified Android 17 ZIP");
        root.addView(select);
        cancel=new Button(this);
        cancel.setText("Cancel import");
        cancel.setVisibility(View.GONE);
        root.addView(cancel);
        open=new Button(this);
        open.setText("Open Android VM LAB");
        open.setEnabled(false);
        root.addView(open);
        open.setOnClickListener(v->startActivity(new Intent(this,GuestPhoneLabActivity.class)));
        setContentView(root);
        refresh();
        select.setOnClickListener(v->{
            if(importing)return;
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(pick,PICK_IMAGE);
        });
        cancel.setOnClickListener(v->{
            cancelled.set(true);
            cancel.setEnabled(false);
            status.setText("Cancelling import…");
        });
    }
    private boolean supported() {
        if(Build.SUPPORTED_ABIS.length==0 || !"arm64-v8a".equals(Build.SUPPORTED_ABIS[0]))
            return false;
        try {
            return java.util.Arrays.asList(getAssets().list("db-guest-firmware"))
                    .containsAll(java.util.List.of("QUBE_ARM_EFI.fd","QUBE_ARM_VARS.fd"));
        } catch(Exception e){return false;}
    }
    private boolean exists() {
        return java.nio.file.Files.exists(new File(getFilesDir(),"arm64-first-boot").toPath(),
                java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }
    private boolean phoneLabEnabled() {
        try{return Build.VERSION.SDK_INT==37 && android.os.Process.is64Bit() &&
                java.util.Arrays.asList(getAssets().list("")).contains("allow-phone-arm64-lab");}
        catch(Exception e){return false;}
    }
    @Override protected void onResume(){super.onResume();if(!importing)refresh();}
    private void refresh() {
        boolean ready=supported();
        boolean existing=exists();
        select.setEnabled(ready&&!existing&&!importing);
        open.setEnabled(ready&&existing&&!importing&&phoneLabEnabled());
        status.setText(!ready?"ARM64 LAB package with verified firmware required."
                :existing?"Guest storage already exists. Open the experimental VM LAB if enabled."
                :"Choose the original pinned LineageOS 24 ARM64 UTM ZIP. At least 5 GiB of free space is required. Import preserves verified files; only explicit LAB builds permit foreground phone execution.");
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=PICK_IMAGE||result!=RESULT_OK||data==null||data.getData()==null||
                importing||!supported()||exists())return;
        android.net.Uri uri=data.getData();
        importing=true;
        cancelled.set(false);
        select.setEnabled(false);
        cancel.setEnabled(true);
        cancel.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        status.setText("Verifying selected document…");
        android.content.Context app=getApplicationContext();
        new Thread(()->{
            String message;
            boolean success=false;
            try{
                GuestArm64Import.install(app,uri,cancelled,(phase,done,total)->runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||cancelled.get())return;
                    status.setText(phase);
                    progress.setProgress((int)(1000L*done/total));
                }));
                success=true;
                message="Verified guest storage committed. Open the VM LAB if enabled.";
            }catch(Exception failure){
                message=cancelled.get()?"Import cancelled. No existing guest overwritten."
                        :"Import failed: "+String.valueOf(failure.getMessage());
            }
            final String text=message;
            final boolean complete=success;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                importing=false;
                cancel.setVisibility(View.GONE);
                select.setEnabled(supported()&&!exists());
                open.setEnabled(complete&&supported()&&exists()&&phoneLabEnabled());
                progress.setProgress(complete?1000:0);
                status.setText(text);
            });
        },"db-arm64-import").start();
    }
    @Override protected void onDestroy() {
        cancelled.set(true);
        super.onDestroy();
    }
}
