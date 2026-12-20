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
    private val whiteKeys = ArrayList<RectF>()
    private val blackKeys = ArrayList<Pair<Int, RectF>>()
    private val controls = ArrayList<Pair<String, RectF>>()
    private val nav = ArrayList<Pair<String, RectF>>()
    private var octave = 0
    private var scale = 0
    private var active = -1
    private val pointerNotes = HashMap<Int, Int>()
    private var drone = false
    private var recording = false
    private var metronome = false
    private var selectedTab = 0
    private val audio = NoteEngine()
    private val names = arrayOf("Sa","Re","Ga","Ma","Pa","Dha","Ni","Sa'","Re'","Ga'","Ma'","Pa'")
    private val midi = intArrayOf(60,62,64,65,67,69,71,72,74,76,77,79)
    private val blackAfter = intArrayOf(0,1,3,4,5,7,8,10)

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w=width.toFloat(); val h=height.toFloat()
        c.drawColor(Color.rgb(22,13,8))
        p.shader=LinearGradient(0f,0f,w,h,Color.rgb(68,35,16),Color.rgb(15,9,6),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,p); p.shader=null
        val frame=RectF(7f,7f,w-7f,h-7f)
        p.shader=LinearGradient(0f,frame.top,0f,frame.bottom,Color.rgb(128,67,29),Color.rgb(48,22,11),Shader.TileMode.CLAMP)
        c.drawRoundRect(frame,18f,18f,p); p.shader=null
        p.color=Color.rgb(222,174,104); p.style=Paint.Style.STROKE; p.strokeWidth=2f
        c.drawRoundRect(RectF(12f,12f,w-12f,h-12f),15f,15f,p); p.style=Paint.Style.FILL

        drawTopBar(c,w,h)
        drawControlDeck(c,w,h)
        drawKeyboard(c,w,h)
        drawNavigation(c,w,h)
    }

    private fun panel(c:Canvas,r:RectF,rad:Float=12f) {
        p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,Color.rgb(88,43,19),Color.rgb(29,15,9),Shader.TileMode.CLAMP)
        c.drawRoundRect(r,rad,rad,p); p.shader=null
        p.color=Color.rgb(180,126,66); p.style=Paint.Style.STROKE; p.strokeWidth=1.3f
        c.drawRoundRect(RectF(r.left+2,r.top+2,r.right-2,r.bottom-2),rad-2,rad-2,p); p.style=Paint.Style.FILL
    }

    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int,bold:Boolean=false) {
        p.color=color; p.textSize=size; p.typeface=if(bold) Typeface.create("serif",Typeface.BOLD) else Typeface.create("sans-serif-medium",Typeface.NORMAL)
        c.drawText(s,x,y,p)
    }

    private fun drawTopBar(c:Canvas,w:Float,h:Float) {
        val top=h*.025f; val bottom=h*.19f
        panel(c,RectF(w*.015f,top,w*.985f,bottom),14f)
        text(c,"☰",w*.035f,h*.125f,25f,Color.rgb(245,220,177),true)
        text(c,"♬",w*.105f,h*.112f,31f,Color.rgb(238,191,112),true)
        p.textSize=if(w<800) 21f else 27f; p.typeface=Typeface.create("serif",Typeface.BOLD); p.color=Color.rgb(255,225,173)
        val title="You-Harmonium"; c.drawText(title,w*.5f-p.measureText(title)/2,h*.105f,p)
        p.textSize=10f; p.typeface=Typeface.DEFAULT; p.color=Color.rgb(213,178,137)
        val sub="VIRTUAL INDIAN HARMONIUM  •  OFFLINE"; c.drawText(sub,w*.5f-p.measureText(sub)/2,h*.145f,p)
        val labels=arrayOf(if(recording) "● REC" else "REC","MET","MIX","SONG","⚙")
        controls.clear()
        val bw=w*.065f; val gap=w*.009f; val right=w*.975f
        for(i in labels.indices) {
            val r=RectF(right-(labels.size-i)*bw-(labels.size-i-1)*gap,h*.055f,right-(labels.size-i-1)*bw-(labels.size-i-1)*gap,h*.155f)
            controls.add(Pair(labels[i],r)); panel(c,r,9f)
            val color=if(i==0 && recording) Color.rgb(255,72,54) else Color.rgb(248,221,177)
            p.textSize=if(i==0) 12f else 16f; p.typeface=Typeface.DEFAULT_BOLD; p.color=color
            c.drawText(labels[i],r.centerX()-p.measureText(labels[i])/2,r.centerY()+5f,p)
        }
    }

    private fun drawControlDeck(c:Canvas,w:Float,h:Float) {
        val y1=h*.215f; val y2=h*.385f
        val boxes=arrayOf(
            RectF(w*.025f,y1,w*.19f,y2),
            RectF(w*.20f,y1,w*.36f,y2),
            RectF(w*.37f,y1,w*.63f,y2),
            RectF(w*.64f,y1,w*.86f,y2),
            RectF(w*.875f,y1,w*.975f,y2)
        )
        boxes.forEach { panel(c,it,11f) }
        text(c,"SCALE",boxes[0].left+12,y1+17,10f,Color.rgb(219,178,126),true)
        text(c,"‹",boxes[0].left+15,y1+57,24f,Color.rgb(255,224,176),true)
        text(c,arrayOf("C","D","E","F","G","A","B")[scale],boxes[0].centerX()-5,y1+56,20f,Color.WHITE,true)
        text(c,"›",boxes[0].right-29,y1+57,24f,Color.rgb(255,224,176),true)

        text(c,"OCTAVE",boxes[1].left+12,y1+17,10f,Color.rgb(219,178,126),true)
        text(c,"−",boxes[1].left+17,y1+57,22f,Color.WHITE,true)
        text(c,(octave+4).toString(),boxes[1].centerX()-5,y1+55,20f,Color.WHITE,true)
        text(c,"+",boxes[1].right-31,y1+57,22f,Color.WHITE,true)

        text(c,"SOUND PRESET",boxes[2].left+15,y1+18,10f,Color.rgb(219,178,126),true)
        text(c,"〰  Harmonium  •  Classic  ▾",boxes[2].left+20,y1+53,if(w<800) 13f else 18f,Color.rgb(255,225,178),true)
        text(c,"DRONE (SA)",boxes[3].left+14,y1+18,10f,Color.rgb(219,178,126),true)
        val opts=arrayOf("OFF","SA","PA","SA+PA")
        for(i in opts.indices) {
            val r=RectF(boxes[3].left+10+i*(boxes[3].width()-20)/4,y1+32,boxes[3].left+10+(i+1)*(boxes[3].width()-20)/4-3,y2-10)
            p.color=if((i==0 && !drone)||(i==1 && drone)) Color.rgb(173,105,38) else Color.rgb(45,25,14)
            c.drawRoundRect(r,6f,6f,p); p.color=Color.rgb(255,231,191); p.textSize=10f; p.typeface=Typeface.DEFAULT_BOLD
            c.drawText(opts[i],r.centerX()-p.measureText(opts[i])/2,r.centerY()+4,p)
        }
        text(c,"VOL",boxes[4].centerX()-11,y1+18,10f,Color.rgb(219,178,126),true)
        p.color=Color.rgb(230,183,105); p.style=Paint.Style.STROKE; p.strokeWidth=5f
        c.drawCircle(boxes[4].centerX(),y1+62,20f,p); p.style=Paint.Style.FILL
        p.color=Color.rgb(255,225,176); c.drawCircle(boxes[4].centerX(),y1+62,13f,p)
        text(c,"85%",boxes[4].centerX()-11,y2-8,10f,Color.rgb(255,232,197),true)

        // Decorative bellows strip
        val b=RectF(w*.025f,h*.405f,w*.975f,h*.465f)
        panel(c,b,7f)
        p.color=Color.rgb(121,40,27); c.drawRoundRect(RectF(b.left+7,b.top+5,b.right-7,b.bottom-5),5f,5f,p)
        p.color=Color.rgb(214,158,91); p.strokeWidth=1.4f
        for(i in 0..30) { val x=b.left+12+(b.width()-24)*i/30f; c.drawLine(x,b.top+8,x+if(i%2==0) -2f else 2f,b.bottom-8,p) }
        text(c,"BELLOWS  •  AIR FLOW",b.left+16,b.centerY()+4,10f,Color.rgb(255,220,174),true)
        text(c,"READY",b.right-62,b.centerY()+4,10f,Color.rgb(255,220,174),true)
    }

    private fun drawKeyboard(c:Canvas,w:Float,h:Float) {
        val area=RectF(w*.025f,h*.49f,w*.975f,h*.84f)
        panel(c,RectF(area.left-5,area.top-5,area.right+5,area.bottom+5),10f)
        val gap=2f; val kw=(area.width()-gap*11)/12f
        whiteKeys.clear(); blackKeys.clear()
        for(i in 0..11) {
            val r=RectF(area.left+i*(kw+gap),area.top,area.left+i*(kw+gap)+kw,area.bottom)
            whiteKeys.add(r)
            p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,if(active==i) Color.rgb(255,221,151) else Color.rgb(255,250,231),Color.rgb(193,169,133),Shader.TileMode.CLAMP)
            c.drawRoundRect(r,5f,5f,p); p.shader=null
            p.color=Color.rgb(110,77,43); p.style=Paint.Style.STROKE; p.strokeWidth=1f; c.drawRoundRect(r,5f,5f,p); p.style=Paint.Style.FILL
            p.color=Color.rgb(54,38,25); p.textSize=if(w<800) 12f else 16f; p.typeface=Typeface.create("serif",Typeface.BOLD)
            c.drawText(names[i],r.centerX()-p.measureText(names[i])/2,r.bottom-15f,p)
        }
        for(base in blackAfter) {
            val center=area.left+(base+1)*(kw+gap)-kw*.16f; val bw=kw*.46f
            val r=RectF(center-bw/2,area.top+2,center+bw/2,area.top+area.height()*.57f)
            blackKeys.add(Pair(base,r))
            p.shader=LinearGradient(r.left,r.top,r.right,r.bottom,Color.rgb(75,70,64),Color.rgb(7,7,7),Shader.TileMode.CLAMP)
            c.drawRoundRect(r,5f,5f,p); p.shader=null
            p.color=Color.rgb(173,135,83); p.style=Paint.Style.STROKE; p.strokeWidth=1f; c.drawRoundRect(r,5f,5f,p); p.style=Paint.Style.FILL
        }
        text(c,"BASS",area.left+5,area.bottom+15,9f,Color.rgb(235,199,147))
        text(c,"TREBLE",area.right-48,area.bottom+15,9f,Color.rgb(235,199,147))
    }

    private fun drawNavigation(c:Canvas,w:Float,h:Float) {
        val y=h*.875f; val bottom=h*.975f
        val labels=arrayOf("Keyboard","Chords","Loops","Tabla","Tuner","Lessons","Songs")
        nav.clear()
        val gap=w*.008f; val left=w*.025f; val total=w*.95f; val bw=(total-gap*6)/7
        for(i in labels.indices) {
            val r=RectF(left+i*(bw+gap),y,left+i*(bw+gap)+bw,bottom)
            nav.add(Pair(labels[i],r))
            p.color=if(i==selectedTab) Color.rgb(146,82,29) else Color.rgb(45,24,13)
            c.drawRoundRect(r,8f,8f,p)
            p.color=if(i==selectedTab) Color.rgb(255,206,111) else Color.rgb(209,177,137)
            p.style=Paint.Style.STROKE; p.strokeWidth=if(i==selectedTab) 2.5f else 1f; c.drawRoundRect(r,8f,8f,p); p.style=Paint.Style.FILL
            p.textSize=if(w<800) 10f else 13f; p.typeface=Typeface.DEFAULT_BOLD
            c.drawText(labels[i],r.centerX()-p.measureText(labels[i])/2,r.centerY()+4,p)
        }
    }

    private fun keyAt(x:Float,y:Float):Int {
        for(j in blackKeys.indices.reversed()) if(blackKeys[j].second.contains(x,y)) return blackKeys[j].first
        return whiteKeys.indexOfFirst { it.contains(x,y) }
    }
    private fun releasePointer(id:Int) {
        pointerNotes.remove(id)
        audio.noteOff(id)
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        val action=e.actionMasked
        val index=e.actionIndex
        val id=e.getPointerId(index)
        if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_POINTER_DOWN) {
            val x=e.getX(index); val y=e.getY(index)
            if(action==MotionEvent.ACTION_DOWN) {
                for(i in controls.indices) if(controls[i].second.contains(x,y)) {
                    when(i) { 0 -> recording=!recording; 1 -> metronome=!metronome; 2 -> drone=!drone; 3 -> selectedTab=6; 4 -> selectedTab=0 }
                    invalidate(); return true
                }
                if(y>height*.215f && y<height*.385f) {
                    val w=width.toFloat()
                    if(x<w*.19f) scale=(scale+1)%7
                    else if(x<w*.36f) octave=(octave+1)%5
                    else if(x>w*.64f && x<w*.86f) drone=!drone
                    invalidate(); return true
                }
                for(i in nav.indices) if(nav[i].second.contains(x,y)) { selectedTab=i; invalidate(); return true }
            }
            val key=keyAt(x,y)
            if(key>=0) {
                val note=midi[key]+(octave-2)*12+scale
                pointerNotes[id]=note; active=key; audio.noteOn(id,note); invalidate()
            }
            return true
        }
        if(action==MotionEvent.ACTION_MOVE) {
            for(i in 0 until e.pointerCount) {
                val pid=e.getPointerId(i); val key=keyAt(e.getX(i),e.getY(i))
                if(key>=0) {
                    val note=midi[key]+(octave-2)*12+scale
                    if(pointerNotes[pid]!=note) {
                        releasePointer(pid); pointerNotes[pid]=note; audio.noteOn(pid,note); active=key
                    }
                } else if(pointerNotes.containsKey(pid)) releasePointer(pid)
            }
            invalidate(); return true
        }
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP) {
            releasePointer(id)
            if(action==MotionEvent.ACTION_UP) { pointerNotes.keys.toList().forEach { audio.noteOff(it) }; pointerNotes.clear(); active=-1 }
            invalidate(); return true
        }
        if(action==MotionEvent.ACTION_CANCEL) {
            pointerNotes.keys.toList().forEach { audio.noteOff(it) }; pointerNotes.clear()
            active=-1; audio.stopAll(); invalidate(); return true
        }
        return true
    }
    override fun onDetachedFromWindow() { audio.release(); super.onDetachedFromWindow() }
}

private class NoteEngine {
    private data class Voice(val note:Int,var phase:Double=0.0)
    private val lock=Any()
    private val voices=HashMap<Int,Voice>()
    @Volatile private var running=true
    private val rate=44100
    private val worker=Thread { renderLoop() }.apply { name="HarmoniumAudio"; priority=Thread.MAX_PRIORITY; start() }

    fun noteOn(pointer:Int,note:Int) { synchronized(lock) { voices[pointer]=Voice(note) } }
    fun noteOff(pointer:Int) { synchronized(lock) { voices.remove(pointer) } }
    fun stopAll() { synchronized(lock) { voices.clear() } }

    private fun renderLoop() {
        val min=AudioTrack.getMinBufferSize(rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val track=AudioTrack(AudioManager.STREAM_MUSIC,rate,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT,min,AudioTrack.MODE_STREAM)
        val buffer=ShortArray(512)
        try {
            track.play()
            while(running) {
                val snapshot=synchronized(lock) { voices.values.toList() }
                for(i in buffer.indices) {
                    var mixed=0.0
                    for(v in snapshot) {
                        val freq=440.0*Math.pow(2.0,(v.note-69)/12.0)
                        val x=v.phase
                        val reed=sin(x)+.58*sin(2*x+.018)+.31*sin(3*x)+.17*sin(4*x+.03)+.09*sin(5*x)
                        mixed+=reed*(1.0+.025*sin(x*.997))
                        v.phase+=2.0*PI*freq/rate
                        if(v.phase>=2.0*PI) v.phase-=2.0*PI
                    }
                    val gain=if(snapshot.isEmpty()) 0.0 else .78/snapshot.size.toDouble()
                    buffer[i]=(kotlin.math.tanh(mixed*gain*1.65)*21000.0).toInt().coerceIn(-32767,32767).toShort()
                }
                track.write(buffer,0,buffer.size)
            }
        } catch (_:Exception) {
        } finally {
            try { track.pause(); track.flush(); track.stop() } catch (_:Exception) {}
            track.release()
        }
    }

    fun release() {
        running=false; stopAll()
        try { worker.join(500) } catch (_:InterruptedException) { Thread.currentThread().interrupt() }
    }
}
