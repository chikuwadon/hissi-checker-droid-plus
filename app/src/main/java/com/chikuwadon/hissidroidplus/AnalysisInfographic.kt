package com.chikuwadon.hissidroidplus

import androidx.core.graphics.withTranslation

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.min

/** Lightweight native illustrations; no image assets or dependencies. */
// Programmatic chart: data and chart kind are required at construction.
@Suppress("ViewConstructor")
internal class AnalysisInfographic(private val activity: ResultActivity,private val values: List<Double>,private val kind: Kind): View(activity) {
    enum class Kind { MINI, QUARTILE, SPAN, NODE, PROGRESS, OCCUPANCY }
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private fun dp(v:Int)=MainNavigation.dp(activity,v).toFloat()
    private val accent=activity.getColor(R.color.accent)
    private val muted=activity.getColor(R.color.text_secondary)
    private val track=ThemeColors.color(activity,R.color.divider)
    init {
        contentDescription=when(kind) {
            Kind.QUARTILE->"最短、下位25%境界、中央値、上位25%境界"
            Kind.SPAN->"初回から最終投稿までの観測範囲"
            Kind.MINI, Kind.OCCUPANCY->"時間帯別投稿数 "+values.joinToString(",") { it.toInt().toString() }
            else->null
        }
        if(kind==Kind.NODE || kind==Kind.PROGRESS) importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val w=width.toFloat();val h=height.toFloat()
        if(w<=0 || h<=0 || values.isEmpty()) return
        p.style=Paint.Style.FILL;p.textAlign=Paint.Align.CENTER;p.typeface=Typeface.DEFAULT
        fun box(l:Float,t:Float,r:Float,b:Float,color:Int,rad:Float=dp(3)) {
            if(r>l && b>t){p.color=color;c.drawRoundRect(l,t,r,b,rad,rad,p)}
        }
        fun label(x:Float,y:Float,v:String,sz:Float,color:Int,maxWidth:Float) {
            p.color=color;p.textSize=sz
            if(p.measureText(v)>maxWidth) p.textSize=sz*maxWidth/p.measureText(v)
            c.drawText(v,x,y,p)
        }
        when(kind) {
            Kind.MINI -> {
                val max=(values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                val step=w/values.size
                values.forEachIndexed { i,n ->
                    val bar=(h-dp(4))*(n/max).toFloat()
                    box(i*step+1,h-maxOf(dp(3),bar), (i+1)*step-1,h,if(n>0) accent else track)
                }
            }
            Kind.OCCUPANCY -> {
                val step=w/24f
                for(i in 0 until minOf(24,values.size)) box(i*step+dp(1),0f,(i+1)*step-dp(1),h-dp(17),if(values[i]>0) accent else track,dp(3))
                for(i in listOf(0,6,12,18,23)) label(((i+.5f)*step).coerceIn(minOf(dp(13),w/2),maxOf(w-dp(13),w/2)),h-dp(3),"${i}時",dp(10),muted,dp(25))
            }
            Kind.PROGRESS -> {
                box(0f,h*.25f,w,h*.75f,track)
                box(0f,h*.25f,w*values[0].coerceIn(0.0,1.0).toFloat(),h*.75f,accent)
            }
            Kind.SPAN -> {
                val pad=dp(13);val span=(w-2*pad).coerceAtLeast(1f)
                val a=pad+span*values[0].coerceIn(0.0,1.0).toFloat()
                val b=pad+span*values[1].coerceIn(0.0,1.0).toFloat()
                box(pad,dp(12),w-pad,dp(20),track,dp(4));box(a,dp(12),b,dp(20),accent,dp(4))
                p.color=AnalysisChart.palette(activity,1);c.drawCircle(a,dp(16),dp(5),p)
                p.color=accent;c.drawCircle(b,dp(16),dp(5),p)
                val days=values[2].toLong()
                if(days==1L) for(i in 0..4) label(pad+span*i/4,dp(43),"${i*6}時",dp(10),muted,dp(28))
                else { label(w/2,dp(43),"${days}日間の観測範囲",dp(12),muted,w-dp(12)) }
            }
            Kind.QUARTILE -> {
                val step=w/4
                val colors=listOf(1,0,3,2)
                for(i in 0..3) {
                    box(i*step+dp(2),dp(7),(i+1)*step-dp(2),dp(29),AnalysisChart.palette(activity,colors[i]),dp(6))
                    label((i+.5f)*step,dp(22),"25%",dp(11),activity.getColor(R.color.on_accent),step-dp(7))
                    label((i+.5f)*step,dp(48),AnalysisFormat.duration(values[i]),dp(11),muted,step-dp(4))
                }
                p.color=accent;p.strokeWidth=dp(1)
                c.drawLine(step,dp(60),step*3,dp(60),p);c.drawLine(step,dp(55),step,dp(60),p);c.drawLine(step*3,dp(55),step*3,dp(60),p)
                label(w/2,dp(80),"中央50%の範囲",dp(12),accent,w-dp(8))
            }
            Kind.NODE -> {
                val cx=w/2;val y=dp(15)
                // Divider color nearly disappears on the tinted timeline cards.
                // The secondary text token provides sufficient contrast in all themes.
                val from=if(values[0]>0) 0f else y
                val to=if(values[1]>0) h else y
                p.color=muted;p.strokeWidth=dp(2);p.strokeCap=Paint.Cap.BUTT
                if(from<to)c.drawLine(cx,from,cx,to,p)
                p.color=values[2].toInt();c.drawCircle(cx,y,dp(6),p)
            }
        }
    }
}

/** Vector glyphs drawn with the app's semantic palette. */
// Programmatic icon: glyph and semantic color are required.
@Suppress("ViewConstructor")
internal class AnalysisGlyph(activity: ResultActivity,private val glyph:String,private val color:Int):View(activity) {
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val glyphPath=android.graphics.Path()
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val side=min(width,height)*.53f
        canvas.withTranslation((width-side)/2,(height-side)/2) {
            canvas.scale(side/24,side/24)
            p.color=color;p.style=Paint.Style.STROKE;p.strokeWidth=1.8f;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
            fun line(x:Float,y:Float,a:Float,b:Float)=canvas.drawLine(x,y,a,b,p)
            fun rect(l:Float,t:Float,r:Float,b:Float)=canvas.drawRoundRect(l,t,r,b,2f,2f,p)
            fun path(vararg v:Float){val a=glyphPath;a.rewind();a.moveTo(v[0],v[1]);for(i in 2 until v.size step 2)a.lineTo(v[i],v[i+1]);canvas.drawPath(a,p)}
            when(glyph) {
                "copy"->{rect(3f,7f,17f,21f);path(8f,4f,8f,3f,21f,3f,21f,16f,19f,16f)}
                "open"->{path(11f,4f,3f,4f,3f,21f,20f,21f,20f,13f);path(15f,3f,21f,3f,21f,9f);line(12f,12f,21f,3f)}
                "image"->{rect(2f,3f,22f,21f);canvas.drawCircle(8f,9f,2f,p);path(3f,18f,10f,12f,15f,17f,19f,13f,22f,16f)}
                "video"->{rect(2f,4f,22f,20f);path(10f,8f,16f,12f,10f,16f,10f,8f)}
                "link"->{canvas.drawRoundRect(2f,7f,13f,16f,5f,5f,p);canvas.drawRoundRect(11f,7f,22f,16f,5f,5f,p);line(8f,11.5f,16f,11.5f)}
                "zap","flame"->path(13f,2f,4f,14f,11f,14f,10f,22f,20f,10f,13f,10f,13f,2f)
                "clock","moon"->{canvas.drawCircle(12f,12f,9f,p);path(12f,6f,12f,12f,16f,14f)}
                "flag"->{line(5f,22f,5f,2f);path(5f,3f,20f,3f,16f,9f,20f,14f,5f,14f)}
                "note"->{rect(4f,2f,20f,22f);line(8f,8f,16f,8f);line(8f,12f,16f,12f);line(8f,16f,14f,16f)}
                "message","reply"->{path(3f,3f,21f,3f,21f,17f,10f,17f,4f,22f,4f,17f,3f,17f,3f,3f);line(7f,9f,17f,9f);line(7f,13f,14f,13f)}
                else->path(2f,12f,7f,12f,10f,4f,14f,20f,17f,12f,22f,12f)
            }
        }
    }
}
