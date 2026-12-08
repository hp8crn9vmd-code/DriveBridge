package com.headswap.desk.dex

import com.headswap.desk.dex.MusicResumeObservation.Stage
import kotlin.random.Random
private var checks=0
private fun verify(ok:Boolean,label:String){check(ok){label};checks++}
fun main(){
    val o=MusicResumeObservation()
    verify(o.takeChanged()==null,"initial")
    o.requested(100)
    verify(o.takeChanged()!!.stage==Stage.PAUSE_REQUESTED,"request")
    verify(o.takeChanged()==null,"no duplicate log")
    o.authorized(110)
    verify(o.authorizedAttempt()==null,"no premature authorization")
    o.acknowledged(120)
    verify(o.takeChanged()!!.pauseAckMs==20L,"ack")
    o.acknowledged(140)
    verify(o.takeChanged()==null,"duplicate ack ignored")
    o.authorized(200)
    val ticket=o.authorizedAttempt()!!
    verify(o.takeChanged()!!.authorizationMs==100L,"authorized")
    o.cancelPending()
    verify(o.authorizedAttempt()==ticket,"consume pending preserves authorization")
    o.playFinished(ticket+1,true,210,215)
    verify(o.takeChanged()==null,"foreign result")
    o.playFinished(ticket,true,210,215)
    verify(o.takeChanged()!!.let{it.stage==Stage.PLAY_RETURNED&&it.playCallMs==5L&&it.pauseAckMs==20L},"returned not playback")
    o.playFinished(ticket,false,210,220)
    verify(o.takeChanged()==null,"duplicate result")
    o.requested(300);o.cancelPending()
    verify(o.takeChanged()!!.stage==Stage.CANCELLED,"cancel")
    o.requested(400);o.acknowledged(399);o.authorized(400)
    verify(o.takeChanged()!!.let{it.pauseAckMs==null&&it.authorizationMs==0L},"invalid ack time")
    o.playFinished(o.authorizedAttempt(),false,400,399)
    verify(o.takeChanged()!!.let{it.stage==Stage.PLAY_THROWN&&it.playCallMs==null},"throw invalid clock")
    o.requested(500);o.acknowledged(500);o.authorized(500);o.playFinished(o.authorizedAttempt(),true,500,500)
    verify(o.takeChanged()!!.let{it.pauseAckMs==0L&&it.authorizationMs==0L&&it.playCallMs==0L},"zero measured")
    o.requested(-1);o.acknowledged(0);o.authorized(0)
    verify(o.takeChanged()!!.authorizationMs==null,"invalid origin")
    val p=DesktopMusicResumePolicy()
    val token=Any()
    fun state(s:DesktopMusicResumePolicy.State,item:String?="x")=DesktopMusicResumePolicy.Playback(token,item,s,10)
    verify(p.pause(state(DesktopMusicResumePolicy.State.PLAYING,null),0)&&p.observation.takeChanged()==null,"unknown item pause only")
    verify(p.pause(state(DesktopMusicResumePolicy.State.PLAYING),100),"policy pause")
    verify(p.takeResume(true,state(DesktopMusicResumePolicy.State.PAUSED),token,false,120)===token,"ack and authorize in same call")
    verify(p.observation.takeChanged()!!.let{it.stage==Stage.RESUME_AUTHORIZED&&it.pauseAckMs==20L&&it.authorizationMs==20L},"same-call ack retained")
    verify(!p.hasPending,"policy consumed")
    p.pause(state(DesktopMusicResumePolicy.State.PLAYING),200)
    verify(p.takeResume(false,state(DesktopMusicResumePolicy.State.PAUSED),token,false,250)==null,"not ready")
    verify(p.observation.takeChanged()!!.stage==Stage.PAUSE_ACKNOWLEDGED,"ack observed")
    p.observe(state(DesktopMusicResumePolicy.State.PAUSED,"changed"),token,false,260)
    verify(p.observation.takeChanged()!!.stage==Stage.CANCELLED&&!p.hasPending,"reject preserves policy")
    var comparisons=0
    repeat(100){seed->
        val rng=Random(seed);var now=0L
        val origReasons=mutableListOf<String>();val newReasons=mutableListOf<String>()
        val a=OriginalPolicy{origReasons+=it};val b=DesktopMusicResumePolicy{newReasons+=it}
        val tokens=listOf(Any(),Any());val items=listOf("a","b",null)
        repeat(500){
            now+=rng.nextLong(0,5000)
            val t=tokens.random(rng);val item=items.random(rng);val st=rng.nextInt(3);val pos=rng.nextLong(-1,5000)
            val aa=OriginalPolicy.Playback(t,item,OriginalPolicy.State.entries[st],pos)
            val bb=DesktopMusicResumePolicy.Playback(t,item,DesktopMusicResumePolicy.State.entries[st],pos)
            val sel=tokens.random(rng);val other=rng.nextBoolean();val ready=rng.nextBoolean()
            when(rng.nextInt(5)){
                0->check(a.pause(aa,now)==b.pause(bb,now))
                1-> {a.observe(aa,sel,other,now);b.observe(bb,sel,other,now)}
                2->check(a.takeResume(ready,aa,sel,other,now)===b.takeResume(ready,bb,sel,other,now))
                3->{a.cancel();b.cancel()}
                4->check(a.acceptsSelectionEvent(sel){sel}==b.acceptsSelectionEvent(sel){sel})
            }
            check(a.hasPending==b.hasPending&&a.acknowledged==b.acknowledged&&a.nextDeadlineDelay(now)==b.nextDeadlineDelay(now)&&origReasons==newReasons)
            comparisons++
        }
    }
    println("PASS $checks assertions; $comparisons original/candidate operations")
}
