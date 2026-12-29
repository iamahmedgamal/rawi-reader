import com.iamahmedgamal.reader.extract.LineOrder
import com.iamahmedgamal.reader.extract.OcrLanguage
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.extract.PaddleLayout
import kotlin.math.abs

fun main() {
    var passed=0
    fun checkCase(name:String, condition:Boolean) { check(condition){name};println("PASS $name");passed++ }
    val textPages=setOf(1,3,5,8,10)
    val raw=(1..12).map { i ->
        when {
            i in textPages -> "This is a unique synthetic text layer on physical page $i.\nThe reader must preserve this independent sentence and its source, with page number $i."
            i<=9 -> "Recovered experimental text from physical page $i."
            else -> ""
        }
    }
    val keep=(1..12).map{it<=10}
    val prepared=PageText.preparePhysicalPages(raw,keep)
    checkCase("all twelve physical slots remain",prepared.size==12)
    for(i in textPages)checkCase("trusted physical page $i retained",prepared[i-1]==raw[i-1])
    checkCase("external recovered text remains",prepared[1]==raw[1] && prepared[3]==raw[3])
    checkCase("two physical blanks remain",prepared[10].isEmpty()&&prepared[11].isEmpty())
    val guarded=PageText.guardPages(listOf(PageText.Page("\u0643\u0644\u0645\u0627\u062a \u0645\u0634\u0645\u0648\u0644\u0629",trustedTextLayer=true)),emptySet(),7)
    checkCase("trusted lexically uncertain Arabic not discarded",guarded.approximate==1&&guarded.unreadable==0)
    checkCase("confirmed blank not unreadable",PageText.guardPages(listOf(PageText.Page("",confirmedBlank=true)),emptySet()).unreadable==0)
    val ar=OcrLanguage.evidence(listOf(PageAlign.Word("\u0627\u0644\u0639\u0631\u0628\u064a\u0629",0,0,20,10,90f)),OcrLanguage.Language.ARABIC)
    val en=OcrLanguage.evidence(listOf(PageAlign.Word("English",0,0,20,10,95f),PageAlign.Word("recognition",0,0,20,10,92f)),OcrLanguage.Language.ENGLISH)
    checkCase("separate per-page language evidence",OcrLanguage.choose(ar,en)==OcrLanguage.Language.ENGLISH)
    checkCase("coherent skew estimate",abs(PaddleLayout.deskewDegrees(listOf(-1.8,-1.9,-2.0))+1.9)<.001)
    checkCase("too few lines no deskew",PaddleLayout.deskewDegrees(listOf(-2.0,-2.1))==0.0)
    checkCase("inconsistent slopes no deskew",PaddleLayout.deskewDegrees(listOf(-4.0,-2.0,3.0,5.0))==0.0)
    checkCase("upright no deskew",PaddleLayout.deskewDegrees(listOf(.1,.2,.3))==0.0)
    checkCase("large angle not small deskew",PaddleLayout.deskewDegrees(listOf(89.0,90.0,91.0))==0.0)
    val boxes=listOf(
        LineOrder.Line(300,340,100,800), LineOrder.Line(200,240,1100,1900),
        LineOrder.Line(50,90,700,1300), LineOrder.Line(200,240,100,800),
        LineOrder.Line(400,440,1100,1900), LineOrder.Line(300,340,1100,1900),
        LineOrder.Line(400,440,100,800))
    checkCase("spanning heading then right and left columns",PaddleLayout.order(boxes,2000,true).contentEquals(intArrayOf(2,1,5,4,3,0,6)))
    checkCase("spanning heading then left and right columns",PaddleLayout.order(boxes,2000,false).contentEquals(intArrayOf(2,3,0,6,1,5,4)))
    checkCase("single column top-to-bottom",PaddleLayout.order(listOf(LineOrder.Line(40,60,100,200),LineOrder.Line(10,30,80,300),LineOrder.Line(70,90,40,210)),400,true).contentEquals(intArrayOf(1,0,2)))
    println("$passed checks passed")
}
