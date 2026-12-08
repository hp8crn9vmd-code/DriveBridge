package com.headswap.desk.dex
import kotlin.random.Random
fun main() {
    val rng=Random(902)
    var reports=0
    val old=BaselineDiagnostics("equivalence")
    val next=DesktopInputDiagnostics("equivalence")
    fun equal(a:String?, b:String?) { check(a==b) { "$a != $b" }; if(a!=null) reports++ }
    for (generation in 1L..200L) {
        equal(old.begin(generation),next.begin(generation))
        val n=when((generation%5).toInt()){0->8193;1->1;2->19;3->20;else->rng.nextInt(21,4097)}
        repeat(n){i ->
            val start=i*100_000L
            val wait=rng.nextLong(0,10_000_000)
            val work=rng.nextLong(0,10_000_000)
            val finish=if(generation%7==0L && i%11==0) start-1 else start+wait+work
            val depth=rng.nextInt(-1,129); val ok=i%17!=0
            equal(old.completed(generation,start,start+wait,finish,depth,ok),next.completed(generation,start,start+wait,finish,depth,ok))
        }
        equal(old.retire(generation),next.retire(generation))
        equal(old.completed(generation,0,0,0,1,false),next.completed(generation,0,0,0,1,false))
    }
    equal(old.close(),next.close())
    println("PASS: $reports identical non-null reports, 200 generations")
}
