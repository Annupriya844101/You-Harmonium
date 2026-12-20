package com.youmang.harmonium

import android.app.Activity
import android.os.Bundle
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
        window.statusBarColor = Color.rgb(30, 17, 11)
        window.navigationBarColor = Color.rgb(20, 12, 8)
        setContentView(HarmoniumView(this))
    }
}

private class HarmoniumView(context: android.content.Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var octave = 0
    private var transpose = 0
    private var bellows = true
    private var drone = false
    private var active = -1
    private val audio = NoteEngine()
    private val labels = arrayOf("Sa", "Re", "Ga", "Ma", "Pa", "Dha", "Ni", "Sa", "Re", "Ga", "Ma", "Pa")
    private val semitones = intArrayOf(0,2,4,5,7,9,11,12,14,16,17,19)
    private val keyRects = ArrayList<RectF>()

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(Color.rgb(28, 19, 15))
        p.color = Color.rgb(74, 39, 22); c.drawRoundRect(RectF(12f,12f,w-12,h-12),28f,28f,p)
        p.color = Color.rgb(129,76,40); c.drawRoundRect(RectF(20f,20f,w-20,h-20),22f,22f,p)
        p.color = Color.rgb(35,22,16); c.drawRoundRect(RectF(28f,28f,w-28,h-28),18f,18f,p)
        p.color = Color.rgb(245,216,166); p.textSize=26f; p.typeface=android.graphics.Typeface.create("serif",1)
        c.drawText("YOU HARMONIUM", 48f, 65f, p)
        p.textSize=12f; p.typeface=android.graphics.Typeface.DEFAULT
        p.color=Color.rgb(220,185,137); c.drawText("INDIAN CLASSICAL • OFFLINE INSTRUMENT", 50f,86f,p)
        drawControl(c, RectF(w-370,42f,w-290,82f), "− OCT", false)
        drawControl(c, RectF(w-280,42f,w-200,82f), "+ OCT", false)
        drawControl(c, RectF(w-190,42f,w-105,82f), if(drone) "DRONE ON" else "DRONE", drone)
        drawControl(c, RectF(w-95,42f,w-38,82f), if(bellows) "AIR" else "OFF", bellows)
        val left=42f; val top=h*0.30f; val bottom=h-35f
        val kw=(w-84f)/12f
        keyRects.clear()
        for(i in 0..11) {
            val r=RectF(left+i*kw,top,left+(i+1)*kw-3,bottom)
            keyRects.add(r)
            p.color=if(active==i) Color.rgb(242,197,112) else Color.rgb(246,235,207)
            c.drawRoundRect(r,8f,8f,p)
            p.color=Color.rgb(110,77,49); p.style=Paint.Style.STROKE; p.strokeWidth=2f; c.drawRoundRect(r,8f,8f,p); p.style=Paint.Style.FILL
            p.color=Color.rgb(66,43,29); p.textSize=20f; p.typeface=android.graphics.Typeface.create("serif",1)
            val tw=p.measureText(labels[i]); c.drawText(labels[i],r.centerX()-tw/2,r.bottom-25f,p)
            p.textSize=11f; p.typeface=android.graphics.Typeface.DEFAULT
            c.drawText((i+1).toString(),r.centerX()-3,r.bottom-9f,p)
        }
        p.color=Color.rgb(218,184,133); p.textSize=13f
        c.drawText("HOLD A KEY TO PLAY  •  OCTAVE: " + (octave+1) + "  •  SA SHIFT: " + transpose,50f,top-15f,p)
        val bx=w*0.43f; val by=top-5f
        for(i in 0..6) { p.color=Color.argb(80,235,186,119); c.drawLine(bx+i*22,by-15,bx+i*22,by+5,p) }
    }

    private fun drawControl(c:Canvas,r:RectF,s:String,on:Boolean) {
        p.color=if(on) Color.rgb(172,111,48) else Color.rgb(82,53,35)
        c.drawRoundRect(r,10f,10f,p); p.color=Color.rgb(255,231,194); p.textSize=12f; p.typeface=android.graphics.Typeface.DEFAULT_BOLD
        c.drawText(s,r.centerX()-p.measureText(s)/2,r.centerY()+4,p)
    }

    override fun onTouchEvent(e:MotionEvent):Boolean {
        val w=width.toFloat()
        if(e.action==MotionEvent.ACTION_DOWN || e.action==MotionEvent.ACTION_MOVE) {
            if(e.y<110f) {
                if(e.action==MotionEvent.ACTION_DOWN) {
                    when {
                        e.x>w-370 && e.x<w-290 -> octave=(octave-1).coerceAtLeast(-2)
                        e.x>w-280 && e.x<w-200 -> octave=(octave+1).coerceAtMost(2)
                        e.x>w-190 && e.x<w-105 -> drone=!drone
                        e.x>w-95 -> bellows=!bellows
                    }
                    invalidate()
                }
                return true
            }
            val idx=keyRects.indexOfFirst { it.contains(e.x,e.y) }
            if(idx>=0 && idx!=active) {
                active=idx
                audio.play(60+semitones[idx]+octave*12+transpose,bellows)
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
    private var running=AtomicBoolean(false)
    @Volatile private var worker:Thread?=null
    @Synchronized fun play(midi:Int, rich:Boolean) {
        stop(); running.set(true)
        worker=Thread {
            val rate=44100
            val min=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            val t=AudioTrack(AudioManager.STREAM_MUSIC,rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,min,AudioTrack.MODE_STREAM)
            try {
                t.play()
                val buf=ShortArray(1024)
                val f=440.0*Math.pow(2.0,(midi-69)/12.0)
                var phase=0.0
                while(running.get()) {
                    for(i in buf.indices) {
                        val x=phase
                        val tone=sin(x)+0.48*sin(2*x)+0.22*sin(3*x)+0.10*sin(4*x)+0.04*sin(5*x)
                        buf[i]=(tone*(if(rich) 0.94 else 0.75)*4200).toInt().coerceIn(-32767,32767).toShort()
                        phase += 2.0*PI*f/rate
                        if(phase>2.0*PI) phase-=2.0*PI
                    }
                    t.write(buf,0,buf.size)
                }
            } catch (_:Exception) { } finally { try { t.stop() } catch (_:Exception) {}; t.release() }
        }.also { it.start() }
    }
    @Synchronized fun stop() {
        running.set(false)
        try { worker?.join(150) } catch (_:InterruptedException) {}
        worker=null
    }
    fun release()=stop()
}
