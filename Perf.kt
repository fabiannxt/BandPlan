import io.github.fabiannxt.bandplan.data.*
import io.github.fabiannxt.bandplan.together.*
fun main(){ val c=FxChain().apply{set(TrackFx(LowCutFx(true),GateFx(true),BleedFx(true),EqFx(true,1f,1f,1f),CompFx(true)),BleedCurve(FloatArray(7*2000){-5f}))}
 val b=FloatArray(2048){(it%100)/300f}; repeat(3){ val t=System.nanoTime(); for(i in 0 until 43*60) c.process(b.copyOf(),1024,i*23.2); println("1 min, 1 Spur, alles an: ${(System.nanoTime()-t)/1000000} ms") } }
