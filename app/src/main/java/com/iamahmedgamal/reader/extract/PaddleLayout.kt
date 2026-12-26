package com.iamahmedgamal.reader.extract

import kotlin.math.abs

/** Pure bounded decisions for the opt-in Paddle detector. */
object PaddleLayout {
    private fun median(v: List<Double>): Double {
        val s=v.sorted(); val n=s.size
        return if(n%2==0)(s[n/2-1]+s[n/2])/2 else s[n/2]
    }
    fun deskewDegrees(angles: List<Double>): Double {
        val a=angles.filter{it.isFinite()}
        if(a.size<3)return 0.0
        val m=median(a);val mad=median(a.map{abs(it-m)})
        return if(abs(m) in .5..5.0 && mad<=1.0)m else 0.0
    }
    fun order(lines: List<LineOrder.Line>, width: Int, rtl: Boolean): IntArray {
        val plain=lines.indices.sortedWith(compareBy({lines[it].top},{if(rtl)-lines[it].left else lines[it].left}))
        if(lines.size<5 || width<32)return plain.toIntArray()
        val lo=width/4;val hi=width*3/4
        val cross=IntArray(hi-lo){k->val x=lo+k;lines.count{it.left<x && x<it.right}}
        val min=cross.minOrNull()?:return plain.toIntArray()
        if(min>maxOf(2,lines.size/5))return plain.toIntArray()
        data class Split(val gap:Int,val left:List<Int>,val right:List<Int>,val spans:List<Int>)
        var best:Split?=null;var i=0
        val mh=median(lines.map{(it.bottom-it.top).toDouble()})
        while(i<cross.size){
            if(cross[i]>min){i++;continue}
            val start=i;while(i<cross.size && cross[i]<=min)i++
            val gap=i-start
            if(gap<width*.04)continue
            val mid=lo+(start+i)/2
            val left=lines.indices.filter{lines[it].right<=mid};val right=lines.indices.filter{lines[it].left>=mid}
            val spans=lines.indices.filter{lines[it].left<mid && lines[it].right>mid}
            if(minOf(left.size,right.size)<2)continue
            val ly0=left.minOf{lines[it].top};val ly1=left.maxOf{lines[it].bottom}
            val ry0=right.minOf{lines[it].top};val ry1=right.maxOf{lines[it].bottom}
            val overlap=minOf(ly1,ry1)-maxOf(ly0,ry0);val short=minOf(ly1-ly0,ry1-ry0)
            if(overlap<.3*short || overlap<2*mh)continue
            if(best==null || gap>best.gap)best=Split(gap,left,right,spans)
        }
        val split=best?:return plain.toIntArray()
        var left=split.left;var right=split.right;val result=ArrayList<Int>()
        fun block(cut:Double){
            val a=left.filter{(lines[it].top+lines[it].bottom)/2.0<cut}
            val b=right.filter{(lines[it].top+lines[it].bottom)/2.0<cut}
            left=left-a.toSet();right=right-b.toSet()
            (if(rtl)listOf(b,a) else listOf(a,b)).forEach{c->result.addAll(c.sortedBy{lines[it].top})}
        }
        split.spans.sortedBy{lines[it].top}.forEach{block((lines[it].top+lines[it].bottom)/2.0);result.add(it)}
        block(Double.POSITIVE_INFINITY)
        return if(result.size==lines.size && result.toSet().size==lines.size)result.toIntArray() else plain.toIntArray()
    }
}
