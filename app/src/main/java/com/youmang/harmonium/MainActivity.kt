package com.youmang.harmonium

import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(22, 13, 9)
        window.navigationBarColor = Color.rgb(15, 10, 7)
        setContentView(HarmoniumView(this))
    }
}

private class HarmoniumView(context: android.content.Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keys = ArrayList<RectF>()
    private val blackKeys = ArrayList<Pair<Int, RectF>>()
    private val controlRects = ArrayList<RectF>()
    private val controlNames = arrayOf("OCT −", "OCT +", "SA −", "SA +", "DRONE")
    private var octave = 0
    private var transpose = 0
    private var active = -1
    private var drone = false
    private var bellowsOn = true
    private val audio = NoteEngine()
    private val names = arrayOf("Sa","Re","Ga","Ma","Pa","Dha","Ni","Sa","Re","Ga","Ma","Pa")
    private val midi = intArrayOf(60,62,64,65,67,69,71,72,74,76,77,79)
    private val blackAfter = intArrayOf(0,1,3,4,5,7,8,10)

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w=width.toFloat(); val h=height.toFloat()
        c.drawColor(Color.rgb(20,14,11))
        p.shader=LinearGradient(0f,0f,w,h,Color.rgb(48,31,22),Color.rgb(13,10,9),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,p); p.shader=null
        drawHeader(c,w)
        val cabinet=RectF(w*.035f,h*.205f,w*.965f,h*.94f)
        p.shader=LinearGradient(cabinet.left,cabinet.top,cabinet.right,cabinet.bottom,
            intArrayOf(Color.rgb(171,105,54),Color.rgb(89,47,26),Color.rgb(43,25,17)),null,Shader.TileMode.CLAMP)
        c.drawRoundRect(cabinet,28f,28f,p); p.shader=null
        p.color=Color.rgb(224,166,98); p.style=Paint.Style.STROKE; p.strokeWidth=3f
        c.drawRoundRect(RectF(cabinet.left+7,cabinet.top+7,cabinet.right-7,cabinet.bottom-7),23f,23f,p)
        p.style=Paint.Style.FILL
        drawWoodGrain(c,cabinet)
        drawGrille(c,w,h)
        drawBellows(c,w,h)
        drawKeyboard(c,w,h)
        drawFooter(c,w,h)
    }

    private fun drawHeader(c:Canvas,w:Float) {
        p.color=Color.rgb(248,222,178); p.typeface=Typeface.create("serif",Typeface.BOLD); p.textSize=25f
        c.drawText("YOU HARMONIUM",24f,38f,p)
        p.color=Color.rgb(183,147,108); p.typeface=Typeface.DEFAULT; p.textSize=10f
        c.drawText("CLASSICAL • REED ORGAN • OFFLINE",26f,55f,p)
        p.color=Color.rgb(212,177,132); p.textSize=11f
        val status="SA " + (12+transpose) + "  •  OCT  " + (octave+1)
        c.drawText(status,w-p.measureText(status)-24f,38f,p)
        p.color=Color.rgb(76,54,38); c.drawRoundRect(RectF(22f,68f,w-22f,105f),12f,12f,p)
        controlRects.clear()
        val gap=7f; val left=30f; val total=w-60f; val cw=(total-gap*4)/5f
        for(i in controlNames.indices) {
            val r=RectF(left+i*(cw+gap),73f,left+i*(cw+gap)+cw,100f)
            controlRects.add(r)
            p.color=if(i==4 && drone) Color.rgb(176,112,53) else Color.rgb(45,32,25)
            c.drawRoundRect(r,7f,7f,p)
            p.color=Color.rgb(246,222,185); p.textSize=10f; p.typeface=Typeface.DEFAULT_BOLD
            val t=controlNames[i]; c.drawText(t,r.centerX()-p.measureText(t)/2,r.centerY()+3.5f,p)
        }
    }

    private fun drawWoodGrain(c:Canvas,r:RectF) {
        p.style=Paint.Style.STROKE; p.strokeWidth=1f
        for(i in 0..8) {
            p.color=Color.argb(28,255,210,150)
            val y=r.top+22+i*17f
            c.drawLine(r.left+12,y,r.right-12,y+((i%3)-1)*3f,p)
        }
        p.style=Paint.Style.FILL
    }

    private fun drawGrille(c:Canvas,w:Float,h:Float) {
        val r=RectF(w*.075f,h*.255f,w*.925f,h*.47f)
        p.color=Color.rgb(28,19,14); c.drawRoundRect(r,13f,13f,p)
        p.color=Color.rgb(176,129,76); p.style=Paint.Style.STROKE; p.strokeWidth=2f
        c.drawRoundRect(RectF(r.left+4,r.top+4,r.right-4,r.bottom-4),10f,10f,p); p.style=Paint.Style.FILL
        p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,Color.rgb(65,43,29),Color.rgb(18,14,11),Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(r.left+9,r.top+9,r.right-9,r.bottom-9),8f,8f,p); p.shader=null
        p.color=Color.argb(115,211,172,111); p.strokeWidth=1.2f
        var x=r.left+15
        while(x<r.right-12) { c.drawLine(x,r.top+12,x,r.bottom-12,p); x+=13f }
        var y=r.top+13
        while(y<r.bottom-10) { c.drawLine(r.left+12,y,r.right-12,y,p); y+=13f }
        p.color=Color.rgb(231,192,132); p.textSize=10f; p.typeface=Typeface.DEFAULT_BOLD
        c.drawText("YOU  •  HANDCRAFTED SOUND",r.centerX()-76,r.bottom-9,p)
    }

    private fun drawBellows(c:Canvas,w:Float,h:Float) {
        val r=RectF(w*.09f,h*.50f,w*.91f,h*.625f)
        p.color=Color.rgb(30,20,15); c.drawRoundRect(r,8f,8f,p)
        p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,Color.rgb(104,42,29),Color.rgb(43,19,17),Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(r.left+5,r.top+5,r.right-5,r.bottom-5),6f,6f,p); p.shader=null
        p.color=Color.rgb(205,157,94); p.strokeWidth=2f
        for(i in 0..14) {
            val x=r.left+12+(r.width()-24)*i/14f
            c.drawLine(x,r.top+8,x+if(i%2==0) -3f else 3f,r.bottom-8,p)
        }
        p.color=Color.rgb(241,210,162); p.textSize=10f; p.typeface=Typeface.DEFAULT_BOLD
        c.drawText(if(bellowsOn) "AIR FLOW  •  ACTIVE" else "AIR FLOW  •  MUTED",r.left+12,r.centerY()+4,p)
        val handle=RectF(r.right-58,r.top+7,r.right-12,r.bottom-7)
        p.color=if(bellowsOn) Color.rgb(194,131,65) else Color.rgb(75,57,46)
        c.drawRoundRect(handle,5f,5f,p)
    }

    private fun drawKeyboard(c:Canvas,w:Float,h:Float) {
        val area=RectF(w*.065f,h*.655f,w*.935f,h*.885f)
        p.color=Color.rgb(22,15,11); c.drawRoundRect(RectF(area.left-8,area.top-8,area.right+8,area.bottom+9),13f,13f,p)
        val gap=2.5f; val kw=(area.width()-gap*11)/12f
        keys.clear(); blackKeys.clear()
        for(i in 0..11) {
            val l=area.left+i*(kw+gap)
            val r=RectF(l,area.top,l+kw,area.bottom)
            keys.add(r)
            p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,
                if(active==i) Color.rgb(255,226,163) else Color.rgb(255,251,237),
                if(active==i) Color.rgb(211,163,86) else Color.rgb(194,177,148),Shader.TileMode.CLAMP)
            c.drawRoundRect(r,5f,5f,p); p.shader=null
            p.color=Color.rgb(103,76,51); p.style=Paint.Style.STROKE; p.strokeWidth=1f
            c.drawRoundRect(r,5f,5f,p); p.style=Paint.Style.FILL
            p.color=Color.rgb(58,42,30); p.textSize=if(w<500) 10f else 14f; p.typeface=Typeface.create("serif",Typeface.BOLD)
            val label=names[i]; c.drawText(label,r.centerX()-p.measureText(label)/2,r.bottom-12f,p)
        }
        for(base in blackAfter) {
            val center=area.left+(base+1)*(kw+gap)-kw*.16f
            val bw=kw*.48f
            val r=RectF(center-bw/2,area.top+2,center+bw/2,area.top+area.height()*.55f)
            blackKeys.add(Pair(base,r))
            p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,Color.rgb(76,69,61),Color.rgb(10,9,8),Shader.TileMode.CLAMP)
            c.drawRoundRect(r,4f,4f,p); p.shader=null
            p.color=Color.rgb(170,139,99); p.style=Paint.Style.STROKE; p.strokeWidth=1f; c.drawRoundRect(r,4f,4f,p); p.style=Paint.Style.FILL
        }
        p.color=Color.rgb(236,203,153); p.textSize=9f; p.typeface=Typeface.DEFAULT
        c.drawText("BASS",area.left,area.bottom+17,p)
        c.drawText("TREBLE",area.right-42,area.bottom+17,p)
    }

    private fun drawFooter(c:Canvas,w:Float,h:Float) {
        p.color=Color.rgb(168,132,93); p.textSize=9f; p.typeface=Typeface.DEFAULT
        c.drawText("TOUCH & HOLD TO PLAY  •  SLIDE ACROSS KEYS",24f,h-12f,p)
        val t="VOL  85%"; c.drawText(t,w-p.measureText(t)-24f,h-12f,p)
    }

    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(e.action==MotionEvent.ACTION_DOWN) {
            for(i in controlRects.indices) if(controlRects[i].contains(e.x,e.y)) {
                when(i) {
                    0 -> octave=(octave-1).coerceAtLeast(-2)
                    1 -> octave=(octave+1).coerceAtMost(2)
                    2 -> transpose=(transpose-1).coerceAtLeast(-6)
                    3 -> transpose=(transpose+1).coerceAtMost(6)
                    4 -> drone=!drone
                }
                invalidate(); return true
            }
            if(e.y>height*.50f && e.y<height*.64f) {
                bellowsOn=!bellowsOn; invalidate(); return true
            }
        }
        if(e.action==MotionEvent.ACTION_DOWN || e.action==MotionEvent.ACTION_MOVE) {
            var idx=-1
            for(j in blackKeys.indices.reversed()) if(blackKeys[j].second.contains(e.x,e.y)) { idx=blackKeys[j].first; break }
            if(idx<0) idx=keys.indexOfFirst { it.contains(e.x,e.y) }
            if(idx>=0 && idx!=active) {
                active=idx
                audio.play(midi[idx]+octave*12+transpose,bellowsOn)
                invalidate()
            }
            return true
        }
        if(e.action==MotionEvent.ACTION_UP || e.action==MotionEvent.ACTION_CANCEL) {
            active=-1; audio.stop(); invalidate(); return true
        }
        return true
    }
    override fun onDetachedFromWindow() { audio.release(); super.onDetachedFromWindow() }
}

private class NoteEngine {
    private val running=AtomicBoolean(false)
    @Volatile private var worker:Thread?=null
    @Synchronized fun play(note:Int,air:Boolean) {
        stop(); running.set(true)
        worker=Thread {
            val rate=44100
            val min=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            val track=AudioTrack(AudioManager.STREAM_MUSIC,rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,min,AudioTrack.MODE_STREAM)
            try {
                track.play()
                val buf=ShortArray(1024); val freq=440.0*Math.pow(2.0,(note-69)/12.0)
                var phase=0.0
                while(running.get()) {
                    for(i in buf.indices) {
                        val x=phase
                        val sample=sin(x)+.48*sin(2*x)+.22*sin(3*x)+.10*sin(4*x)+.04*sin(5*x)
                        buf[i]=(sample*(if(air) .86 else .35)*3900).toInt().coerceIn(-32767,32767).toShort()
                        phase+=2.0*PI*freq/rate
                        if(phase>2.0*PI) phase-=2.0*PI
                    }
                    track.write(buf,0,buf.size)
                }
            } catch (_:Exception) { } finally { try { track.stop() } catch (_:Exception) {}; track.release() }
        }.also { it.start() }
    }
    @Synchronized fun stop() {
        running.set(false)
        try { worker?.join(180) } catch (_:InterruptedException) {}
        worker=null
    }
    fun release()=stop()
}
