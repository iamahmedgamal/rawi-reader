package com.iamahmedgamal.reader.extract

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import org.json.JSONArray
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Opt-in, isolated PP-OCRv5 mobile pilot. Official Apache-2.0 model assets are pinned
 * by the lab staging task. No network, one CPU thread. The detector is a bounded
 * connected-component approximation to DB postprocessing, not a production layout engine.
 * All output remains explicitly approximate until device + diverse-document validation.
 */
class PaddlePageOcr private constructor(private val ctx: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val chars: List<String> = JSONArray(ctx.assets.open("paddle-ocr-lab/chars.json")
        .bufferedReader().use { it.readText() }).let { a -> List(a.length()) { a.getString(it) } }
    private fun open(name: String): OrtSession = OrtSession.SessionOptions().use { opts ->
        opts.setIntraOpNumThreads(1)
        opts.setInterOpNumThreads(1)
        env.createSession(ctx.assets.open("paddle-ocr-lab/$name").use { it.readBytes() }, opts)
    }
    private val detector = open("det.onnx")
    private val recognizer = try { open("rec.onnx") } catch (e: Exception) { detector.close(); throw e }

    data class Result(val text: String, val words: List<PageAlign.Word>, val blank: Boolean, val score: Double)
    private data class Line(val text: String, val confidence: Float, val box: Rect, val words: List<PageAlign.Word>)
    private data class Candidate(val lines: List<Line>, val rotation: Int, val score: Double, val confidence: Double,
                                 val deskew: Double, val correctedWidth: Int, val correctedHeight: Int)
    private data class Detection(val boxes: List<Rect>, val deskew: Double)
    private data class Run(val left: Int, val top: Int, val right: Int, val sum: Double)
    private data class Component(var left: Int, var top: Int, var right: Int, var bottom: Int,
                                 var area: Int, var sum: Double)
    private data class Token(val text: String, val step: Int, val conf: Float)
    private val latinRun = Regex("[a-zA-Z0-9 :*./%+\\-]+|[^a-zA-Z0-9 :*./%+\\-]")
    private fun Arabic(s: String) = s.count { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
    private fun Latin(s: String) = s.count { it.isLetter() && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
    private fun logical(s: String, rtl: Boolean) = if (rtl) latinRun.findAll(s).map { it.value }.toList().asReversed().joinToString("") else s

    fun page(r: PdfRenderer, index: Int, stop: () -> Boolean): Result? = r.openPage(index).use { page ->
        val ratio = page.height.toDouble() / page.width.coerceAtLeast(1)
        if (ratio !in 0.0002..5000.0) return@use null
        val rw = minOf(1600, kotlin.math.sqrt(5_000_000.0 / ratio).toInt(), (5000.0 / ratio).toInt()).coerceAtLeast(1)
        val rh = (rw * ratio).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            if (white(bitmap)) return@use Result("", emptyList(), true, 0.0)
            var best = candidate(bitmap, 0, stop) ?: return@use null
            // Rotate only when initial evidence is weak; the bounded alternatives were
            // measured on a 90-degree raster. Good initial evidence avoids 4x work.
            if (best.confidence < .75 || best.lines.sumOf { it.text.count(Char::isLetter) } < 4) {
                for (angle in listOf(90, 180, 270)) {
                    if (stop()) return@use null
                    val rotated = Bitmap.createBitmap(bitmap, 0, 0, rw, rh, Matrix().apply { postRotate(angle.toFloat()) }, true)
                    try {
                        val c = candidate(rotated, angle, stop) ?: continue
                        if (c.score > best.score) best = c
                    } finally { if (rotated !== bitmap) rotated.recycle() }
                }
            }
            if (stop() || best.lines.isEmpty() || best.confidence < .50 || best.score <= 0.0) return@use null
            val ar = best.lines.sumOf { Arabic(it.text) }; val la = best.lines.sumOf { Latin(it.text) }
            // The lab's RTL mixed-page fixture has both scripts; preserve a verified central gutter.
            val rtl = ar >= 20 && ar * 4 >= (ar + la)
            val orthoW = if (best.rotation % 180 == 0) rw else rh
            val orthoH = if (best.rotation % 180 == 0) rh else rw
            val order = PaddleLayout.order(best.lines.map { LineOrder.Line(it.box.top, it.box.bottom, it.box.left, it.box.right) }, best.correctedWidth, rtl)
            val sx = page.width.toDouble() / rw; val sy = page.height.toDouble() / rh
            val words = order.flatMap { i ->
                best.lines[i].words.map { w ->
                    val corrected = undoDeskew(Rect(w.left,w.top,w.right,w.bottom),best.deskew,orthoW,orthoH,best.correctedWidth,best.correctedHeight)
                    val b = inverse(corrected, best.rotation, rw, rh)
                    PageAlign.Word(w.text, (b.left * sx).toInt(), (b.top * sy).toInt(),
                        (b.right * sx).toInt(), (b.bottom * sy).toInt(), w.conf)
                }
            }
            Result(order.joinToString("\n") { best.lines[it].text }, words, false, best.score)
        } finally { bitmap.recycle() }
    }

    private fun white(b: Bitmap): Boolean {
        val row = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            if (row.any { (it and 0xffffff) != 0xffffff }) return false
        }
        return true
    }

    private fun inverse(r: Rect, angle: Int, w: Int, h: Int): Rect = when (angle) {
        90 -> Rect(r.top, h - r.right, r.bottom, h - r.left)
        180 -> Rect(w - r.right, h - r.bottom, w - r.left, h - r.top)
        270 -> Rect(w - r.bottom, r.left, w - r.top, r.right)
        else -> Rect(r)
    }

    private fun undoDeskew(r: Rect, angle: Double, w: Int, h: Int, cw: Int, ch: Int): Rect {
        if(angle==0.0)return Rect(r)
        val theta=Math.toRadians(angle);val c=kotlin.math.cos(theta);val s=kotlin.math.sin(theta)
        val pts=listOf(r.left to r.top,r.right to r.top,r.left to r.bottom,r.right to r.bottom).map{(x,y)->
            val dx=x-cw/2.0;val dy=y-ch/2.0
            (c*dx+s*dy+w/2.0) to (-s*dx+c*dy+h/2.0)
        }
        return Rect(kotlin.math.floor(pts.minOf{it.first}).toInt().coerceIn(0,w),kotlin.math.floor(pts.minOf{it.second}).toInt().coerceIn(0,h),
            ceil(pts.maxOf{it.first}).toInt().coerceIn(0,w),ceil(pts.maxOf{it.second}).toInt().coerceIn(0,h))
    }

    private fun input(b: Bitmap, w: Int, h: Int, padWidth: Int, detection: Boolean): FloatArray {
        val scaled = Bitmap.createScaledBitmap(b, w, h, true)
        try {
            val pixel = IntArray(w * h); scaled.getPixels(pixel, 0, w, 0, 0, w, h)
            val a = FloatArray(3 * padWidth * h)
            val mean = floatArrayOf(.485f, .456f, .406f); val std = floatArrayOf(.229f, .224f, .225f)
            for (y in 0 until h) for (x in 0 until w) {
                val px = pixel[y*w+x]
                for (c in 0..2) {
                    val v = ((px shr (8*c)) and 255).toFloat()
                    a[c*padWidth*h+y*padWidth+x] = if (detection) (v/255f-mean[c])/std[c] else v/127.5f-1f
                }
            }
            return a
        } finally { if (scaled !== b) scaled.recycle() }
    }

    private fun detect(b: Bitmap): Detection? {
        val k = 960.0 / maxOf(b.width, b.height)
        val dw = maxOf(32, (b.width*k/32).roundToInt()*32)
        val dh = maxOf(32, (b.height*k/32).roundToInt()*32)
        val inp = input(b, dw, dh, dw, true)
        val mask = OnnxTensor.createTensor(env, FloatBuffer.wrap(inp), longArrayOf(1, 3, dh.toLong(), dw.toLong())).use { t ->
            detector.run(mapOf(detector.inputNames.first() to t)).use { result ->
                @Suppress("UNCHECKED_CAST")
                (result[0].value as Array<Array<Array<FloatArray>>>)[0][0]
            }
        }
        return components(mask,b.width,b.height)
    }

    private fun candidate(b: Bitmap, angle: Int, stop: () -> Boolean): Candidate? {
        if (stop()) return null
        val first=detect(b)?:return null
        // Detector slope is y-down; Android clockwise correction is its opposite.
        val correction= -first.deskew
        val corrected=if(correction==0.0)b else Bitmap.createBitmap(b,0,0,b.width,b.height,Matrix().apply{postRotate(correction.toFloat())},true)
        try {
            if(stop())return null
            val det=if(corrected===b)first else detect(corrected)?:return null
            val lines=ArrayList<Line>()
            for(box in det.boxes) {
                if(stop())return null
                val l=recognize(corrected,box)?:return null
                if(l.text.isNotBlank())lines.add(l)
            }
            val score=lines.sumOf{l->l.text.count(Char::isLetter)*l.confidence.toDouble()*l.confidence*l.confidence}
            return Candidate(lines,angle,score,lines.map{it.confidence.toDouble()}.average().takeIf(Double::isFinite)?:0.0,correction,corrected.width,corrected.height)
        } finally { if(corrected!==b)corrected.recycle() }
    }

    private fun components(m: Array<FloatArray>, width: Int, height: Int): Detection? {
        if (m.isEmpty() || m[0].isEmpty()) return null
        val runs = ArrayList<Run>(); val parents = ArrayList<Int>()
        fun find(i: Int): Int { var k=i; while (parents[k]!=k) { parents[k]=parents[parents[k]]; k=parents[k] }; return k }
        fun join(a: Int,b: Int) { val x=find(a);val y=find(b);if(x!=y) parents[y]=x }
        var last = emptyList<Int>()
        for (y in m.indices) {
            val row=m[y]; val current=ArrayList<Int>();var x=0
            while(x<row.size) {
                if(row[x]<=.3f){x++;continue}
                val start=x;var sum=0.0
                while(x<row.size && row[x]>.3f){sum+=row[x];x++}
                val ix=runs.size
                // A pathological raster fails closed to the established OCR route.
                if(ix>=100_000)return null
                runs.add(Run(start,y,x,sum));parents.add(ix);current.add(ix)
                for(j in last) { val a=runs[j];if(a.right+1<start)continue;if(a.left-1>x)break;join(ix,j) }
            }
            last=current
        }
        val groups=HashMap<Int,Component>()
        for(i in runs.indices) {
            val v=runs[i];val g=groups[find(i)]
            if(g==null)groups[find(i)]=Component(v.left,v.top,v.right,v.top+1,v.right-v.left,v.sum)
            else { g.left=minOf(g.left,v.left);g.top=minOf(g.top,v.top);g.right=maxOf(g.right,v.right);g.bottom=maxOf(g.bottom,v.top+1);g.area+=v.right-v.left;g.sum+=v.sum }
        }
        val boxes=groups.values.filter { it.right-it.left>=3 && it.bottom-it.top>=3 && it.area>=12 && it.sum/it.area>=.6 }.mapTo(ArrayList()) { Rect(it.left,it.top,it.right,it.bottom) }
        if(boxes.size>1000)return null
        var changed=true
        while(changed) {
            changed=false
            outer@ for(i in boxes.indices) for(j in i+1 until boxes.size) {
                val a=boxes[i];val b=boxes[j]
                val h=minOf(a.height(),b.height());val overlap=maxOf(0,minOf(a.bottom,b.bottom)-maxOf(a.top,b.top))
                val gap=maxOf(0,maxOf(a.left,b.left)-minOf(a.right,b.right))
                if(h>=3 && overlap.toDouble()/h>=.5 && gap<=1.5*h){
                    a.union(b);boxes.removeAt(j);changed=true;break@outer
                }
            }
        }
        val sx=width.toDouble()/m[0].size;val sy=height.toDouble()/m.size
        val angles=ArrayList<Double>()
        for(a in boxes){
            if(a.width()<maxOf(30,4*a.height()))continue
            var n=0.0;var sumX=0.0;var sumY=0.0;var sumXX=0.0;var sumXY=0.0
            for(y in a.top until a.bottom)for(x in a.left until a.right)if(m[y][x]>.3f){
                val dx=(x-a.left).toDouble();val dy=(y-a.top).toDouble()
                n++;sumX+=dx;sumY+=dy;sumXX+=dx*dx;sumXY+=dx*dy
            }
            val denom=n*sumXX-sumX*sumX
            if(n>=30 && denom>n*n)angles.add(Math.toDegrees(kotlin.math.atan((n*sumXY-sumX*sumY)/denom*sy/sx)))
        }
        val rects=boxes.map { a ->
            val px=maxOf(5.0,a.height()*sx*.35);val py=maxOf(5.0,a.height()*sy*.35)
            Rect((a.left*sx-px).toInt().coerceIn(0,width), (a.top*sy-py).toInt().coerceIn(0,height),
                ceil(a.right*sx+px).toInt().coerceIn(0,width),ceil(a.bottom*sy+py).toInt().coerceIn(0,height))
        }.filter { it.width()>0 && it.height()>0 }
        return Detection(rects,PaddleLayout.deskewDegrees(angles))
    }

    private fun recognize(b: Bitmap, box: Rect): Line? {
        val crop=Bitmap.createBitmap(b,box.left,box.top,box.width(),box.height())
        try {
            val rw=ceil(48.0*box.width()/box.height()).toInt().coerceAtLeast(1)
            val iw=maxOf(320,rw);if(iw>3200)return null
            val x=input(crop,rw,48,iw,false)
            val pred=OnnxTensor.createTensor(env,FloatBuffer.wrap(x),longArrayOf(1,3,48,iw.toLong())).use { t ->
                recognizer.run(mapOf(recognizer.inputNames.first() to t)).use { out ->
                    @Suppress("UNCHECKED_CAST")
                    (out[0].value as Array<Array<FloatArray>>)[0]
                }
            }
            val tok=ArrayList<Token>();var prev=-1
            for(i in pred.indices){
                val probs=pred[i];if(probs.size!=chars.size)return null
                var id=0;for(j in 1 until probs.size)if(probs[j]>probs[id])id=j
                if(id!=0 && id!=prev)tok.add(Token(chars[id],i,probs[id]))
                prev=id
            }
            val raw=tok.joinToString(""){it.text};val rtl=Arabic(raw)>Latin(raw)
            val text=logical(raw,rtl)
            val confidence=tok.map{it.conf.toDouble()}.average().takeIf(Double::isFinite)?.toFloat()?:0f
            // CTC gives coarse horizontal token intervals, not exact glyph boxes.
            // Keep word boxes only if logical word reconstruction exactly agrees with full decoded line.
            val groups=ArrayList<List<Token>>();var group=ArrayList<Token>()
            for(t in tok){if(t.text.isBlank()){if(group.isNotEmpty()){groups.add(group);group=ArrayList()}}else group.add(t)}
            if(group.isNotEmpty())groups.add(group)
            val ordered=if(rtl)groups.asReversed() else groups
            val words=ordered.map { g ->
                val s=logical(g.joinToString(""){it.text},rtl)
                val factor=box.width().toDouble()*iw/(rw*pred.size.coerceAtLeast(1))
                val left=(box.left+(g.first().step-1)*factor).toInt().coerceIn(box.left,box.right-1)
                val right=ceil(box.left+(g.last().step+2)*factor).toInt().coerceIn(left+1,box.right)
                PageAlign.Word(s,left,box.top,right,box.bottom,(g.map{it.conf.toDouble()}.average()*100).toFloat())
            }
            val valid=if(words.map{it.text}==text.trim().split(Regex("\\s+")).filter{it.isNotBlank()})words else emptyList()
            return Line(text,confidence,box,valid)
        } finally { if(crop!==b)crop.recycle() }
    }

    override fun close(){runCatching{recognizer.close()};runCatching{detector.close()}}
    companion object {
        fun openIfEnabled(ctx: Context): PaddlePageOcr? =
            if (com.iamahmedgamal.reader.BuildConfig.ISOLATED_LAB && com.iamahmedgamal.reader.BuildConfig.PADDLE_OCR_LAB)
                runCatching { PaddlePageOcr(ctx) }.getOrNull() else null
    }
}
