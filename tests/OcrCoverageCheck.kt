import com.iamahmedgamal.reader.extract.OcrCoverage
import com.iamahmedgamal.reader.extract.PageImage
import com.iamahmedgamal.reader.extract.PageText
import java.io.File
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val band = { top: Int, bottom: Int -> OcrCoverage.Band(top, bottom) }
    val w = 1000; val h = 1200
    val px = IntArray(w*h) { -1 }
    for (top in listOf(100,200,300)) for (y in top until top+30) for (x in 50 until 450) if (x%8 < 3) px[y*w+x] = 0xff000000.toInt()
    val lines = OcrCoverage.inkBands(px,w,h)
    check(lines == listOf(band(100,130),band(200,230),band(300,330))); println("PASS three separated visual lines")
    check(!OcrCoverage.possibleMissingRows(lines,lines)); println("PASS all lines covered")
    check(OcrCoverage.possibleMissingRows(lines,listOf(lines[0],lines[2]))); println("PASS entire missed middle line detected")
    check(!OcrCoverage.possibleMissingRows(lines,emptyList())); println("PASS blank recognition does not pretend coverage")
    check(!OcrCoverage.possibleMissingRows(lines.take(2),lines.take(1))); println("PASS too little visual evidence")
    check(OcrCoverage.inkBands(IntArray(20),100,100).isEmpty()); println("PASS mismatched pixel array safe")
    check(OcrCoverage.inkBands(IntArray(w*h){-1},w,h).isEmpty()); println("PASS blank page safe")
    val body = "This recognised sentence remains intact."
    val guarded = PageText.guardPages(listOf(PageText.Page(body, englishOcrQuality=PageText.Quality.NORMAL,possibleMissingRows=true)),emptySet(),7)
    check(guarded.approximate==1 && guarded.unreadable==0 && guarded.pages.single().substringAfter('\n') == body && PageText.markPage(guarded.pages.single().lineSequence().first())==7); println("PASS warning retains all recognized text and actual page number")
    check(PageText.guardPages(listOf(PageText.Page(body, englishOcrQuality=PageText.Quality.NORMAL)),emptySet()).pages.single()==body); println("PASS normal page unchanged")
    // Both columns share row heights; one absent left row must not be masked by the right column.
    for (top in listOf(100,200,300)) for (y in top until top+30) for (x in 650 until 950) if (x%8 < 3) px[y*w+x] = 0xff000000.toInt()
    val regions=OcrCoverage.inkRegions(px,w,h)
    check(regions.size==6); println("PASS strong gutter checks six individual column rows")
    check(OcrCoverage.possibleMissingRegions(regions,regions.filterNot { it.left==0 && it.top==200 })); println("PASS other column cannot mask missing row")
    check(!OcrCoverage.possibleMissingRegions(regions,regions)); println("PASS complete two-column coverage unchanged")
    // Optional independent host evidence: original rendered page and Tesseract word geometry.
    // CLI TSV is a host experiment, not Android OCR instrumentation.
    for (arg in args) {
        val fields=arg.split('|'); require(fields.size==3)
        val img=ImageIO.read(File(fields[0])); val pixels=img.getRGB(0,0,img.width,img.height,null,0,img.width)
        PageImage.normalizeInPlace(pixels,img.width,img.height)
        val ink=OcrCoverage.inkRegions(pixels,img.width,img.height)
        val words=File(fields[1]).readLines().drop(1).mapNotNull { line ->
            val a=line.split('\t'); if(a.size<12 || a[0]!="5" || (a[10].toFloatOrNull()?:-1f)<=25 || a[11].isBlank()) null else OcrCoverage.Region(a[6].toInt(),a[7].toInt(),a[6].toInt()+a[8].toInt(),a[7].toInt()+a[9].toInt())
        }
        val actual=OcrCoverage.possibleMissingRegions(ink,words)
        check(actual==fields[2].toBooleanStrict()) { "${fields[0]} expected ${fields[2]}, got $actual (${ink.size} bands)" }
        println("PASS ${File(fields[0]).name} ${ink.size} ink bands, possibleMissingRows=$actual")
    }
}
