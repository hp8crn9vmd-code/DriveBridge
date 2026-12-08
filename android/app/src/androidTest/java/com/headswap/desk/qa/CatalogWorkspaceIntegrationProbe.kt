package com.headswap.desk.qa

import android.app.Activity
import android.app.ActivityManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.os.*
import android.view.MotionEvent
import com.headswap.desk.CarLifeState
import com.headswap.desk.component.DesktopComponents
import com.headswap.desk.component.OfficialLauncher
import com.headswap.desk.dex.*
import com.headswap.desk.embed.EmbeddedSessionRegistry
import java.io.File
import java.util.concurrent.Executors

/** Disposable emulator, actual independently built Launcher and application, parent touch path. */
internal object CatalogWorkspaceIntegrationProbe {
    @JvmStatic fun run(test: Instrumentation, panelToken: String?) {
        val result=Bundle()
        var ui: UiAutomation?=null
        try {
            check(Build.HARDWARE in listOf("ranchu","goldfish"))
            val automation=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            ui=automation
            automation.adoptShellPermissionIdentity(DelegatedDesktopAccess.ADD_TRUSTED_DISPLAY,
                DelegatedDesktopAccess.ADD_ALWAYS_UNLOCKED_DISPLAY,DelegatedDesktopAccess.INJECT_EVENTS,
                DelegatedDesktopAccess.REAL_GET_TASKS,DelegatedDesktopAccess.MEDIA_CONTENT_CONTROL,
                ShellDisplayIme.PERMISSION,"android.permission.DUMP","android.permission.WAKE_LOCK")
            val context=test.targetContext
            val provider=checkNotNull(DesktopComponents.installed(context,ComponentName(OfficialLauncher.PACKAGE,OfficialLauncher.ACTIVITY)))
            check(OfficialLauncher.matches(provider) && DesktopComponents.select(context,provider))
            val fixture=ComponentName("com.drivebridge.qa.fixture","com.drivebridge.qa.fixture.LauncherSplitFixture")
            check(context.packageManager.getLaunchIntentForPackage(fixture.packageName)?.component==fixture)
            val uids=listOf(context.packageName,test.context.packageName,OfficialLauncher.PACKAGE,fixture.packageName)
                .map { context.packageManager.getPackageUid(it,0) }
            check(uids.all { it>=10000 } && uids.distinct().size==4)
            ShellPanelClient.connect(requireNotNull(panelToken))
            check(ShellPanelClient.isConnected)
            check(!ShellPanelClient.verifiesDisplayOwner(Int.MAX_VALUE))
            runScene(test,automation,fixture.packageName,result)
        } catch(error:Throwable) {
            result.putString("error",android.util.Log.getStackTraceString(error))
        } finally {
            DesktopComponents.clear(test.targetContext)
            DexState.displayId=-1; DexState.running=false; CarLifeState.running=false
            ShellPanelClient.close()
            ui?.dropShellPermissionIdentity()
        }
        test.finish(if(result.containsKey("error")) Activity.RESULT_CANCELED else Activity.RESULT_OK,result)
    }

    private data class Task(val display:Int,val task:Int)
    @Suppress("DEPRECATION")
    private fun task(context:Context,pkg:String):Task? =
        context.getSystemService(ActivityManager::class.java).getRunningTasks(100).filter {
            it.topActivity?.packageName==pkg
        }.mapNotNull {
            val id=FrameworkTaskIdentityReader.read(it)?.displayId ?: return@mapNotNull null
            Task(id,it.taskId)
        }.distinct().singleOrNull()?.takeIf { it.display>0 }

    private fun runScene(test:Instrumentation,ui:UiAutomation,pkg:String,result:Bundle) {
        val scene=VdmFunctionalProbe.Scene(test,ui)
        val owner=Any()
        val calls=Executors.newSingleThreadExecutor()
        try {
            scene.start(threeChildren=true, reuseAuthenticatedLegacyHelper=true)
            EmbeddedSessionRegistry.activate(owner,scene.remote,scene.parent,calls,DesktopModePolicy.ANDROID_DESKTOP,
                128,false,nativeLifetime=scene.gateway.nativeProducerLifetime ?: scene.remote.asBinder())
            DexState.displayId=scene.parent;DexState.running=true;CarLifeState.running=true
            val pixels=scene.frames.first()
            await(75000,"Auto-launched fixture and full visible app"){
                task(scene.context,pkg)!=null && task(scene.context,OfficialLauncher.PACKAGE)!=null &&
                    pixels.fixtureColorFraction()>.70 && controls(ui,"apps")!=null
            }
            val initial=checkNotNull(task(scene.context,pkg))
            val launcher=checkNotNull(task(scene.context,OfficialLauncher.PACKAGE))
            check(initial.display!=launcher.display && initial.display!=scene.parent)
            check(listOf(initial.display,launcher.display).all { it in DelegatedInputGateway.ownedDisplayIds() &&
                ShellPanelClient.verifiesDisplayOwner(it) })
            fun gesture(x:Float,y:Float,endX:Float=x,endY:Float=y){
                fun send(action:Int,px:Float,py:Float)=scene.remote.injectTouchPoints(action,0,intArrayOf(0),floatArrayOf(px),floatArrayOf(py))
                send(MotionEvent.ACTION_DOWN,x,y);SystemClock.sleep(80)
                if(x!=endX||y!=endY) for(i in 1..8){
                    send(MotionEvent.ACTION_MOVE,x+(endX-x)*i/8,y+(endY-y)*i/8);SystemClock.sleep(45)
                }
                send(MotionEvent.ACTION_UP,endX,endY)
            }
            fun sameTask()=task(scene.context,pkg)==initial && task(scene.context,OfficialLauncher.PACKAGE)==launcher
            val full=pixels.fixtureColorFraction()
            val apps=checkNotNull(controls(ui,"apps"))
            gesture(apps.first,apps.second)
            await(20000,"Catalog initial request and visible reduced app"){
                val fraction=pixels.fixtureColorFraction()
                confirmed(ui).contains(650) && controls(ui,"divider")!=null &&
                    fraction>.30 && fraction<full-.12 && sameTask()
            }
            val before=pixels.fixtureColorFraction()
            pixels.save(File(scene.context.filesDir,"qa-catalog-initial.png"))
            // The actual app must receive touch even while the adjacent drawer is visible.
            val point=checkNotNull(pixels.fixtureTouchPoint(false))
            gesture(point.first,point.second)
            await(12000,"App touch while catalog visible"){
                pixels.fixtureColorFraction(true)>.25 && sameTask()
            }
            val divider=checkNotNull(controls(ui,"divider"))
            gesture(divider.first,divider.second,divider.first-180f,divider.second)
            await(25000,"Divider drag confirmed and fixture resized with its state retained"){
                val fraction=pixels.fixtureColorFraction(true)
                confirmed(ui).any { it in 250..550 } && fraction>.15 && fraction<before-.07 && sameTask()
            }
            // The first drag above counts as operation 1. Alternate between
            // two distinct layouts using real parent-surface divider gestures.
            // Require a newly emitted confirmation, unchanged app/launcher task
            // and display identities, and retained touched color for every drag.
            val resizeMs=mutableListOf<Long>()
            var completed=1
            try {
                while(completed<100){
                    val history=confirmed(ui)
                    val previous=history.last()
                    val oldFraction=pixels.fixtureColorFraction(true)
                    val handle=checkNotNull(controls(ui,"divider"))
                    val direction=if(previous<550) 180f else -180f
                    val start=SystemClock.elapsedRealtime()
                    gesture(handle.first,handle.second,handle.first+direction,handle.second)
                    await(25000,"Resize ${completed+1} confirmation, identity and state"){
                        val now=confirmed(ui)
                        val fraction=pixels.fixtureColorFraction(true)
                        now.size>history.size && kotlin.math.abs(now.last()-previous)>=50 &&
                            fraction>.15 && kotlin.math.abs(fraction-oldFraction)>.035 && sameTask()
                    }
                    resizeMs.add(SystemClock.elapsedRealtime()-start)
                    completed++
                    result.putInt("catalogResizeOperations",completed)
                    check(initial.display in DelegatedInputGateway.ownedDisplayIds() &&
                        launcher.display in DelegatedInputGateway.ownedDisplayIds())
                    if(completed%10==0) android.util.Log.i("DriveBridgeResizeQA","completed=$completed")
                }
            } finally {
                result.putInt("catalogResizeOperations",completed)
                result.putString("catalogResizeFollowupMs",resizeMs.joinToString(","))
            }
            check(completed==100 && resizeMs.size==99)
            result.putBoolean("catalogResize100IdentityStateRetained",true)
            val after=pixels.fixtureColorFraction(true)
            pixels.save(File(scene.context.filesDir,"qa-catalog-resized.png"))
            val secondPoint=checkNotNull(pixels.fixtureTouchPoint(true))
            gesture(secondPoint.first,secondPoint.second)
            await(12000,"App touch after resize"){
                pixels.fixtureColorFraction()>.15 && pixels.fixtureColorFraction(true)<.03 && sameTask()
            }
            check(!shell(ui,"logcat -d -s DriveBridgeWorkspace:I").contains("fallback;"))
            var samples=0
            repeat(20){
                check(sameTask() && pixels.fixtureColorFraction()>.15)
                samples++;SystemClock.sleep(500)
            }
            result.putBoolean("catalogRealParentTouch",true)
            result.putBoolean("catalogStateRetainedAfterResize",true)
            result.putBoolean("catalogSameTaskAndDisplay",true)
            result.putDouble("catalogFullFraction",full)
            result.putDouble("catalogBeforeFraction",before)
            result.putDouble("catalogAfterFraction",after)
            result.putInt("catalogStabilitySamples",samples)
            result.putString("scope","Emulator actual app plus drawer; not physical CarLife or continuous frame-by-frame resize")
        } catch(failure:Throwable) {
            runCatching { scene.frames.firstOrNull()?.save(File(scene.context.filesDir,"qa-catalog-failure.png")) }
            throw failure
        } finally {
            EmbeddedSessionRegistry.deactivate(owner)
            try { scene.close() } finally {
                EmbeddedSessionRegistry.producerStopped(owner)
                calls.shutdownNow()
                DexState.displayId=-1;DexState.running=false;CarLifeState.running=false
            }
        }
    }

    private fun controls(ui:UiAutomation,name:String):Pair<Float,Float>? {
        val pattern=Regex("""$name; x=(\d+); y=(\d+); w=(\d+); h=(\d+)""")
        val m=pattern.findAll(shell(ui,"logcat -d -s DriveBridgeCatalogQA:I")).lastOrNull() ?: return null
        val (x,y,w,h)=m.groupValues.drop(1).map(String::toInt)
        if(w<=0||h<=0||x !in 0 until w||y !in 0 until h)return null
        return x*1280f/w to y*720f/h
    }
    private fun confirmed(ui:UiAutomation):List<Int> =
        Regex("""catalog-confirmed; edge=2; ratio=(\d+);""").findAll(shell(ui,"logcat -d -s DriveBridgeWorkspace:I"))
            .map { it.groupValues[1].toInt() }.toList()
    private fun shell(ui:UiAutomation,command:String):String =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }
    private fun await(ms:Long,label:String,condition:()->Boolean){
        val until=SystemClock.elapsedRealtime()+ms
        while(!condition()){check(SystemClock.elapsedRealtime()<until){label};SystemClock.sleep(400)}
    }
}
